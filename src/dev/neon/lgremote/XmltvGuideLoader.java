package dev.neon.lgremote;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Xml;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import org.xmlpull.v1.XmlPullParser;

/** Fetches, caches, and parses multi-country or custom XMLTV guides for 12-hour EPG schedules and channel icons. */
public final class XmltvGuideLoader {
    public interface Listener {
        void onXmltvUpdated(int channelsWithGuide);
    }

    public static final class CountrySpec {
        public final String code;
        public final String name;
        public final String iso2;

        public CountrySpec(String code, String name, String iso2) {
            this.code = code;
            this.name = name;
            this.iso2 = iso2;
        }
    }

    public static final String PREF_EPG_ENABLED = "epg_enabled";
    public static final String PREF_PRIMARY_COUNTRY = "epg_primary_country";
    public static final String PREF_SECONDARY_COUNTRY = "epg_secondary_country";
    public static final String PREF_CUSTOM_URL = "epg_custom_url";
    public static final String PREF_USE_CUSTOM_ONLY = "epg_use_custom_only";

    private static final String PREFS_NAME = "lg_remote_prefs";
    private static final String TAG = "LGRemote";
    private static final String BASE_URL = "https://epgshare01.online/epgshare01/epg_ripper_";
    private static final long CACHE_TTL_MS = 2L * 3600_000L;
    private static final long PARSE_LOOKBACK_MS = 2L * 3600_000L;
    private static final long PARSE_HORIZON_MS = 24L * 3600_000L;
    private static final long DISPLAY_WINDOW_MS = 12L * 3600_000L;

    private static final List<CountrySpec> COUNTRY_CATALOG;
    private static final Map<String, CountrySpec> BY_CODE = new HashMap<>();
    private static final Map<String, CountrySpec> BY_ISO2 = new HashMap<>();

    static {
        List<CountrySpec> list = new ArrayList<>();
        // Europe
        list.add(new CountrySpec("RO1", "Romania", "RO"));
        list.add(new CountrySpec("HU1", "Hungary", "HU"));
        list.add(new CountrySpec("DE1", "Germany", "DE"));
        list.add(new CountrySpec("AT1", "Austria", "AT"));
        list.add(new CountrySpec("CH1", "Switzerland", "CH"));
        list.add(new CountrySpec("UK1", "United Kingdom", "GB"));
        list.add(new CountrySpec("IE1", "Ireland", "IE"));
        list.add(new CountrySpec("FR1", "France", "FR"));
        list.add(new CountrySpec("ES1", "Spain", "ES"));
        list.add(new CountrySpec("IT1", "Italy", "IT"));
        list.add(new CountrySpec("NL1", "Netherlands", "NL"));
        list.add(new CountrySpec("BE1", "Belgium", "BE"));
        list.add(new CountrySpec("PT1", "Portugal", "PT"));
        list.add(new CountrySpec("PL1", "Poland", "PL"));
        list.add(new CountrySpec("CZ1", "Czechia", "CZ"));
        list.add(new CountrySpec("SK1", "Slovakia", "SK"));
        list.add(new CountrySpec("BG1", "Bulgaria", "BG"));
        list.add(new CountrySpec("GR1", "Greece", "GR"));
        list.add(new CountrySpec("HR1", "Croatia", "HR"));
        list.add(new CountrySpec("RS1", "Serbia", "RS"));
        list.add(new CountrySpec("SI1", "Slovenia", "SI"));
        list.add(new CountrySpec("UA1", "Ukraine", "UA"));
        list.add(new CountrySpec("SE1", "Sweden", "SE"));
        list.add(new CountrySpec("NO1", "Norway", "NO"));
        list.add(new CountrySpec("DK1", "Denmark", "DK"));
        list.add(new CountrySpec("FI1", "Finland", "FI"));
        list.add(new CountrySpec("TR1", "Turkey", "TR"));
        list.add(new CountrySpec("LT1", "Lithuania", "LT"));
        list.add(new CountrySpec("LV1", "Latvia", "LV"));
        list.add(new CountrySpec("EE1", "Estonia", "EE"));
        // Americas & APAC
        list.add(new CountrySpec("US1", "United States", "US"));
        list.add(new CountrySpec("CA1", "Canada", "CA"));
        list.add(new CountrySpec("MX1", "Mexico", "MX"));
        list.add(new CountrySpec("BR1", "Brazil", "BR"));
        list.add(new CountrySpec("AR1", "Argentina", "AR"));
        list.add(new CountrySpec("AU1", "Australia", "AU"));
        list.add(new CountrySpec("NZ1", "New Zealand", "NZ"));
        list.add(new CountrySpec("IN1", "India", "IN"));
        list.add(new CountrySpec("JP1", "Japan", "JP"));
        list.add(new CountrySpec("KR1", "South Korea", "KR"));
        list.add(new CountrySpec("ZA1", "South Africa", "ZA"));
        COUNTRY_CATALOG = Collections.unmodifiableList(list);
        for (CountrySpec c : list) {
            BY_CODE.put(c.code, c);
            BY_ISO2.put(c.iso2, c);
        }
    }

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

