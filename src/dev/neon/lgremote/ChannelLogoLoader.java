package dev.neon.lgremote;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Fetches, caches, and serves real broadcast TV channel logos from TV or iptv-org. */
public final class ChannelLogoLoader {
    public interface Listener {
        void onLogoLoaded(String channelKey, Bitmap bitmap);
    }

    private static final String TAG = "LGRemote";
    private static final String LOGOS_CSV = "https://raw.githubusercontent.com/iptv-org/database/master/data/logos.csv";
    private static final String CHANNELS_CSV = "https://raw.githubusercontent.com/iptv-org/database/master/data/channels.csv";
    private static final long INDEX_TTL_MS = 14L * 24 * 60 * 60 * 1000;
    private static final String PREFS_NAME = "lg_remote_prefs";
    private static final String PREF_LOGO_CACHE_VERSION = "logo_cache_version";
    private static final int LOGO_CACHE_VERSION = 2;
    private static final String ANTENA_3_CNN_RO_LOGO =
            "https://raw.githubusercontent.com/tv-logo/tv-logos/main/countries/romania/antena-3-cnn-ro.png";
    private static final Map<String, String> DIRECT_OVERRIDES = new HashMap<>();
    private static final Map<String, String> DIRECT_FALLBACKS = new HashMap<>();
    private static final Map<Bitmap, Bitmap> DARK_ADAPTED_CACHE = new WeakHashMap<>();

    static {
        DIRECT_OVERRIDES.put("antena3", ANTENA_3_CNN_RO_LOGO);
        DIRECT_OVERRIDES.put("antena3hd", ANTENA_3_CNN_RO_LOGO);
        DIRECT_OVERRIDES.put("antena3cnn", ANTENA_3_CNN_RO_LOGO);
        DIRECT_OVERRIDES.put("antena3cnnhd", ANTENA_3_CNN_RO_LOGO);

        DIRECT_FALLBACKS.put("balcanmusictv", "https://yt3.googleusercontent.com/y_gJ7eazr8ckHb_pHsLGsQXOAfByuvyE4zorJ_lP-UHZJ89C3zuRbmP25gBwXrWfqCXzbhoIJA=s800-c-k-c0x00ffffff-no-rj");
        DIRECT_FALLBACKS.put("balcanmusic", "https://yt3.googleusercontent.com/y_gJ7eazr8ckHb_pHsLGsQXOAfByuvyE4zorJ_lP-UHZJ89C3zuRbmP25gBwXrWfqCXzbhoIJA=s800-c-k-c0x00ffffff-no-rj");
        DIRECT_FALLBACKS.put("fishingandhunting", "https://static.cinemagia.ro/img/tv_station/the-fishing-and-hunting-channel.jpg");
        DIRECT_FALLBACKS.put("thefishinghuntingchannel", "https://static.cinemagia.ro/img/tv_station/the-fishing-and-hunting-channel.jpg");
        DIRECT_FALLBACKS.put("rtt", "https://yt3.googleusercontent.com/ytc/AIdro_kHiv1cDm4XYtgrHlQb2cq3Yx21W--Z5RcPR5EzqI7w_w=s800-c-k-c0x00ffffff-no-rj");
    }

