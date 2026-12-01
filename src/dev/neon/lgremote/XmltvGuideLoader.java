package dev.neon.lgremote;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Xml;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import org.xmlpull.v1.XmlPullParser;

/** Fetches, caches, and parses compressed XMLTV guides for 12-hour EPG schedules and channel icons. */
public final class XmltvGuideLoader {
    public interface Listener {
        void onXmltvUpdated(int channelsWithGuide);
    }

    private static final String TAG = "LGRemote";
    private static final String RO_EPG_URL = "https://epgshare01.online/epgshare01/epg_ripper_RO1.xml.gz";
    private static final String HU_EPG_URL = "https://epgshare01.online/epgshare01/epg_ripper_HU1.xml.gz";
    private static final long CACHE_TTL_MS = 2L * 3600_000L;
    private static final long PARSE_HORIZON_MS = 24L * 3600_000L;
    private static final long DISPLAY_WINDOW_MS = 12L * 3600_000L;

    private static final class XmltvEvent {
        final String title;
        final String desc;
        final long startMs;
        final long endMs;

        XmltvEvent(String title, String desc, long startMs, long endMs) {
            this.title = title;
            this.desc = desc;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    private final File roCacheFile;
    private final File huCacheFile;
    private final ChannelLogoLoader logoLoader;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();

    private volatile boolean loading = false;
    private volatile Map<String, String> roKeyToXmlId = Collections.emptyMap();
    private volatile Map<String, String> huKeyToXmlId = Collections.emptyMap();
    private volatile Map<String, List<XmltvEvent>> xmlIdToEvents = Collections.emptyMap();
    private volatile List<WebOsClient.EpgChannel> fallbackChannels = Collections.emptyList();

    public XmltvGuideLoader(Context ctx, ChannelLogoLoader logoLoader) {
        File dir = ctx.getFilesDir();
        this.roCacheFile = new File(dir, "xmltv_ro1.xml.gz");
        this.huCacheFile = new File(dir, "xmltv_hu1.xml.gz");
        this.logoLoader = logoLoader;
    }

    public void shutdown() {
        exec.shutdownNow();
    }

    public boolean hasGuideData() {
        return !xmlIdToEvents.isEmpty();
    }

    public boolean isLoading() {
        return loading;
    }

    public boolean isCacheStale() {
        if (!roCacheFile.exists() || roCacheFile.length() <= 1024) return true;
        return (System.currentTimeMillis() - roCacheFile.lastModified()) >= CACHE_TTL_MS;
    }

    public String getUpdatedLabel() {
        if (!roCacheFile.exists() || roCacheFile.length() <= 1024) return "";
        return formatLocalHhMm(roCacheFile.lastModified());
    }

    public List<WebOsClient.EpgChannel> getFallbackChannels() {
        return new ArrayList<>(fallbackChannels);
    }

    public void loadAsync(boolean forceRefresh, Listener listener) {
        if (loading && !forceRefresh) return;
        loading = true;
        exec.execute(() -> {
            try {
                Map<String, String> allIcons = new HashMap<>();
                Map<String, List<XmltvEvent>> allEvents = new HashMap<>();
                Map<String, List<String>> channelNames = new HashMap<>();

                ensureDownloaded(RO_EPG_URL, roCacheFile, forceRefresh);
                if (roCacheFile.exists()) {
                    parseGzipXmltv(roCacheFile, true, allIcons, channelNames, allEvents);
                }

                // Publish RO1 immediately so UI updates fast, then enrich with HU1 for minority channels
                publishParsed(allIcons, channelNames, allEvents, listener);

                ensureDownloaded(HU_EPG_URL, huCacheFile, forceRefresh);
                if (huCacheFile.exists()) {
                    parseGzipXmltv(huCacheFile, false, allIcons, channelNames, allEvents);
                    publishParsed(allIcons, channelNames, allEvents, listener);
                }
            } catch (Exception e) {
                Log.d(TAG, "XMLTV load error: " + e);
            } finally {
                loading = false;
            }
        });
    }

    private void publishParsed(Map<String, String> allIcons,
                               Map<String, List<String>> channelNames,
                               Map<String, List<XmltvEvent>> allEvents,
                               Listener listener) {
        Map<String, String> nextRoMap = new HashMap<>();
        Map<String, Integer> roRank = new HashMap<>();
        Map<String, String> nextHuMap = new HashMap<>();
        Map<String, Integer> huRank = new HashMap<>();

        for (Map.Entry<String, List<String>> e : channelNames.entrySet()) {
            String xmlId = e.getKey();
            List<XmltvEvent> evs = allEvents.get(xmlId);
            boolean hasEvents = evs != null && !evs.isEmpty();
            boolean isRo = xmlId.toLowerCase(Locale.US).endsWith(".ro");
            int baseRank = hasEvents ? 100 : 10;
            Map<String, String> targetMap = isRo ? nextRoMap : nextHuMap;
            Map<String, Integer> targetRank = isRo ? roRank : huRank;

            int dot = xmlId.lastIndexOf('.');
            String idPrefix = dot > 0 ? xmlId.substring(0, dot) : xmlId;
            putRankedId(targetMap, targetRank, ChannelAliases.normalize(idPrefix), xmlId, baseRank);
            putRankedId(targetMap, targetRank, ChannelAliases.normalize(ChannelAliases.stripSuffix(idPrefix)), xmlId, baseRank - 2);

            for (String dn : e.getValue()) {
                putRankedId(targetMap, targetRank, ChannelAliases.normalize(dn), xmlId, baseRank + 5);
                putRankedId(targetMap, targetRank, ChannelAliases.normalize(ChannelAliases.stripSuffix(dn)), xmlId, baseRank - 1);
            }
        }

        for (List<XmltvEvent> list : allEvents.values()) {
            Collections.sort(list, (a, b) -> Long.compare(a.startMs, b.startMs));
        }

        List<WebOsClient.EpgChannel> fb = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : channelNames.entrySet()) {
            String xmlId = e.getKey();
            if (!xmlId.toLowerCase(Locale.US).endsWith(".ro")) continue;
            List<XmltvEvent> evs = allEvents.get(xmlId);
            if (evs == null || evs.isEmpty() || e.getValue().isEmpty()) continue;
            String dn = e.getValue().get(0);
            boolean hd = dn.toUpperCase(Locale.US).contains("HD") || xmlId.toUpperCase(Locale.US).contains(".HD.");
            String icon = allIcons.get(ChannelAliases.normalize(dn));
            fb.add(new WebOsClient.EpgChannel(xmlId, "", dn, "Guide", hd, icon != null ? icon : ""));
        }
        Collections.sort(fb, (a, b) -> a.name.compareToIgnoreCase(b.name));
        List<WebOsClient.EpgChannel> numberedFb = new ArrayList<>(fb.size());
        for (int i = 0; i < fb.size(); i++) {
            WebOsClient.EpgChannel c = fb.get(i);
            numberedFb.add(new WebOsClient.EpgChannel(c.channelId, String.valueOf(i + 1), c.name, c.mode, c.isHd, c.imgUrl));
        }

        this.xmlIdToEvents = allEvents;
        this.roKeyToXmlId = nextRoMap;
        this.huKeyToXmlId = nextHuMap;
        this.fallbackChannels = numberedFb;
        if (logoLoader != null) {
            logoLoader.registerXmltvIcons(allIcons);
        }
        final int guideCount = allEvents.size();
        Log.d(TAG, "XMLTV ready: channels=" + channelNames.size() + " withShows=" + guideCount + " icons=" + allIcons.size());
        if (listener != null) {
            mainHandler.post(() -> listener.onXmltvUpdated(guideCount));
        }
    }

