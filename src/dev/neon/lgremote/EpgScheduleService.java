package dev.neon.lgremote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import java.util.Calendar;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Headless shortService foreground worker for EPG Auto-Wake & Watch:
 * - Phase "START": Wake LG webOS TV via WoL and tune to the scheduled channel.
 * - Phase "END": Show 15s Keep Watching grace alert, then safely power off or blank screen (NEVER sends WoL).
 */
public final class EpgScheduleService extends Service {
    private static final String TAG = "LGRemote";
    private static final String PREFS_NAME = "lg_remote_prefs";

    private static final String CHANNEL_ID = "epg_schedule_channel";
    private static final String CHANNEL_NAME = "Scheduled TV Actions";
    private static final String GRACE_CHANNEL_ID = "epg_schedule_grace_channel";
    private static final String GRACE_CHANNEL_NAME = "Auto Off Countdown";

    private static final int ONGOING_NOTIF_ID = 201;
    private static final int RESULT_NOTIF_ID = 202;
    private static final int GRACE_NOTIF_ID = 203;

    public static final String ACTION_CANCEL_RUNNING = "dev.neon.lgremote.ACTION_EPG_CANCEL_RUNNING";

    private static final long WAKE_LOCK_TIMEOUT_MS = 45_000L;
    private static final long START_TOTAL_TIMEOUT_MS = 32_000L;
    private static final long START_CONNECT_TIMEOUT_MS = 30_000L;
    private static final long WOL_INTERVAL_MS = 2_500L;
    private static final long CONNECT_RETRY_MS = 2_000L;
    private static final long TUNE_SETTLE_MS = 1_500L;

    private static final long END_GRACE_MS = 15_000L;
    private static final long END_CONNECT_TIMEOUT_MS = 6_000L;
    private static final long END_ACK_SETTLE_MS = 1_000L;

    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private final AtomicInteger activeRunId = new AtomicInteger(0);
    private volatile CountDownLatch activeGraceLatch;
    private volatile WsClient activeWs;
    private volatile Thread workerThread;
    private volatile PowerManager.WakeLock currentWakeLock;
    private volatile String activeScheduleId;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        ensureNotificationChannels();
        String action = intent != null ? intent.getAction() : null;
        if (ACTION_CANCEL_RUNNING.equals(action)) {
            cancelled.set(true);
            CountDownLatch latch = activeGraceLatch;
            if (latch != null) latch.countDown();
            closeActiveSocket();
            Thread t = workerThread;
            if (t != null) t.interrupt();
            cancelGraceNotification();
            String schedId = intent != null ? intent.getStringExtra(EpgScheduleManager.EXTRA_SCHEDULE_ID) : null;
            if (schedId == null || schedId.isEmpty()) schedId = activeScheduleId;
            if (schedId != null && !schedId.isEmpty()) {
                EpgScheduleManager.cancel(this, schedId);
            } else {
                EpgScheduleManager.notifyChanged(this);
            }
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }

        String scheduleId = intent != null ? intent.getStringExtra(EpgScheduleManager.EXTRA_SCHEDULE_ID) : null;
        String phase = intent != null ? intent.getStringExtra(EpgScheduleManager.EXTRA_PHASE) : null;
        boolean isEndPhase = EpgScheduleManager.PHASE_END.equals(phase);

        EpgScheduleManager.ScheduledWatch watch = scheduleId != null
                ? EpgScheduleManager.findById(this, scheduleId) : null;

        String chLabel = watch != null ? displayChannelName(watch) : "LG TV";
        String pgmLabel = watch != null && !watch.programmeTitle.isEmpty()
                ? watch.programmeTitle : "Scheduled programme";

        if (isEndPhase) {
            boolean powerOff = watch == null || EpgScheduleManager.END_POWER_OFF.equals(watch.endAction);
            String title = powerOff ? "TV Power Off in 15s" : "TV Screen Off in 15s";
            String text = "End of " + pgmLabel + " on " + chLabel;
            startForegroundCompat(buildOngoingNotification(title, text, "Keep Watching", scheduleId, 0L));
        } else {
            startForegroundCompat(buildOngoingNotification(
                    "Waking TV for " + chLabel, pgmLabel, "Cancel", scheduleId, 0L));
        }

