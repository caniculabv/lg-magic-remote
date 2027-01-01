package dev.neon.lgremote;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pure-Java LAN REST client for Jellyfin /Sessions Now-Playing integration.
 * Uses only platform HttpURLConnection, org.json, BitmapFactory, and a 4 MB LruCache.
 */
public final class JellyfinNowPlayingClient {
    private static final String TAG = "LGRemote";
    public static final String PREFS = "lg_remote_prefs";
    public static final String PREF_URL = "jellyfin_url";
    public static final String PREF_API_KEY = "jellyfin_api_key";

    private static final long POLL_INTERVAL_MS = 5000L;
    private static final int CONNECT_TIMEOUT_MS = 2500;
    private static final int READ_TIMEOUT_MS = 3000;
    private static final int MAX_POSTER_CACHE_BYTES = 4 * 1024 * 1024;

    public enum Status {
        UNCONFIGURED,
        IDLE_BROWSING,
        PLAYING,
        PAUSED,
        ERROR
    }

    public static final class NowPlayingState {
        public final Status status;
        public final String itemId;
        public final String seriesId;
        public final String mediaType;
        public final String title;
        public final String subtitle;
        public final long positionTicks;
        public final long runTimeTicks;
        public final float progress;
        public final Bitmap posterBitmap;
        public final String errorMessage;

        public NowPlayingState(Status status, String itemId, String seriesId, String mediaType,
                               String title, String subtitle, long positionTicks, long runTimeTicks,
                               float progress, Bitmap posterBitmap, String errorMessage) {
            this.status = status;
            this.itemId = itemId != null ? itemId : "";
            this.seriesId = seriesId != null ? seriesId : "";
            this.mediaType = mediaType != null ? mediaType : "";
            this.title = title != null ? title : "";
            this.subtitle = subtitle != null ? subtitle : "";
            this.positionTicks = positionTicks;
            this.runTimeTicks = runTimeTicks;
            this.progress = Math.max(0f, Math.min(1f, progress));
            this.posterBitmap = posterBitmap;
            this.errorMessage = errorMessage != null ? errorMessage : "";
        }

        public static NowPlayingState simple(Status status, String err) {
            return new NowPlayingState(status, "", "", "", "", "", 0L, 0L, 0f, null, err);
        }

        public boolean isActiveMedia() {
            return status == Status.PLAYING || status == Status.PAUSED;
        }
    }

    public interface Listener {
        void onNowPlayingUpdated(NowPlayingState state);
    }

    public interface TestCallback {
        void onSuccess(String serverName);
        void onError(String reason);
    }

