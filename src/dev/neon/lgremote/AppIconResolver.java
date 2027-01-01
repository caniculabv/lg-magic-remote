package dev.neon.lgremote;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * 3-Tier Universal App Icon Engine:
 * Tier 1: 150 bundled high-res WebP icons (instant, zero network).
 * Tier 2: Live TV largeIcon composited 1:1 over iconColor/bgColor with disk cache.
 * Tier 3: Procedural monogram tile fallback (never blank or broken).
 */
public final class AppIconResolver {
    public interface IconCallback {
        void onIconReady(String appId, Bitmap bmp, boolean fromBundled);
    }

    private static final int CANVAS_SIZE = 256;
    private static final int MAX_MEM_KB = 8 * 1024;
    private static final int DEFAULT_DARK_SLATE = 0xFF1E2532;

    private static final int[] MONOGRAM_PALETTE = {
            0xFF2563EB, 0xFF0284C7, 0xFF0D9488, 0xFF7C3AED,
            0xFFDB2777, 0xFFEA580C, 0xFF4F46E5, 0xFF059669
    };

    private static final Map<String, Integer> TITLE_MAP = new HashMap<>(256);

    static {
        TITLE_MAP.put("abciview", R.drawable.ic_app_abc_iview);
        TITLE_MAP.put("acorntv", R.drawable.ic_app_acorn_tv);
        TITLE_MAP.put("airplay", R.drawable.ic_app_airplay);
        TITLE_MAP.put("amazonluna", R.drawable.ic_app_amazon_luna);
        TITLE_MAP.put("amazonmusic", R.drawable.ic_app_amazon_music);
        TITLE_MAP.put("amcplus", R.drawable.ic_app_amc_plus);
        TITLE_MAP.put("amc", R.drawable.ic_app_amc_plus);
        TITLE_MAP.put("antenaplay", R.drawable.ic_app_antenaplay);
        TITLE_MAP.put("applemusic", R.drawable.ic_app_apple_music);
        TITLE_MAP.put("appletv", R.drawable.ic_app_apple_tv);
        TITLE_MAP.put("ardmediathek", R.drawable.ic_app_ard_mediathek);
        TITLE_MAP.put("arte", R.drawable.ic_app_arte);
        TITLE_MAP.put("atresplayer", R.drawable.ic_app_atresplayer);
        TITLE_MAP.put("bbciplayer", R.drawable.ic_app_bbc_iplayer);
        TITLE_MAP.put("bbcsounds", R.drawable.ic_app_bbc_sounds);
        TITLE_MAP.put("binge", R.drawable.ic_app_binge);
        TITLE_MAP.put("bluetv", R.drawable.ic_app_blue_tv);
        TITLE_MAP.put("boosteroid", R.drawable.ic_app_boosteroid);
        TITLE_MAP.put("britbox", R.drawable.ic_app_britbox);
        TITLE_MAP.put("browser", R.drawable.ic_app_browser);
        TITLE_MAP.put("webbrowser", R.drawable.ic_app_browser);
        TITLE_MAP.put("canalplus", R.drawable.ic_app_canal_plus);
        TITLE_MAP.put("canal", R.drawable.ic_app_canal_plus);
        TITLE_MAP.put("cbcgem", R.drawable.ic_app_cbc_gem);
        TITLE_MAP.put("channel4", R.drawable.ic_app_channel_4);
        TITLE_MAP.put("chili", R.drawable.ic_app_chili);
        TITLE_MAP.put("clarovideo", R.drawable.ic_app_claro_video);
        TITLE_MAP.put("crave", R.drawable.ic_app_crave);
        TITLE_MAP.put("crunchyroll", R.drawable.ic_app_crunchyroll);
        TITLE_MAP.put("curiositystream", R.drawable.ic_app_curiosity_stream);
        TITLE_MAP.put("dazn", R.drawable.ic_app_dazn);
        TITLE_MAP.put("deezer", R.drawable.ic_app_deezer);
        TITLE_MAP.put("digionline", R.drawable.ic_app_digi_online);
        TITLE_MAP.put("directv", R.drawable.ic_app_directv);
        TITLE_MAP.put("discoveryplus", R.drawable.ic_app_discovery_plus);
        TITLE_MAP.put("discovery", R.drawable.ic_app_discovery_plus);
        TITLE_MAP.put("disneyplus", R.drawable.ic_app_disney_plus);
        TITLE_MAP.put("disney", R.drawable.ic_app_disney_plus);
        TITLE_MAP.put("drtv", R.drawable.ic_app_dr_tv);
        TITLE_MAP.put("emby", R.drawable.ic_app_emby);
        TITLE_MAP.put("espn", R.drawable.ic_app_espn);
        TITLE_MAP.put("eurosport", R.drawable.ic_app_eurosport);
        TITLE_MAP.put("f1tv", R.drawable.ic_app_f1_tv);
        TITLE_MAP.put("filmboxplus", R.drawable.ic_app_filmbox_plus);
        TITLE_MAP.put("filmbox", R.drawable.ic_app_filmbox_plus);
        TITLE_MAP.put("filmin", R.drawable.ic_app_filmin);
        TITLE_MAP.put("focussat", R.drawable.ic_app_focus_sat);
        TITLE_MAP.put("francetv", R.drawable.ic_app_france_tv);
        TITLE_MAP.put("fubo", R.drawable.ic_app_fubo);
        TITLE_MAP.put("fubotv", R.drawable.ic_app_fubo);
        TITLE_MAP.put("geforcenow", R.drawable.ic_app_geforce_now);
        TITLE_MAP.put("nvidiageforcenow", R.drawable.ic_app_geforce_now);
        TITLE_MAP.put("globoplay", R.drawable.ic_app_globoplay);
        TITLE_MAP.put("googlephotos", R.drawable.ic_app_google_photos);
        TITLE_MAP.put("hbo", R.drawable.ic_app_hbo);
        TITLE_MAP.put("max", R.drawable.ic_app_hbo);
        TITLE_MAP.put("homeassistant", R.drawable.ic_app_home_assistant);
        TITLE_MAP.put("hulu", R.drawable.ic_app_hulu);
        TITLE_MAP.put("iptvsmarters", R.drawable.ic_app_iptv_smarters);
        TITLE_MAP.put("iqiyi", R.drawable.ic_app_iqiyi);
        TITLE_MAP.put("itvx", R.drawable.ic_app_itvx);
        TITLE_MAP.put("ivysilani", R.drawable.ic_app_ivysilani);
        TITLE_MAP.put("jellyfin", R.drawable.ic_app_jellyfin);
        TITLE_MAP.put("jiohotstar", R.drawable.ic_app_jiohotstar);
        TITLE_MAP.put("joyn", R.drawable.ic_app_joyn);
        TITLE_MAP.put("kanopy", R.drawable.ic_app_kanopy);
        TITLE_MAP.put("kodi", R.drawable.ic_app_kodi);
        TITLE_MAP.put("lgchannels", R.drawable.ic_app_lg_channels);
        TITLE_MAP.put("m6plus", R.drawable.ic_app_m6_plus);
        TITLE_MAP.put("m6", R.drawable.ic_app_m6_plus);
        TITLE_MAP.put("magentatv", R.drawable.ic_app_magenta_tv);
        TITLE_MAP.put("magiotv", R.drawable.ic_app_magio_tv);
        TITLE_MAP.put("mediastationx", R.drawable.ic_app_media_station_x);
        TITLE_MAP.put("mediasetinfinity", R.drawable.ic_app_mediaset_infinity);
        TITLE_MAP.put("megogo", R.drawable.ic_app_megogo);
        TITLE_MAP.put("mgmplus", R.drawable.ic_app_mgm_plus);
        TITLE_MAP.put("mgm", R.drawable.ic_app_mgm_plus);
        TITLE_MAP.put("mitele", R.drawable.ic_app_mitele);
        TITLE_MAP.put("mlb", R.drawable.ic_app_mlb);
        TITLE_MAP.put("molotov", R.drawable.ic_app_molotov);
        TITLE_MAP.put("moonlight", R.drawable.ic_app_moonlight);
        TITLE_MAP.put("movistarplus", R.drawable.ic_app_movistar_plus);
        TITLE_MAP.put("mubi", R.drawable.ic_app_mubi);
        TITLE_MAP.put("my5", R.drawable.ic_app_my5);
        TITLE_MAP.put("nba", R.drawable.ic_app_nba);
        TITLE_MAP.put("nebula", R.drawable.ic_app_nebula);
        TITLE_MAP.put("netflix", R.drawable.ic_app_netflix);
        TITLE_MAP.put("nfl", R.drawable.ic_app_nfl);
        TITLE_MAP.put("nlziet", R.drawable.ic_app_nlziet);
        TITLE_MAP.put("nowtv", R.drawable.ic_app_now_tv);
        TITLE_MAP.put("now", R.drawable.ic_app_now_tv);
        TITLE_MAP.put("npostart", R.drawable.ic_app_npo_start);
        TITLE_MAP.put("nrktv", R.drawable.ic_app_nrk_tv);
        TITLE_MAP.put("optosic", R.drawable.ic_app_opto_sic);
        TITLE_MAP.put("orangetvgo", R.drawable.ic_app_orange_tv_go);
        TITLE_MAP.put("orfon", R.drawable.ic_app_orf_on);
        TITLE_MAP.put("paramountplus", R.drawable.ic_app_paramount_plus);
        TITLE_MAP.put("paramount", R.drawable.ic_app_paramount_plus);
        TITLE_MAP.put("peacock", R.drawable.ic_app_peacock);
        TITLE_MAP.put("philo", R.drawable.ic_app_philo);
        TITLE_MAP.put("playerpl", R.drawable.ic_app_player_pl);
        TITLE_MAP.put("player", R.drawable.ic_app_player_pl);
        TITLE_MAP.put("plex", R.drawable.ic_app_plex);
        TITLE_MAP.put("plutotv", R.drawable.ic_app_pluto_tv);
        TITLE_MAP.put("polsatboxgo", R.drawable.ic_app_polsat_box_go);
        TITLE_MAP.put("primaplus", R.drawable.ic_app_prima_plus);
        TITLE_MAP.put("prima", R.drawable.ic_app_prima_plus);
        TITLE_MAP.put("primaplay", R.drawable.ic_app_primaplay);
        TITLE_MAP.put("primevideo", R.drawable.ic_app_prime_video);
        TITLE_MAP.put("radiogarden", R.drawable.ic_app_radio_garden);
        TITLE_MAP.put("raiplay", R.drawable.ic_app_raiplay);
        TITLE_MAP.put("rakutentv", R.drawable.ic_app_rakuten_tv);
        TITLE_MAP.put("redbulltv", R.drawable.ic_app_red_bull_tv);
        TITLE_MAP.put("rokuchannel", R.drawable.ic_app_roku_channel);
        TITLE_MAP.put("therokuchannel", R.drawable.ic_app_roku_channel);
        TITLE_MAP.put("rteplayer", R.drawable.ic_app_rte_player);
        TITLE_MAP.put("rtlplus", R.drawable.ic_app_rtl_plus);
        TITLE_MAP.put("rtl", R.drawable.ic_app_rtl_plus);
        TITLE_MAP.put("rtveplay", R.drawable.ic_app_rtve_play);
        TITLE_MAP.put("sbsondemand", R.drawable.ic_app_sbs_on_demand);
        TITLE_MAP.put("servustvon", R.drawable.ic_app_servustv_on);
        TITLE_MAP.put("skygo", R.drawable.ic_app_sky_go);
        TITLE_MAP.put("skyshowtime", R.drawable.ic_app_skyshowtime);
        TITLE_MAP.put("slingtv", R.drawable.ic_app_sling_tv);
        TITLE_MAP.put("sonyliv", R.drawable.ic_app_sonyliv);
        TITLE_MAP.put("soundcloud", R.drawable.ic_app_soundcloud);
        TITLE_MAP.put("spotify", R.drawable.ic_app_spotify);
        TITLE_MAP.put("srfplay", R.drawable.ic_app_srf_play);
        TITLE_MAP.put("playsrf", R.drawable.ic_app_srf_play);
        TITLE_MAP.put("ssiptv", R.drawable.ic_app_ss_iptv);
        TITLE_MAP.put("stan", R.drawable.ic_app_stan);
        TITLE_MAP.put("starz", R.drawable.ic_app_starz);
        TITLE_MAP.put("stremio", R.drawable.ic_app_stremio);
        TITLE_MAP.put("stvplayer", R.drawable.ic_app_stv_player);
        TITLE_MAP.put("svtplay", R.drawable.ic_app_svt_play);
        TITLE_MAP.put("sweettv", R.drawable.ic_app_sweet_tv);
        TITLE_MAP.put("teleboy", R.drawable.ic_app_teleboy);
        TITLE_MAP.put("tf1plus", R.drawable.ic_app_tf1_plus);
        TITLE_MAP.put("tf1", R.drawable.ic_app_tf1_plus);
        TITLE_MAP.put("tidal", R.drawable.ic_app_tidal);
        TITLE_MAP.put("timvision", R.drawable.ic_app_timvision);
        TITLE_MAP.put("tubi", R.drawable.ic_app_tubi);
        TITLE_MAP.put("tunein", R.drawable.ic_app_tunein);
        TITLE_MAP.put("tuneinradio", R.drawable.ic_app_tunein);
        TITLE_MAP.put("tv4play", R.drawable.ic_app_tv4_play);
        TITLE_MAP.put("tvpvod", R.drawable.ic_app_tvp_vod);
        TITLE_MAP.put("twitch", R.drawable.ic_app_twitch);
        TITLE_MAP.put("uktvplay", R.drawable.ic_app_uktv_play);
        TITLE_MAP.put("uuktvplay", R.drawable.ic_app_uktv_play);
        TITLE_MAP.put("viaplay", R.drawable.ic_app_viaplay);
        TITLE_MAP.put("videoland", R.drawable.ic_app_videoland);
        TITLE_MAP.put("viki", R.drawable.ic_app_viki);
        TITLE_MAP.put("rakutenviki", R.drawable.ic_app_viki);
        TITLE_MAP.put("vimeo", R.drawable.ic_app_vimeo);
        TITLE_MAP.put("vix", R.drawable.ic_app_vix);
        TITLE_MAP.put("vlc", R.drawable.ic_app_vlc);
        TITLE_MAP.put("vodafonetv", R.drawable.ic_app_vodafone_tv);
        TITLE_MAP.put("voyo", R.drawable.ic_app_voyo);
        TITLE_MAP.put("vrtmax", R.drawable.ic_app_vrt_max);
        TITLE_MAP.put("vtmgo", R.drawable.ic_app_vtm_go);
        TITLE_MAP.put("waiputv", R.drawable.ic_app_waipu_tv);
        TITLE_MAP.put("wowtv", R.drawable.ic_app_wow_tv);
        TITLE_MAP.put("wow", R.drawable.ic_app_wow_tv);
        TITLE_MAP.put("wppilot", R.drawable.ic_app_wp_pilot);
        TITLE_MAP.put("pilotwp", R.drawable.ic_app_wp_pilot);
        TITLE_MAP.put("xbox", R.drawable.ic_app_xbox);
        TITLE_MAP.put("yleareena", R.drawable.ic_app_yle_areena);
        TITLE_MAP.put("youtube", R.drawable.ic_app_youtube);
        TITLE_MAP.put("youtubekids", R.drawable.ic_app_youtube_kids);
        TITLE_MAP.put("youtubemusic", R.drawable.ic_app_youtube_music);
        TITLE_MAP.put("youtubetv", R.drawable.ic_app_youtube_tv);
        TITLE_MAP.put("zattoo", R.drawable.ic_app_zattoo);
        TITLE_MAP.put("zdfmediathek", R.drawable.ic_app_zdf_mediathek);
        TITLE_MAP.put("zee5", R.drawable.ic_app_zee5);
        TITLE_MAP.put("hbomax", R.drawable.ic_app_hbo);
        TITLE_MAP.put("litefin", R.drawable.ic_app_jellyfin);
        TITLE_MAP.put("internet", R.drawable.ic_app_browser);
        TITLE_MAP.put("prime", R.drawable.ic_app_prime_video);
        TITLE_MAP.put("appletvplus", R.drawable.ic_app_apple_tv);
        TITLE_MAP.put("uktv", R.drawable.ic_app_uktv_play);
        TITLE_MAP.put("u", R.drawable.ic_app_uktv_play);
        TITLE_MAP.put("sky", R.drawable.ic_app_sky_go);
        TITLE_MAP.put("ard", R.drawable.ic_app_ard_mediathek);
        TITLE_MAP.put("zdf", R.drawable.ic_app_zdf_mediathek);
        TITLE_MAP.put("orftv", R.drawable.ic_app_orf_on);
        TITLE_MAP.put("servustv", R.drawable.ic_app_servustv_on);
        TITLE_MAP.put("srf", R.drawable.ic_app_srf_play);
        TITLE_MAP.put("dr", R.drawable.ic_app_dr_tv);
        TITLE_MAP.put("yle", R.drawable.ic_app_yle_areena);
        TITLE_MAP.put("nrk", R.drawable.ic_app_nrk_tv);
        TITLE_MAP.put("svt", R.drawable.ic_app_svt_play);
        TITLE_MAP.put("tv4", R.drawable.ic_app_tv4_play);
        TITLE_MAP.put("smarters", R.drawable.ic_app_iptv_smarters);
        TITLE_MAP.put("iptvsmarterspro", R.drawable.ic_app_iptv_smarters);
        TITLE_MAP.put("smartersplayerlite", R.drawable.ic_app_iptv_smarters);
        TITLE_MAP.put("lgthinq", R.drawable.ic_app_lg_channels);
        TITLE_MAP.put("hotstar", R.drawable.ic_app_jiohotstar);
        TITLE_MAP.put("xboxcloudgaming", R.drawable.ic_app_xbox);
        TITLE_MAP.put("luna", R.drawable.ic_app_amazon_luna);
        TITLE_MAP.put("roku", R.drawable.ic_app_roku_channel);
        TITLE_MAP.put("peacocktv", R.drawable.ic_app_peacock);
        TITLE_MAP.put("digitv", R.drawable.ic_app_digi_online);
    }

