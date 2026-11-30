package dev.neon.lgremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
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
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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

    private final File cacheDir;
    private final File indexFile;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private Map<String, String> memoryIndex;

    public ChannelLogoLoader(Context ctx) {
        this.cacheDir = new File(ctx.getFilesDir(), "ch_logos");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        this.indexFile = new File(ctx.getFilesDir(), "logo_index.tsv");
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
        File f = new File(cacheDir, key + ".png");
        if (!f.exists()) return null;
        try {
            return BitmapFactory.decodeFile(f.getAbsolutePath());
        } catch (Exception e) {
            return null;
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

        exec.execute(() -> {
            Bitmap again = loadCachedExact(channelName);
            if (again != null) {
                mainHandler.post(() -> listener.onLogoLoaded(key, again));
                return;
            }
            Bitmap bmp = null;
            if (tvImgUrl != null && tvImgUrl.startsWith("http")) {
                bmp = downloadBitmap(tvImgUrl);
            }
            if (bmp == null) {
                String url = lookupUrl(channelName);
                if (url != null && !url.isEmpty()) {
                    Log.d(TAG, "Fetching logo for '" + channelName + "': " + url);
                    bmp = downloadBitmap(url);
                }
            }
            if (bmp != null) {
                Bitmap scaled = scaleBitmap(bmp, 192);
                savePng(new File(cacheDir, key + ".png"), scaled);
                saveLastCopy(scaled);
                final Bitmap result = scaled;
                mainHandler.post(() -> listener.onLogoLoaded(key, result));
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

    private String lookupUrl(String channelName) {
        ensureIndexLoaded();
        if (memoryIndex == null || memoryIndex.isEmpty()) return null;

        String stripped = stripSuffix(channelName);
        String[] candidates = {
            normalize(channelName),
            normalize(stripped),
            normalize(stripped) + "tv",
            normalize(stripped.replace("tv", ""))
        };
        for (String c : candidates) {
            if (c.isEmpty()) continue;
            String u = memoryIndex.get(c);
            if (u != null) return u;
        }
        // Prefix fallback for minor regional variants (e.g., "tvr1" vs "tvr1ro")
        String base = normalize(stripped);
        if (base.length() >= 4) {
            for (Map.Entry<String, String> e : memoryIndex.entrySet()) {
                if (e.getKey().equals(base + "ro") || e.getKey().equals(base + "hd")) {
                    return e.getValue();
                }
            }
        }
        return null;
    }

    private void ensureIndexLoaded() {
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
                        int rank = "RO".equals(country) ? 20 : (("GB".equals(country) || "US".equals(country) || "FR".equals(country) || "DE".equals(country)) ? 5 : 3);
                        putRanked(result, resultRank, normalize(name), url, rank);
                        putRanked(result, resultRank, normalize(stripSuffix(name)), url, rank);
                        if (!alts.isEmpty()) {
                            for (String alt : alts.split(";")) {
                                putRanked(result, resultRank, normalize(alt), url, rank - 1);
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
        return url.substring(0, idx) + "/wikipedia/commons/thumb/" + rest + "/320px-" + file + ".png";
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
        if (name == null) return "";
        return name.replaceAll("(?i)\\s+(HD|UHD|4K|SD|RO|TV\\s+HD)$", "").trim();
    }

    public static String normalize(String s) {
        if (s == null) return "";
        String norm = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return norm.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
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