    private final Context appCtx;
    private final SharedPreferences prefs;
    private final File filesDir;
    private final ChannelLogoLoader logoLoader;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private volatile boolean loading = false;
    private volatile Map<String, String> primaryKeyToXmlId = Collections.emptyMap();
    private volatile Map<String, String> secondaryKeyToXmlId = Collections.emptyMap();
    private volatile Map<String, List<XmltvEvent>> xmlIdToEvents = Collections.emptyMap();
    private volatile List<WebOsClient.EpgChannel> fallbackChannels = Collections.emptyList();
    private volatile long lastUpdatedMs = 0L;
    private final AtomicInteger syncGeneration = new AtomicInteger(0);

    public XmltvGuideLoader(Context ctx, ChannelLogoLoader logoLoader) {
        this.appCtx = ctx.getApplicationContext();
        this.prefs = this.appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.filesDir = this.appCtx.getFilesDir();
        this.logoLoader = logoLoader;
        ensureMigratedDefaults();
        syncLogoCountries();
    }

    public static List<CountrySpec> getCountryCatalog() {
        return COUNTRY_CATALOG;
    }

    public static CountrySpec findCountryByCode(String code) {
        if (code == null || code.isEmpty()) return null;
        return BY_CODE.get(code.toUpperCase(Locale.US));
    }

    public static String autoDetectCountryCode() {
        String iso = Locale.getDefault().getCountry();
        if (iso != null) {
            CountrySpec spec = BY_ISO2.get(iso.toUpperCase(Locale.US));
            if (spec != null) return spec.code;
        }
        return "RO1";
    }

    private void ensureMigratedDefaults() {
        if (prefs.contains(PREF_PRIMARY_COUNTRY)) return;
        String detected = autoDetectCountryCode();
        boolean hasLegacyHu = new File(filesDir, "xmltv_hu1.xml.gz").exists()
                || new File(filesDir, "epg_ripper_HU1.xml.gz").exists();
        String primary;
        String secondary;
        if ("RO1".equals(detected) || hasLegacyHu) {
            primary = "RO1";
            secondary = "HU1";
        } else {
            primary = detected;
            secondary = "";
        }
        prefs.edit()
                .putBoolean(PREF_EPG_ENABLED, prefs.getBoolean(PREF_EPG_ENABLED, true))
                .putString(PREF_PRIMARY_COUNTRY, primary)
                .putString(PREF_SECONDARY_COUNTRY, secondary)
                .putString(PREF_CUSTOM_URL, prefs.getString(PREF_CUSTOM_URL, ""))
                .putBoolean(PREF_USE_CUSTOM_ONLY, prefs.getBoolean(PREF_USE_CUSTOM_ONLY, false))
                .apply();
    }

    public boolean isEnabled() {
        return prefs.getBoolean(PREF_EPG_ENABLED, true);
    }

    public String getPrimaryCountry() {
        return prefs.getString(PREF_PRIMARY_COUNTRY, autoDetectCountryCode());
    }

    public String getSecondaryCountry() {
        return prefs.getString(PREF_SECONDARY_COUNTRY, "");
    }

    public String getCustomUrl() {
        return prefs.getString(PREF_CUSTOM_URL, "").trim();
    }

    public boolean isUseCustomOnly() {
        return prefs.getBoolean(PREF_USE_CUSTOM_ONLY, false);
    }