    /** Exact/substring webOS appId patterns mapped to bundled drawables (most specific first). */
    private static final Object[][] APP_ID_PATTERNS = {
            // YouTube variants before generic youtube
            {"youtube.leanback.kids", R.drawable.ic_app_youtube_kids},
            {"youtubekids", R.drawable.ic_app_youtube_kids},
            {"youtube.leanback.tv", R.drawable.ic_app_youtube_tv},
            {"youtubetv", R.drawable.ic_app_youtube_tv},
            {"youtube.leanback.music", R.drawable.ic_app_youtube_music},
            {"youtubemusic", R.drawable.ic_app_youtube_music},
            {"youtube", R.drawable.ic_app_youtube},

            // Self-hosted & Players
            {"jellyfin", R.drawable.ic_app_jellyfin},
            {"litefin", R.drawable.ic_app_jellyfin},
            {"cdp-30", R.drawable.ic_app_plex},
            {"plex", R.drawable.ic_app_plex},
            {"emby", R.drawable.ic_app_emby},
            {"kodi", R.drawable.ic_app_kodi},
            {"stremio", R.drawable.ic_app_stremio},
            {"videolan", R.drawable.ic_app_vlc},
            {"vlc", R.drawable.ic_app_vlc},
            {"moonlight", R.drawable.ic_app_moonlight},
            {"mediastationx", R.drawable.ic_app_media_station_x},
            {"smarters", R.drawable.ic_app_iptv_smarters},
            {"ssiptv", R.drawable.ic_app_ss_iptv},

            // System & Utilities
            {"com.webos.app.browser", R.drawable.ic_app_browser},
            {"browser", R.drawable.ic_app_browser},
            {"com.webos.app.livetv", R.drawable.ic_app_lg_channels},
            {"lgchannels", R.drawable.ic_app_lg_channels},
            {"airplay", R.drawable.ic_app_airplay},
            {"homeassistant", R.drawable.ic_app_home_assistant},
            {"googlephotos", R.drawable.ic_app_google_photos},

            // Global Streaming
            {"netflix", R.drawable.ic_app_netflix},
            {"com.wbd.stream", R.drawable.ic_app_hbo},
            {"com.hbo", R.drawable.ic_app_hbo},
            {"hbonow", R.drawable.ic_app_hbo},
            {"hbomax", R.drawable.ic_app_hbo},
            {"amazonmusic", R.drawable.ic_app_amazon_music},
            {"amazonluna", R.drawable.ic_app_amazon_luna},
            {"primevideo", R.drawable.ic_app_prime_video},
            {"amazon", R.drawable.ic_app_prime_video},
            {"disneyplus", R.drawable.ic_app_disney_plus},
            {"disney", R.drawable.ic_app_disney_plus},
            {"applemusic", R.drawable.ic_app_apple_music},
            {"appletv", R.drawable.ic_app_apple_tv},
            {"com.apple.appletv", R.drawable.ic_app_apple_tv},
            {"com.cbs.app", R.drawable.ic_app_paramount_plus},
            {"paramount", R.drawable.ic_app_paramount_plus},
            {"peacock", R.drawable.ic_app_peacock},
            {"hulu", R.drawable.ic_app_hulu},
            {"discoveryplus", R.drawable.ic_app_discovery_plus},
            {"rakutenviki", R.drawable.ic_app_viki},
            {"rakutentv", R.drawable.ic_app_rakuten_tv},
            {"rakuten", R.drawable.ic_app_rakuten_tv},
            {"mubi", R.drawable.ic_app_mubi},
            {"curiositystream", R.drawable.ic_app_curiosity_stream},
            {"vimeo", R.drawable.ic_app_vimeo},
            {"plutotv", R.drawable.ic_app_pluto_tv},
            {"pluto", R.drawable.ic_app_pluto_tv},
            {"tubi", R.drawable.ic_app_tubi},
            {"rokuchannel", R.drawable.ic_app_roku_channel},
            {"starz", R.drawable.ic_app_starz},
            {"mgmplus", R.drawable.ic_app_mgm_plus},
            {"amcplus", R.drawable.ic_app_amc_plus},
            {"britbox", R.drawable.ic_app_britbox},
            {"acorntv", R.drawable.ic_app_acorn_tv},
            {"kanopy", R.drawable.ic_app_kanopy},
            {"nebula", R.drawable.ic_app_nebula},

            // Romania & CEE
            {"skyshowtime", R.drawable.ic_app_skyshowtime},
            {"voyo", R.drawable.ic_app_voyo},
            {"digionline", R.drawable.ic_app_digi_online},
            {"digi", R.drawable.ic_app_digi_online},
            {"antenaplay", R.drawable.ic_app_antenaplay},
            {"orangetv", R.drawable.ic_app_orange_tv_go},
            {"primaplay", R.drawable.ic_app_primaplay},
            {"focussat", R.drawable.ic_app_focus_sat},
            {"vodafonetv", R.drawable.ic_app_vodafone_tv},
            {"sweet.tv", R.drawable.ic_app_sweet_tv},
            {"sweettv", R.drawable.ic_app_sweet_tv},
            {"megogo", R.drawable.ic_app_megogo},
            {"filmbox", R.drawable.ic_app_filmbox_plus},
            {"player.pl", R.drawable.ic_app_player_pl},
            {"polsatbox", R.drawable.ic_app_polsat_box_go},
            {"tvpvod", R.drawable.ic_app_tvp_vod},
            {"pilotwp", R.drawable.ic_app_wp_pilot},
            {"ivysilani", R.drawable.ic_app_ivysilani},
            {"primaplus", R.drawable.ic_app_prima_plus},
            {"magiotv", R.drawable.ic_app_magio_tv},

            // UK & Ireland
            {"iplayer", R.drawable.ic_app_bbc_iplayer},
            {"bbcsounds", R.drawable.ic_app_bbc_sounds},
            {"itvx", R.drawable.ic_app_itvx},
            {"all4", R.drawable.ic_app_channel_4},
            {"channel4", R.drawable.ic_app_channel_4},
            {"demand5", R.drawable.ic_app_my5},
            {"my5", R.drawable.ic_app_my5},
            {"nowtv", R.drawable.ic_app_now_tv},
            {"skygo", R.drawable.ic_app_sky_go},
            {"uktv", R.drawable.ic_app_uktv_play},
            {"stvplayer", R.drawable.ic_app_stv_player},
            {"rteplayer", R.drawable.ic_app_rte_player},

            // DACH
            {"ardmediathek", R.drawable.ic_app_ard_mediathek},
            {"zdf", R.drawable.ic_app_zdf_mediathek},
            {"rtlplus", R.drawable.ic_app_rtl_plus},
            {"joyn", R.drawable.ic_app_joyn},
            {"waipu", R.drawable.ic_app_waipu_tv},
            {"zattoo", R.drawable.ic_app_zattoo},
            {"magentatv", R.drawable.ic_app_magenta_tv},
            {"arte", R.drawable.ic_app_arte},
            {"orfon", R.drawable.ic_app_orf_on},
            {"servustv", R.drawable.ic_app_servustv_on},
            {"playsrf", R.drawable.ic_app_srf_play},
            {"bluetv", R.drawable.ic_app_blue_tv},
            {"teleboy", R.drawable.ic_app_teleboy},

            // Western & Northern Europe
            {"canalplus", R.drawable.ic_app_canal_plus},
            {"francetv", R.drawable.ic_app_france_tv},
            {"m6plus", R.drawable.ic_app_m6_plus},
            {"molotov", R.drawable.ic_app_molotov},
            {"tf1", R.drawable.ic_app_tf1_plus},
            {"movistar", R.drawable.ic_app_movistar_plus},
            {"rtve", R.drawable.ic_app_rtve_play},
            {"atresplayer", R.drawable.ic_app_atresplayer},
            {"mitele", R.drawable.ic_app_mitele},
            {"filmin", R.drawable.ic_app_filmin},
            {"raiplay", R.drawable.ic_app_raiplay},
            {"mediaset", R.drawable.ic_app_mediaset_infinity},
            {"timvision", R.drawable.ic_app_timvision},
            {"chili", R.drawable.ic_app_chili},
            {"optosic", R.drawable.ic_app_opto_sic},
            {"npostart", R.drawable.ic_app_npo_start},
            {"videoland", R.drawable.ic_app_videoland},
            {"nlziet", R.drawable.ic_app_nlziet},
            {"vrtmax", R.drawable.ic_app_vrt_max},
            {"vtmgo", R.drawable.ic_app_vtm_go},
            {"viaplay", R.drawable.ic_app_viaplay},
            {"svtplay", R.drawable.ic_app_svt_play},
            {"tv4play", R.drawable.ic_app_tv4_play},
            {"nrktv", R.drawable.ic_app_nrk_tv},
            {"drtv", R.drawable.ic_app_dr_tv},
            {"yleareena", R.drawable.ic_app_yle_areena},

            // Americas & APAC
            {"sling", R.drawable.ic_app_sling_tv},
            {"fubo", R.drawable.ic_app_fubo},
            {"philo", R.drawable.ic_app_philo},
            {"directv", R.drawable.ic_app_directv},
            {"cbcgem", R.drawable.ic_app_cbc_gem},
            {"crave", R.drawable.ic_app_crave},
            {"globoplay", R.drawable.ic_app_globoplay},
            {"clarovideo", R.drawable.ic_app_claro_video},
            {"binge", R.drawable.ic_app_binge},
            {"iview", R.drawable.ic_app_abc_iview},
            {"sbsondemand", R.drawable.ic_app_sbs_on_demand},
            {"hotstar", R.drawable.ic_app_jiohotstar},
            {"sonyliv", R.drawable.ic_app_sonyliv},
            {"zee5", R.drawable.ic_app_zee5},

            // Sports, Anime & Cloud Gaming
            {"dazn", R.drawable.ic_app_dazn},
            {"eurosport", R.drawable.ic_app_eurosport},
            {"f1tv", R.drawable.ic_app_f1_tv},
            {"espn", R.drawable.ic_app_espn},
            {"redbulltv", R.drawable.ic_app_red_bull_tv},
            {"crunchyroll", R.drawable.ic_app_crunchyroll},
            {"viki", R.drawable.ic_app_viki},
            {"iqiyi", R.drawable.ic_app_iqiyi},
            {"twitch", R.drawable.ic_app_twitch},
            {"geforcenow", R.drawable.ic_app_geforce_now},
            {"xbox", R.drawable.ic_app_xbox},
            {"boosteroid", R.drawable.ic_app_boosteroid},

            // Music & Audio
            {"spotify", R.drawable.ic_app_spotify},
            {"tidal", R.drawable.ic_app_tidal},
            {"deezer", R.drawable.ic_app_deezer},
            {"soundcloud", R.drawable.ic_app_soundcloud},
            {"tunein", R.drawable.ic_app_tunein},
            {"radiogarden", R.drawable.ic_app_radio_garden},
    };

