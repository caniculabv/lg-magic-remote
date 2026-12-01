package dev.neon.lgremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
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
    private static final Map<String, String> DIRECT_FALLBACKS = new HashMap<>();

    static {
        DIRECT_FALLBACKS.put("balcanmusictv", "https://yt3.googleusercontent.com/y_gJ7eazr8ckHb_pHsLGsQXOAfByuvyE4zorJ_lP-UHZJ89C3zuRbmP25gBwXrWfqCXzbhoIJA=s240-c-k-c0x00ffffff-no-rj");
        DIRECT_FALLBACKS.put("balcanmusic", "https://yt3.googleusercontent.com/y_gJ7eazr8ckHb_pHsLGsQXOAfByuvyE4zorJ_lP-UHZJ89C3zuRbmP25gBwXrWfqCXzbhoIJA=s240-c-k-c0x00ffffff-no-rj");
        DIRECT_FALLBACKS.put("fishingandhunting", "https://static.cinemagia.ro/img/tv_station/the-fishing-and-hunting-channel.jpg");
        DIRECT_FALLBACKS.put("thefishinghuntingchannel", "https://static.cinemagia.ro/img/tv_station/the-fishing-and-hunting-channel.jpg");
        DIRECT_FALLBACKS.put("rtt", "https://yt3.googleusercontent.com/ytc/AIdro_kHiv1cDm4XYtgrHlQb2cq3Yx21W--Z5RcPR5EzqI7w_w=s240-c-k-c0x00ffffff-no-rj");
    }

    private final File cacheDir;
    private final File indexFile;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newFixedThreadPool(4);
    private final Object indexLock = new Object();
    private final LruCache<String, Bitmap> memCache = new LruCache<>(160);
    private final Map<String, List<Listener>> inFlight = new HashMap<>();
    private final Set<String> missingKeys = new HashSet<>();
    private final Map<String, String> xmltvIcons = new HashMap<>();
    private Map<String, String> memoryIndex;

    public ChannelLogoLoader(Context ctx) {
        this.cacheDir = new File(ctx.getFilesDir(), "ch_logos");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        this.indexFile = new File(ctx.getFilesDir(), "logo_index_v2.tsv");
    }

    public void registerXmltvIcons(Map<String, String> icons) {
        if (icons == null || icons.isEmpty()) return;
        synchronized (inFlight) {
            xmltvIcons.putAll(icons);
            missingKeys.clear();
        }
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
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Exception e) {
            return null;
        }
    }

    public Bitmap loadCachedExact(String channelName) {
        String key = normalize(stripSuffix(channelName));
        if (key.isEmpty()) return null;
        Bitmap mem = memCache.get(key);
        if (mem != null) return mem;
        File f = new File(cacheDir, key + ".png");
        if (!f.exists()) return null;
        try {
            Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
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
                    Bitmap bmp = null;
                    if (tvImgUrl != null && tvImgUrl.startsWith("http")) {
                        bmp = downloadBitmap(tvImgUrl);
                    }
                    if (bmp == null) {
                        for (String url : lookupUrls(channelName)) {
                            if (url == null || url.isEmpty()) continue;
                            Log.d(TAG, "Fetching logo for '" + channelName + "': " + url);
                            bmp = downloadBitmap(url);
                            if (bmp != null) break;
                        }
                    }
                    if (bmp != null) {
                        Bitmap scaled = scaleBitmap(bmp, 192);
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
    }

    private List<String> lookupUrls(String channelName) {
        List<String> urls = new ArrayList<>(4);
        List<String> candidates = ChannelAliases.candidateKeys(channelName);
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
                            score = 1;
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
        // Seed direct channelId prefixes too (e.g. "TVRSport.ro" -> "tvrsport")
        for (Map.Entry<String, String> e : idToUrl.entrySet()) {
            String chId = e.getKey();
            int dot = chId.indexOf('.');
            String base = dot > 0 ? chId.substring(0, dot) : chId;
            boolean isRo = chId.toLowerCase(Locale.US).endsWith(".ro");
            putRanked(result, resultRank, normalize(base), e.getValue(), isRo ? 10 : 2);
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
                        int rank = "RO".equals(country) ? 20
                                : ("HU".equals(country) ? 10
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
        return url.substring(0, idx) + "/wikipedia/commons/thumb/" + rest + "/330px-" + file + ".png";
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
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; LGMagicRemote)");
        return conn;
    }

    private static Bitmap downloadBitmap(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = openGet(urlStr, 6000);
            if (conn.getResponseCode() != 200) return null;
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) != -1 && out.size() < 2_097_152) {
                    out.write(buf, 0, n);
                }
                byte[] bytes = out.toByteArray();
                return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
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