    public List<WebOsClient.EpgProgram> getNext12Hours(String channelName) {
        if (channelName == null || channelName.isEmpty() || xmlIdToEvents.isEmpty()) {
            return null;
        }
        Map<String, List<XmltvEvent>> eventsMap = this.xmlIdToEvents;
        List<String> candidates = ChannelAliases.candidateKeys(channelName);

        String xmlId = findInMap(candidates, this.roKeyToXmlId, eventsMap);
        if (xmlId == null) {
            xmlId = findInMap(candidates, this.huKeyToXmlId, eventsMap);
        }
        if (xmlId == null) return null;

        List<XmltvEvent> raw = eventsMap.get(xmlId);
        if (raw == null || raw.isEmpty()) return null;

        long now = System.currentTimeMillis();
        long cutoffEnd = now + DISPLAY_WINDOW_MS;
        List<WebOsClient.EpgProgram> out = new ArrayList<>();
        for (XmltvEvent ev : raw) {
            if (ev.endMs <= now - 60_000L) continue;
            if (ev.startMs > cutoffEnd) break;
            boolean live = now >= ev.startMs && now < ev.endMs;
            out.add(new WebOsClient.EpgProgram(
                    ev.title,
                    ev.desc,
                    formatLocalHhMm(ev.startMs),
                    formatLocalHhMm(ev.endMs),
                    ev.startMs,
                    ev.endMs,
                    live));
        }
        return out.isEmpty() ? null : out;
    }