    public String getRegionSummary() {
        if (!isEnabled()) return "Disabled";
        String custom = getCustomUrl();
        if (isUseCustomOnly() && !custom.isEmpty()) return "Custom XMLTV";
        CountrySpec p = findCountryByCode(getPrimaryCountry());
        CountrySpec s = findCountryByCode(getSecondaryCountry());
        String pName = p != null ? p.name : getPrimaryCountry();
        if (s != null && !s.code.equals(getPrimaryCountry())) {
            return pName + " + " + s.name + (!custom.isEmpty() ? " + Custom" : "");
        }
        return pName + (!custom.isEmpty() ? " + Custom" : "");
    }

    public String getRegionBadge() {
        if (!isEnabled()) return "OFF";
        String custom = getCustomUrl();
        if (isUseCustomOnly() && !custom.isEmpty()) return "CUSTOM";
        CountrySpec p = findCountryByCode(getPrimaryCountry());
        CountrySpec s = findCountryByCode(getSecondaryCountry());
        String pTag = p != null ? p.iso2 : getPrimaryCountry();
        if (s != null && !s.code.equals(getPrimaryCountry())) {
            return pTag + "+" + s.iso2;
        }
        return pTag;
    }

    public void applyConfig(boolean enabled, String primaryCode, String secondaryCode,
                            String customUrl, boolean useCustomOnly) {
        String p = (primaryCode == null || primaryCode.isEmpty()) ? autoDetectCountryCode() : primaryCode.toUpperCase(Locale.US);
        String s = secondaryCode == null ? "" : secondaryCode.toUpperCase(Locale.US);
        if (s.equals(p)) s = "";
        String cUrl = customUrl == null ? "" : customUrl.trim();

        prefs.edit()
                .putBoolean(PREF_EPG_ENABLED, enabled)
                .putString(PREF_PRIMARY_COUNTRY, p)
                .putString(PREF_SECONDARY_COUNTRY, s)
                .putString(PREF_CUSTOM_URL, cUrl)
                .putBoolean(PREF_USE_CUSTOM_ONLY, useCustomOnly)
                .apply();

        syncGeneration.incrementAndGet();
        syncLogoCountries();
        cleanupObsoleteCacheFiles();

        xmlIdToEvents = Collections.emptyMap();
        primaryKeyToXmlId = Collections.emptyMap();
        secondaryKeyToXmlId = Collections.emptyMap();
        fallbackChannels = Collections.emptyList();
        lastUpdatedMs = 0L;
        if (logoLoader != null) {
            logoLoader.clearXmltvIcons();
        }

        if (!enabled) {
            notifyListeners(0);
        } else {
            notifyListeners(0);
            loadAsync(true, null);
        }
    }

    private void syncLogoCountries() {
        if (logoLoader == null) return;
        CountrySpec p = findCountryByCode(getPrimaryCountry());
        CountrySpec s = findCountryByCode(getSecondaryCountry());
        logoLoader.setPreferredCountries(p != null ? p.iso2 : "", s != null ? s.iso2 : "");
    }

    private File cacheFileForCode(String code) {
        return new File(filesDir, "xmltv_" + code.toLowerCase(Locale.US) + ".xml.gz");
    }

    private File customCacheFile() {
        return new File(filesDir, "xmltv_custom.xml");
    }

    private Set<String> activeCacheFileNames() {
        Set<String> keep = new HashSet<>();
        String custom = getCustomUrl();
        boolean customOnly = isUseCustomOnly() && !custom.isEmpty();
        if (!customOnly) {
            String p = getPrimaryCountry();
            if (!p.isEmpty()) keep.add(cacheFileForCode(p).getName());
            String s = getSecondaryCountry();
            if (!s.isEmpty() && !s.equals(p)) keep.add(cacheFileForCode(s).getName());
        }
        if (!custom.isEmpty()) {
            keep.add(customCacheFile().getName());
        }
        return keep;
    }