        if (watch == null || (isEndPhase && !watch.hasEndAction())) {
            cancelGraceNotification();
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        activeScheduleId = watch.id;
        cancelled.set(false);
        final int runId = activeRunId.incrementAndGet();
        final EpgScheduleManager.ScheduledWatch target = watch;

        CountDownLatch prevLatch = activeGraceLatch;
        if (prevLatch != null) prevLatch.countDown();
        cancelGraceNotification();
        closeActiveSocket();
        Thread prev = workerThread;
        if (prev != null) prev.interrupt();

        Thread t = new Thread(() -> {
            if (isEndPhase) {
                runEndAction(target, runId, startId);
            } else {
                runStartWakeAndTune(target, runId, startId);
            }
        }, isEndPhase ? "epg-end-action" : "epg-wake-tune");
        workerThread = t;
        t.start();
        return START_NOT_STICKY;
    }

    private void startForegroundCompat(Notification notif) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ONGOING_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
        } else {
            startForeground(ONGOING_NOTIF_ID, notif);
        }
    }

    private void runStartWakeAndTune(EpgScheduleManager.ScheduledWatch watch, int runId, int startId) {
        PowerManager.WakeLock wl = acquireWakeLock();
        String resultTitle = null;
        String resultText = null;
        String chLabel = displayChannelName(watch);
        String pgmLabel = watch.programmeTitle.isEmpty() ? chLabel : watch.programmeTitle;

        try {
            if (!WebOsClient.isWifiConnected(this)) {
                resultTitle = "Skipped: " + pgmLabel;
                resultText = "Not connected to Wi-Fi";
                return;
            }

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String ip = prefs.getString("ip", "").trim();
            String mac = prefs.getString("mac", "").trim();
            String clientKey = prefs.getString("clientKey", "").trim();
            boolean savedUseTls = prefs.getBoolean("useTls", false);

            if (ip.isEmpty()) {
                resultTitle = "Could not wake TV for " + pgmLabel;
                resultText = "No LG TV configured in app";
                return;
            }

            String[] resolved = resolveChannelTarget(prefs, watch.channelId, watch.channelNumber, watch.channelName);
            String targetChId = resolved[0];
            String targetChNum = resolved[1];

            long startedAt = System.currentTimeMillis();
            long overallDeadline = startedAt + START_TOTAL_TIMEOUT_MS;
            long connectDeadline = Math.min(overallDeadline, startedAt + START_CONNECT_TIMEOUT_MS);

            AtomicBoolean registered = new AtomicBoolean(false);
            AtomicBoolean openChError = new AtomicBoolean(false);
            AtomicReference<String> openChReqId = new AtomicReference<>("");
            AtomicReference<CountDownLatch> openChDone = new AtomicReference<>(new CountDownLatch(1));
            AtomicInteger seq = new AtomicInteger(1);

            long lastWolAt = 0L;
            int attempt = 0;

            while (!cancelled.get() && activeRunId.get() == runId
                    && !registered.get() && System.currentTimeMillis() < connectDeadline) {
                boolean useTlsNow = (attempt % 2 == 0) ? savedUseTls : !savedUseTls;
                attempt++;

                final CountDownLatch attemptDone = new CountDownLatch(1);
                final AtomicReference<WsClient> ref = new AtomicReference<>();
                final String regId = "w_" + seq.getAndIncrement();
                String url = (useTlsNow ? "wss://" : "ws://") + ip + ":" + (useTlsNow ? 3001 : 3000);

                try {
                    WsClient ws = new WsClient(url, new WsClient.Listener() {
                        @Override
                        public void onOpen() {
                            if (cancelled.get() || activeWs != ref.get()) {
                                attemptDone.countDown();
                                return;
                            }
                            try {
                                JSONObject reg = WebOsClient.buildRegisterRequest(regId, clientKey);
                                WsClient c = ref.get();
                                if (c != null) c.send(reg.toString());
                            } catch (Exception e) {
                                attemptDone.countDown();
                            }
                        }

                        @Override
                        public void onMessage(String text) {
                            if (cancelled.get() || activeWs != ref.get()) return;
                            try {
                                JSONObject msg = new JSONObject(text);
                                String type = msg.optString("type");
                                String id = msg.optString("id");
                                JSONObject payload = msg.optJSONObject("payload");

                                if ("registered".equals(type) && payload != null) {
                                    String newKey = payload.optString("client-key", "").trim();
                                    SharedPreferences.Editor ed = prefs.edit().putBoolean("useTls", useTlsNow);
                                    if (!newKey.isEmpty()) ed.putString("clientKey", newKey);
                                    ed.apply();
                                    registered.set(true);
                                    attemptDone.countDown();
                                } else if ("response".equals(type) && id.equals(regId)
                                        && payload != null && "PROMPT".equals(payload.optString("pairingType"))) {
                                    Log.w(TAG, "Scheduled wake requires TV pairing prompt");
                                    attemptDone.countDown();
                                } else if ("error".equals(type) && id.equals(regId)) {
                                    Log.w(TAG, "Scheduled wake register error: " + msg);
                                    attemptDone.countDown();
                                } else if (id.equals(openChReqId.get())) {
                                    if ("error".equals(type)) {
                                        openChError.set(true);
                                    }
                                    openChDone.get().countDown();
                                }
                            } catch (Exception ignored) {}
                        }

                        @Override
                        public void onClosed(String reason) {
                            attemptDone.countDown();
                            if (registered.get()) openChDone.get().countDown();
                        }
                    });
                    ref.set(ws);
                    activeWs = ws;
                    ws.connect(1800);
                } catch (Exception e) {
                    attemptDone.countDown();
                }

                long waitStart = System.currentTimeMillis();
                while (!cancelled.get() && activeRunId.get() == runId
                        && !registered.get() && attemptDone.getCount() > 0) {
                    long tNow = System.currentTimeMillis();
                    if (tNow >= connectDeadline) break;
                    if (!mac.isEmpty() && (tNow - lastWolAt) >= WOL_INTERVAL_MS && (tNow - waitStart) >= 250L) {
                        lastWolAt = tNow;
                        SsdpDiscovery.sendWol(mac, ip);
                    }
                    try {
                        attemptDone.await(300L, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }

                if (registered.get()) break;

                if (!mac.isEmpty() && !cancelled.get() && (System.currentTimeMillis() - lastWolAt) >= WOL_INTERVAL_MS) {
                    lastWolAt = System.currentTimeMillis();
                    SsdpDiscovery.sendWol(mac, ip);
                }

                closeActiveSocket();
                long remaining = connectDeadline - System.currentTimeMillis();
                if (remaining <= 0 || cancelled.get() || activeRunId.get() != runId) break;
                try {
                    Thread.sleep(Math.min(CONNECT_RETRY_MS, remaining));
                } catch (InterruptedException ignored) {
                    break;
                }
            }

            if (cancelled.get() || activeRunId.get() != runId) return;

            WsClient ws = activeWs;
            if (!registered.get() || ws == null || !ws.isOpen()) {
                resultTitle = "Could not wake TV for " + pgmLabel;
                resultText = mac.isEmpty()
                        ? "Connect to TV once to save MAC for Wake-on-LAN"
                        : "TV did not respond on Wi-Fi";
                return;
            }

            // Ensure TV display wakes if screen was blanked
            try {
                JSONObject wakePayload = new JSONObject().put("standbyMode", "active");
                sendSsap(ws, "w_" + seq.getAndIncrement(),
                        "ssap://com.webos.service.tvpower/power/turnOnScreen", wakePayload);
                sendSsap(ws, "w_" + seq.getAndIncrement(),
                        "ssap://com.webos.service.tv.power/turnOnScreen", wakePayload);
            } catch (Exception ignored) {}

            boolean sentTune = false;
            long tuneStartedAt = System.currentTimeMillis();
            JSONObject chPayload = buildOpenChannelPayload(targetChId, targetChNum);
            if (chPayload.length() > 0) {
                openChError.set(false);
                openChDone.set(new CountDownLatch(1));
                String reqId = "w_" + seq.getAndIncrement();
                openChReqId.set(reqId);
                sendSsap(ws, reqId, "ssap://tv/openChannel", chPayload);
                sentTune = true;
                try {
                    openChDone.get().await(Math.max(500L, Math.min(TUNE_SETTLE_MS, overallDeadline - System.currentTimeMillis())),
                            TimeUnit.MILLISECONDS);
                } catch (InterruptedException ignored) {}

                if (openChError.get() && !cancelled.get() && ws.isOpen()) {
                    try {
                        sendSsap(ws, "w_" + seq.getAndIncrement(),
                                "ssap://system.launcher/launch",
                                new JSONObject().put("id", "com.webos.app.livetv"));
                        Thread.sleep(700L);
                        tuneStartedAt = System.currentTimeMillis();
                        openChError.set(false);
                        openChDone.set(new CountDownLatch(1));
                        String retryId = "w_" + seq.getAndIncrement();
                        openChReqId.set(retryId);
                        sendSsap(ws, retryId, "ssap://tv/openChannel", chPayload);
                        openChDone.get().await(TUNE_SETTLE_MS, TimeUnit.MILLISECONDS);
                    } catch (Exception ignored) {}
                }
            } else {
                try {
                    sendSsap(ws, "w_" + seq.getAndIncrement(),
                            "ssap://system.launcher/launch",
                            new JSONObject().put("id", "com.webos.app.livetv"));
                    sentTune = true;
                } catch (Exception ignored) {}
            }

            if (sentTune && !cancelled.get()) {
                long waitMore = TUNE_SETTLE_MS - (System.currentTimeMillis() - tuneStartedAt);
                if (waitMore > 0L) {
                    try { Thread.sleep(waitMore); } catch (InterruptedException ignored) {}
                }
                resultTitle = "TV tuned to " + chLabel;
                if (watch.hasEndAction() && watch.endTriggerAtMs > System.currentTimeMillis()) {
                    String endTime = formatHhMm(watch.endTriggerAtMs);
                    resultText = EpgScheduleManager.END_POWER_OFF.equals(watch.endAction)
                            ? ("Auto Power Off armed for " + endTime)
                            : ("Auto Screen Off armed for " + endTime);
                } else {
                    resultText = pgmLabel;
                }
            } else if (!cancelled.get()) {
                resultTitle = "Could not wake TV for " + pgmLabel;
                resultText = "Channel unavailable on TV";
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in EpgScheduleService START phase", e);
            if (!cancelled.get()) {
                resultTitle = "Could not wake TV for " + pgmLabel;
                resultText = "Wake error";
            }
        } finally {
            closeActiveSocket();
            if (activeRunId.get() == runId && !cancelled.get()) {
                EpgScheduleManager.markStartExecuted(this, watch.id);
            }
            releaseWakeLock(wl);
            if (activeRunId.get() == runId) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                if (!cancelled.get() && resultTitle != null) {
                    postResultNotification(resultTitle, resultText != null ? resultText : "");
                }
                stopSelf(startId);
            }
        }
    }

    /** Phase 2: 15s Keep Watching grace alert, then fast SSAP Power Off / Screen Off (ZERO WoL). */
    private void runEndAction(EpgScheduleManager.ScheduledWatch watch, int runId, int startId) {
        PowerManager.WakeLock wl = acquireWakeLock();
        String resultTitle = null;
        String resultText = null;
        String chLabel = displayChannelName(watch);
        String pgmLabel = watch.programmeTitle.isEmpty() ? chLabel : watch.programmeTitle;
        boolean powerOff = EpgScheduleManager.END_POWER_OFF.equals(watch.endAction);

        try {
            if (!WebOsClient.isWifiConnected(this)) {
                resultTitle = "Skipped: " + pgmLabel;
                resultText = "Not connected to Wi-Fi";
                return;
            }

            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String ip = prefs.getString("ip", "").trim();
            String clientKey = prefs.getString("clientKey", "").trim();
            boolean savedUseTls = prefs.getBoolean("useTls", false);
            if (ip.isEmpty()) {
                return;
            }

            // 15-second grace countdown alert with prominent "Keep Watching" action.
            long graceEndMs = System.currentTimeMillis() + END_GRACE_MS;
            String alertTitle = powerOff ? "TV Power Off in 15s" : "TV Screen Off in 15s";
            String alertText = "End of " + pgmLabel + " on " + chLabel;
            postGraceAlertNotification(alertTitle, alertText, watch.id, graceEndMs);
            updateOngoingNotification(alertTitle, alertText, "Keep Watching", watch.id, graceEndMs);

            CountDownLatch graceLatch = new CountDownLatch(1);
            activeGraceLatch = graceLatch;
            try {
                graceLatch.await(END_GRACE_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {
                return;
            } finally {
                if (activeGraceLatch == graceLatch) activeGraceLatch = null;
                cancelGraceNotification();
            }

            if (cancelled.get() || activeRunId.get() != runId) return;

            // Fast single headless connect — strictly ZERO Wake-on-LAN packets.
            updateOngoingNotification(
                    powerOff ? "Turning off TV..." : "Turning off TV screen...",
                    alertText, "Keep Watching", watch.id, 0L);

            long connectDeadline = System.currentTimeMillis() + END_CONNECT_TIMEOUT_MS;
            AtomicBoolean registered = new AtomicBoolean(false);
            AtomicInteger seq = new AtomicInteger(1);

            for (int attempt = 0; attempt < 2 && !cancelled.get() && activeRunId.get() == runId
                    && !registered.get(); attempt++) {
                long remaining = connectDeadline - System.currentTimeMillis();
                if (remaining <= 200L) break;
                boolean useTlsNow = (attempt == 0) ? savedUseTls : !savedUseTls;
                final CountDownLatch attemptDone = new CountDownLatch(1);
                final AtomicReference<WsClient> ref = new AtomicReference<>();
                final String regId = "e_" + seq.getAndIncrement();
                String url = (useTlsNow ? "wss://" : "ws://") + ip + ":" + (useTlsNow ? 3001 : 3000);

                try {
                    WsClient ws = new WsClient(url, new WsClient.Listener() {
                        @Override
                        public void onOpen() {
                            if (cancelled.get() || activeWs != ref.get()) {
                                attemptDone.countDown();
                                return;
                            }
                            try {
                                JSONObject reg = WebOsClient.buildRegisterRequest(regId, clientKey);
                                WsClient c = ref.get();
                                if (c != null) c.send(reg.toString());
                            } catch (Exception e) {
                                attemptDone.countDown();
                            }
                        }

                        @Override
                        public void onMessage(String text) {
                            if (cancelled.get() || activeWs != ref.get()) return;
                            try {
                                JSONObject msg = new JSONObject(text);
                                String type = msg.optString("type");
                                String id = msg.optString("id");
                                JSONObject payload = msg.optJSONObject("payload");

                                if ("registered".equals(type) && payload != null) {
                                    String newKey = payload.optString("client-key", "").trim();
                                    SharedPreferences.Editor ed = prefs.edit().putBoolean("useTls", useTlsNow);
                                    if (!newKey.isEmpty()) ed.putString("clientKey", newKey);
                                    ed.apply();
                                    registered.set(true);
                                    attemptDone.countDown();
                                } else if ("response".equals(type) && id.equals(regId)
                                        && payload != null && "PROMPT".equals(payload.optString("pairingType"))) {
                                    attemptDone.countDown();
                                } else if ("error".equals(type) && id.equals(regId)) {
                                    attemptDone.countDown();
                                }
                            } catch (Exception ignored) {}
                        }

                        @Override
                        public void onClosed(String reason) {
                            attemptDone.countDown();
                        }
                    });
                    ref.set(ws);
                    activeWs = ws;
                    int connectTimeout = (int) Math.max(800L, Math.min(2800L, remaining));
                    ws.connect(connectTimeout);
                } catch (Exception e) {
                    attemptDone.countDown();
                }

                long waitMs = Math.max(0L, connectDeadline - System.currentTimeMillis());
                if (waitMs > 0L) {
                    try {
                        attemptDone.await(Math.min(waitMs, 3_000L), TimeUnit.MILLISECONDS);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                }
                if (registered.get()) break;
                closeActiveSocket();
            }

            if (cancelled.get() || activeRunId.get() != runId) return;

            WsClient ws = activeWs;
            if (!registered.get() || ws == null || !ws.isOpen()) {
                // TV is already off or unreachable — finish silently without waking it or spamming errors.
                Log.d(TAG, "END phase skipped silently (TV unreachable/off, no WoL sent): " + watch.id);
                return;
            }

            if (powerOff) {
                sendSsap(ws, "e_" + seq.getAndIncrement(), "ssap://system/turnOff", null);
            } else {
                JSONObject payload = new JSONObject().put("standbyMode", "active");
                sendSsap(ws, "e_" + seq.getAndIncrement(),
                        "ssap://com.webos.service.tvpower/power/turnOffScreen", payload);
                sendSsap(ws, "e_" + seq.getAndIncrement(),
                        "ssap://com.webos.service.tv.power/turnOffScreen", payload);
            }

            try {
                Thread.sleep(END_ACK_SETTLE_MS);
            } catch (InterruptedException ignored) {
                return;
            }

            if (!cancelled.get()) {
                resultTitle = powerOff ? "TV turned off" : "TV screen turned off";
                resultText = "End of " + pgmLabel;
            }
        } catch (Exception e) {
            Log.e(TAG, "Error in EpgScheduleService END phase", e);
        } finally {
            cancelGraceNotification();
            closeActiveSocket();
            if (activeRunId.get() == runId && !cancelled.get()) {
                EpgScheduleManager.cancel(this, watch.id);
            }
            releaseWakeLock(wl);
            if (activeRunId.get() == runId) {
                stopForeground(STOP_FOREGROUND_REMOVE);
                if (!cancelled.get() && resultTitle != null) {
                    postResultNotification(resultTitle, resultText != null ? resultText : "");
                }
                stopSelf(startId);
            }
        }
    }

    private PowerManager.WakeLock acquireWakeLock() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm == null) return null;
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lgremote:epg_schedule");
        wl.setReferenceCounted(false);
        wl.acquire(WAKE_LOCK_TIMEOUT_MS);
        currentWakeLock = wl;
        return wl;
    }

    private void releaseWakeLock(PowerManager.WakeLock wl) {
        if (wl != null && wl.isHeld()) {
            try { wl.release(); } catch (Exception ignored) {}
        }
        if (currentWakeLock == wl) currentWakeLock = null;
    }

    private static void sendSsap(WsClient ws, String id, String uri, JSONObject payload) {
        if (ws == null || !ws.isOpen()) return;
        try {
            JSONObject obj = new JSONObject()
                    .put("id", id)
                    .put("type", "request")
                    .put("uri", uri);
            if (payload != null) obj.put("payload", payload);
            ws.send(obj.toString());
        } catch (Exception ignored) {}
    }

    private static JSONObject buildOpenChannelPayload(String channelId, String channelNumber) {
        JSONObject payload = new JSONObject();
        try {
            if (channelId != null && !channelId.isEmpty() && !channelId.contains(".")) {
                payload.put("channelId", channelId);
            }
            if (channelNumber != null && !channelNumber.isEmpty()
                    && (channelId == null || !channelId.contains("."))) {
                payload.put("channelNumber", channelNumber);
            }
        } catch (Exception ignored) {}
        return payload;
    }

    /** Resolves an EPG target against cached TV channels so XMLTV fallback entries tune cleanly. */
    private static String[] resolveChannelTarget(SharedPreferences prefs, String rawId,
                                                 String rawNum, String rawName) {
        String id = rawId != null ? rawId.trim() : "";
        String num = rawNum != null ? rawNum.trim() : "";
        String name = rawName != null ? rawName.trim() : "";
        String json = prefs.getString("savedChannelsJson", "");
        if (json == null || json.isEmpty()) return new String[]{id, num};
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String cId = o.optString("id", "").trim();
                if (!id.isEmpty() && id.equals(cId)) {
                    return new String[]{cId, o.optString("num", num).trim()};
                }
            }
            String normTarget = ChannelAliases.normalize(ChannelAliases.stripSuffix(name));
            if (!normTarget.isEmpty()) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String cName = o.optString("name", "").trim();
                    if (normTarget.equals(ChannelAliases.normalize(ChannelAliases.stripSuffix(cName)))) {
                        return new String[]{o.optString("id", "").trim(), o.optString("num", num).trim()};
                    }
                }
            }
        } catch (Exception ignored) {}
        return new String[]{id, num};
    }

    private void closeActiveSocket() {
        WsClient old = activeWs;
        activeWs = null;
        if (old != null) {
            try { old.close(); } catch (Exception ignored) {}
        }
    }

    private void ensureNotificationChannels() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(GRACE_CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    GRACE_CHANNEL_ID, GRACE_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH);
            ch.setShowBadge(false);
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[]{0, 180, 90, 180});
            nm.createNotificationChannel(ch);
        }
    }

    private PendingIntent makeCancelPendingIntent(int reqCode, String scheduleId) {
        Intent cancelIntent = new Intent(this, EpgScheduleService.class);
        cancelIntent.setAction(ACTION_CANCEL_RUNNING);
        if (scheduleId != null) cancelIntent.putExtra(EpgScheduleManager.EXTRA_SCHEDULE_ID, scheduleId);
        return PendingIntent.getService(
                this, reqCode, cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildOngoingNotification(String title, String text, String actionLabel,
                                                  String scheduleId, long countdownTargetMs) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(
                this, ONGOING_NOTIF_ID, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Action cancelAction = new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_launcher_mono),
                actionLabel, makeCancelPendingIntent(ONGOING_NOTIF_ID + 10, scheduleId)).build();

        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_mono)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openPi)
                .addAction(cancelAction);
        if (countdownTargetMs > 0L) {
            b.setWhen(countdownTargetMs)
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true);
        }
        return b.build();
    }

    private void updateOngoingNotification(String title, String text, String actionLabel,
                                           String scheduleId, long countdownTargetMs) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            nm.notify(ONGOING_NOTIF_ID, buildOngoingNotification(title, text, actionLabel, scheduleId, countdownTargetMs));
        } catch (SecurityException ignored) {}
    }

    private void postGraceAlertNotification(String title, String text, String scheduleId, long countdownTargetMs) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            Intent openIntent = new Intent(this, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(
                    this, GRACE_NOTIF_ID, openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification.Action keepAction = new Notification.Action.Builder(
                    Icon.createWithResource(this, R.drawable.ic_launcher_mono),
                    "Keep Watching", makeCancelPendingIntent(GRACE_NOTIF_ID + 10, scheduleId)).build();

            Notification notif = new Notification.Builder(this, GRACE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_mono)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setCategory(Notification.CATEGORY_EVENT)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setTimeoutAfter(END_GRACE_MS + 1_500L)
                    .setWhen(countdownTargetMs)
                    .setShowWhen(true)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setContentIntent(openPi)
                    .addAction(keepAction)
                    .build();
            nm.notify(GRACE_NOTIF_ID, notif);
        } catch (SecurityException ignored) {}
    }

    private void cancelGraceNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) {
            nm.cancel(GRACE_NOTIF_ID);
        }
    }

    private void postResultNotification(String title, String text) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            Intent openIntent = new Intent(this, MainActivity.class);
            openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(
                    this, RESULT_NOTIF_ID, openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification notif = new Notification.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_launcher_mono)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setTimeoutAfter(180_000L)
                    .setContentIntent(openPi)
                    .build();
            nm.notify(RESULT_NOTIF_ID, notif);
        } catch (SecurityException ignored) {
            // POST_NOTIFICATIONS denied on Android 13+
        }
    }

    private static String displayChannelName(EpgScheduleManager.ScheduledWatch w) {
        if (w.channelName != null && !w.channelName.isEmpty()) return w.channelName;
        if (w.channelNumber != null && !w.channelNumber.isEmpty()) return "CH " + w.channelNumber;
        return "LG TV";
    }

    private static String formatHhMm(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    @Override
    public void onTimeout(int startId) {
        handleServiceTimeout(startId);
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        handleServiceTimeout(startId);
    }

    private void handleServiceTimeout(int startId) {
        cancelled.set(true);
        CountDownLatch latch = activeGraceLatch;
        if (latch != null) latch.countDown();
        cancelGraceNotification();
        closeActiveSocket();
        releaseWakeLock(currentWakeLock);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(startId);
    }

    @Override
    public void onDestroy() {
        cancelled.set(true);
        CountDownLatch latch = activeGraceLatch;
        if (latch != null) latch.countDown();
        cancelGraceNotification();
        closeActiveSocket();
        Thread t = workerThread;
        if (t != null) t.interrupt();
        releaseWakeLock(currentWakeLock);
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