    private static String findInMap(List<String> candidates, Map<String, String> keys,
                                    Map<String, List<XmltvEvent>> eventsMap) {
        String fallback = null;
        for (String c : candidates) {
            String hit = keys.get(c);
            if (hit != null) {
                List<XmltvEvent> list = eventsMap.get(hit);
                if (list != null && !list.isEmpty()) return hit;
                if (fallback == null) fallback = hit;
            }
        }
        return fallback;
    }

    private static void putRankedId(Map<String, String> map, Map<String, Integer> ranks,
                                    String key, String xmlId, int rank) {
        if (key == null || key.isEmpty()) return;
        Integer cur = ranks.get(key);
        if (cur == null || rank > cur) {
            ranks.put(key, rank);
            map.put(key, xmlId);
        }
    }

    private void ensureDownloaded(String urlStr, File dest, boolean force) {
        if (!force && dest.exists() && dest.length() > 1024
                && (System.currentTimeMillis() - dest.lastModified()) < CACHE_TTL_MS) {
            return;
        }
        HttpURLConnection conn = null;
        File tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; LGMagicRemote)");
            if (conn.getResponseCode() == 200) {
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                    }
                }
                if (tmp.length() > 1024) {
                    if (dest.exists()) dest.delete();
                    tmp.renameTo(dest);
                    Log.d(TAG, "Downloaded " + dest.getName() + " (" + dest.length() + " B)");
                } else if (tmp.exists()) {
                    tmp.delete();
                }
            }
        } catch (Exception e) {
            Log.d(TAG, "Download error " + urlStr + ": " + e);
            if (tmp.exists()) tmp.delete();
        } finally {
            if (tmp.exists()) tmp.delete();
            if (conn != null) conn.disconnect();
        }
    }

    private void parseGzipXmltv(File gzFile, boolean isPrimary,
                                Map<String, String> iconOut,
                                Map<String, List<String>> namesOut,
                                Map<String, List<XmltvEvent>> eventsOut) {
        long now = System.currentTimeMillis();
        long winStart = now - 5L * 60_000L;
        long winEnd = now + PARSE_HORIZON_MS;

        try (InputStream in = new GZIPInputStream(new BufferedInputStream(new FileInputStream(gzFile), 32768))) {
            XmlPullParser p = Xml.newPullParser();
            p.setInput(in, "UTF-8");

            String curChannelId = null;
            List<String> curDisplayNames = null;
            String curIcon = null;

            String progChannel = null;
            long progStart = -1L;
            long progEnd = -1L;
            String progTitle = null;
            String progDesc = null;

            int eventType = p.getEventType();
            while (eventType != XmlPullParser.END_DOCUMENT) {
                if (eventType == XmlPullParser.START_TAG) {
                    String tag = p.getName();
                    if ("channel".equals(tag)) {
                        curChannelId = p.getAttributeValue(null, "id");
                        curDisplayNames = new ArrayList<>(2);
                        curIcon = null;
                    } else if (curChannelId != null && "display-name".equals(tag)) {
                        String dn = p.nextText();
                        if (dn != null && !dn.trim().isEmpty()) {
                            curDisplayNames.add(dn.trim());
                        }
                    } else if (curChannelId != null && "icon".equals(tag)) {
                        if (curIcon == null) {
                            String src = p.getAttributeValue(null, "src");
                            if (src != null && src.startsWith("http")) curIcon = src.trim();
                        }
                    } else if ("programme".equals(tag)) {
                        progChannel = p.getAttributeValue(null, "channel");
                        progStart = parseXmltvTime(p.getAttributeValue(null, "start"));
                        progEnd = parseXmltvTime(p.getAttributeValue(null, "stop"));
                        progTitle = null;
                        progDesc = null;
                    } else if (progChannel != null && "title".equals(tag)) {
                        if (progTitle == null && progEnd > winStart && progStart > 0 && progStart <= winEnd) {
                            progTitle = p.nextText();
                        }
                    } else if (progChannel != null && "desc".equals(tag)) {
                        if (progDesc == null && progEnd > winStart && progStart > 0 && progStart <= winEnd) {
                            progDesc = p.nextText();
                        }
                    }
                } else if (eventType == XmlPullParser.END_TAG) {
                    String tag = p.getName();
                    if ("channel".equals(tag) && curChannelId != null) {
                        if (curDisplayNames != null && !curDisplayNames.isEmpty()) {
                            namesOut.put(curChannelId, curDisplayNames);
                            if (curIcon != null) {
                                int dot = curChannelId.lastIndexOf('.');
                                String idPrefix = dot > 0 ? curChannelId.substring(0, dot) : curChannelId;
                                putIconIfAllowed(iconOut, ChannelAliases.normalize(idPrefix), curIcon, isPrimary);
                                putIconIfAllowed(iconOut, ChannelAliases.normalize(ChannelAliases.stripSuffix(idPrefix)), curIcon, isPrimary);
                                for (String dn : curDisplayNames) {
                                    putIconIfAllowed(iconOut, ChannelAliases.normalize(dn), curIcon, isPrimary);
                                    putIconIfAllowed(iconOut, ChannelAliases.normalize(ChannelAliases.stripSuffix(dn)), curIcon, isPrimary);
                                }
                            }
                        }
                        curChannelId = null;
                        curDisplayNames = null;
                        curIcon = null;
                    } else if ("programme".equals(tag) && progChannel != null) {
                        if (progTitle != null && !progTitle.trim().isEmpty()
                                && progStart > 0 && progEnd > progStart
                                && progEnd > winStart && progStart <= winEnd) {
                            List<XmltvEvent> evs = eventsOut.get(progChannel);
                            if (evs == null) {
                                evs = new ArrayList<>();
                                eventsOut.put(progChannel, evs);
                            }
                            evs.add(new XmltvEvent(
                                    progTitle.trim().replace('\u00A0', ' '),
                                    progDesc != null ? progDesc.trim().replace('\u00A0', ' ') : "",
                                    progStart,
                                    progEnd));
                        }
                        progChannel = null;
                    }
                }
                eventType = p.next();
            }
        } catch (Exception e) {
            Log.d(TAG, "XMLTV parse error " + gzFile.getName() + ": " + e);
            if (gzFile.exists()) gzFile.delete();
        }
    }

    private static void putIconIfAllowed(Map<String, String> out, String key, String url, boolean overwrite) {
        if (key == null || key.isEmpty() || url == null || url.isEmpty()) return;
        if (overwrite || !out.containsKey(key)) {
            out.put(key, url);
        }
    }

    private static long parseXmltvTime(String s) {
        if (s == null || s.length() < 14) return -1L;
        try {
            int y = fastInt(s, 0, 4);
            int m = fastInt(s, 4, 6);
            int d = fastInt(s, 6, 8);
            int hh = fastInt(s, 8, 10);
            int mm = fastInt(s, 10, 12);
            int ss = fastInt(s, 12, 14);
            int offsetMin = 0;
            int sp = s.indexOf(' ');
            if (sp > 0 && sp + 5 < s.length()) {
                char sign = s.charAt(sp + 1);
                if (sign == '+' || sign == '-') {
                    int oh = fastInt(s, sp + 2, sp + 4);
                    int om = fastInt(s, sp + 4, sp + 6);
                    offsetMin = (oh * 60 + om) * (sign == '-' ? -1 : 1);
                }
            }
            Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            cal.set(y, m - 1, d, hh, mm, ss);
            cal.set(Calendar.MILLISECOND, 0);
            return cal.getTimeInMillis() - offsetMin * 60_000L;
        } catch (Exception e) {
            return -1L;
        }
    }

    private static int fastInt(String s, int start, int end) {
        int val = 0;
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') throw new NumberFormatException();
            val = val * 10 + (c - '0');
        }
        return val;
    }

    private static String formatLocalHhMm(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }
}
