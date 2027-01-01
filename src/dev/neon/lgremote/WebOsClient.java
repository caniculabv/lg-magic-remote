package dev.neon.lgremote;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/** LG webOS SSAP + Pointer WebSocket controller with automatic IP-change recovery and WoL. */
public final class WebOsClient {
    public enum State { DISCONNECTED, DISCOVERING, CONNECTING, PAIRING, CONNECTED }

    public static final class AppItem {
        public final String id;
        public final String label;
        public final boolean isInput;
        public final String iconUrl;
        public final String largeIcon;
        public final String iconColor;
        public final String bgColor;

        public AppItem(String id, String label, boolean isInput) {
            this(id, label, isInput, "", "", "", "");
        }

        public AppItem(String id, String label, boolean isInput, String iconUrl, String iconColor) {
            this(id, label, isInput, iconUrl, iconUrl, iconColor, "");
        }

        public AppItem(String id, String label, boolean isInput, String iconUrl,
                String largeIcon, String iconColor, String bgColor) {
            this.id = id == null ? "" : id;
            this.label = label == null ? "" : label;
            this.isInput = isInput;
            this.iconUrl = iconUrl == null ? "" : iconUrl;
            this.largeIcon = largeIcon == null ? "" : largeIcon;
            this.iconColor = iconColor == null ? "" : iconColor;
            this.bgColor = bgColor == null ? "" : bgColor;
        }
    }

    public static final class ChannelInfo {
        public final String number;
        public final String name;
        public final String show;
        public final String imgUrl;
        public final boolean isLive;

        public ChannelInfo(String number, String name, String show, String imgUrl, boolean isLive) {
            this.number = number != null ? number : "";
            this.name = name != null ? name : "";
            this.show = show != null ? show : "";
            this.imgUrl = imgUrl != null ? imgUrl : "";
            this.isLive = isLive;
        }
    }

    public static final class EpgChannel {
        public final String channelId;
        public final String number;
        public final String name;
        public final String mode;
        public final boolean isHd;
        public final String imgUrl;

        public EpgChannel(String channelId, String number, String name, String mode, boolean isHd, String imgUrl) {
            this.channelId = channelId != null ? channelId : "";
            this.number = number != null ? number : "";
            this.name = name != null ? name : "";
            this.mode = mode != null ? mode : "";
            this.isHd = isHd;
            this.imgUrl = imgUrl != null ? imgUrl : "";
        }
    }

    public static final class EpgProgram {
        public final String title;
        public final String description;
        public final String startTime;
        public final String endTime;
        public final long startMs;
        public final long endMs;
        public final boolean isLive;

        public EpgProgram(String title, String description, String startTime, String endTime,
                long startMs, long endMs, boolean isLive) {
            this.title = title != null ? title : "";
            this.description = description != null ? description : "";
            this.startTime = startTime != null ? startTime : "";
            this.endTime = endTime != null ? endTime : "";
            this.startMs = startMs;
            this.endMs = endMs;
            this.isLive = isLive;
        }
    }

    public interface Callback {
        void onStateChanged(State state, String statusText);
        void onVolumeChanged(int volume, boolean muted);
        void onChannelChanged(ChannelInfo info);
        void onAppsLoaded(List<AppItem> apps);
        void onChannelListLoaded(List<EpgChannel> channels);
        void onChannelProgramsLoaded(String channelId, List<EpgProgram> programs);
        void onTvListDiscovered(List<SsdpDiscovery.TvInfo> tvs);
        void onTvKeyboardFocusChanged(boolean focused);
        void onMediaModesChanged(String pictureMode, String soundOutput);
        void onToast(String msg);
    }

    public static final class RecentTv {
        public final String ip;
        public final String udn;
        public final String name;
        public final String mac;
        public final String clientKey;

        public RecentTv(String ip, String udn, String name, String mac, String clientKey) {
            this.ip = ip != null ? ip : "";
            this.udn = udn != null ? udn : "";
            this.name = (name != null && !name.isEmpty()) ? name : ("LG TV (" + this.ip + ")");
            this.mac = mac != null ? mac : "";
            this.clientKey = clientKey != null ? clientKey : "";
        }
    }

    public static final String STATUS_WIFI_OFF = "Wi-Fi is off · Tap to fix";
    private static final String PREF_RECENT_TVS = "recent_tvs_json";
    private static final String PREFS = "lg_remote_prefs";
    private final Context ctx;
    private final SharedPreferences prefs;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Callback cb;
    private final AtomicInteger seq = new AtomicInteger(1);

    private WsClient ssapWs;
    private WsClient pointerWs;
    private volatile State state = State.DISCONNECTED;
    private volatile boolean muted = false;
    private volatile int volume = -1;
    private volatile boolean volumeSupported = true;
    private volatile boolean autoDiscoverAttempted = false;
    private volatile boolean userDisconnected = false;

    private String regReqId;
    private String ptrReqId;
    private String volSubId;
    private String volPollReqId;
    private String volStatusReqId;
    private String connReqId;
    private String appsReqId;
    private String inputsReqId;
    private String fgSubId;
    private String chSubId;
    private String pgmSubId;
    private String chListReqId;
    private String openChReqId;
    private String imeSubId;
    private String enterReqId;
    private String powerOffReqId;
    private String launchReqId;
    private String picSubId;
    private String picSetReqId;
    private String soundOutSubId;
    private String soundSetReqId;
    private int soundSetStage = 0;
    private String pendingSoundOutput = "";
    private volatile String currentPictureMode = "";
    private volatile String currentSoundOutput = "";
    private volatile String pendingButton;
    private volatile AppItem pendingLaunchItem;
    private volatile EpgChannel pendingChannel;
    private volatile String pendingShareUrl;
    private volatile long pendingShareExpiry;
    private volatile String shareLaunchReqId;
    private volatile JSONObject shareFallbackPayload;
    private volatile EpgChannel lastOpenedAttempt;
    private volatile boolean retryAfterLiveTv = false;
    private volatile boolean pendingWakeAttempted = false;
    private volatile long pendingLaunchExpiry;
    private volatile AppItem lastLaunchedItem;
    private volatile int wolRetries = 0;
    private volatile long lastConnectAttemptMs = 0L;
    private volatile boolean tvImeFocused = false;
    private volatile long lastImeWarnMs = 0L;
    private volatile String currentAppId = "";
    private volatile String curChId = "";
    private volatile String curChNum = "";
    private volatile String curChName = "";
    private volatile String curChImg = "";
    private volatile String curShow = "";
    private volatile int channelRetries = 0;
    private volatile int pgmRetries = 0;

    private final List<AppItem> cachedApps = new ArrayList<>();
    private final List<AppItem> cachedInputs = new ArrayList<>();
    private volatile List<EpgChannel> cachedChannelList = Collections.emptyList();
    private final Map<String, String> pgmListReqIds = new ConcurrentHashMap<>();
    private final Set<String> imeReqIds = ConcurrentHashMap.newKeySet();
    private final Map<String, List<EpgProgram>> cachedPrograms = new ConcurrentHashMap<>();

    public WebOsClient(Context ctx, Callback cb) {
        this.ctx = ctx.getApplicationContext();
        this.prefs = this.ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.cb = cb;
    }

    public State getState() { return state; }
    public boolean shouldAutoStayConnected() { return !userDisconnected && !getSavedIp().isEmpty(); }
    public boolean isWakeInProgress() { return state == State.CONNECTING && wolRetries > 0; }
    public boolean hasPendingWakeTarget() {
        long now = System.currentTimeMillis();
        return ((pendingLaunchItem != null || pendingChannel != null) && now < pendingLaunchExpiry)
                || (pendingShareUrl != null && now < pendingShareExpiry);
    }

    /** Resets reconnect backoff and immediately opens a fresh WebSocket if disconnected or stale. */
    public void reconnectNowIfNeeded() {
        if (userDisconnected || getSavedIp().isEmpty() || !isWifiConnected()) return;
        WsClient cur = ssapWs;
        if (state == State.CONNECTED && cur != null && cur.isOpen()) return;
        if (state == State.DISCOVERING || state == State.PAIRING) return;
        if (state == State.CONNECTING && wolRetries > 0) return;
        if (state == State.CONNECTING && (System.currentTimeMillis() - lastConnectAttemptMs) < 2500L) return;
        autoDiscoverAttempted = false;
        pendingWakeAttempted = false;
        wolRetries = 0;
        connectToIp(getSavedIp(), prefs.getBoolean("useTls", false), false);
    }
    public String getSavedIp() { return prefs.getString("ip", ""); }
    public String getSavedName() { return prefs.getString("name", "LG webOS TV"); }
    public String getSavedMac() { return prefs.getString("mac", ""); }
    public boolean isPaired() { return !prefs.getString("clientKey", "").isEmpty(); }
    public String getCurChannelId() { return curChId; }
    public String getCurChannelNumber() { return curChNum; }
    public String getCurChannelName() { return curChName; }
    public String getCurChannelShow() { return curShow; }
    public String getCurChannelImg() { return curChImg; }
    public String getCurrentAppId() { return currentAppId; }
    public int getVolume() { return volume; }
    public boolean isMuted() { return muted; }
    public boolean isVolumeSupported() { return volumeSupported; }
    public String getPictureMode() { return currentPictureMode; }
    public String getSoundOutput() { return currentSoundOutput; }

    public ChannelInfo getLastChannel() {
        return new ChannelInfo(
                prefs.getString("lastChNum", ""),
                prefs.getString("lastChName", ""),
                prefs.getString("lastChShow", ""),
                prefs.getString("lastChImg", ""),
                false);
    }