    private final Context appCtx;
    private final File diskDir;
    private final LruCache<String, Bitmap> memCache;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "app-icon-fetcher");
        t.setDaemon(true);
        return t;
    });
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Set<String> inflight = ConcurrentHashMap.newKeySet();
    private volatile String tvHost = "";

    public AppIconResolver(Context context) {
        this.appCtx = context.getApplicationContext();
        this.diskDir = new File(this.appCtx.getFilesDir(), "app_icons");
        if (!this.diskDir.exists()) {
            this.diskDir.mkdirs();
        }
        this.memCache = new LruCache<String, Bitmap>(MAX_MEM_KB) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return Math.max(1, value.getByteCount() / 1024);
            }
        };
    }

    public void setTvHost(String host) {
        this.tvHost = host == null ? "" : host.trim();
    }

    private static String normalize(String s) {
        if (s == null || s.isEmpty()) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFKD);
        StringBuilder sb = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); i++) {
            char c = n.charAt(i);
            if (c < 128 && Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    private static String sanitizeFileName(String appId) {
        String n = appId == null ? "unknown" : appId.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (n.length() > 80) n = n.substring(0, 80) + "_" + Math.abs(appId.hashCode());
        return n;
    }

    /** Tier 1: Returns R.drawable.ic_app_* resource ID, or 0 if unmatched. */
    public static int resolveBundledIconRes(String appId, String title) {
        String idLow = appId == null ? "" : appId.toLowerCase(Locale.US);
        String idNorm = normalize(idLow);
        if (!idLow.isEmpty()) {
            for (Object[] entry : APP_ID_PATTERNS) {
                String pat = (String) entry[0];
                if (idLow.contains(pat) || idNorm.contains(pat)) {
                    return (Integer) entry[1];
                }
            }
        }
        String titleNorm = normalize(title);
        if (!titleNorm.isEmpty()) {
            Integer exact = TITLE_MAP.get(titleNorm);
            if (exact != null) return exact;
        }
        return 0;
    }

    public Bitmap getBundledBitmap(int resId) {
        if (resId == 0) return null;
        String key = "res:" + resId;
        Bitmap cached = memCache.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        try {
            Bitmap raw = BitmapFactory.decodeResource(appCtx.getResources(), resId);
            if (raw != null) {
                Bitmap trimmed = UiMaterials.trimTransparentBounds(raw);
                Bitmap out = trimmed != null ? trimmed : raw;
                memCache.put(key, out);
                return out;
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public Bitmap getCachedTier2Bitmap(String appId) {
        if (appId == null || appId.isEmpty()) return null;
        String key = "tv:" + appId;
        Bitmap mem = memCache.get(key);
        if (mem != null && !mem.isRecycled()) return mem;
        File webpFile = new File(diskDir, sanitizeFileName(appId) + ".webp");
        File pngFile = new File(diskDir, sanitizeFileName(appId) + ".png");
        File target = webpFile.exists() ? webpFile : (pngFile.exists() ? pngFile : null);
        if (target != null && target.length() > 0) {
            try {
                Bitmap bmp = BitmapFactory.decodeFile(target.getAbsolutePath());
                if (bmp != null) {
                    memCache.put(key, bmp);
                    return bmp;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    public Bitmap getMonogramBitmap(WebOsClient.AppItem app) {
        String id = app != null ? app.id : "";
        String label = app != null ? app.label : "TV";
        String colorHint = app != null ? firstColor(app.iconColor, app.bgColor) : "";
        String key = "mono:" + id + ":" + label + ":" + colorHint;
        Bitmap cached = memCache.get(key);
        if (cached != null && !cached.isRecycled()) return cached;

        int baseColor = parseHexColor(colorHint, MONOGRAM_PALETTE[Math.abs(id.hashCode()) % MONOGRAM_PALETTE.length]);
        int topColor = lighten(baseColor, 0.14f);
        int botColor = darken(baseColor, 0.16f);

        Bitmap bmp = Bitmap.createBitmap(CANVAS_SIZE, CANVAS_SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0f, 0f, 0f, CANVAS_SIZE, topColor, botColor, Shader.TileMode.CLAMP));
        c.drawRect(0f, 0f, CANVAS_SIZE, CANVAS_SIZE, p);

        String initials = buildInitials(label, id);
        int textColor = isLightColor(baseColor) ? 0xFF0F172A : Color.WHITE;
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(textColor);
        tp.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTextSize(initials.length() >= 3 ? CANVAS_SIZE * 0.28f : CANVAS_SIZE * 0.40f);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float ty = CANVAS_SIZE / 2f - (fm.ascent + fm.descent) / 2f;
        c.drawText(initials, CANVAS_SIZE / 2f, ty, tp);

        memCache.put(key, bmp);
        return bmp;
    }

    /** Synchronous best-available bitmap for Android Launcher Shortcuts or OLED banner accent extraction. */
    public Bitmap getBitmapForShortcut(WebOsClient.AppItem app) {
        if (app == null) return null;
        int resId = resolveBundledIconRes(app.id, app.label);
        if (resId != 0) {
            Bitmap b = getBundledBitmap(resId);
            if (b != null) return b;
        }
        Bitmap t2 = getCachedTier2Bitmap(app.id);
        if (t2 != null) return t2;
        return getMonogramBitmap(app);
    }

    public void bindAppIcon(ImageView target, WebOsClient.AppItem app, float radiusPx) {
        bindAppIcon(target, app, radiusPx, null);
    }

    public void bindAppIcon(ImageView target, WebOsClient.AppItem app, float radiusPx, IconCallback cb) {
        if (target == null || app == null) return;
        target.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (radiusPx > 0f) {
            UiMaterials.applyUniformTileMask(target, radiusPx);
        }
        final String tag = "icon:" + app.id;
        target.setTag(tag);

        // Tier 1: bundled 150 HD WebP icons
        int resId = resolveBundledIconRes(app.id, app.label);
        if (resId != 0) {
            Bitmap bmp = getBundledBitmap(resId);
            if (bmp != null) {
                target.setImageBitmap(bmp);
                if (cb != null) cb.onIconReady(app.id, bmp, true);
                return;
            }
        }

        // Tier 2 cached
        Bitmap t2 = getCachedTier2Bitmap(app.id);
        if (t2 != null) {
            target.setImageBitmap(t2);
            if (cb != null) cb.onIconReady(app.id, t2, false);
            return;
        }

        // Tier 3 immediate fallback while Tier 2 fetches
        Bitmap mono = getMonogramBitmap(app);
        target.setImageBitmap(mono);
        if (cb != null) cb.onIconReady(app.id, mono, false);

        // Trigger async Tier 2 download if TV URL exists
        String url = (app.largeIcon != null && !app.largeIcon.isEmpty()) ? app.largeIcon : app.iconUrl;
        if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
            resolveAsync(app, (id, bmp, fromBundled) -> {
                if (bmp != null && tag.equals(target.getTag())) {
                    target.setImageBitmap(bmp);
                    if (cb != null) cb.onIconReady(id, bmp, fromBundled);
                }
            });
        }
    }

    public void resolveAsync(final WebOsClient.AppItem app, final IconCallback cb) {
        if (app == null || app.id.isEmpty()) return;
        int resId = resolveBundledIconRes(app.id, app.label);
        if (resId != 0) {
            Bitmap b = getBundledBitmap(resId);
            if (b != null && cb != null) mainHandler.post(() -> cb.onIconReady(app.id, b, true));
            return;
        }
        Bitmap cached = getCachedTier2Bitmap(app.id);
        if (cached != null) {
            if (cb != null) mainHandler.post(() -> cb.onIconReady(app.id, cached, false));
            return;
        }
        final String urlStr = (app.largeIcon != null && !app.largeIcon.isEmpty()) ? app.largeIcon : app.iconUrl;
        if (urlStr == null || !(urlStr.startsWith("http://") || urlStr.startsWith("https://"))) return;
        if (!inflight.add(app.id)) return;

        executor.execute(() -> {
            try {
                byte[] data = downloadBytes(urlStr);
                if (data == null || data.length == 0) return;
                Bitmap raw = BitmapFactory.decodeByteArray(data, 0, data.length);
                if (raw == null) return;
                Bitmap composed = composeTier2Tile(raw, firstColor(app.iconColor, app.bgColor));
                saveToDisk(app.id, composed);
                memCache.put("tv:" + app.id, composed);
                if (cb != null) {
                    mainHandler.post(() -> cb.onIconReady(app.id, composed, false));
                }
            } catch (Throwable ignored) {
            } finally {
                inflight.remove(app.id);
            }
        });
    }

    private Bitmap composeTier2Tile(Bitmap raw, String colorHint) {
        int bgColor = parseHexColor(colorHint, DEFAULT_DARK_SLATE);
        int topColor = lighten(bgColor, 0.08f);
        int botColor = darken(bgColor, 0.14f);

        Bitmap out = Bitmap.createBitmap(CANVAS_SIZE, CANVAS_SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setShader(new LinearGradient(0f, 0f, 0f, CANVAS_SIZE, topColor, botColor, Shader.TileMode.CLAMP));
        c.drawRect(0f, 0f, CANVAS_SIZE, CANVAS_SIZE, bg);

        Bitmap trimmed = UiMaterials.trimTransparentBounds(raw);
        if (trimmed == null) trimmed = raw;
        float target = CANVAS_SIZE * 0.70f;
        float scale = Math.min(target / Math.max(1f, trimmed.getWidth()),
                target / Math.max(1f, trimmed.getHeight()));
        float dw = trimmed.getWidth() * scale;
        float dh = trimmed.getHeight() * scale;
        RectF dst = new RectF((CANVAS_SIZE - dw) / 2f, (CANVAS_SIZE - dh) / 2f,
                (CANVAS_SIZE + dw) / 2f, (CANVAS_SIZE + dh) / 2f);
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        c.drawBitmap(trimmed, null, dst, bp);
        return out;
    }

    private void saveToDisk(String appId, Bitmap bmp) {
        if (!diskDir.exists()) diskDir.mkdirs();
        File out = new File(diskDir, sanitizeFileName(appId) + ".webp");
        try (FileOutputStream fos = new FileOutputStream(out)) {
            if (Build.VERSION.SDK_INT >= 30) {
                bmp.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, fos);
            } else {
                bmp.compress(Bitmap.CompressFormat.WEBP, 88, fos);
            }
        } catch (Throwable e) {
            File fallback = new File(diskDir, sanitizeFileName(appId) + ".png");
            try (FileOutputStream fos = new FileOutputStream(fallback)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 95, fos);
            } catch (Throwable ignored) {}
        }
    }

    private byte[] downloadBytes(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            if (conn instanceof HttpsURLConnection) {
                String host = url.getHost();
                String savedTv = tvHost;
                boolean isTvHost = host != null && (
                        (!savedTv.isEmpty() && host.equalsIgnoreCase(savedTv))
                                || isPrivateLanIp(host));
                if (isTvHost) {
                    HttpsURLConnection https = (HttpsURLConnection) conn;
                    SSLContext sc = SSLContext.getInstance("TLS");
                    sc.init(null, new TrustManager[]{new X509TrustManager() {
                        public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                        public void checkClientTrusted(X509Certificate[] c, String a) {}
                        public void checkServerTrusted(X509Certificate[] c, String a) {}
                    }}, new SecureRandom());
                    https.setSSLSocketFactory(sc.getSocketFactory());
                    final String allowedHost = host;
                    final HostnameVerifier hv = (h, s) -> h != null && h.equalsIgnoreCase(allowedHost);
                    https.setHostnameVerifier(hv);
                }
            }
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(6000);
            conn.setInstanceFollowRedirects(true);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                int total = 0;
                while ((n = is.read(buf)) != -1) {
                    total += n;
                    if (total > 2 * 1024 * 1024) return null;
                    baos.write(buf, 0, n);
                }
                return baos.toByteArray();
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static boolean isPrivateLanIp(String host) {
        return host.startsWith("192.168.") || host.startsWith("10.")
                || host.startsWith("172.16.") || host.startsWith("172.17.")
                || host.startsWith("172.18.") || host.startsWith("172.19.")
                || host.startsWith("172.2") || host.startsWith("172.30.")
                || host.startsWith("172.31.");
    }

    private static String firstColor(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return "";
    }

    private static int parseHexColor(String hex, int fallback) {
        if (hex == null || hex.isEmpty()) return fallback;
        try {
            String h = hex.startsWith("#") ? hex : ("#" + hex);
            return Color.parseColor(h) | 0xFF000000;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int lighten(int color, float amount) {
        int r = Math.min(255, Math.round(Color.red(color) + (255 - Color.red(color)) * amount));
        int g = Math.min(255, Math.round(Color.green(color) + (255 - Color.green(color)) * amount));
        int b = Math.min(255, Math.round(Color.blue(color) + (255 - Color.blue(color)) * amount));
        return Color.rgb(r, g, b);
    }

    private static int darken(int color, float amount) {
        int r = Math.max(0, Math.round(Color.red(color) * (1f - amount)));
        int g = Math.max(0, Math.round(Color.green(color) * (1f - amount)));
        int b = Math.max(0, Math.round(Color.blue(color) * (1f - amount)));
        return Color.rgb(r, g, b);
    }

    private static boolean isLightColor(int color) {
        double lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
        return lum > 0.65;
    }

    private static String buildInitials(String label, String appId) {
        String src = (label != null && !label.trim().isEmpty()) ? label.trim() : appId;
        if (src == null || src.isEmpty()) return "TV";
        String[] parts = src.split("[\\s._-]+");
        if (parts.length >= 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(Locale.US);
        }
        return src.substring(0, Math.min(2, src.length())).toUpperCase(Locale.US);
    }
}
