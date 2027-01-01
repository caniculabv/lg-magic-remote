package dev.neon.lgremote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Unobtrusive foreground service keeping Wi-Fi and TV WebSocket alive briefly in the background.
 * - Uses a secret, IMPORTANCE_MIN notification channel (hidden from Lock Screen & status bar).
 * - Automatically shuts down 90s after backgrounding, or immediately on standby/task removal.
 */
public final class TvKeepAliveService extends Service {
    public static final String EXTRA_TV_NAME = "tv_name";
    public static final String EXTRA_STATUS_TEXT = "status_text";

    public static final String ACTION_START = "dev.neon.lgremote.ACTION_KEEPALIVE_START";
    public static final String ACTION_APP_FOREGROUND = "dev.neon.lgremote.ACTION_KEEPALIVE_FOREGROUND";
    public static final String ACTION_APP_BACKGROUND = "dev.neon.lgremote.ACTION_KEEPALIVE_BACKGROUND";
    public static final String ACTION_STOP_NOW = "dev.neon.lgremote.ACTION_KEEPALIVE_STOP_NOW";

    private static final String LEGACY_CHANNEL_ID = "tv_connection";
    private static final String CHANNEL_ID = "tv_keepalive_silent_v2";
    private static final String CHANNEL_NAME = "TV Connection (Silent)";
    private static final int NOTIF_ID = 101;
    private static final long BG_IDLE_TIMEOUT_MS = 90_000L;

    private static volatile TvKeepAliveService sInstance;
    private static volatile boolean sRunning;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile boolean appInForeground = false;
    private boolean foregroundStarted = false;
    private WifiManager.WifiLock wifiLock;
    private String lastTvName = "LG webOS TV";
    private String lastStatusText = "";

    private final Runnable bgStopRunnable = () -> {
        if (!appInForeground) {
            stopCleanly();
        }
    };

    public static boolean isRunning() {
        return sRunning;
    }

    /** Cancels any pending background auto-stop timer directly when returning to foreground. */
    public static void notifyAppForeground() {
        TvKeepAliveService inst = sInstance;
        if (inst == null) return;
        inst.mainHandler.post(inst::handleForeground);
    }

    /** Arms the 90s background shutdown timer (or stops immediately if requested). */
    public static void notifyAppBackground() {
        TvKeepAliveService inst = sInstance;
        if (inst == null) return;
        inst.mainHandler.post(inst::handleBackground);
    }

    /** Immediately stops the service if running, without ever starting it from background. */
    public static void stopIfRunning(Context ctx) {
        TvKeepAliveService inst = sInstance;
        if (inst != null) {
            inst.mainHandler.post(inst::stopCleanly);
            return;
        }
        if (sRunning && ctx != null) {
            try {
                ctx.getApplicationContext().stopService(new Intent(ctx, TvKeepAliveService.class));
            } catch (Exception ignored) {}
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sInstance = this;
        ensureSilentChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;

        if (ACTION_STOP_NOW.equals(action)) {
            stopCleanly();
            return START_NOT_STICKY;
        }

        if (ACTION_APP_FOREGROUND.equals(action)) {
            handleForeground();
            if (!foregroundStarted) {
                stopCleanly();
            }
            return START_NOT_STICKY;
        }

        if (ACTION_APP_BACKGROUND.equals(action)) {
            handleBackground();
            if (!foregroundStarted) {
                stopCleanly();
            }
            return START_NOT_STICKY;
        }

        String tvName = intent != null ? intent.getStringExtra(EXTRA_TV_NAME) : null;
        if (tvName != null && !tvName.isEmpty()) lastTvName = tvName;
        String status = intent != null ? intent.getStringExtra(EXTRA_STATUS_TEXT) : null;
        lastStatusText = (status != null && !status.isEmpty())
                ? status
                : ("Connected to " + lastTvName);

        ensureSilentChannel();
        Notification notif = buildNotification(lastStatusText);
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
        } else {
            startForeground(NOTIF_ID, notif);
        }
        foregroundStarted = true;
        sRunning = true;
        sInstance = this;
        handleForeground();
        acquireWifiLock();
        return START_NOT_STICKY;
    }

    private void handleForeground() {
        appInForeground = true;
        mainHandler.removeCallbacks(bgStopRunnable);
    }

    private void handleBackground() {
        appInForeground = false;
        mainHandler.removeCallbacks(bgStopRunnable);
        mainHandler.postDelayed(bgStopRunnable, BG_IDLE_TIMEOUT_MS);
    }

    private void ensureSilentChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        // Remove legacy channel so cached importance/lock-screen visibility never persists.
        // Never touch EPG schedule channels (epg_schedule_channel / epg_schedule_grace_channel).
        if (nm.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
            nm.deleteNotificationChannel(LEGACY_CHANNEL_ID);
        }
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_MIN);
            ch.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.enableLights(false);
            nm.createNotificationChannel(ch);
        }
    }

    @SuppressWarnings("deprecation")
    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_mono)
                .setContentTitle("LG Magic")
                .setContentText(text)
                .setPriority(Notification.PRIORITY_MIN)
                .setVisibility(Notification.VISIBILITY_SECRET)
                .setShowWhen(false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(pi)
                .build();
    }

    @SuppressWarnings("deprecation")
    private void acquireWifiLock() {
        if (wifiLock == null) {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wm != null) {
                int mode = Build.VERSION.SDK_INT >= 29
                        ? WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                        : WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                wifiLock = wm.createWifiLock(mode, "LGRemote:KeepAlive");
                wifiLock.setReferenceCounted(false);
            }
        }
        if (wifiLock != null && !wifiLock.isHeld()) {
            wifiLock.acquire();
        }
    }

    private void releaseWifiLock() {
        if (wifiLock != null && wifiLock.isHeld()) {
            try { wifiLock.release(); } catch (Exception ignored) {}
        }
    }

    private void stopCleanly() {
        mainHandler.removeCallbacks(bgStopRunnable);
        releaseWifiLock();
        foregroundStarted = false;
        sRunning = false;
        if (sInstance == this) sInstance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopCleanly();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        mainHandler.removeCallbacks(bgStopRunnable);
        releaseWifiLock();
        foregroundStarted = false;
        sRunning = false;
        if (sInstance == this) sInstance = null;
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