    public static boolean isWifiConnected(Context ctx) {
        if (ctx == null) return false;
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getApplicationContext()
                    .getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active != null) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(active);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return true;
                }
            }
            for (Network net : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    public boolean isWifiConnected() {
        return isWifiConnected(ctx);
    }

    public List<RecentTv> getRecentTvs() {
        List<RecentTv> out = new ArrayList<>();
        String raw = prefs.getString(PREF_RECENT_TVS, "");
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String ip = o.optString("ip", "").trim();
                    if (ip.isEmpty()) continue;
                    out.add(new RecentTv(
                            ip,
                            o.optString("udn", ""),
                            o.optString("name", ""),
                            o.optString("mac", ""),
                            o.optString("clientKey", "")));
                }
            } catch (Exception ignored) {}
        }
        String curIp = getSavedIp();
        if (!curIp.isEmpty() && out.isEmpty()) {
            out.add(new RecentTv(curIp, prefs.getString("udn", ""), getSavedName(),
                    getSavedMac(), prefs.getString("clientKey", "")));
        }
        return out;
    }

    private void saveRecentTv(String ip, String udn, String name, String mac, String clientKey) {
        if (ip == null || ip.trim().isEmpty()) return;
        String cleanIp = ip.trim();
        String cleanUdn = udn != null ? udn.trim() : "";
        String cleanName = (name != null && !name.trim().isEmpty()) ? name.trim() : ("LG TV (" + cleanIp + ")");
        String cleanMac = mac != null ? mac.trim() : "";
        String cleanKey = clientKey != null ? clientKey.trim() : "";

        List<RecentTv> existing = getRecentTvs();
        List<RecentTv> updated = new ArrayList<>();
        for (RecentTv r : existing) {
            boolean sameUdn = !cleanUdn.isEmpty() && cleanUdn.equalsIgnoreCase(r.udn);
            boolean sameIp = cleanIp.equals(r.ip);
            if (sameUdn || sameIp) {
                if (cleanMac.isEmpty() && !r.mac.isEmpty()) cleanMac = r.mac;
                if (cleanKey.isEmpty() && !r.clientKey.isEmpty()) cleanKey = r.clientKey;
                if (cleanUdn.isEmpty() && !r.udn.isEmpty()) cleanUdn = r.udn;
                if (cleanName.startsWith("LG TV (") && !r.name.startsWith("LG TV (")) cleanName = r.name;
                continue;
            }
            updated.add(r);
        }
        updated.add(0, new RecentTv(cleanIp, cleanUdn, cleanName, cleanMac, cleanKey));
        while (updated.size() > 8) updated.remove(updated.size() - 1);
        JSONArray arr = new JSONArray();
        try {
            for (RecentTv r : updated) {
                arr.put(new JSONObject()
                        .put("ip", r.ip)
                        .put("udn", r.udn)
                        .put("name", r.name)
                        .put("mac", r.mac)
                        .put("clientKey", r.clientKey));
            }
            prefs.edit().putString(PREF_RECENT_TVS, arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private RecentTv findRecentMatch(String ip, String udn) {
        List<RecentTv> list = getRecentTvs();
        if (udn != null && !udn.isEmpty()) {
            for (RecentTv r : list) {
                if (udn.equalsIgnoreCase(r.udn)) return r;
            }
        }
        if (ip != null && !ip.isEmpty()) {
            for (RecentTv r : list) {
                if (ip.equals(r.ip)) return r;
            }
        }
        return null;
    }

    public void setManualTv(String ip, String mac) {
        String cleanIp = ip != null ? ip.trim() : "";
        String cleanMac = mac != null ? mac.trim() : "";
        String prevIp = getSavedIp();
        SharedPreferences.Editor ed = prefs.edit();
        if (ip != null) ed.putString("ip", cleanIp);
        if (mac != null) ed.putString("mac", cleanMac);
        if (!cleanIp.isEmpty() && !cleanIp.equals(prevIp)) {
            RecentTv known = findRecentMatch(cleanIp, "");
            if (known != null) {
                ed.putString("udn", known.udn);
                ed.putString("name", known.name);
                if (!known.clientKey.isEmpty()) ed.putString("clientKey", known.clientKey);
                else ed.remove("clientKey");
                if (cleanMac.isEmpty() && !known.mac.isEmpty()) ed.putString("mac", known.mac);
            } else {
                ed.remove("udn").remove("clientKey").remove("savedAppsJson").remove("savedInputsJson").remove("savedChannelsJson");
                ed.putString("name", "LG TV (" + cleanIp + ")");
            }
        }
        ed.apply();
        if (!cleanIp.isEmpty()) {
            saveRecentTv(cleanIp, prefs.getString("udn", ""), getSavedName(),
                    getSavedMac(), prefs.getString("clientKey", ""));
        }
    }

    public void selectTv(SsdpDiscovery.TvInfo tv) {
        if (tv == null || tv.ip == null || tv.ip.isEmpty()) return;
        String oldUdn = prefs.getString("udn", "");
        String oldIp = getSavedIp();
        boolean sameTv = (!oldUdn.isEmpty() && !tv.udn.isEmpty() && oldUdn.equalsIgnoreCase(tv.udn))
                || (oldUdn.isEmpty() && tv.ip.equals(oldIp));
        RecentTv saved = findRecentMatch(tv.ip, tv.udn);
        SharedPreferences.Editor ed = prefs.edit()
                .putString("ip", tv.ip)
                .putString("udn", tv.udn)
                .putString("name", tv.name);
        if (!sameTv) {
            ed.remove("savedAppsJson").remove("savedInputsJson").remove("savedChannelsJson");
            if (saved != null && !saved.clientKey.isEmpty()) ed.putString("clientKey", saved.clientKey);
            else ed.remove("clientKey");
            if (saved != null && !saved.mac.isEmpty()) ed.putString("mac", saved.mac);
            else ed.remove("mac");
        }
        ed.apply();
        saveRecentTv(tv.ip, tv.udn, tv.name, prefs.getString("mac", ""), prefs.getString("clientKey", ""));
        connect();
    }

    public void selectRecentTv(RecentTv r) {
        if (r == null || r.ip.isEmpty()) return;
        String oldUdn = prefs.getString("udn", "");
        String oldIp = getSavedIp();
        boolean sameTv = (!oldUdn.isEmpty() && !r.udn.isEmpty() && oldUdn.equalsIgnoreCase(r.udn))
                || (r.ip.equals(oldIp));
        SharedPreferences.Editor ed = prefs.edit()
                .putString("ip", r.ip)
                .putString("udn", r.udn)
                .putString("name", r.name);
        if (!sameTv) {
            ed.remove("savedAppsJson").remove("savedInputsJson").remove("savedChannelsJson");
            if (!r.clientKey.isEmpty()) ed.putString("clientKey", r.clientKey);
            else ed.remove("clientKey");
            if (!r.mac.isEmpty()) ed.putString("mac", r.mac);
            else ed.remove("mac");
        }
        ed.apply();
        connect();
    }

    public void connect() {
        userDisconnected = false;
        autoDiscoverAttempted = false;
        if (!isWifiConnected()) {
            closeSockets();
            setState(State.DISCONNECTED, STATUS_WIFI_OFF);
            return;
        }
        String ip = getSavedIp();
        if (ip.isEmpty()) {
            discoverAndConnect(true);
        } else {
            connectToIp(ip, prefs.getBoolean("useTls", false), false);
        }
    }

    public void disconnect() {
        userDisconnected = true;
        wolRetries = 0;
        pendingWakeAttempted = false;
        pendingLaunchItem = null;
        pendingChannel = null;
        pendingShareUrl = null;
        shareFallbackPayload = null;
        lastLaunchedItem = null;
        updateTvImeFocus(false);
        pgmListReqIds.clear();
        imeReqIds.clear();
        mainHandler.removeCallbacksAndMessages(null);
        closeSockets();
        setState(State.DISCONNECTED, "Disconnected");
    }

    public void scanNetwork() {
        userDisconnected = false;
        wolRetries = 0;
        if (!isWifiConnected()) {
            setState(State.DISCONNECTED, STATUS_WIFI_OFF);
            return;
        }
        setState(State.DISCOVERING, "Scanning Wi-Fi for LG TV...");
        new Thread(() -> {
            List<SsdpDiscovery.TvInfo> tvs = SsdpDiscovery.discover(ctx, 2200);
            mainHandler.post(() -> {
                if (userDisconnected) return;
                cb.onTvListDiscovered(tvs);
                if (tvs.isEmpty() && state == State.DISCOVERING) {
                    setState(State.DISCONNECTED, isWifiConnected() ? "No LG TV found" : STATUS_WIFI_OFF);
                }
            });
        }, "ssdp-scan").start();
    }

    private void discoverAndConnect(boolean initial) {
        if (!isWifiConnected()) {
            setState(State.DISCONNECTED, STATUS_WIFI_OFF);
            return;
        }
        setState(State.DISCOVERING, initial ? "Finding LG TV on Wi-Fi..." : "TV IP unreachable, checking new IP...");
        new Thread(() -> {
            List<SsdpDiscovery.TvInfo> tvs = SsdpDiscovery.discover(ctx, 2300);
            if (tvs.isEmpty()) {
                mainHandler.post(() -> {
                    if (!userDisconnected && !tryWakeForPendingTarget()) {
                        setState(State.DISCONNECTED, isWifiConnected() ? "TV offline or not found" : STATUS_WIFI_OFF);
                    }
                });
                return;
            }
            String savedUdn = prefs.getString("udn", "");
            String savedName = prefs.getString("name", "");
            SsdpDiscovery.TvInfo match = null;
            for (SsdpDiscovery.TvInfo tv : tvs) {
                if (!savedUdn.isEmpty() && savedUdn.equalsIgnoreCase(tv.udn)) { match = tv; break; }
            }
            if (match == null && !savedName.isEmpty() && !savedName.startsWith("LG TV (")) {
                for (SsdpDiscovery.TvInfo tv : tvs) {
                    if (savedName.equalsIgnoreCase(tv.name)) { match = tv; break; }
                }
            }
            if (match == null && tvs.size() == 1) {
                match = tvs.get(0);
            }
            final SsdpDiscovery.TvInfo chosen = match;
            mainHandler.post(() -> {
                if (userDisconnected) return;
                if (chosen != null) {
                    String oldIp = getSavedIp();
                    SharedPreferences.Editor ed = prefs.edit()
                            .putString("ip", chosen.ip)
                            .putString("name", chosen.name);
                    if (!chosen.udn.isEmpty()) ed.putString("udn", chosen.udn);
                    ed.apply();
                    if (!oldIp.isEmpty() && !oldIp.equals(chosen.ip)) {
                        cb.onToast("Auto-fixed TV IP: " + chosen.ip);
                    }
                    connectToIp(chosen.ip, prefs.getBoolean("useTls", false), false);
                } else {
                    cb.onTvListDiscovered(tvs);
                    setState(State.DISCONNECTED, "Select your TV");
                }
            });
        }, "ssdp-autofix").start();
    }

    private void connectToIp(String ip, boolean useTls, boolean isFallbackPort) {
        if (userDisconnected) return;
        String cleanIp = ip != null ? ip.trim() : "";
        if (cleanIp.isEmpty() || cleanIp.contains(" ")) {
            setState(State.DISCONNECTED, "Invalid TV IP");
            return;
        }
        closeSockets();
        lastConnectAttemptMs = System.currentTimeMillis();
        setState(State.CONNECTING, "Connecting to " + cleanIp + "...");
        String url = (useTls ? "wss://" : "ws://") + cleanIp + ":" + (useTls ? 3001 : 3000);
        final WsClient[] ref = new WsClient[1];
        try {
            ref[0] = new WsClient(url, new WsClient.Listener() {
                @Override
                public void onOpen() {
                    if (ssapWs != ref[0]) return;
                    prefs.edit().putBoolean("useTls", useTls).apply();
                    sendRegister();
                }

                @Override
                public void onMessage(String text) {
                    if (ssapWs != ref[0]) return;
                    handleSsapMessage(text);
                }

                @Override
                public void onClosed(String reason) {
                    if (userDisconnected || ssapWs != ref[0]) return;
                    boolean unreachable = isHostUnreachable(reason);
                    if (state == State.CONNECTING && !isFallbackPort && (!unreachable || autoDiscoverAttempted)) {
                        mainHandler.post(() -> {
                            if (!userDisconnected) connectToIp(cleanIp, !useTls, true);
                        });
                        return;
                    }
                    if (state == State.CONNECTING && wolRetries > 0) {
                        wolRetries--;
                        mainHandler.postDelayed(() -> {
                            if (!userDisconnected) connectToIp(cleanIp, prefs.getBoolean("useTls", false), false);
                        }, 1500);
                        return;
                    }
                    if ((state == State.CONNECTING || state == State.PAIRING || state == State.CONNECTED)
                            && !autoDiscoverAttempted) {
                        autoDiscoverAttempted = true;
                        mainHandler.post(() -> {
                            if (!userDisconnected) discoverAndConnect(false);
                        });
                        return;
                    }
                    mainHandler.post(() -> {
                        if (ssapWs == ref[0]) {
                            closePointer();
                            updateTvImeFocus(false);
                            if (!tryWakeForPendingTarget()) {
                                setState(State.DISCONNECTED, isWifiConnected() ? "TV offline or not found" : STATUS_WIFI_OFF);
                            }
                        }
                    });
                }
            });
        } catch (IllegalArgumentException e) {
            setState(State.DISCONNECTED, "Invalid TV IP");
            return;
        }
        ssapWs = ref[0];
        ssapWs.connect(2200);
    }

    private boolean tryWakeForPendingTarget() {
        if (userDisconnected || pendingWakeAttempted || getSavedMac().isEmpty()) return false;
        boolean hasTarget = ((pendingLaunchItem != null || pendingChannel != null)
                && System.currentTimeMillis() < pendingLaunchExpiry)
                || (pendingShareUrl != null && System.currentTimeMillis() < pendingShareExpiry);
        if (!hasTarget) return false;
        pendingWakeAttempted = true;
        wakeOnLan();
        return true;
    }

    private static boolean isHostUnreachable(String reason) {
        if (reason == null) return false;
        String lower = reason.toLowerCase(Locale.US);
        return lower.contains("timed out") || lower.contains("timeout")
                || lower.contains("unreachable") || lower.contains("no route");
    }

    private void hydrateTvIdentityAsync(final String expectedIp) {
        if (expectedIp == null || expectedIp.isEmpty()) return;
        new Thread(() -> {
            List<SsdpDiscovery.TvInfo> tvs = SsdpDiscovery.discover(ctx, 1400);
            for (SsdpDiscovery.TvInfo info : tvs) {
                if (expectedIp.equals(info.ip)) {
                    mainHandler.post(() -> {
                        if (!expectedIp.equals(getSavedIp())) return;
                        SharedPreferences.Editor ed = prefs.edit();
                        if (!info.udn.isEmpty()) ed.putString("udn", info.udn);
                        if (!info.name.isEmpty() && !info.name.startsWith("LG TV (")) {
                            ed.putString("name", info.name);
                            if (state == State.CONNECTED) setState(State.CONNECTED, info.name);
                        }
                        ed.apply();
                        saveRecentTv(expectedIp, prefs.getString("udn", ""), getSavedName(),
                                getSavedMac(), prefs.getString("clientKey", ""));
                    });
                    return;
                }
            }
        }, "ssdp-hydrate").start();
    }

    private void closeSockets() {
        closePointer();
        if (ssapWs != null) {
            WsClient old = ssapWs;
            ssapWs = null;
            old.close();
        }
    }

    private void closePointer() {
        if (pointerWs != null) {
            WsClient old = pointerWs;
            pointerWs = null;
            old.close();
        }
    }

    public static JSONObject buildRegisterRequest(String id, String clientKey) throws Exception {
        JSONArray perms = new JSONArray(new String[]{
            "LAUNCH", "LAUNCH_WEBAPP", "APP_TO_APP", "CLOSE",
            "TEST_OPEN", "TEST_PROTECTED", "TEST_CONTROL", "TEST_SECURE",
            "CONTROL_INPUT_TEXT", "CONTROL_MOUSE_AND_KEYBOARD",
            "READ_INSTALLED_APPS", "READ_LGE_SDX", "READ_NOTIFICATIONS",
            "CONTROL_POWER", "READ_POWER_STATE", "READ_COUNTRY_INFO",
            "READ_SETTINGS", "CONTROL_TV_SCREEN", "CONTROL_TV_STANDBY",
            "CONTROL_INPUT_JOYSTICK", "CONTROL_INPUT_MEDIA_PLAYBACK",
            "CONTROL_INPUT_TV", "READ_INPUT_DEVICE_LIST",
            "READ_NETWORK_STATE", "READ_RUNNING_APPS",
            "READ_TV_CHANNEL_LIST", "WRITE_NOTIFICATION_TOAST",
            "READ_CURRENT_CHANNEL", "READ_UPDATE_INFO",
            "UPDATE_FROM_REMOTE_APP", "READ_LGE_TV_INPUT_EVENTS",
            "CONTROL_AUDIO", "CONTROL_DISPLAY", "CONTROL_USER_INFO", "READ_USER_INFO",
            "WRITE_SETTINGS"
        });
        JSONObject manifest = new JSONObject()
                .put("manifestVersion", 1)
                .put("appId", "dev.neon.lgremote")
                .put("vendorId", "dev.neon")
                .put("localizedAppNames", new JSONObject().put("", "LG Magic"))
                .put("localizedVendorNames", new JSONObject().put("", "Neon"))
                .put("permissions", perms);

        JSONObject payload = new JSONObject()
                .put("forcePairing", false)
                .put("pairingType", "PROMPT")
                .put("manifest", manifest);

        if (clientKey != null && !clientKey.isEmpty()) payload.put("client-key", clientKey);

        return new JSONObject()
                .put("type", "register")
                .put("id", id)
                .put("payload", payload);
    }

    private void sendRegister() {
        try {
            if (prefs.getInt("manifestVer", 0) < 2) {
                prefs.edit().remove("clientKey").putInt("manifestVer", 2).apply();
            }
            regReqId = nextId();
            JSONObject req = buildRegisterRequest(regReqId, prefs.getString("clientKey", ""));
            if (ssapWs != null) ssapWs.send(req.toString());
        } catch (Exception ignored) {}
    }

    private void handleSsapMessage(String text) {
        try {
            Log.d("LGRemote", "SSAP <- " + (text.length() > 220 ? text.substring(0, 220) + "..." : text));
            JSONObject msg = new JSONObject(text);
            String type = msg.optString("type");
            String id = msg.optString("id");
            JSONObject payload = msg.optJSONObject("payload");

            if ("registered".equals(type) && payload != null) {
                String key = payload.optString("client-key", "");
                if (!key.isEmpty()) prefs.edit().putString("clientKey", key).apply();
                saveRecentTv(getSavedIp(), prefs.getString("udn", ""), getSavedName(),
                        getSavedMac(), prefs.getString("clientKey", ""));
                mainHandler.post(() -> setState(State.CONNECTED, getSavedName()));
                onRegistered();
            } else if ("response".equals(type) && id.equals(regReqId) && payload != null) {
                if ("PROMPT".equals(payload.optString("pairingType"))) {
                    mainHandler.post(() -> setState(State.PAIRING, "Accept pairing prompt on TV"));
                }
            } else if ("error".equals(type) && id.equals(regReqId)) {
                prefs.edit().remove("clientKey").apply();
                mainHandler.post(() -> setState(State.DISCONNECTED, "Pairing rejected"));
            } else if ("error".equals(type) && msg.optString("error").contains("401")) {
                if (id.equals(ptrReqId) || id.equals(volSubId)) {
                    mainHandler.post(() -> {
                        if (state == State.CONNECTED) {
                            prefs.edit().remove("clientKey").apply();
                            cb.onToast("Re-pairing TV for remote permissions...");
                            connect();
                        }
                    });
                }
            } else if (id.equals(ptrReqId) && payload != null) {
                String socketPath = payload.optString("socketPath", "");
                if (!socketPath.isEmpty()) connectPointerSocket(socketPath);
            } else if ((id.equals(volSubId) || id.equals(volPollReqId) || id.equals(volStatusReqId)) && payload != null) {
                applyVolumePayload(payload);
            } else if (id.equals(connReqId) && payload != null) {
                String mac = extractMac(payload.optJSONObject("wiredInfo"));
                if (mac.isEmpty()) mac = extractMac(payload.optJSONObject("wifiInfo"));
                if (mac.isEmpty()) mac = extractMac(payload.optJSONObject("wired"));
                if (mac.isEmpty()) mac = extractMac(payload.optJSONObject("wifi"));
                if (!mac.isEmpty()) {
                    prefs.edit().putString("mac", mac).apply();
                    saveRecentTv(getSavedIp(), prefs.getString("udn", ""), getSavedName(),
                            mac, prefs.getString("clientKey", ""));
                }
            } else if (id.equals(fgSubId) && payload != null) {
                currentAppId = payload.optString("appId", "");
                if ((currentAppId.isEmpty() || currentAppId.contains("livetv")) && curChName.isEmpty()) {
                    if (chSubId == null || chSubId.isEmpty()) {
                        chSubId = sendRequest("ssap://tv/getCurrentChannel", null, "subscribe");
                    }
                    if (pgmSubId == null || pgmSubId.isEmpty()) {
                        pgmSubId = sendRequest("ssap://tv/getChannelCurrentProgramInfo", null, "subscribe");
                    }
                }
                publishChannel();
            } else if (id.equals(chSubId)) {
                if ("error".equals(type)) {
                    if (state == State.CONNECTED && channelRetries < 4) {
                        channelRetries++;
                        mainHandler.postDelayed(() -> {
                            if (state == State.CONNECTED) {
                                chSubId = sendRequest("ssap://tv/getCurrentChannel", null, "subscribe");
                            }
                        }, 1500);
                    }
                } else if (payload != null) {
                    String chId = payload.optString("channelId", "").trim();
                    String num = payload.optString("channelNumber", "").trim();
                    String name = payload.optString("channelName", "").trim();
                    String img = payload.optString("imgUrl", payload.optString("channelLogo", "")).trim();
                    if (!num.isEmpty() || !name.isEmpty()) {
                        boolean changed = !name.equals(curChName) || !num.equals(curChNum);
                        if (!chId.isEmpty()) curChId = chId;
                        curChNum = num;
                        curChName = name;
                        if (!img.isEmpty()) curChImg = img;
                        if (changed) curShow = "";
                        saveLastChannel();
                        publishChannel();
                    }
                }
            } else if (id.equals(pgmSubId)) {
                if ("error".equals(type)) {
                    if (state == State.CONNECTED && pgmRetries < 4) {
                        pgmRetries++;
                        mainHandler.postDelayed(() -> {
                            if (state == State.CONNECTED) {
                                pgmSubId = sendRequest("ssap://tv/getChannelCurrentProgramInfo", null, "subscribe");
                            }
                        }, 1800);
                    }
                } else if (payload != null) {
                    String num = payload.optString("channelNumber", "").trim();
                    String name = payload.optString("channelName", "").trim();
                    if (!num.isEmpty()) curChNum = num;
                    if (!name.isEmpty()) curChName = name;
                    String pName = payload.optString("programName", "").trim();
                    String start = formatWebOsTime(payload.optString("localStartTime", ""));
                    String end = formatWebOsTime(payload.optString("localEndTime", ""));
                    if (!pName.isEmpty()) {
                        curShow = (!start.isEmpty() && !end.isEmpty()) ? (pName + " (" + start + "–" + end + ")") : pName;
                    } else {
                        curShow = "";
                    }
                    saveLastChannel();
                    publishChannel();
                }
            } else if (id.equals(powerOffReqId)) {
                mainHandler.postDelayed(this::finishPowerOff, 180);
            } else if (id.equals(shareLaunchReqId)) {
                if ("error".equals(type) && shareFallbackPayload != null && state == State.CONNECTED) {
                    JSONObject fb = shareFallbackPayload;
                    shareFallbackPayload = null;
                    shareLaunchReqId = sendRequest("ssap://system.launcher/launch", fb, "request");
                } else {
                    shareFallbackPayload = null;
                }
            } else if (id.equals(launchReqId) && "error".equals(type)) {
                final AppItem retry = lastLaunchedItem;
                lastLaunchedItem = null;
                if (retry != null && state == State.CONNECTED) {
                    mainHandler.postDelayed(() -> {
                        if (state == State.CONNECTED) launch(retry);
                    }, 1200);
                }
            } else if (id.equals(appsReqId) && payload != null) {
                JSONArray arr = payload.optJSONArray("launchPoints");
                if (arr != null) {
                    cachedApps.clear();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String appId = o.optString("id").trim();
                        String title = o.optString("title").trim();
                        String lowerId = appId.toLowerCase(Locale.US);
                        String lowerTitle = title.toLowerCase(Locale.US);
                        if (lowerId.contains("hbchannel") || lowerId.contains("homebrew") || lowerTitle.contains("homebrew")) {
                            continue;
                        }
                        String iconUrl = resolveTvUrl(firstNonEmpty(o, "icon", "mediumLargeIcon", "largeIcon"));
                        String largeIcon = resolveTvUrl(firstNonEmpty(
                                o, "extraLargeIcon", "largeIcon", "mediumLargeIcon", "icon"));
                        String iconColor = o.optString("iconColor", "").trim();
                        String bgColor = o.optString("bgColor", "").trim();
                        if (lowerId.contains("litefin") || lowerTitle.contains("litefin")) {
                            Log.d("LGRemote", "App launchPoint: " + appId + " (Jellyfin) largeIcon=" + largeIcon + " color=" + iconColor);
                            cachedApps.add(0, new AppItem(appId, "Jellyfin", false, iconUrl, largeIcon, iconColor, bgColor));
                            continue;
                        }
                        boolean visible = o.optBoolean("systemApp", false) ? isUsefulSystemApp(appId) : true;
                        if (visible && !appId.isEmpty() && !title.isEmpty()) {
                            Log.d("LGRemote", "App launchPoint: " + appId + " (" + title + ") largeIcon=" + largeIcon + " color=" + iconColor);
                            cachedApps.add(new AppItem(appId, title, false, iconUrl, largeIcon, iconColor, bgColor));
                        }
                    }
                    notifyApps();
                }
            } else if (id.equals(inputsReqId) && payload != null) {
                JSONArray arr = payload.optJSONArray("devices");
                if (arr != null) {
                    cachedInputs.clear();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String inputId = o.optString("id");
                        String label = o.optString("label");
                        String lid = inputId.toLowerCase();
                        String llbl = label.toLowerCase();
                        if (lid.startsWith("av_") || llbl.equals("av")
                                || lid.startsWith("comp_") || llbl.contains("component")) {
                            continue;
                        }
                        if (!inputId.isEmpty()) {
                            cachedInputs.add(new AppItem(inputId, label.isEmpty() ? inputId : label, true));
                        }
                    }
                    notifyApps();
                }
            } else if (id.equals(chListReqId) && payload != null) {
                JSONArray arr = payload.optJSONArray("channelList");
                if (arr != null) {
                    parseAndPublishChannelList(arr);
                }
            } else if (pgmListReqIds.containsKey(id)) {
                String chId = pgmListReqIds.remove(id);
                if (chId != null) {
                    parseAndPublishPrograms(chId, "error".equals(type) ? null : payload);
                }
            } else if (id.equals(openChReqId)) {
                if ("error".equals(type)) {
                    final EpgChannel retryCh = lastOpenedAttempt;
                    if (retryAfterLiveTv && retryCh != null && state == State.CONNECTED) {
                        retryAfterLiveTv = false;
                        try {
                            sendRequest("ssap://system.launcher/launch",
                                    new JSONObject().put("id", "com.webos.app.livetv"), "request");
                            mainHandler.postDelayed(() -> {
                                if (state == State.CONNECTED) openChannel(retryCh);
                            }, 650);
                        } catch (Exception ignored) {}
                    } else {
                        mainHandler.post(() -> cb.onToast("Could not switch channel"));
                    }
                } else {
                    retryAfterLiveTv = false;
                    mainHandler.postDelayed(() -> {
                        if (state == State.CONNECTED) {
                            chSubId = sendRequest("ssap://tv/getCurrentChannel", null, "subscribe");
                            pgmSubId = sendRequest("ssap://tv/getChannelCurrentProgramInfo", null, "subscribe");
                        }
                    }, 700);
                }
            } else if (id.equals(imeSubId) && payload != null) {
                JSONObject w = payload.optJSONObject("currentWidget");
                if (w == null) w = payload.optJSONObject("focusChanged");
                if (w != null) {
                    updateTvImeFocus(w.optBoolean("focus", false));
                } else if (payload.has("focus")) {
                    updateTvImeFocus(payload.optBoolean("focus", false));
                }
            } else if (id.equals(enterReqId)) {
                enterReqId = null;
                if ("error".equals(type)) {
                    sendButton("ENTER");
                }
            } else if (id.equals(picSubId) && payload != null) {
                JSONObject settings = payload.optJSONObject("settings");
                String pm = settings != null ? settings.optString("pictureMode", "") : "";
                if (!pm.isEmpty() && !pm.equals(currentPictureMode)) {
                    currentPictureMode = pm;
                    notifyMediaModesChanged();
                }
            } else if (id.equals(picSetReqId)) {
                picSetReqId = null;
                if ("error".equals(type)) {
                    mainHandler.post(() -> cb.onToast("TV blocked Picture Mode change for this source"));
                } else {
                    queryPictureMode();
                }
            } else if (id.equals(soundOutSubId) && payload != null) {
                String out = payload.optString("soundOutput", payload.optString("output", ""));
                if (!out.isEmpty() && !out.equals(currentSoundOutput)) {
                    currentSoundOutput = out;
                    notifyMediaModesChanged();
                }
            } else if (id.equals(soundSetReqId)) {
                if ("error".equals(type)) {
                    if (soundSetStage == 0) {
                        soundSetStage = 1;
                        try {
                            soundSetReqId = sendRequest("ssap://com.webos.service.apiadapter/audio/changeSoundOutput",
                                    new JSONObject().put("output", pendingSoundOutput), "request");
                        } catch (Exception ignored) {}
                    } else if (soundSetStage == 1) {
                        soundSetStage = 2;
                        try {
                            soundSetReqId = sendRequest("ssap://settings/setSystemSettings",
                                    new JSONObject().put("category", "sound")
                                            .put("settings", new JSONObject().put("soundOutput", pendingSoundOutput)),
                                    "request");
                        } catch (Exception ignored) {}
                    } else {
                        soundSetReqId = null;
                        mainHandler.post(() -> cb.onToast("Could not switch audio output on TV"));
                    }
                } else {
                    soundSetReqId = null;
                    if (!pendingSoundOutput.isEmpty()) {
                        currentSoundOutput = pendingSoundOutput;
                        notifyMediaModesChanged();
                    }
                    volStatusReqId = sendRequest("ssap://audio/getStatus", null, "request");
                }
            } else if (imeReqIds.remove(id) && "error".equals(type)) {
                Log.d("LGRemote", "IME error: " + msg);
                long now = System.currentTimeMillis();
                if (!tvImeFocused && (now - lastImeWarnMs) > 4000L) {
                    lastImeWarnMs = now;
                    mainHandler.post(() -> cb.onToast("TV keyboard inactive — open a TV text box first (some apps only allow D-Pad)"));
                }
            }
        } catch (Exception ignored) {}
    }

    private static boolean isUsefulSystemApp(String id) {
        return id.contains("livetv") || id.contains("browser") || id.contains("youtube");
    }

    private static String extractMac(JSONObject net) {
        if (net == null) return "";
        String mac = net.optString("macAddress", "");
        if (mac.isEmpty()) return "";
        String state = net.optString("state", "");
        return (state.isEmpty() || "connected".equalsIgnoreCase(state)) ? mac : "";
    }

    public List<AppItem> getCachedAppsAndInputs() {
        List<AppItem> out = new ArrayList<>();
        loadItemsFromJson(prefs.getString("savedInputsJson", ""), true, out);
        loadItemsFromJson(prefs.getString("savedAppsJson", ""), false, out);
        if (out.isEmpty()) {
            out.add(new AppItem("org.litefin.webos", "Jellyfin", false));
            out.add(new AppItem("com.hbo.hbonow", "HBO Max", false));
            out.add(new AppItem("youtube.leanback.v4", "YouTube", false));
            out.add(new AppItem("com.webos.app.browser", "Web Browser", false));
            out.add(new AppItem("HDMI_1", "HDMI 1", true));
            out.add(new AppItem("HDMI_2", "HDMI 2", true));
            out.add(new AppItem("HDMI_3", "HDMI 3", true));
        }
        return out;
    }

    private static void loadItemsFromJson(String raw, boolean isInput, List<AppItem> dest) {
        if (raw == null || raw.isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id");
                String label = o.optString("label");
                String iconUrl = o.optString("iconUrl", "");
                String largeIcon = o.optString("largeIcon", iconUrl);
                String iconColor = o.optString("iconColor", "");
                String bgColor = o.optString("bgColor", "");
                if (!id.isEmpty() && !label.isEmpty()) {
                    dest.add(new AppItem(id, label, isInput, iconUrl, largeIcon, iconColor, bgColor));
                }
            }
        } catch (Exception ignored) {}
    }

    private static String serializeItems(List<AppItem> items) {
        JSONArray arr = new JSONArray();
        try {
            for (AppItem it : items) {
                JSONObject o = new JSONObject().put("id", it.id).put("label", it.label);
                if (!it.iconUrl.isEmpty()) o.put("iconUrl", it.iconUrl);
                if (!it.largeIcon.isEmpty()) o.put("largeIcon", it.largeIcon);
                if (!it.iconColor.isEmpty()) o.put("iconColor", it.iconColor);
                if (!it.bgColor.isEmpty()) o.put("bgColor", it.bgColor);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        return arr.toString();
    }

    private static String firstNonEmpty(JSONObject o, String... keys) {
        for (String k : keys) {
            String v = o.optString(k, "").trim();
            if (!v.isEmpty() && !"null".equalsIgnoreCase(v)) return v;
        }
        return "";
    }

    private String resolveTvUrl(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw;
        if (raw.startsWith("/resources/")) {
            String ip = getSavedIp();
            return ip.isEmpty() ? "" : ("http://" + ip + ":3000" + raw);
        }
        return "";
    }

    private void notifyApps() {
        SharedPreferences.Editor ed = prefs.edit();
        if (!cachedApps.isEmpty()) ed.putString("savedAppsJson", serializeItems(cachedApps));
        if (!cachedInputs.isEmpty()) ed.putString("savedInputsJson", serializeItems(cachedInputs));
        ed.apply();

        List<AppItem> merged = new ArrayList<>(cachedInputs);
        merged.addAll(cachedApps);
        mainHandler.post(() -> cb.onAppsLoaded(merged));
        if (!currentAppId.isEmpty()) publishChannel();
    }

    private void saveLastChannel() {
        if (curChName.isEmpty() && curChNum.isEmpty()) return;
        prefs.edit()
                .putString("lastChId", curChId)
                .putString("lastChNum", curChNum)
                .putString("lastChName", curChName)
                .putString("lastChShow", curShow)
                .putString("lastChImg", curChImg)
                .apply();
    }

    private void publishChannel() {
        final ChannelInfo info;
        if (currentAppId.isEmpty() || currentAppId.contains("livetv")) {
            if (!curChName.isEmpty() || !curChNum.isEmpty()) {
                info = new ChannelInfo(curChNum, curChName, curShow, curChImg, true);
            } else {
                info = getLastChannel();
            }
        } else {
            // While watching an app/HDMI, still show active source or last TV channel
            String appLabel = resolveAppName(currentAppId);
            ChannelInfo last = getLastChannel();
            if (!last.name.isEmpty() || !last.number.isEmpty()) {
                info = new ChannelInfo(last.number, last.name, "Currently on " + appLabel, last.imgUrl, false);
            } else {
                info = new ChannelInfo("", appLabel, "Running on TV", "", true);
            }
        }
        mainHandler.post(() -> cb.onChannelChanged(info));
    }

    private static String formatWebOsTime(String raw) {
        // Format: "2026,11,30,17,00,00" -> "17:00"
        if (raw == null || raw.isEmpty()) return "";
        String[] parts = raw.split(",");
        if (parts.length >= 5) {
            return parts[3].trim() + ":" + parts[4].trim();
        }
        return "";
    }

    private String resolveAppName(String appId) {
        String low = appId.toLowerCase();
        for (AppItem item : cachedApps) {
            if (item.id.equalsIgnoreCase(appId)) return item.label;
        }
        if (low.contains("litefin") || low.contains("jellyfin")) return "Jellyfin";
        if (low.contains("youtube")) return "YouTube";
        if (low.contains("hbo") || low.contains("wbd")) return "HBO Max";
        if (low.contains("browser")) return "Web Browser";
        if (low.contains("hdmi1")) return findInputLabel("HDMI_1", "HDMI 1");
        if (low.contains("hdmi2")) return findInputLabel("HDMI_2", "HDMI 2");
        if (low.contains("hdmi3")) return findInputLabel("HDMI_3", "HDMI 3");
        if (low.contains("hdmi4")) return findInputLabel("HDMI_4", "HDMI 4");
        int dot = appId.lastIndexOf('.');
        return dot >= 0 && dot + 1 < appId.length() ? appId.substring(dot + 1) : appId;
    }

    private String findInputLabel(String inputId, String fallback) {
        for (AppItem item : cachedInputs) {
            if (item.id.equalsIgnoreCase(inputId)) return item.label;
        }
        return fallback;
    }

    private void onRegistered() {
        autoDiscoverAttempted = false;
        pendingWakeAttempted = false;
        wolRetries = 0;
        channelRetries = 0;
        pgmRetries = 0;
        volume = -1;
        muted = false;
        volumeSupported = true;
        screenOff = false;
        currentAppId = "";
        currentPictureMode = "";
        currentSoundOutput = "";
        curChId = "";
        curChNum = "";
        curChName = "";
        curChImg = "";
        curShow = "";
        tvImeFocused = false;
        pgmListReqIds.clear();
        imeReqIds.clear();
        if (prefs.getString("udn", "").isEmpty() || getSavedName().startsWith("LG TV (")) {
            hydrateTvIdentityAsync(getSavedIp());
        }
        ptrReqId = sendRequest("ssap://com.webos.service.networkinput/getPointerInputSocket", null, "request");
        volSubId = sendRequest("ssap://audio/getVolume", null, "subscribe");
        volStatusReqId = sendRequest("ssap://audio/getStatus", null, "subscribe");
        connReqId = sendRequest("ssap://com.webos.service.connectionmanager/getinfo", null, "request");
        appsReqId = sendRequest("ssap://com.webos.applicationManager/listLaunchPoints", null, "request");
        inputsReqId = sendRequest("ssap://tv/getExternalInputList", null, "request");
        fgSubId = sendRequest("ssap://com.webos.applicationManager/getForegroundAppInfo", null, "subscribe");
        chSubId = sendRequest("ssap://tv/getCurrentChannel", null, "subscribe");
        pgmSubId = sendRequest("ssap://tv/getChannelCurrentProgramInfo", null, "subscribe");
        chListReqId = sendRequest("ssap://tv/getChannelList", null, "request");
        imeSubId = sendRequest("ssap://com.webos.service.ime/registerRemoteKeyboard", null, "subscribe");
        queryPictureMode();
        soundOutSubId = sendRequest("ssap://audio/getSoundOutput", null, "subscribe");

        final AppItem toLaunch = pendingLaunchItem;
        final EpgChannel toChannel = pendingChannel;
        final String toShare = pendingShareUrl;
        final long shareExp = pendingShareExpiry;
        if (toLaunch != null && System.currentTimeMillis() < pendingLaunchExpiry) {
            pendingLaunchItem = null;
            pendingChannel = null;
            pendingShareUrl = null;
            mainHandler.postDelayed(() -> {
                if (state == State.CONNECTED) launch(toLaunch);
            }, 450);
        } else if (toChannel != null && System.currentTimeMillis() < pendingLaunchExpiry) {
            pendingChannel = null;
            pendingLaunchItem = null;
            pendingShareUrl = null;
            mainHandler.postDelayed(() -> {
                if (state == State.CONNECTED) openChannel(toChannel);
            }, 650);
        } else if (toShare != null && System.currentTimeMillis() < shareExp) {
            pendingShareUrl = null;
            pendingLaunchItem = null;
            pendingChannel = null;
            mainHandler.postDelayed(() -> {
                if (state == State.CONNECTED) openSharedUrl(toShare);
            }, 550);
        } else {
            pendingLaunchItem = null;
            pendingChannel = null;
            pendingShareUrl = null;
        }
    }

    private void connectPointerSocket(String socketPath) {
        closePointer();
        Log.d("LGRemote", "Pointer connecting: " + socketPath);
        pointerWs = new WsClient(socketPath, new WsClient.Listener() {
            @Override
            public void onOpen() {
                String btn = pendingButton;
                pendingButton = null;
                if (btn != null) sendButton(btn);
            }
            @Override public void onMessage(String text) {}
            @Override public void onClosed(String reason) {
                Log.d("LGRemote", "Pointer closed: " + reason);
            }
        });
        pointerWs.connect(2500);
    }

    private String sendRequest(String uri, JSONObject payload, String type) {
        if (ssapWs == null || !ssapWs.isOpen()) {
            Log.d("LGRemote", "sendRequest skipped (not open): " + uri);
            return "";
        }
        try {
            String id = nextId();
            JSONObject obj = new JSONObject()
                    .put("id", id)
                    .put("type", type)
                    .put("uri", uri);
            if (payload != null) obj.put("payload", payload);
            Log.d("LGRemote", "SSAP -> " + uri);
            ssapWs.send(obj.toString());
            return id;
        } catch (Exception e) {
            Log.d("LGRemote", "sendRequest error: " + e);
            return "";
        }
    }

    private String nextId() {
        return "r_" + seq.getAndIncrement();
    }

    private void setState(State s, String text) {
        this.state = s;
        cb.onStateChanged(s, text);
    }

    // --- Remote Control Actions ---

    public void sendButton(String name) {
        if (pointerWs != null && pointerWs.isOpen()) {
            pointerWs.send("type:button\nname:" + name + "\n\n");
            return;
        }
        // Fallback SSAP for key actions if pointer socket isn't ready yet
        if ("VOLUMEUP".equals(name)) volumeUp();
        else if ("VOLUMEDOWN".equals(name)) volumeDown();
        else if ("MUTE".equals(name)) toggleMute();
        else if ("CHANNELUP".equals(name)) sendRequest("ssap://tv/channelUp", null, "request");
        else if ("CHANNELDOWN".equals(name)) sendRequest("ssap://tv/channelDown", null, "request");
        else if ("PLAY".equals(name)) sendRequest("ssap://media.controls/play", null, "request");
        else if ("PAUSE".equals(name)) sendRequest("ssap://media.controls/pause", null, "request");
        else if ("STOP".equals(name)) sendRequest("ssap://media.controls/stop", null, "request");
        else if ("REWIND".equals(name)) sendRequest("ssap://media.controls/rewind", null, "request");
        else if ("FASTFORWARD".equals(name)) sendRequest("ssap://media.controls/fastForward", null, "request");
        else if (state == State.CONNECTED) {
            pendingButton = name;
            ptrReqId = sendRequest("ssap://com.webos.service.networkinput/getPointerInputSocket", null, "request");
        }
    }

    public void movePointer(float dx, float dy) {
        if (pointerWs != null && pointerWs.isOpen()) {
            pointerWs.send("type:move\ndx:" + Math.round(dx) + "\ndy:" + Math.round(dy) + "\ndown:0\n\n");
        }
    }

    public void clickPointer() {
        if (pointerWs != null && pointerWs.isOpen()) {
            pointerWs.send("type:click\n\n");
        }
    }

    public void scrollPointer(int dy) {
        if (pointerWs != null && pointerWs.isOpen()) {
            pointerWs.send("type:scroll\ndx:0\ndy:" + dy + "\n\n");
        }
    }

    private void applyVolumePayload(JSONObject payload) {
        JSONObject vs = payload.optJSONObject("volumeStatus");
        JSONObject src = vs != null ? vs : payload;
        String scenario = src.optString("scenario", payload.optString("scenario", ""));
        boolean volSupported = src.optBoolean("supportvolume",
                !scenario.contains("ext_speaker"));
        this.volumeSupported = volSupported;
        if (!volSupported) {
            // HDMI-ARC / external speakers report an unsynced shadow counter when supportvolume is false
            volume = -1;
        } else if (src.has("volume")) {
            volume = src.optInt("volume", volume);
        }
        if (src.has("muted")) muted = src.optBoolean("muted", muted);
        else if (src.has("muteStatus")) muted = src.optBoolean("muteStatus", muted);
        else if (src.has("mute")) muted = src.optBoolean("mute", muted);
        String out = src.optString("soundOutput", payload.optString("soundOutput", ""));
        if (out.isEmpty()) {
            if (scenario.contains("ext_speaker_arc") || scenario.contains("_arc")) out = "external_arc";
            else if (scenario.contains("optical")) out = "external_optical";
            else if (scenario.contains("bluetooth") || scenario.contains("_bt")) out = "bt_soundbar";
            else if (scenario.contains("tv_speaker")) out = "tv_speaker";
        }
        if (!out.isEmpty() && !out.equals(currentSoundOutput)) {
            currentSoundOutput = out;
            notifyMediaModesChanged();
        }
        final int v = volume;
        final boolean m = muted;
        mainHandler.post(() -> cb.onVolumeChanged(v, m));
    }

    private final Runnable pollVolumeTask = () -> {
        if (state == State.CONNECTED) {
            volPollReqId = sendRequest("ssap://audio/getVolume", null, "request");
        }
    };

    private void scheduleVolumeSync() {
        mainHandler.removeCallbacks(pollVolumeTask);
        mainHandler.postDelayed(pollVolumeTask, 450);
    }

    public void volumeUp() {
        sendRequest("ssap://audio/volumeUp", null, "request");
        scheduleVolumeSync();
    }

    public void volumeDown() {
        sendRequest("ssap://audio/volumeDown", null, "request");
        scheduleVolumeSync();
    }

    public void toggleMute() {
        try {
            muted = !muted;
            sendRequest("ssap://audio/setMute", new JSONObject().put("mute", muted), "request");
            scheduleVolumeSync();
        } catch (Exception ignored) {}
    }

    private volatile boolean screenOff = false;
    private volatile boolean mediaPlaying = true;

    public boolean isScreenOff() {
        return screenOff;
    }

    public void turnOnScreen() {
        if (state != State.CONNECTED) {
            cb.onToast("TV not connected");
            return;
        }
        screenOff = false;
        try {
            JSONObject payload = new JSONObject().put("standbyMode", "active");
            sendRequest("ssap://com.webos.service.tvpower/power/turnOnScreen", payload, "request");
            sendRequest("ssap://com.webos.service.tv.power/turnOnScreen", payload, "request");
            sendRequest("ssap://com.webos.service.tvpower/power/getPowerState", null, "request");
        } catch (Exception ignored) {}
    }

    public void toggleScreenOff() {
        if (state != State.CONNECTED) {
            cb.onToast("TV not connected");
            return;
        }
        screenOff = !screenOff;
        try {
            JSONObject payload = new JSONObject().put("standbyMode", "active");
            String primary = screenOff
                    ? "ssap://com.webos.service.tvpower/power/turnOffScreen"
                    : "ssap://com.webos.service.tvpower/power/turnOnScreen";
            String fallback = screenOff
                    ? "ssap://com.webos.service.tv.power/turnOffScreen"
                    : "ssap://com.webos.service.tv.power/turnOnScreen";
            sendRequest(primary, payload, "request");
            sendRequest(fallback, payload, "request");
            sendRequest("ssap://com.webos.service.tvpower/power/getPowerState", null, "request");
        } catch (Exception ignored) {}
    }

    public void sendMediaRewind() {
        if (state == State.CONNECTED) sendRequest("ssap://media.controls/rewind", null, "request");
        sendButton("REWIND");
    }

    public void sendMediaPlayPause() {
        mediaPlaying = !mediaPlaying;
        String ssap = mediaPlaying ? "ssap://media.controls/play" : "ssap://media.controls/pause";
        String btn = mediaPlaying ? "PLAY" : "PAUSE";
        if (state == State.CONNECTED) sendRequest(ssap, null, "request");
        sendButton(btn);
    }

    public void sendMediaFastForward() {
        if (state == State.CONNECTED) sendRequest("ssap://media.controls/fastForward", null, "request");
        sendButton("FASTFORWARD");
    }

    public void powerToggle() {
        if (state == State.CONNECTED) {
            userDisconnected = true;
            powerOffReqId = sendRequest("ssap://system/turnOff", null, "request");
            mainHandler.postDelayed(this::finishPowerOff, 750);
        } else {
            wakeOnLan();
        }
    }

    private void finishPowerOff() {
        wolRetries = 0;
        pendingLaunchItem = null;
        pendingChannel = null;
        pendingShareUrl = null;
        shareFallbackPayload = null;
        lastLaunchedItem = null;
        screenOff = false;
        updateTvImeFocus(false);
        pgmListReqIds.clear();
        imeReqIds.clear();
        mainHandler.removeCallbacksAndMessages(null);
        closeSockets();
        setState(State.DISCONNECTED, "TV off");
    }

    public void wakeOnLan() {
        String mac = getSavedMac();
        if (mac.isEmpty()) {
            pendingLaunchItem = null;
            pendingChannel = null;
            pendingShareUrl = null;
            cb.onToast("Pair TV once while on (or set MAC in Settings) for Wake-on-LAN");
            return;
        }
        String ip = getSavedIp();
        userDisconnected = false;
        wolRetries = 5;
        AppItem target = pendingLaunchItem;
        EpgChannel chTarget = pendingChannel;
        String shareTarget = pendingShareUrl;
        String wakeMsg = "Waking TV...";
        if (target != null) wakeMsg = "Waking TV for " + target.label + "...";
        else if (chTarget != null) wakeMsg = "Waking TV for " + (chTarget.name.isEmpty() ? ("CH " + chTarget.number) : chTarget.name) + "...";
        else if (shareTarget != null) wakeMsg = "Waking TV for link…";
        setState(State.CONNECTING, wakeMsg);
        new Thread(() -> {
            SsdpDiscovery.sendWol(mac, ip);
            try { Thread.sleep(1800); } catch (InterruptedException ignored) {}
            mainHandler.post(() -> {
                if (!userDisconnected) connect();
            });
        }, "wol").start();
    }

    public void launch(AppItem item) {
        if (item == null) return;
        pendingChannel = null;
        pendingShareUrl = null;
        retryAfterLiveTv = false;
        if (state != State.CONNECTED) {
            pendingWakeAttempted = false;
            pendingLaunchItem = item;
            pendingLaunchExpiry = System.currentTimeMillis() + 30000L;
            if (state == State.DISCONNECTED || state == State.DISCOVERING) {
                wakeOnLan();
            } else {
                cb.onToast("Opening " + item.label + " once connected...");
            }
            return;
        }
        pendingLaunchItem = null;
        lastLaunchedItem = item;
        try {
            if (item.isInput) {
                launchReqId = sendRequest("ssap://tv/switchInput", new JSONObject().put("inputId", item.id), "request");
            } else {
                launchReqId = sendRequest("ssap://system.launcher/launch", new JSONObject().put("id", item.id), "request");
            }
        } catch (Exception ignored) {}
    }

    public List<EpgChannel> getCachedChannelList() {
        List<EpgChannel> current = this.cachedChannelList;
        if (!current.isEmpty()) return new ArrayList<>(current);
        List<EpgChannel> out = new ArrayList<>();
        String raw = prefs.getString("savedChannelsJson", "");
        if (raw == null || raw.isEmpty()) return out;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new EpgChannel(
                        o.optString("id"),
                        o.optString("num"),
                        o.optString("name"),
                        o.optString("mode"),
                        o.optBoolean("hd", false),
                        o.optString("img")));
            }
        } catch (Exception ignored) {}
        return out;
    }

    public List<EpgProgram> getCachedPrograms(String channelId) {
        List<EpgProgram> list = cachedPrograms.get(channelId);
        return list != null ? new ArrayList<>(list) : null;
    }

    public void refreshChannelList() {
        if (state == State.CONNECTED) {
            chListReqId = sendRequest("ssap://tv/getChannelList", null, "request");
        } else if (state == State.DISCONNECTED) {
            connect();
        }
    }

    public void loadChannelPrograms(String channelId) {
        if (channelId == null || channelId.isEmpty()) return;
        if (state != State.CONNECTED) {
            List<EpgProgram> cached = cachedPrograms.get(channelId);
            final List<EpgProgram> res = cached != null ? new ArrayList<>(cached) : Collections.emptyList();
            mainHandler.post(() -> cb.onChannelProgramsLoaded(channelId, res));
            return;
        }
        try {
            String reqId = sendRequest("ssap://tv/getChannelProgramInfo",
                    new JSONObject().put("channelId", channelId), "request");
            if (!reqId.isEmpty()) pgmListReqIds.put(reqId, channelId);
        } catch (Exception ignored) {}
    }

    public void openChannel(EpgChannel ch) {
        if (ch == null) return;
        ch = resolveRealChannel(ch);
        pendingLaunchItem = null;
        pendingShareUrl = null;
        if (state != State.CONNECTED) {
            pendingChannel = ch;
            pendingLaunchExpiry = System.currentTimeMillis() + 30000L;
            if (state == State.DISCONNECTED || state == State.DISCOVERING) {
                wakeOnLan();
            } else {
                String label = ch.name.isEmpty() ? ("CH " + ch.number) : ch.name;
                cb.onToast("Tuning " + label + " once connected...");
            }
            return;
        }
        pendingChannel = null;
        try {
            JSONObject payload = new JSONObject();
            if (!ch.channelId.isEmpty() && !ch.channelId.contains(".")) payload.put("channelId", ch.channelId);
            if (!ch.number.isEmpty() && !ch.channelId.contains(".")) payload.put("channelNumber", ch.number);
            if (payload.length() == 0) {
                launch(new AppItem("com.webos.app.livetv", "Live TV", false));
                return;
            }
            openChReqId = sendRequest("ssap://tv/openChannel", payload, "request");

            // Optimistic card update until TV subscription confirms
            curChId = ch.channelId;
            curChNum = ch.number;
            curChName = ch.name;
            if (!ch.imgUrl.isEmpty()) curChImg = ch.imgUrl;
            curShow = "";
            currentAppId = "com.webos.app.livetv";
            saveLastChannel();
            publishChannel();
        } catch (Exception ignored) {}
    }

    private EpgChannel resolveRealChannel(EpgChannel target) {
        List<EpgChannel> list = getCachedChannelList();
        if (list.isEmpty()) return target;
        for (EpgChannel real : list) {
            if (!target.channelId.isEmpty() && target.channelId.equals(real.channelId)) return real;
        }
        String normTarget = ChannelAliases.normalize(ChannelAliases.stripSuffix(target.name));
        if (!normTarget.isEmpty()) {
            for (EpgChannel real : list) {
                if (normTarget.equals(ChannelAliases.normalize(ChannelAliases.stripSuffix(real.name)))) {
                    return real;
                }
            }
        }
        return target;
    }

    private void parseAndPublishChannelList(JSONArray arr) {
        List<EpgChannel> parsed = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            if (o.optBoolean("Invisible", false) || o.optBoolean("Radio", false)) continue;
            String id = o.optString("channelId", "").trim();
            String num = o.optString("channelNumber", "").trim();
            String name = o.optString("channelName", "").trim();
            if (id.isEmpty() || (num.isEmpty() && name.isEmpty())) continue;
            String mode = o.optString("channelMode", "").trim();
            boolean hd = o.optBoolean("HDTV", false) || name.toUpperCase().contains(" HD");
            String img = o.optString("imgUrl", o.optString("channelLogo", "")).trim();
            parsed.add(new EpgChannel(id, num, name, mode, hd, img));
        }
        Collections.sort(parsed, (a, b) -> {
            double na = parseChNumKey(a.number);
            double nb = parseChNumKey(b.number);
            int cmp = Double.compare(na, nb);
            return cmp != 0 ? cmp : a.name.compareToIgnoreCase(b.name);
        });
        List<EpgChannel> snapshot = Collections.unmodifiableList(new ArrayList<>(parsed));
        this.cachedChannelList = snapshot;
        saveChannelsCache(snapshot);
        final List<EpgChannel> out = new ArrayList<>(snapshot);
        mainHandler.post(() -> cb.onChannelListLoaded(out));
    }

    private void saveChannelsCache(List<EpgChannel> list) {
        if (list.isEmpty()) return;
        JSONArray arr = new JSONArray();
        try {
            for (EpgChannel ch : list) {
                arr.put(new JSONObject()
                        .put("id", ch.channelId)
                        .put("num", ch.number)
                        .put("name", ch.name)
                        .put("mode", ch.mode)
                        .put("hd", ch.isHd)
                        .put("img", ch.imgUrl));
            }
            prefs.edit().putString("savedChannelsJson", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void parseAndPublishPrograms(String channelId, JSONObject payload) {
        List<EpgProgram> list = new ArrayList<>();
        if (payload != null) {
            JSONArray arr = payload.optJSONArray("programList");
            if (arr == null) arr = payload.optJSONArray("programs");
            long now = System.currentTimeMillis();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String title = o.optString("programName", o.optString("title", "")).trim();
                    if (title.isEmpty()) continue;
                    String desc = o.optString("description", "").trim();
                    String locStart = o.optString("localStartTime", "");
                    String locEnd = o.optString("localEndTime", "");
                    long startMs = !locStart.isEmpty() ? parseWebOsEpochMs(locStart, false)
                            : parseWebOsEpochMs(o.optString("startTime", ""), true);
                    long endMs = !locEnd.isEmpty() ? parseWebOsEpochMs(locEnd, false)
                            : parseWebOsEpochMs(o.optString("endTime", ""), true);
                    if (startMs > 0 && endMs > 0 && endMs <= startMs) {
                        endMs += 24L * 3600L * 1000L;
                    }
                    String startStr = !locStart.isEmpty() ? formatWebOsTime(locStart) : formatEpochHhMm(startMs);
                    String endStr = !locEnd.isEmpty() ? formatWebOsTime(locEnd) : formatEpochHhMm(endMs);
                    if (endMs > 0 && endMs < now - 60000L) continue;
                    boolean live = startMs > 0 && endMs > startMs && now >= startMs && now < endMs;
                    list.add(new EpgProgram(title, desc, startStr, endStr, startMs, endMs, live));
                }
            } else {
                String pName = payload.optString("programName", "").trim();
                if (!pName.isEmpty()) {
                    String locStart = payload.optString("localStartTime", "");
                    String locEnd = payload.optString("localEndTime", "");
                    long sMs = !locStart.isEmpty() ? parseWebOsEpochMs(locStart, false)
                            : parseWebOsEpochMs(payload.optString("startTime", ""), true);
                    long eMs = !locEnd.isEmpty() ? parseWebOsEpochMs(locEnd, false)
                            : parseWebOsEpochMs(payload.optString("endTime", ""), true);
                    list.add(new EpgProgram(pName, payload.optString("description", "").trim(),
                            !locStart.isEmpty() ? formatWebOsTime(locStart) : formatEpochHhMm(sMs),
                            !locEnd.isEmpty() ? formatWebOsTime(locEnd) : formatEpochHhMm(eMs),
                            sMs, eMs, true));
                }
            }
        }
        Log.d("LGRemote", "EPG " + channelId + " parsed programs=" + list.size());
        cachedPrograms.put(channelId, list);
        final List<EpgProgram> copy = new ArrayList<>(list);
        mainHandler.post(() -> cb.onChannelProgramsLoaded(channelId, copy));
    }

    private static double parseChNumKey(String num) {
        if (num == null || num.isEmpty()) return 999999d;
        try {
            return Double.parseDouble(num.replace('-', '.').replace('_', '.').replaceAll("[^0-9.]", ""));
        } catch (Exception e) {
            return 999999d;
        }
    }

    private static long parseWebOsEpochMs(String raw, boolean utc) {
        if (raw == null || raw.isEmpty()) return -1L;
        String[] parts = raw.split(",");
        if (parts.length < 5) return -1L;
        try {
            int y = Integer.parseInt(parts[0].trim());
            int m = Integer.parseInt(parts[1].trim());
            int d = Integer.parseInt(parts[2].trim());
            int h = Integer.parseInt(parts[3].trim());
            int min = Integer.parseInt(parts[4].trim());
            int sec = parts.length >= 6 ? Integer.parseInt(parts[5].trim()) : 0;
            Calendar cal = utc ? Calendar.getInstance(TimeZone.getTimeZone("UTC")) : Calendar.getInstance();
            cal.set(y, m - 1, d, h, min, sec);
            cal.set(Calendar.MILLISECOND, 0);
            return cal.getTimeInMillis();
        } catch (Exception e) {
            return -1L;
        }
    }

    private static String formatEpochHhMm(long ms) {
        if (ms <= 0) return "";
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private void updateTvImeFocus(boolean nextFocused) {
        if (tvImeFocused == nextFocused) return;
        tvImeFocused = nextFocused;
        mainHandler.post(() -> cb.onTvKeyboardFocusChanged(nextFocused));
    }

    public void insertText(String text) {
        insertText(text, false);
    }

    public void insertText(String text, boolean replace) {
        if (text == null || text.isEmpty()) return;
        try {
            String id = sendRequest("ssap://com.webos.service.ime/insertText",
                    new JSONObject().put("text", text).put("replace", replace), "request");
            if (!id.isEmpty()) imeReqIds.add(id);
        } catch (Exception ignored) {}
    }

    public void backspaceText() {
        backspaceText(1);
    }

    public void backspaceText(int count) {
        if (count <= 0) return;
        try {
            String id = sendRequest("ssap://com.webos.service.ime/deleteCharacters",
                    new JSONObject().put("count", count), "request");
            if (!id.isEmpty()) imeReqIds.add(id);
        } catch (Exception ignored) {}
    }

    public void refreshChannel() {
        if (state == State.CONNECTED) {
            fgSubId = sendRequest("ssap://com.webos.applicationManager/getForegroundAppInfo", null, "subscribe");
            chSubId = sendRequest("ssap://tv/getCurrentChannel", null, "subscribe");
            pgmSubId = sendRequest("ssap://tv/getChannelCurrentProgramInfo", null, "subscribe");
        } else if (state == State.DISCONNECTED) {
            connect();
        }
    }

    public String resolveFriendlyAppName(String appId) {
        return resolveAppName(appId);
    }

    public void switchBackToLiveTv() {
        if (state != State.CONNECTED) {
            launch(new AppItem("com.webos.app.livetv", "Live TV", false));
            return;
        }
        String chId = !curChId.isEmpty() ? curChId : prefs.getString("lastChId", "");
        String chNum = !curChNum.isEmpty() ? curChNum : prefs.getString("lastChNum", "");
        String chName = !curChName.isEmpty() ? curChName : prefs.getString("lastChName", "");
        String chImg = !curChImg.isEmpty() ? curChImg : prefs.getString("lastChImg", "");
        if (!chId.isEmpty() || !chNum.isEmpty()) {
            EpgChannel target = new EpgChannel(chId, chNum, chName, "", false, chImg);
            lastOpenedAttempt = target;
            retryAfterLiveTv = true;
            String label = !chName.isEmpty() ? chName : ("CH " + chNum);
            cb.onToast("Switching to " + label + "...");
            openChannel(target);
        } else {
            launch(new AppItem("com.webos.app.livetv", "Live TV", false));
        }
    }

    public void onChannelCardClicked() {
        if (state == State.CONNECTED && !currentAppId.isEmpty() && !currentAppId.contains("livetv")) {
            switchBackToLiveTv();
            return;
        }
        refreshChannel();
    }

    private void notifyMediaModesChanged() {
        final String pm = currentPictureMode;
        final String so = currentSoundOutput;
        mainHandler.post(() -> cb.onMediaModesChanged(pm, so));
    }

    private void queryPictureMode() {
        try {
            JSONObject payload = new JSONObject()
                    .put("category", "picture")
                    .put("keys", new JSONArray(new String[]{"pictureMode"}));
            picSubId = sendRequest("ssap://settings/getSystemSettings", payload, "subscribe");
        } catch (Exception ignored) {}
    }

    public void setPictureMode(String modeKey, String label) {
        if (modeKey == null || modeKey.isEmpty()) return;
        if (state != State.CONNECTED) {
            cb.onToast("Connect to TV to switch Picture Mode");
            return;
        }
        try {
            JSONObject payload = new JSONObject()
                    .put("category", "picture")
                    .put("settings", new JSONObject().put("pictureMode", modeKey));
            picSetReqId = sendRequest("ssap://settings/setSystemSettings", payload, "request");
            currentPictureMode = modeKey;
            notifyMediaModesChanged();
            cb.onToast("Picture: " + label);
        } catch (Exception ignored) {}
    }

    public void setSoundOutput(String outputKey, String label) {
        if (outputKey == null || outputKey.isEmpty()) return;
        if (state != State.CONNECTED) {
            cb.onToast("Connect to TV to switch Audio Output");
            return;
        }
        try {
            pendingSoundOutput = outputKey;
            soundSetStage = 0;
            soundSetReqId = sendRequest("ssap://audio/changeSoundOutput",
                    new JSONObject().put("output", outputKey), "request");
            cb.onToast("Sound: " + label);
        } catch (Exception ignored) {}
    }

    public boolean isMediaContext() {
        return state == State.CONNECTED && !currentAppId.isEmpty() && !currentAppId.contains("livetv");
    }

    private static final Pattern YT_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{11}$");

    private String findYouTubeAppId() {
        for (AppItem item : cachedApps) {
            if (item == null || item.isInput || item.id == null) continue;
            String idLow = item.id.toLowerCase(Locale.US);
            String lblLow = item.label != null ? item.label.toLowerCase(Locale.US) : "";
            if (idLow.contains("youtube") || lblLow.contains("youtube")) {
                return item.id;
            }
        }
        return "youtube.leanback.v4";
    }

    private static int parseStartSeconds(String raw) {
        if (raw == null || raw.isEmpty()) return 0;
        String s = raw.trim().toLowerCase(Locale.US);
        if (s.endsWith("s")) s = s.substring(0, s.length() - 1);
        if (s.matches("\\d+")) {
            try {
                return Math.max(0, Integer.parseInt(s));
            } catch (NumberFormatException ignored) {}
        }
        return 0;
    }

    private static String[] parseYouTubeShare(String url) {
        if (url == null || url.isEmpty()) return null;
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            if (host == null) return null;
            host = host.toLowerCase(Locale.US);
            String path = uri.getPath();
            if (path == null) path = "";
            String vid = null;
            if (host.equals("youtu.be") || host.equals("www.youtu.be")) {
                String seg = path.startsWith("/") ? path.substring(1) : path;
                int slash = seg.indexOf('/');
                if (slash > 0) seg = seg.substring(0, slash);
                vid = seg;
            } else if (host.equals("youtube.com") || host.endsWith(".youtube.com")) {
                if (path.startsWith("/watch")) {
                    vid = uri.getQueryParameter("v");
                } else if (path.startsWith("/shorts/")) {
                    String rest = path.substring("/shorts/".length());
                    int slash = rest.indexOf('/');
                    vid = slash > 0 ? rest.substring(0, slash) : rest;
                } else if (path.startsWith("/live/")) {
                    String rest = path.substring("/live/".length());
                    int slash = rest.indexOf('/');
                    vid = slash > 0 ? rest.substring(0, slash) : rest;
                }
            }
            if (vid == null || !YT_ID_PATTERN.matcher(vid).matches()) return null;
            int startSec = parseStartSeconds(uri.getQueryParameter("t"));
            if (startSec <= 0) startSec = parseStartSeconds(uri.getQueryParameter("start"));
            return new String[]{vid, startSec > 0 ? String.valueOf(startSec) : ""};
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Routes a shared URL to YouTube deep-link or TV browser, queuing with WoL if TV is off. */
    public String openSharedUrl(String url) {
        if (url == null || url.trim().isEmpty()) return "No link found to share";
        final String cleanUrl = url.trim();
        final String[] yt = parseYouTubeShare(cleanUrl);
        if (state != State.CONNECTED) {
            pendingLaunchItem = null;
            pendingChannel = null;
            pendingWakeAttempted = false;
            pendingShareUrl = cleanUrl;
            pendingShareExpiry = System.currentTimeMillis() + 20_000L;
            if (state == State.DISCONNECTED || state == State.DISCOVERING) {
                wakeOnLan();
            }
            return "Waking TV for link…";
        }
        pendingShareUrl = null;
        shareFallbackPayload = null;
        try {
            if (yt != null) {
                String target = "https://www.youtube.com/watch?v=" + yt[0];
                if (!yt[1].isEmpty()) target = target + "&t=" + yt[1];
                String ytAppId = findYouTubeAppId();
                JSONObject params = new JSONObject().put("contentTarget", target);
                JSONObject payload = new JSONObject().put("id", ytAppId).put("params", params);
                shareFallbackPayload = payload;
                shareLaunchReqId = sendRequest("ssap://com.webos.applicationManager/launch", payload, "request");
                return "Opening in YouTube…";
            } else {
                shareLaunchReqId = sendRequest("ssap://system.launcher/open",
                        new JSONObject().put("target", cleanUrl), "request");
                return "Opening link on TV…";
            }
        } catch (Exception ignored) {
            return "Failed to send link";
        }
    }

    public void enterText() {
        enterReqId = sendRequest("ssap://com.webos.service.ime/sendEnterKey", null, "request");
    }

    public boolean isConnected() {
        return state == State.CONNECTED;
    }

    public void launchApp(String appId) {
        if (appId == null || appId.trim().isEmpty()) return;
        launch(new AppItem(appId.trim(), appId.trim(), false));
    }

    public List<AppItem> getCachedApps() {
        List<AppItem> out = new ArrayList<>();
        synchronized (cachedApps) {
            out.addAll(cachedApps);
        }
        return out;
    }

    public void refreshLaunchPoints() {
        if (state == State.CONNECTED) {
            appsReqId = sendRequest("ssap://com.webos.applicationManager/listLaunchPoints", null, "request");
        }
    }
}