    private final SharedPreferences prefs;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "jellyfin-poll");
        t.setDaemon(true);
        return t;
    });

    private final LruCache<String, Bitmap> posterCache = new LruCache<String, Bitmap>(MAX_POSTER_CACHE_BYTES) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount());
        }
    };

    private volatile boolean polling = false;
    private volatile boolean shutdown = false;
    private volatile int pollGeneration = 0;
    private volatile String activeTvName = "";
    private volatile NowPlayingState lastState = NowPlayingState.simple(Status.UNCONFIGURED, "");

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!polling || shutdown) return;
            if (!isConfigured()) {
                publish(NowPlayingState.simple(Status.UNCONFIGURED, ""));
                polling = false;
                return;
            }
            final int gen = pollGeneration;
            final String tvName = activeTvName;
            exec.execute(() -> doPoll(gen, tvName, true));
        }
    };

    public JellyfinNowPlayingClient(Context ctx, Listener listener) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        this.listener = listener;
        this.lastState = NowPlayingState.simple(isConfigured() ? Status.IDLE_BROWSING : Status.UNCONFIGURED, "");
    }

    public String getUrl() {
        return normalizeUrl(prefs.getString(PREF_URL, ""));
    }

    public static String sanitizeApiKey(String raw) {
        return raw != null ? raw.replaceAll("\\s+", "") : "";
    }

    private static void applyAuthHeaders(HttpURLConnection conn, String apiKey) {
        String sanitized = sanitizeApiKey(apiKey);
        conn.setRequestProperty("Authorization",
                "MediaBrowser Client=\"LG Magic\", Device=\"Android\", DeviceId=\"lg-magic-remote\", Version=\"2.4\", Token=\"" + sanitized + "\"");
        conn.setRequestProperty("X-Emby-Token", sanitized);
    }

    public String getApiKey() {
        return sanitizeApiKey(prefs.getString(PREF_API_KEY, ""));
    }

    public boolean isConfigured() {
        String u = getUrl();
        String k = getApiKey();
        return isValidHttpUrl(u) && !k.isEmpty();
    }

    public void saveConfig(String rawUrl, String rawApiKey) {
        String url = normalizeUrl(rawUrl);
        String key = sanitizeApiKey(rawApiKey);
        prefs.edit()
                .putString(PREF_URL, url)
                .putString(PREF_API_KEY, key)
                .apply();
        posterCache.evictAll();
        if (!isConfigured()) {
            stopPolling();
            publish(NowPlayingState.simple(Status.UNCONFIGURED, ""));
        }
    }

    public void clearConfig() {
        prefs.edit().remove(PREF_URL).remove(PREF_API_KEY).apply();
        posterCache.evictAll();
        stopPolling();
        publish(NowPlayingState.simple(Status.UNCONFIGURED, ""));
    }

    public NowPlayingState getLastState() {
        if (!isConfigured()) return NowPlayingState.simple(Status.UNCONFIGURED, "");
        return lastState;
    }

    public static String normalizeUrl(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        return s;
    }

    public static boolean isValidHttpUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        String lower = url.toLowerCase(Locale.US);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false;
        try {
            Uri uri = Uri.parse(url);
            String host = uri.getHost();
            return host != null && !host.trim().isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    public static String getHostLabel(String rawUrl) {
        String norm = normalizeUrl(rawUrl);
        if (norm.isEmpty()) return "";
        try {
            Uri uri = Uri.parse(norm);
            String host = uri.getHost();
            int port = uri.getPort();
            if (host != null && !host.isEmpty()) {
                return port > 0 ? (host + ":" + port) : host;
            }
        } catch (Exception ignored) {}
        return norm;
    }

    public void startPolling(String tvName) {
        if (shutdown) return;
        this.activeTvName = tvName != null ? tvName : "";
        if (!isConfigured()) {
            stopPolling();
            publish(NowPlayingState.simple(Status.UNCONFIGURED, ""));
            return;
        }
        if (polling) return;
        polling = true;
        pollGeneration++;
        final int gen = pollGeneration;
        final String snapTvName = this.activeTvName;
        mainHandler.removeCallbacks(pollRunnable);
        exec.execute(() -> doPoll(gen, snapTvName, true));
    }

    public void pollNow(String tvName) {
        if (shutdown) return;
        this.activeTvName = tvName != null ? tvName : "";
        if (!isConfigured()) {
            publish(NowPlayingState.simple(Status.UNCONFIGURED, ""));
            return;
        }
        final int gen = pollGeneration;
        final String snapTvName = this.activeTvName;
        mainHandler.removeCallbacks(pollRunnable);
        exec.execute(() -> doPoll(gen, snapTvName, polling));
    }

    public void stopPolling() {
        polling = false;
        pollGeneration++;
        mainHandler.removeCallbacks(pollRunnable);
    }

    public void shutdown() {
        shutdown = true;
        stopPolling();
        exec.shutdownNow();
    }

    private void publish(NowPlayingState next) {
        this.lastState = next;
        if (listener != null) {
            mainHandler.post(() -> {
                if (!shutdown) listener.onNowPlayingUpdated(next);
            });
        }
    }

    private void scheduleNextPoll(int gen) {
        if (!polling || shutdown || gen != pollGeneration) return;
        mainHandler.removeCallbacks(pollRunnable);
        mainHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
    }

    private void doPoll(int gen, String tvName, boolean reschedule) {
        if (shutdown || (reschedule && (!polling || gen != pollGeneration))) return;
        String baseUrl = getUrl();
        String apiKey = getApiKey();
        if (!isValidHttpUrl(baseUrl) || apiKey.isEmpty()) {
            publish(NowPlayingState.simple(Status.UNCONFIGURED, ""));
            return;
        }

        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(baseUrl + "/Sessions").openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            applyAuthHeaders(conn, apiKey);
            conn.setRequestProperty("Accept", "application/json");

            int code = conn.getResponseCode();
            if (code == 401 || code == 403) {
                publish(NowPlayingState.simple(Status.ERROR, "Invalid API key (HTTP " + code + ")"));
                return;
            }
            if (code != 200) {
                publish(NowPlayingState.simple(Status.ERROR, "HTTP " + code));
                return;
            }

            String body = readStreamUtf8(conn.getInputStream());
            JSONArray sessions = new JSONArray(body);
            JSONObject chosen = selectSession(sessions, tvName);
            if (chosen == null) {
                publish(NowPlayingState.simple(Status.IDLE_BROWSING, ""));
                return;
            }

            JSONObject item = chosen.optJSONObject("NowPlayingItem");
            if (item == null) {
                publish(NowPlayingState.simple(Status.IDLE_BROWSING, ""));
                return;
            }

            JSONObject playState = chosen.optJSONObject("PlayState");
            boolean isPaused = playState != null && playState.optBoolean("IsPaused", false);
            long posTicks = playState != null ? playState.optLong("PositionTicks", 0L) : 0L;
            long runTicks = item.optLong("RunTimeTicks", 0L);
            float progress = runTicks > 0L ? (float) ((double) posTicks / (double) runTicks) : 0f;
            progress = Math.max(0f, Math.min(1f, progress));

            String itemId = item.optString("Id", "");
            String seriesId = item.optString("SeriesId", "");
            String mediaType = item.optString("Type", "");
            String name = item.optString("Name", "").trim();
            String seriesName = item.optString("SeriesName", "").trim();
            int season = item.optInt("ParentIndexNumber", -1);
            int episode = item.optInt("IndexNumber", -1);
            int year = item.optInt("ProductionYear", 0);

            String title;
            String subtitle;
            if ("Episode".equalsIgnoreCase(mediaType)) {
                title = !seriesName.isEmpty() ? seriesName : name;
                StringBuilder sub = new StringBuilder();
                if (isPaused) sub.append("Paused · ");
                if (season >= 0 && episode >= 0) {
                    sub.append(String.format(Locale.US, "S%02dE%02d", season, episode));
                    if (!name.isEmpty()) sub.append(" · ").append(name);
                } else if (!name.isEmpty()) {
                    sub.append(name);
                } else {
                    sub.append(isPaused ? "Paused" : "Playing");
                }
                subtitle = sub.toString();
            } else {
                title = !name.isEmpty() ? name : (!seriesName.isEmpty() ? seriesName : "Jellyfin");
                String stateLabel = isPaused ? "Paused" : "Playing";
                if (year > 0) {
                    subtitle = year + " · " + stateLabel;
                } else {
                    subtitle = stateLabel;
                }
            }

            String posterId = !seriesId.isEmpty() ? seriesId : itemId;
            Bitmap poster = loadPosterCached(baseUrl, apiKey, posterId);

            if (shutdown || (reschedule && (!polling || gen != pollGeneration))) return;
            publish(new NowPlayingState(
                    isPaused ? Status.PAUSED : Status.PLAYING,
                    itemId, seriesId, mediaType, title, subtitle,
                    posTicks, runTicks, progress, poster, ""));
        } catch (Exception e) {
            Log.d(TAG, "Jellyfin poll error: " + e.getMessage());
            publish(NowPlayingState.simple(Status.ERROR, e.getMessage() != null ? e.getMessage() : "Unreachable"));
        } finally {
            if (conn != null) conn.disconnect();
            if (reschedule) scheduleNextPoll(gen);
        }
    }

    private static JSONObject selectSession(JSONArray sessions, String tvName) {
        if (sessions == null || sessions.length() == 0) return null;
        String tvLower = tvName != null ? tvName.toLowerCase(Locale.US).trim() : "";
        String modelToken = extractModelToken(tvLower);

        JSONObject firstPlaying = null;
        JSONObject preferred = null;
        int bestScore = 0;

        for (int i = 0; i < sessions.length(); i++) {
            JSONObject s = sessions.optJSONObject(i);
            if (s == null) continue;
            JSONObject np = s.optJSONObject("NowPlayingItem");
            if (np == null) continue;
            if (firstPlaying == null) firstPlaying = s;

            String client = s.optString("Client", "").toLowerCase(Locale.US);
            String device = s.optString("DeviceName", "").toLowerCase(Locale.US);
            String combined = client + " " + device;
            int score = 0;
            if (!tvLower.isEmpty() && combined.contains(tvLower)) score += 10;
            if (!modelToken.isEmpty() && combined.contains(modelToken)) score += 8;
            if (combined.contains("webos")) score += 5;
            if (combined.contains("litefin")) score += 5;
            if (combined.contains("lg")) score += 3;
            if (combined.contains("tv")) score += 2;
            if (score > bestScore) {
                bestScore = score;
                preferred = s;
            }
        }
        return preferred != null ? preferred : firstPlaying;
    }

    private static String extractModelToken(String tvNameLower) {
        if (tvNameLower == null || tvNameLower.isEmpty()) return "";
        String[] parts = tvNameLower.split("\\s+");
        for (String p : parts) {
            if (p.length() >= 4 && containsDigit(p) && containsLetter(p)) {
                return p;
            }
        }
        return "";
    }

    private static boolean containsDigit(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isDigit(s.charAt(i))) return true;
        }
        return false;
    }

    private static boolean containsLetter(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isLetter(s.charAt(i))) return true;
        }
        return false;
    }

    private Bitmap loadPosterCached(String baseUrl, String apiKey, String imageItemId) {
        if (imageItemId == null || imageItemId.isEmpty()) return null;
        String cacheKey = baseUrl + "|" + imageItemId;
        Bitmap cached = posterCache.get(cacheKey);
        if (cached != null && !cached.isRecycled()) return cached;

        HttpURLConnection conn = null;
        try {
            String posterUrl = baseUrl + "/Items/" + Uri.encode(imageItemId)
                    + "/Images/Primary?maxWidth=200&quality=85";
            conn = (HttpURLConnection) new URL(posterUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            applyAuthHeaders(conn, apiKey);

            if (conn.getResponseCode() != 200) return null;
            byte[] bytes = readStreamBytes(conn.getInputStream(), 1_048_576);
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp != null) {
                posterCache.put(cacheKey, bmp);
            }
            return bmp;
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public void testConnection(String rawUrl, String rawApiKey, TestCallback cb) {
        final String baseUrl = normalizeUrl(rawUrl);
        final String apiKey = sanitizeApiKey(rawApiKey);

        if (!isValidHttpUrl(baseUrl)) {
            mainHandler.post(() -> cb.onError("URL must start with http:// or https://"));
            return;
        }
        if (apiKey.isEmpty()) {
            mainHandler.post(() -> cb.onError("API key is required"));
            return;
        }

        exec.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(baseUrl + "/System/Info").openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(READ_TIMEOUT_MS);
                applyAuthHeaders(conn, apiKey);
                conn.setRequestProperty("Accept", "application/json");

                int code = conn.getResponseCode();
                if (code == 401 || code == 403) {
                    mainHandler.post(() -> cb.onError("Unauthorized — check API key (HTTP " + code + ")"));
                    return;
                }
                if (code != 200) {
                    mainHandler.post(() -> cb.onError("Server returned HTTP " + code));
                    return;
                }
                String body = readStreamUtf8(conn.getInputStream());
                JSONObject info = new JSONObject(body);
                String serverName = info.optString("ServerName", "Jellyfin").trim();
                if (serverName.isEmpty()) serverName = "Jellyfin";
                final String finalName = serverName;
                mainHandler.post(() -> cb.onSuccess(finalName));
            } catch (Exception e) {
                String msg = e.getMessage();
                final String reason = (msg != null && !msg.isEmpty()) ? msg : e.getClass().getSimpleName();
                mainHandler.post(() -> cb.onError(reason));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static String readStreamUtf8(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }

    private static byte[] readStreamBytes(InputStream in, int maxBytes) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream stream = in) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = stream.read(buf)) != -1 && out.size() < maxBytes) {
                out.write(buf, 0, n);
            }
        }
        return out.toByteArray();
    }
}