    private final File cacheDir;
    private final File indexFile;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newFixedThreadPool(4);
    private final Object indexLock = new Object();
    private final LruCache<String, Bitmap> memCache = new LruCache<String, Bitmap>(32 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getAllocationByteCount() / 1024);
        }
    };
    private final Map<String, List<Listener>> inFlight = new HashMap<>();
    private final Set<String> missingKeys = new HashSet<>();
    private final Map<String, String> xmltvIcons = new HashMap<>();
    private Map<String, String> memoryIndex;
    private volatile String preferredPrimaryIso = "RO";
    private volatile String preferredSecondaryIso = "HU";
    private volatile String indexedCountrySig = "";

    public ChannelLogoLoader(Context ctx) {
        this.cacheDir = new File(ctx.getCacheDir(), "channel_logos");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        this.indexFile = new File(ctx.getFilesDir(), "logo_index_v3.tsv");
        SharedPreferences prefs = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        if (prefs.getInt(PREF_LOGO_CACHE_VERSION, 1) < LOGO_CACHE_VERSION) {
            evictMatchingLogos("antena3");
            prefs.edit().putInt(PREF_LOGO_CACHE_VERSION, LOGO_CACHE_VERSION).apply();
        }
        File legacyDir = new File(ctx.getFilesDir(), "ch_logos");
        File legacyIdx = new File(ctx.getFilesDir(), "logo_index_v2.tsv");
        if (legacyDir.exists() || legacyIdx.exists()) {
            exec.execute(() -> {
                deleteDir(legacyDir);
                if (legacyIdx.exists()) legacyIdx.delete();
            });
        }
    }

    public void evictMatchingLogos(String substring) {
        String match = substring == null ? "" : substring.toLowerCase(Locale.US);
        File[] files = cacheDir.listFiles();
        if (files != null) {
            for (File f : files) {
                String name = f.getName().toLowerCase(Locale.US);
                if (name.contains(match) || "_last.png".equals(name)) {
                    f.delete();
                }
            }
        }
        memCache.evictAll();
        synchronized (inFlight) {
            missingKeys.clear();
        }
    }

    public void clearMemoryCache() {
        memCache.evictAll();
        synchronized (inFlight) {
            missingKeys.clear();
        }
    }

    public void setPreferredCountries(String primaryIso2, String secondaryIso2) {
        String p = primaryIso2 == null ? "" : primaryIso2.trim().toUpperCase(Locale.US);
        String s = secondaryIso2 == null ? "" : secondaryIso2.trim().toUpperCase(Locale.US);
        String nextSig = p + "|" + s;
        this.preferredPrimaryIso = p;
        this.preferredSecondaryIso = s;
        if (!nextSig.equals(this.indexedCountrySig)) {
            synchronized (indexLock) {
                if (!nextSig.equals(this.indexedCountrySig)) {
                    this.memoryIndex = null;
                    this.indexedCountrySig = nextSig;
                }
            }
        }
    }

    public void registerXmltvIcons(Map<String, String> icons) {
        if (icons == null || icons.isEmpty()) return;
        synchronized (inFlight) {
            xmltvIcons.putAll(icons);
            missingKeys.clear();
        }
    }

    public void clearXmltvIcons() {
        synchronized (inFlight) {
            xmltvIcons.clear();
            missingKeys.clear();
        }
        memCache.evictAll();
    }

    public void shutdown() {
        exec.shutdownNow();
    }

    public Bitmap loadCached(String channelName) {
        String key = normalize(stripSuffix(channelName));
        if (key.isEmpty()) return null;
        File f = new File(cacheDir, key + ".png");
        if (!f.exists()) f = new File(cacheDir, "_last.png");
        if (!f.exists()) return null;
        try {
            return trimMargins(BitmapFactory.decodeFile(f.getAbsolutePath()));
        } catch (Exception e) {
            return null;
        }
    }

    public Bitmap loadCachedExact(String channelName) {
        return loadCachedKey(normalize(stripSuffix(channelName)));
    }

    public Bitmap loadCachedAppIcon(String appId) {
        String norm = normalize(appId);
        return norm.isEmpty() ? null : loadCachedKey("_app_" + norm);
    }

    private Bitmap loadCachedKey(String key) {
        if (key.isEmpty()) return null;
        Bitmap mem = memCache.get(key);
        if (mem != null) return mem;
        File f = new File(cacheDir, key + ".png");
        if (!f.exists()) return null;
        try {
            Bitmap bmp = trimMargins(BitmapFactory.decodeFile(f.getAbsolutePath()));
            if (bmp != null) memCache.put(key, bmp);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    public boolean isKnownMissing(String channelName) {
        String key = normalize(stripSuffix(channelName));
        synchronized (inFlight) {
            return missingKeys.contains(key);
        }
    }

    public void loadAppIcon(String appId, String tvIconUrl, Listener listener) {
        loadAppIcon(appId, "", tvIconUrl, listener);
    }

    public void loadAppIcon(String appId, String label, String tvIconUrl, Listener listener) {
        final String norm = normalize(appId);
        final String fallbackUrl = resolveFallbackAppIconUrl(appId, label);
        final String primaryUrl = (tvIconUrl != null && tvIconUrl.startsWith("http")) ? tvIconUrl : fallbackUrl;
        if (norm.isEmpty() || (primaryUrl == null || !primaryUrl.startsWith("http"))) return;
        final String key = "_app_" + norm;

        Bitmap cached = loadCachedKey(key);
        if (cached != null) {
            mainHandler.post(() -> listener.onLogoLoaded(key, cached));
            return;
        }

        if (!enqueueInFlight(key, listener)) return;
        exec.execute(() -> {
            Bitmap result = null;
            try {
                Bitmap again = loadCachedKey(key);
                if (again != null) {
                    result = again;
                } else {
                    Bitmap raw = downloadBitmap(primaryUrl);
                    if (raw == null && fallbackUrl != null && !fallbackUrl.equals(primaryUrl)) {
                        raw = downloadBitmap(fallbackUrl);
                    }
                    if (raw != null) {
                        Bitmap scaled = scaleBitmap(trimMargins(raw), 512);
                        memCache.put(key, scaled);
                        savePng(new File(cacheDir, key + ".png"), scaled);
                        result = scaled;
                    }
                }
            } finally {
                finishInFlight(key, result);
            }
        });
    }

    private static String resolveFallbackAppIconUrl(String rawId, String rawLabel) {
        String id = rawId == null ? "" : rawId.toLowerCase(java.util.Locale.US);
        String lbl = rawLabel == null ? "" : rawLabel.toLowerCase(java.util.Locale.US);
        if (id.contains("jellyfin") || id.contains("litefin") || lbl.contains("jellyfin") || lbl.contains("litefin")) {
            return "https://raw.githubusercontent.com/selfhst/icons/main/png/jellyfin.png";
        }
        if (id.contains("hbo") || id.contains("wbd") || lbl.contains("hbo") || lbl.equals("max")) {
            return "https://raw.githubusercontent.com/selfhst/icons/main/png/hbo-max.png";
        }
        if (id.contains("youtube") || lbl.contains("youtube")) {
            return "https://raw.githubusercontent.com/selfhst/icons/main/png/youtube.png";
        }
        if (id.contains("browser") || lbl.contains("browser")) {
            return "https://raw.githubusercontent.com/walkxcode/dashboard-icons/main/png/chrome.png";
        }
        if (id.contains("netflix") || lbl.contains("netflix")) {
            return "https://raw.githubusercontent.com/walkxcode/dashboard-icons/main/png/netflix.png";
        }
        if (id.contains("plex") || lbl.contains("plex")) {
            return "https://raw.githubusercontent.com/walkxcode/dashboard-icons/main/png/plex.png";
        }
        if (id.contains("kodi") || lbl.contains("kodi")) {
            return "https://raw.githubusercontent.com/walkxcode/dashboard-icons/main/png/kodi.png";
        }
        return null;
    }

    private boolean enqueueInFlight(String key, Listener listener) {
        synchronized (inFlight) {
            if (missingKeys.contains(key)) return false;
            List<Listener> waiting = inFlight.get(key);
            if (waiting == null) {
                waiting = new ArrayList<>();
                inFlight.put(key, waiting);
                waiting.add(listener);
                return true;
            }
            waiting.add(listener);
            return false;
        }
    }

    private void finishInFlight(String key, Bitmap result) {
        final List<Listener> listeners;
        synchronized (inFlight) {
            listeners = inFlight.remove(key);
            if (result == null) missingKeys.add(key);
        }
        if (result != null && listeners != null && !listeners.isEmpty()) {
            final Bitmap finalBmp = result;
            mainHandler.post(() -> {
                for (Listener l : listeners) l.onLogoLoaded(key, finalBmp);
            });
        }
    }

    public void loadAsync(String channelName, String tvImgUrl, Listener listener) {
        final String key = normalize(stripSuffix(channelName));
        if (key.isEmpty()) return;

        Bitmap cached = loadCachedExact(channelName);
        if (cached != null) {
            saveLastCopy(cached);
            mainHandler.post(() -> listener.onLogoLoaded(key, cached));
            return;
        }

        boolean startTask = false;
        synchronized (inFlight) {
            if (missingKeys.contains(key)) return;
            List<Listener> waiting = inFlight.get(key);
            if (waiting == null) {
                waiting = new ArrayList<>();
                inFlight.put(key, waiting);
                startTask = true;
            }
            waiting.add(listener);
        }
        if (!startTask) return;

        exec.execute(() -> {
            Bitmap result = null;
            try {
                Bitmap again = loadCachedExact(channelName);
                if (again != null) {
                    result = again;
                } else {
                    List<String> urls = lookupUrls(channelName);
                    if (tvImgUrl != null && tvImgUrl.startsWith("http") && !urls.contains(tvImgUrl)) {
                        urls.add(tvImgUrl);
                    }
                    Bitmap best = null;
                    long bestArea = 0;
                    int attempts = 0;
                    for (String url : urls) {
                        if (url == null || url.isEmpty()) continue;
                        Log.d(TAG, "Fetching logo for '" + channelName + "': " + url);
                        Bitmap raw = downloadBitmap(url);
                        if (raw == null) continue;
                        Bitmap trimmed = trimMargins(raw);
                        long area = (long) trimmed.getWidth() * trimmed.getHeight();
                        if (best == null || area > bestArea) {
                            best = trimmed;
                            bestArea = area;
                        }
                        if (Math.max(trimmed.getWidth(), trimmed.getHeight()) >= 260) break;
                        if (++attempts >= 3) break;
                    }
                    if (best != null) {
                        Bitmap scaled = scaleBitmap(best, 512);
                        memCache.put(key, scaled);
                        savePng(new File(cacheDir, key + ".png"), scaled);
                        saveLastCopy(scaled);
                        result = scaled;
                    }
                }
            } finally {
                final List<Listener> listeners;
                synchronized (inFlight) {
                    listeners = inFlight.remove(key);
                    if (result == null) missingKeys.add(key);
                }
                if (result != null && listeners != null && !listeners.isEmpty()) {
                    final Bitmap finalBmp = result;
                    mainHandler.post(() -> {
                        for (Listener l : listeners) l.onLogoLoaded(key, finalBmp);
                    });
                }
            }
        });
    }

    private void saveLastCopy(Bitmap bmp) {
        savePng(new File(cacheDir, "_last.png"), bmp);
    }

    private void savePng(File target, Bitmap bmp) {
        try (FileOutputStream out = new FileOutputStream(target)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 95, out);
        } catch (Exception ignored) {}
        pruneDiskCacheIfNeeded();
    }

    private void pruneDiskCacheIfNeeded() {
        File[] files = cacheDir.listFiles();
        if (files == null || files.length < 20) return;
        long total = 0L;
        for (File f : files) total += f.length();
        long cap = 20L * 1024L * 1024L;
        if (total <= cap) return;
        java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (File f : files) {
            if (total <= cap * 3 / 4) break;
            if ("_last.png".equals(f.getName())) continue;
            long len = f.length();
            if (f.delete()) total -= len;
        }
    }

    private List<String> lookupUrls(String channelName) {
        List<String> urls = new ArrayList<>(4);
        List<String> candidates = ChannelAliases.candidateKeys(channelName);
        if ("RO".equals(preferredPrimaryIso)) {
            for (String c : candidates) {
                String u = DIRECT_OVERRIDES.get(c);
                if (u != null && !u.isEmpty() && !urls.contains(u)) urls.add(u);
            }
        }
        synchronized (inFlight) {
            for (String c : candidates) {
                String u = xmltvIcons.get(c);
                if (u != null && !u.isEmpty() && !urls.contains(u)) urls.add(u);
            }
        }
        for (String c : candidates) {
            String u = DIRECT_FALLBACKS.get(c);
            if (u != null && !u.isEmpty() && !urls.contains(u)) urls.add(u);
        }

        ensureIndexLoaded();
        if (memoryIndex != null && !memoryIndex.isEmpty()) {
            for (String c : candidates) {
                String u = memoryIndex.get(c);
                if (u != null && !u.isEmpty() && !urls.contains(u)) urls.add(u);
            }
        }
        return urls;
    }

    private void ensureIndexLoaded() {
        if (memoryIndex != null && !memoryIndex.isEmpty()) return;
        synchronized (indexLock) {
            if (memoryIndex != null && !memoryIndex.isEmpty()) return;
            if (indexFile.exists() && (System.currentTimeMillis() - indexFile.lastModified()) < INDEX_TTL_MS) {
                Map<String, String> loaded = readIndexFile();
                if (!loaded.isEmpty()) {
                    memoryIndex = loaded;
                    return;
                }
            }
            Map<String, String> built = fetchAndBuildIndex();
            if (!built.isEmpty()) {
                memoryIndex = built;
                writeIndexFile(built);
            } else if (indexFile.exists()) {
                memoryIndex = readIndexFile();
            }
        }
    }

    private Map<String, String> fetchAndBuildIndex() {
        Map<String, String> idToUrl = new HashMap<>();
        Map<String, Integer> idToScore = new HashMap<>();
        try {
            HttpURLConnection c1 = openGet(LOGOS_CSV, 10000);
            if (c1.getResponseCode() == 200) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(c1.getInputStream(), StandardCharsets.UTF_8))) {
                    String line = br.readLine(); // header
                    while ((line = br.readLine()) != null) {
                        List<String> cols = parseCsvLine(line);
                        if (cols.size() < 8) continue;
                        String chId = cols.get(0).trim();
                        String fmt = cols.get(6).trim().toUpperCase(Locale.US);
                        String url = cols.get(7).trim();
                        if (chId.isEmpty() || url.isEmpty()) continue;

                        int score = scoreLogo(fmt, url);
                        if ("SVG".equals(fmt)) {
                            String png = toWikimediaThumb(url);
                            if (png == null) continue;
                            url = png;
                            score = 4;
                        }
                        if (score <= 0) continue;
                        Integer prev = idToScore.get(chId);
                        if (prev == null || score > prev) {
                            idToScore.put(chId, score);
                            idToUrl.put(chId, url);
                        }
                    }
                }
            }
            c1.disconnect();
        } catch (Exception e) {
            Log.d(TAG, "logos.csv error: " + e);
            return new HashMap<>();
        }

        Map<String, String> result = new HashMap<>();
        Map<String, Integer> resultRank = new HashMap<>();
        // Seed direct channelId prefixes dynamically prioritizing selected country
        String pIsoLow = preferredPrimaryIso.toLowerCase(Locale.US);
        for (Map.Entry<String, String> e : idToUrl.entrySet()) {
            String chId = e.getKey();
            int dot = chId.indexOf('.');
            String base = dot > 0 ? chId.substring(0, dot) : chId;
            boolean isPri = !pIsoLow.isEmpty() && chId.toLowerCase(Locale.US).endsWith("." + pIsoLow);
            putRanked(result, resultRank, normalize(base), e.getValue(), isPri ? 10 : 2);
        }

        try {
            HttpURLConnection c2 = openGet(CHANNELS_CSV, 10000);
            if (c2.getResponseCode() == 200) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(c2.getInputStream(), StandardCharsets.UTF_8))) {
                    String line = br.readLine(); // header
                    while ((line = br.readLine()) != null) {
                        List<String> cols = parseCsvLine(line);
                        if (cols.size() < 6) continue;
                        String chId = cols.get(0).trim();
                        String url = idToUrl.get(chId);
                        if (url == null) continue;
                        String name = cols.get(1).trim();
                        String alts = cols.get(2).trim();
                        String country = cols.get(5).trim().toUpperCase(Locale.US);
                        int rank = (!preferredPrimaryIso.isEmpty() && preferredPrimaryIso.equals(country)) ? 20
                                : ((!preferredSecondaryIso.isEmpty() && preferredSecondaryIso.equals(country)) ? 12
                                : (("GB".equals(country) || "US".equals(country) || "DE".equals(country)) ? 6
                                : ("FR".equals(country) ? 4 : 3)));
                        putRanked(result, resultRank, normalize(name), url, rank);
                        putRanked(result, resultRank, normalize(stripSuffix(name)), url, rank);
                        if (!alts.isEmpty()) {
                            int altRank = Math.max(1, rank - 3);
                            for (String alt : alts.split(";")) {
                                putRanked(result, resultRank, normalize(alt), url, altRank);
                            }
                        }
                    }
                }
            }
            c2.disconnect();
        } catch (Exception e) {
            Log.d(TAG, "channels.csv error: " + e);
        }
        Log.d(TAG, "Built logo index entries: " + result.size());
        return result;
    }

    private static void putRanked(Map<String, String> map, Map<String, Integer> ranks, String key, String url, int rank) {
        if (key.isEmpty()) return;
        Integer cur = ranks.get(key);
        if (cur == null || rank > cur) {
            ranks.put(key, rank);
            map.put(key, url);
        }
    }

    private static int scoreLogo(String fmt, String url) {
        int s = 0;
        if ("PNG".equals(fmt)) s = 5;
        else if ("WEBP".equals(fmt)) s = 4;
        else if ("JPEG".equals(fmt) || "JPG".equals(fmt)) s = 2;
        else if ("GIF".equals(fmt)) s = 1;
        if (url.contains("imgur.com") || url.contains("wikimedia.org")) s += 1;
        return s;
    }

    private static String toWikimediaThumb(String url) {
        if (!url.contains("upload.wikimedia.org/wikipedia/commons/")) return null;
        if (url.contains("/thumb/")) return null;
        int idx = url.indexOf("/wikipedia/commons/");
        String rest = url.substring(idx + "/wikipedia/commons/".length());
        int slash = rest.lastIndexOf('/');
        if (slash < 0) return null;
        String file = rest.substring(slash + 1);
        return url.substring(0, idx) + "/wikipedia/commons/thumb/" + rest + "/800px-" + file + ".png";
    }

    private Map<String, String> readIndexFile() {
        Map<String, String> m = new HashMap<>();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(indexFile), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab > 0) m.put(line.substring(0, tab), line.substring(tab + 1));
            }
        } catch (Exception ignored) {}
        return m;
    }

    private void writeIndexFile(Map<String, String> m) {
        try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(indexFile), StandardCharsets.UTF_8))) {
            for (Map.Entry<String, String> e : m.entrySet()) {
                bw.write(e.getKey());
                bw.write('\t');
                bw.write(e.getValue());
                bw.newLine();
            }
        } catch (Exception ignored) {}
    }

    private static HttpURLConnection openGet(String urlStr, int timeoutMs) throws Exception {
        String cur = urlStr;
        for (int hops = 0; hops < 4; hops++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(cur).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(Math.min(timeoutMs, 4000));
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; LGMagicRemote)");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) return null;
                cur = new URL(new URL(cur), loc).toString();
                continue;
            }
            return conn;
        }
        return null;
    }

    private static Bitmap downloadBitmap(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = openGet(urlStr, 5000);
            if (conn == null || conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) != -1 && out.size() < 2_097_152) {
                    out.write(buf, 0, n);
                }
                byte[] bytes = out.toByteArray();
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                BitmapFactory.Options opts = new BitmapFactory.Options();
                int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
                int sample = 1;
                while (maxDim / sample > 512) sample *= 2;
                opts.inSampleSize = sample;
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static Bitmap trimMargins(Bitmap src) {
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (w < 4 || h < 4) return src;
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);

        boolean trimWhite = isPureWhite(px[0]) && isPureWhite(px[w - 1])
                && isPureWhite(px[(h - 1) * w]) && isPureWhite(px[h * w - 1]);

        int top = 0, bottom = h - 1, left = 0, right = w - 1;
        while (top <= bottom && rowIsMargin(px, w, top, left, right, trimWhite)) top++;
        while (bottom >= top && rowIsMargin(px, w, bottom, left, right, trimWhite)) bottom--;
        while (left <= right && colIsMargin(px, w, left, top, bottom, trimWhite)) left++;
        while (right >= left && colIsMargin(px, w, right, top, bottom, trimWhite)) right--;

        int cw = right - left + 1;
        int ch = bottom - top + 1;
        if (cw < 4 || ch < 4 || (cw == w && ch == h)) return src;
        return Bitmap.createBitmap(src, left, top, cw, ch);
    }

    private static boolean rowIsMargin(int[] px, int stride, int y, int left, int right, boolean trimWhite) {
        int off = y * stride;
        for (int x = left; x <= right; x++) {
            if (!isMarginPixel(px[off + x], trimWhite)) return false;
        }
        return true;
    }

    private static boolean colIsMargin(int[] px, int stride, int x, int top, int bottom, boolean trimWhite) {
        for (int y = top; y <= bottom; y++) {
            if (!isMarginPixel(px[y * stride + x], trimWhite)) return false;
        }
        return true;
    }

    private static boolean isMarginPixel(int p, boolean trimWhite) {
        int a = (p >>> 24) & 0xFF;
        if (a <= 24) return true;
        return trimWhite && a >= 235
                && ((p >> 16) & 0xFF) >= 242
                && ((p >> 8) & 0xFF) >= 242
                && (p & 0xFF) >= 242;
    }

    private static boolean isPureWhite(int p) {
        int a = (p >>> 24) & 0xFF;
        return a >= 235 && ((p >> 16) & 0xFF) >= 242 && ((p >> 8) & 0xFF) >= 242 && (p & 0xFF) >= 242;
    }

    /**
     * Binds a broadcast logo into its rounded pill container with edge-matched fill or clean
     * transparent framing so white margins are eliminated while preserving legibility.
     */
    public static void bindLogo(FrameLayout box, GradientDrawable bg, ImageView img, TextView fallback,
                                Bitmap bmp, int radiusDp, boolean isLight) {
        bindLogo(box, bg, img, fallback, bmp, radiusDp, isLight, Color.TRANSPARENT, 0, 0);
    }

    /**
     * Binds a broadcast or app logo into its rounded container with edge-matched fill or clean
     * fallback surface framing so white margins are eliminated while preserving legibility.
     */
    public static void bindLogo(FrameLayout box, GradientDrawable bg, ImageView img, TextView fallback,
                                Bitmap bmp, int radiusDp, boolean isLight,
                                int neutralBg, int neutralStroke, int neutralPadDp) {
        float density = box.getResources().getDisplayMetrics().density;
        box.setClipToOutline(true);
        bg.setCornerRadius(radiusDp * density);

        int w = bmp.getWidth(), h = bmp.getHeight();
        int inset = Math.max(0, Math.min(2, Math.min(w, h) / 10));
        int[] xs = {inset, w / 2, w - 1 - inset, inset, w - 1 - inset, inset, w / 2, w - 1 - inset};
        int[] ys = {inset, inset, inset, h / 2, h / 2, h - 1 - inset, h - 1 - inset, h - 1 - inset};

        // Check full 8-point perimeter OR 4 edge midpoints (indices 1,3,4,6 for rounded-corner app icons)
        int ref = 0;
        boolean hasRef = false;
        int matches = 0;
        int midRef = 0;
        boolean hasMidRef = false;
        int midMatches = 0;
        for (int i = 0; i < xs.length; i++) {
            int p = bmp.getPixel(xs[i], ys[i]);
            if (((p >>> 24) & 0xFF) < 225) continue;
            if (!hasRef) {
                ref = p;
                hasRef = true;
                matches = 1;
            } else if (colorDist(p, ref) <= 36) {
                matches++;
            }
            if (i == 1 || i == 3 || i == 4 || i == 6) {
                if (!hasMidRef) {
                    midRef = p;
                    hasMidRef = true;
                    midMatches = 1;
                } else if (colorDist(p, midRef) <= 36) {
                    midMatches++;
                }
            }
        }

        if ((hasRef && matches >= 6) || (hasMidRef && midMatches >= 3)) {
            int fillCol = (hasRef && matches >= 6) ? ref : midRef;
            boolean whiteFill = Color.red(fillCol) >= 232 && Color.green(fillCol) >= 232 && Color.blue(fillCol) >= 232;
            if (whiteFill && !isLight) {
                bmp = stripOuterWhiteForDark(bmp);
                int pad = Math.round(neutralPadDp * density);
                box.setPadding(pad, pad, pad, pad);
                bg.setColor(neutralBg != Color.TRANSPARENT ? neutralBg : Color.TRANSPARENT);
                bg.setStroke(neutralStroke != 0 ? Math.round(density) : 0, neutralStroke);
                img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            } else {
                box.setPadding(0, 0, 0, 0);
                bg.setColor(0xFF000000 | (fillCol & 0x00FFFFFF));
                bg.setStroke(whiteFill && neutralStroke != 0 ? Math.round(density) : 0,
                        whiteFill ? neutralStroke : 0);
                img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            }
        } else {
            float lumSum = 0f;
            int visCount = 0;
            for (int gy = 1; gy <= 5; gy++) {
                int py = (h * gy) / 6;
                for (int gx = 1; gx <= 5; gx++) {
                    int p = bmp.getPixel((w * gx) / 6, py);
                    if (((p >>> 24) & 0xFF) >= 128) {
                        int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                        lumSum += (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
                        visCount++;
                    }
                }
            }
            float avgLum = visCount > 0 ? (lumSum / visCount) : 0.4f;
            if (neutralBg != Color.TRANSPARENT) {
                int pad = Math.round(neutralPadDp * density);
                box.setPadding(pad, pad, pad, pad);
                bg.setColor(neutralBg);
                bg.setStroke(neutralStroke != 0 ? Math.round(density) : 0, neutralStroke);
                boolean darkBg = ((0.2126f * Color.red(neutralBg) + 0.7152f * Color.green(neutralBg) + 0.0722f * Color.blue(neutralBg)) / 255f) < 0.45f;
                if (darkBg) {
                    if (hasOuterWhite(bmp)) bmp = stripOuterWhiteForDark(bmp);
                    if (avgLum < 0.55f) bmp = adaptForDarkSurface(bmp);
                }
            } else if (isLight && avgLum >= 0.78f) {
                // White transparent logo on light card needs a dark slate backing to stay visible
                int pad = Math.round(2f * density);
                box.setPadding(pad, pad, pad, pad);
                bg.setColor(0xFF1E293B);
                bg.setStroke(0, 0);
            } else {
                box.setPadding(0, 0, 0, 0);
                bg.setColor(Color.TRANSPARENT);
                bg.setStroke(0, 0);
                if (!isLight && avgLum < 0.55f) {
                    bmp = adaptForDarkSurface(bmp);
                }
            }
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }

        img.setImageBitmap(bmp);
        img.setVisibility(View.VISIBLE);
        if (fallback != null) fallback.setVisibility(View.GONE);
    }

    /** Lifts dark/black ink in transparent logos to crisp light tones for Dark Mode cards without a backing box. */
    private static Bitmap adaptForDarkSurface(Bitmap src) {
        Bitmap cached = DARK_ADAPTED_CACHE.get(src);
        if (cached != null && !cached.isRecycled()) return cached;

        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int a = (p >>> 24) & 0xFF;
            if (a <= 12) continue;
            int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
            float lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
            if (lum < 0.45f) {
                int maxC = Math.max(r, Math.max(g, b));
                int minC = Math.min(r, Math.min(g, b));
                if (maxC - minC < 42) {
                    px[i] = (a << 24) | 0x00F6F8FC;
                } else {
                    int boost = Math.round((0.52f - lum) * 210f);
                    int nr = Math.min(255, r + boost);
                    int ng = Math.min(255, g + boost);
                    int nb = Math.min(255, b + boost);
                    px[i] = (a << 24) | (nr << 16) | (ng << 8) | nb;
                }
            }
        }
        Bitmap out = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        DARK_ADAPTED_CACHE.put(src, out);
        return out;
    }

    /** Flood-clears connected outer near-white card backgrounds so round/emblem icons sit cleanly on Dark Mode pills. */
    private static Bitmap stripOuterWhiteForDark(Bitmap src) {
        Bitmap cached = DARK_ADAPTED_CACHE.get(src);
        if (cached != null && !cached.isRecycled()) return cached;

        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        boolean[] vis = new boolean[w * h];
        int[] queue = new int[w * h];
        int head = 0, tail = 0;

        for (int x = 0; x < w; x++) {
            int top = x, bot = (h - 1) * w + x;
            if (isWhiteOrClear(px[top])) { vis[top] = true; queue[tail++] = top; }
            if (!vis[bot] && isWhiteOrClear(px[bot])) { vis[bot] = true; queue[tail++] = bot; }
        }
        for (int y = 1; y < h - 1; y++) {
            int left = y * w, right = y * w + (w - 1);
            if (!vis[left] && isWhiteOrClear(px[left])) { vis[left] = true; queue[tail++] = left; }
            if (!vis[right] && isWhiteOrClear(px[right])) { vis[right] = true; queue[tail++] = right; }
        }

        while (head < tail) {
            int idx = queue[head++];
            px[idx] = 0;
            int x = idx % w, y = idx / w;
            int[] nbrs = {
                    x > 0 ? idx - 1 : -1,
                    x + 1 < w ? idx + 1 : -1,
                    y > 0 ? idx - w : -1,
                    y + 1 < h ? idx + w : -1
            };
            for (int n : nbrs) {
                if (n >= 0 && !vis[n] && isWhiteOrClear(px[n])) {
                    vis[n] = true;
                    queue[tail++] = n;
                }
            }
        }
        Bitmap out = trimMargins(Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888));
        DARK_ADAPTED_CACHE.put(src, out);
        return out;
    }

    private static boolean hasOuterWhite(Bitmap bmp) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] pts = {
                bmp.getPixel(0, 0), bmp.getPixel(w / 2, 0), bmp.getPixel(w - 1, 0),
                bmp.getPixel(0, h / 2), bmp.getPixel(w - 1, h / 2),
                bmp.getPixel(0, h - 1), bmp.getPixel(w / 2, h - 1), bmp.getPixel(w - 1, h - 1)
        };
        int count = 0;
        for (int p : pts) {
            if (((p >>> 24) & 0xFF) >= 225 && isWhiteOrClear(p)) count++;
        }
        return count >= 2;
    }

    private static boolean isWhiteOrClear(int p) {
        int a = (p >>> 24) & 0xFF;
        if (a <= 28) return true;
        int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
        int minC = Math.min(r, Math.min(g, b));
        int maxC = Math.max(r, Math.max(g, b));
        return minC >= 224 && (maxC - minC) <= 24;
    }

    /** Shows initials cleanly edge-to-edge inside the logo pill when no image is loaded. */
    public static void showLogoFallback(FrameLayout box, GradientDrawable bg, ImageView img, TextView fallback,
                                        String text, int color, int radiusDp) {
        float density = box.getResources().getDisplayMetrics().density;
        box.setClipToOutline(true);
        box.setPadding(0, 0, 0, 0);
        bg.setCornerRadius(radiusDp * density);
        bg.setColor(color);
        bg.setStroke(0, 0);
        img.setImageDrawable(null);
        img.setVisibility(View.GONE);
        if (fallback != null) {
            fallback.setBackground(null);
            fallback.setText(text);
            fallback.setVisibility(View.VISIBLE);
        }
    }

    private static int colorDist(int a, int b) {
        int dr = Math.abs(((a >> 16) & 0xFF) - ((b >> 16) & 0xFF));
        int dg = Math.abs(((a >> 8) & 0xFF) - ((b >> 8) & 0xFF));
        int db = Math.abs((a & 0xFF) - (b & 0xFF));
        return Math.max(dr, Math.max(dg, db));
    }

    private static void deleteDir(File f) {
        if (f == null || !f.exists()) return;
        File[] children = f.listFiles();
        if (children != null) {
            for (File c : children) deleteDir(c);
        }
        f.delete();
    }

    private static Bitmap scaleBitmap(Bitmap src, int maxDim) {
        int w = src.getWidth(), h = src.getHeight();
        if (w <= maxDim && h <= maxDim) return src;
        float ratio = Math.min((float) maxDim / w, (float) maxDim / h);
        return Bitmap.createScaledBitmap(src, Math.max(1, Math.round(w * ratio)), Math.max(1, Math.round(h * ratio)), true);
    }

    public static String stripSuffix(String name) {
        return ChannelAliases.stripSuffix(name);
    }

    public static String normalize(String s) {
        return ChannelAliases.normalize(s);
    }

    private static List<String> parseCsvLine(String line) {
        List<String> out = new ArrayList<>(8);
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (c == ',' && !inQuotes) {
                out.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        out.add(sb.toString());
        return out;
    }
}