    private void cleanupObsoleteCacheFiles() {
        Set<String> keep = activeCacheFileNames();
        File[] files = filesDir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String n = f.getName();
            if ((n.startsWith("xmltv_") || n.startsWith("epg_ripper_"))
                    && (n.endsWith(".xml.gz") || n.endsWith(".xml") || n.endsWith(".tmp"))
                    && !keep.contains(n)) {
                f.delete();
            }
        }
    }

    public void addListener(Listener listener) {
        if (listener != null) listeners.addIfAbsent(listener);
    }

    public void removeListener(Listener listener) {
        if (listener != null) listeners.remove(listener);
    }

    public void shutdown() {
        listeners.clear();
        exec.shutdownNow();
    }

    public boolean hasGuideData() {
        return isEnabled() && !xmlIdToEvents.isEmpty();
    }

    public boolean isLoading() {
        return loading;
    }

    public boolean isCacheStale() {
        if (!isEnabled()) return false;
        File primary = getPrimaryActiveFile();
        if (primary == null || !primary.exists() || primary.length() <= 512) return true;
        return (System.currentTimeMillis() - primary.lastModified()) >= CACHE_TTL_MS;
    }

    public String getUpdatedLabel() {
        if (!isEnabled()) return "";
        long ts = lastUpdatedMs;
        if (ts <= 0L) {
            File primary = getPrimaryActiveFile();
            if (primary != null && primary.exists() && primary.length() > 512) {
                ts = primary.lastModified();
            }
        }
        return ts > 0L ? formatLocalHhMm(ts) : "";
    }

    private File getPrimaryActiveFile() {
        String custom = getCustomUrl();
        if (isUseCustomOnly() && !custom.isEmpty()) return customCacheFile();
        String p = getPrimaryCountry();
        if (!p.isEmpty()) return cacheFileForCode(p);
        return !custom.isEmpty() ? customCacheFile() : null;
    }

    public List<WebOsClient.EpgChannel> getFallbackChannels() {
        return new ArrayList<>(fallbackChannels);
    }

    public void loadAsync(boolean forceRefresh, Listener listener) {
        if (listener != null) listeners.addIfAbsent(listener);
        if (!isEnabled()) {
            notifyListeners(0);
            return;
        }
        if (loading && !forceRefresh) return;
        final int gen = forceRefresh ? syncGeneration.incrementAndGet() : syncGeneration.get();
        if (forceRefresh && logoLoader != null) {
            logoLoader.clearMemoryCache();
        }
        loading = true;
        exec.execute(() -> {
            try {
                if (syncGeneration.get() != gen) return;
                final String pCode = getPrimaryCountry();
                final String sCode = getSecondaryCountry();
                final String customUrl = getCustomUrl();
                final boolean customOnly = isUseCustomOnly() && !customUrl.isEmpty();

                CountrySpec pSpec = findCountryByCode(pCode);
                CountrySpec sSpec = findCountryByCode(sCode);
                String pIso = pSpec != null ? pSpec.iso2.toLowerCase(Locale.US) : "";

                List<FeedSource> feeds = new ArrayList<>();
                if (!customOnly) {
                    if (!pCode.isEmpty()) {
                        feeds.add(new FeedSource(BASE_URL + pCode + ".xml.gz", cacheFileForCode(pCode), pIso, true));
                    }
                    if (!sCode.isEmpty() && !sCode.equals(pCode)) {
                        String sIso = sSpec != null ? sSpec.iso2.toLowerCase(Locale.US) : "";
                        feeds.add(new FeedSource(BASE_URL + sCode + ".xml.gz", cacheFileForCode(sCode), sIso, false));
                    }
                }
                if (!customUrl.isEmpty()) {
                    feeds.add(new FeedSource(customUrl, customCacheFile(), "", customOnly));
                }

                // Warm from disk immediately if available
                boolean warmFromDisk = !forceRefresh && !hasGuideData();
                if (warmFromDisk) {
                    Map<String, String> diskIcons = new HashMap<>();
                    Map<String, List<XmltvEvent>> diskEvents = new HashMap<>();
                    Map<String, List<String>> diskNames = new HashMap<>();
                    Map<String, Boolean> diskPrimary = new HashMap<>();
                    boolean anyDisk = false;
                    boolean allFresh = !feeds.isEmpty();
                    for (FeedSource f : feeds) {
                        if (f.cacheFile.exists() && f.cacheFile.length() > 512) {
                            parseXmltvStream(f.cacheFile, f.isPrimary, diskIcons, diskNames, diskEvents, diskPrimary);
                            anyDisk = true;
                            if ((System.currentTimeMillis() - f.cacheFile.lastModified()) >= CACHE_TTL_MS) {
                                allFresh = false;
                            }
                        } else {
                            allFresh = false;
                        }
                    }
                    if (anyDisk && !diskEvents.isEmpty() && syncGeneration.get() == gen) {
                        publishParsed(diskIcons, diskNames, diskEvents, diskPrimary, pIso, gen);
                    }
                    if (allFresh) return;
                }

                Map<String, String> allIcons = new HashMap<>();
                Map<String, List<XmltvEvent>> allEvents = new HashMap<>();
                Map<String, List<String>> channelNames = new HashMap<>();
                Map<String, Boolean> channelIsPrimary = new HashMap<>();

                for (FeedSource f : feeds) {
                    if (syncGeneration.get() != gen) return;
                    ensureDownloaded(f.url, f.cacheFile, forceRefresh);
                    if (syncGeneration.get() != gen) return;
                    if (f.cacheFile.exists() && f.cacheFile.length() > 512) {
                        parseXmltvStream(f.cacheFile, f.isPrimary, allIcons, channelNames, allEvents, channelIsPrimary);
                        if (syncGeneration.get() != gen) return;
                        if (f.isPrimary) {
                            // Publish primary immediately so UI refreshes fast
                            publishParsed(allIcons, channelNames, allEvents, channelIsPrimary, pIso, gen);
                        }
                    }
                }
                if (syncGeneration.get() == gen) {
                    publishParsed(allIcons, channelNames, allEvents, channelIsPrimary, pIso, gen);
                }
            } catch (Exception e) {
                Log.d(TAG, "XMLTV load error: " + e);
            } finally {
                loading = false;
            }
        });
    }

    private static final class FeedSource {
        final String url;
        final File cacheFile;
        final String iso2;
        final boolean isPrimary;

        FeedSource(String url, File cacheFile, String iso2, boolean isPrimary) {
            this.url = url;
            this.cacheFile = cacheFile;
            this.iso2 = iso2;
            this.isPrimary = isPrimary;
        }
    }

    private void publishParsed(Map<String, String> allIcons,
                               Map<String, List<String>> channelNames,
                               Map<String, List<XmltvEvent>> allEvents,
                               Map<String, Boolean> channelIsPrimary,
                               String primaryIsoLower,
                               int gen) {
        if (syncGeneration.get() != gen) return;
        Map<String, String> nextPrimaryMap = new HashMap<>();
        Map<String, Integer> primaryRank = new HashMap<>();
        Map<String, String> nextSecondaryMap = new HashMap<>();
        Map<String, Integer> secondaryRank = new HashMap<>();

        for (Map.Entry<String, List<String>> e : channelNames.entrySet()) {
            String xmlId = e.getKey();
            List<XmltvEvent> evs = allEvents.get(xmlId);
            boolean hasEvents = evs != null && !evs.isEmpty();
            boolean isPri = Boolean.TRUE.equals(channelIsPrimary.get(xmlId))
                    || (!primaryIsoLower.isEmpty() && xmlId.toLowerCase(Locale.US).endsWith("." + primaryIsoLower));
            int baseRank = hasEvents ? 100 : 10;
            Map<String, String> targetMap = isPri ? nextPrimaryMap : nextSecondaryMap;
            Map<String, Integer> targetRank = isPri ? primaryRank : secondaryRank;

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
            if (!Boolean.TRUE.equals(channelIsPrimary.get(xmlId))) continue;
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

        if (syncGeneration.get() != gen) return;
        this.xmlIdToEvents = allEvents;
        this.primaryKeyToXmlId = nextPrimaryMap;
        this.secondaryKeyToXmlId = nextSecondaryMap;
        this.fallbackChannels = numberedFb;
        this.lastUpdatedMs = System.currentTimeMillis();
        if (logoLoader != null) {
            logoLoader.registerXmltvIcons(allIcons);
        }
        final int guideCount = allEvents.size();
        Log.d(TAG, "XMLTV ready (" + getRegionBadge() + "): channels=" + channelNames.size()
                + " withShows=" + guideCount + " icons=" + allIcons.size());
        notifyListeners(guideCount);
    }

    private void notifyListeners(final int guideCount) {
        if (listeners.isEmpty()) return;
        mainHandler.post(() -> {
            for (Listener l : listeners) {
                l.onXmltvUpdated(guideCount);
            }
        });
    }

    public WebOsClient.EpgProgram getCurrentProgram(String channelName) {
        if (!isEnabled()) return null;
        List<WebOsClient.EpgProgram> progs = getNext12Hours(channelName);
        if (progs == null || progs.isEmpty()) return null;
        long now = System.currentTimeMillis();
        for (WebOsClient.EpgProgram p : progs) {
            if (p.startMs > 0L && p.endMs > p.startMs && now >= p.startMs && now < p.endMs) {
                return p;
            }
            if (p.isLive) return p;
        }
        return null;
    }

    public List<WebOsClient.EpgProgram> getNext12Hours(String channelName) {
        if (!isEnabled() || channelName == null || channelName.isEmpty() || xmlIdToEvents.isEmpty()) {
            return null;
        }
        Map<String, List<XmltvEvent>> eventsMap = this.xmlIdToEvents;
        List<String> candidates = ChannelAliases.candidateKeys(channelName);

        String xmlId = findInMap(candidates, this.primaryKeyToXmlId, eventsMap);
        if (xmlId == null) {
            xmlId = findInMap(candidates, this.secondaryKeyToXmlId, eventsMap);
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

    private HttpURLConnection openWithRedirects(String urlStr) throws Exception {
        String cur = urlStr;
        for (int hops = 0; hops < 5; hops++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(cur).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(20000);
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

    private void ensureDownloaded(String urlStr, File dest, boolean force) {
        if (!force && dest.exists() && dest.length() > 512
                && (System.currentTimeMillis() - dest.lastModified()) < CACHE_TTL_MS) {
            return;
        }
        HttpURLConnection conn = null;
        File tmp = new File(dest.getParentFile(), dest.getName() + ".tmp");
        try {
            conn = openWithRedirects(urlStr);
            if (conn != null && conn.getResponseCode() == 200) {
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                    }
                }
                if (tmp.length() > 512) {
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

    /** Auto-detects GZIP magic (0x1F 0x8B) via PushbackInputStream so both .xml and .xml.gz work seamlessly. */
    private InputStream openXmltvAutoStream(File file) throws Exception {
        PushbackInputStream pb = new PushbackInputStream(new BufferedInputStream(new FileInputStream(file), 32768), 2);
        byte[] sig = new byte[2];
        int read = pb.read(sig, 0, 2);
        if (read > 0) pb.unread(sig, 0, read);
        if (read == 2 && (sig[0] & 0xFF) == 0x1F && (sig[1] & 0xFF) == 0x8B) {
            return new GZIPInputStream(pb, 32768);
        }
        return pb;
    }

    private void parseXmltvStream(File file, boolean isPrimary,
                                  Map<String, String> iconOut,
                                  Map<String, List<String>> namesOut,
                                  Map<String, List<XmltvEvent>> eventsOut,
                                  Map<String, Boolean> isPrimaryOut) {
        long now = System.currentTimeMillis();
        long winStart = now - PARSE_LOOKBACK_MS;
        long winEnd = now + PARSE_HORIZON_MS;

        try (InputStream in = openXmltvAutoStream(file)) {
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
                            if (src != null) {
                                String t = src.trim();
                                if (t.startsWith("http://") || t.startsWith("https://")) {
                                    curIcon = t;
                                }
                            }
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
                            List<String> existing = namesOut.get(curChannelId);
                            if (existing == null || isPrimary) {
                                namesOut.put(curChannelId, curDisplayNames);
                            }
                            if (isPrimary || !isPrimaryOut.containsKey(curChannelId)) {
                                isPrimaryOut.put(curChannelId, isPrimary);
                            }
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
            Log.d(TAG, "XMLTV parse error " + file.getName() + ": " + e);
            if (file.exists()) file.delete();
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
            String rest = s.substring(14).trim();
            if (!rest.isEmpty()) {
                char first = rest.charAt(0);
                if (first == 'Z' || first == 'z') {
                    offsetMin = 0;
                } else if ((first == '+' || first == '-') && rest.length() >= 5) {
                    int oh = fastInt(rest, 1, 3);
                    int om = fastInt(rest, 3, 5);
                    offsetMin = (oh * 60 + om) * (first == '-' ? -1 : 1);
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
        Calendar c = Calendar.getInstance(TimeZone.getDefault());
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }
}
