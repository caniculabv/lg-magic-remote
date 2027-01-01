package dev.neon.lgremote;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.RadialGradient;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Switch;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.provider.Settings;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Modern, full-screen zero-bloat LG webOS TV remote UI. */
public final class MainActivity extends Activity implements WebOsClient.Callback {
    private static final int ACCENT = 0xFFFF2E63;
    private static final int ACCENT_DARK = 0xFFE11D48;

    private boolean isLight;
    private int BG;
    private int SURF_TOP;
    private int SURF_BOT;
    private int SURF_ALT;
    private int STROKE;
    private int TEXT;
    private int TEXT_DIM;
    private int CYAN;
    private int GREEN;
    private int AMBER;
    private int DPAD_TOP;
    private int DPAD_BOT;
    private int MODE_ACT_TOP;
    private int MODE_ACT_BOT;
    private int MODE_ACT_STROKE;
    private int MODE_TRACK_TOP;
    private int MODE_TRACK_BOT;
    private int RIPPLE_COLOR;
    private int HINT_COLOR;

    private static final int IC_POWER = 1;
    private static final int IC_KEYBOARD = 2;
    private static final int IC_REFRESH = 3;
    private static final int IC_GUIDE = 4;
    private static final int IC_PLUS = 5;
    private static final int IC_MINUS = 6;
    private static final int IC_CH_UP = 7;
    private static final int IC_CH_DOWN = 8;
    private static final int IC_HOME = 9;
    private static final int IC_BACK = 10;
    private static final int IC_MENU = 11;
    private static final int IC_EXIT = 12;
    private static final int IC_PLAY = 13;
    private static final int IC_PAUSE = 14;
    private static final int IC_STOP = 15;
    private static final int IC_REW = 16;
    private static final int IC_FF = 17;
    private static final int IC_PICTURE = 18;
    private static final int IC_SOUND = 19;
    private static final int IC_MODES = 20;

    private static final String[][] PICTURE_MODES = {
            {"filmMaker", "Filmmaker Mode", "Filmmaker"},
            {"cinema", "Cinema", "Cinema"},
            {"cinemaBright", "Cinema Home", "Cinema Hm"},
            {"game", "Game Optimizer", "Game Opt."},
            {"standard", "Standard", "Standard"},
            {"vivid", "Vivid", "Vivid"},
            {"eco", "Auto Power Save", "Eco"},
            {"expert1", "ISF Expert (Bright)", "ISF Bright"},
            {"expert2", "ISF Expert (Dark)", "ISF Dark"}
    };

    private static final String[][] SOUND_OUTPUTS = {
            {"external_arc", "HDMI ARC / eARC", "HDMI ARC"},
            {"tv_speaker", "TV Speaker", "TV Spk"},
            {"bt_soundbar", "Bluetooth Audio", "Bluetooth"},
            {"external_optical", "Optical Out", "Optical"},
            {"tv_speaker_external_arc", "TV + HDMI ARC", "TV + ARC"},
            {"lineout", "Audio Line Out", "Line Out"}
    };

    private static final String PREF_DOCK_SLOTS = "dock_slots_v1";
    private static final String PREF_DOCK_CUSTOMIZED = "dock_user_customized";
    private static final String PREF_CACHED_LAUNCH_POINTS = "cached_launch_points_v1";

    private WebOsClient tv;
    private ChannelLogoLoader logoLoader;
    private AppIconResolver appIconResolver;
    private XmltvGuideLoader xmltvLoader;
    private final List<WebOsClient.AppItem> dockSlots = new ArrayList<>();
    private final List<WebOsClient.AppItem> allLaunchPointsCache = new ArrayList<>();
    private JellyfinNowPlayingClient jellyfinClient;
    private JellyfinNowPlayingClient.NowPlayingState jellyfinState =
            JellyfinNowPlayingClient.NowPlayingState.simple(JellyfinNowPlayingClient.Status.UNCONFIGURED, "");
    private View rootView;
    private View contentStackView;
    private LinearLayout statusPillView;
    private View statusDot;
    private TextView statusLabel;
    private ImageView statusChevron;
    private ImageView powerBtn;
    private LinearLayout volRockerView;
    private LinearLayout chRockerView;
    private LinearLayout.LayoutParams chLp;
    private LinearLayout.LayoutParams centerLp;
    private LinearLayout.LayoutParams dockLp;
    private MagicWheelView dpadWheelView;
    private int lastAppliedDpadMaxRadiusPx = 0;
    private boolean compactCornerTiles = false;
    private boolean exitConfirmPending = false;
    private final Runnable clearExitConfirmRunnable = () -> exitConfirmPending = false;
    private ConnectivityManager.NetworkCallback wifiCallback;
    private boolean wifiCallbackRegistered = false;
    private Dialog activeTvDialog;
    private Runnable activeTvDialogRefresh;
    private final List<SsdpDiscovery.TvInfo> activeDiscoveredTvs = new ArrayList<>();
    private boolean activeTvScanning = false;
    private String lastGestureKey = "";
    private String lastStatusText = "";
    private FrameLayout channelCard;
    private FrameLayout liveRevealUnderlay;
    private LinearLayout liveRevealContent;
    private ImageView liveRevealLogo;
    private TextView liveRevealTitle;
    private TextView liveRevealSub;
    private ImageView liveRevealIcon;
    private FrameLayout chSlidingForeground;
    private LinearLayout chContentRow;
    private FrameLayout chLogoBox;
    private GradientDrawable chLogoBg;
    private ImageView chLogoImg;
    private TextView chLogoFallback;
    private TextView chNameView;
    private TextView chNumView;
    private TextView chShowView;
    private TextView chShowTimeView;
    private View chLiveDot;
    private TextView chBadgeView;
    private android.animation.ObjectAnimator liveLedPulseAnim;
    private LinearLayout chRightMeta;
    private TextView chActionPill;
    private LinearLayout chSwipeHint;
    private TextView chSwipeHintLeft;
    private TextView chSwipeHintRight;
    private OledProgressBar chProgressBar;
    private LinearLayout chHudOverlay;
    private ImageView hudIcon;
    private TextView hudTitle;
    private TextView hudValue;
    private OledProgressBar hudBar;
    private TextView jfSettingsSubView;
    private TextView jfSettingsPillView;
    private TextView epgRegionSubView;
    private String activeChannelKey = "";
    private String lastBannerRenderKey = "";
    private int lastOledAccentColor = 0;
    private boolean lastOledIsDark = false;
    private int currentBannerMode = 0; // 0=standby, 1=screenoff, 2=livetv, 3=jellyfin, 4=input, 5=app
    private boolean swipeDragging = false;
    private boolean swipeArmed = false;
    private boolean swipeCommitting = false;
    private boolean swipeModeIsPrevChannel = false;
    private boolean peekAnimating = false;
    private String prevChannelId = "";
    private String prevChannelNumber = "";
    private String prevChannelName = "";
    private String trackedLiveChId = "";
    private String trackedLiveChNum = "";
    private String trackedLiveChName = "";
    private final Runnable resetSwipeSafetyRunnable = this::resetSwipeState;
    private boolean isResumed = false;
    private boolean isStarted = false;
    private long lastUserVolActionMs = 0L;
    private int lastVolDir = 0;
    private String digitBuffer = "";
    private final Handler bannerHandler = new Handler(Looper.getMainLooper());
    private final Runnable dismissHudRunnable = this::hideHudOverlay;
    private final Runnable clearDigitBufferRunnable = () -> digitBuffer = "";
    private final Runnable liveTvProgressTick = new Runnable() {
        @Override
        public void run() {
            if (!isResumed) return;
            if (currentBannerMode == 2) {
                renderBanner();
            }
            bannerHandler.postDelayed(this, 30_000L);
        }
    };
    private int powerColor;
    private TextView muteBtn;
    private TextView mediaMuteBtn;
    private TextView compactMuteBtn;
    private LinearLayout deckNormalContainer;
    private View compactMidBar;
    private View numPadView;
    private View mediaPadView;
    private LinearLayout.LayoutParams midRowLp;
    private boolean numPadExpanded = false;
    private Dialog keyboardDialog;
    private LinearLayout keyboardBar;
    private EditText keyboardInput;
    private View dpadView;
    private View touchpadView;
    private View extraPanelView;
    private TextView modeDpadBtn;
    private TextView modePadBtn;
    private TextView modeExtraBtn;
    private int centerTabMode = 0; // 0 = D-PAD, 1 = TOUCHPAD, 2 = EXTRA
    private LinearLayout appsRow;
    private TextView inputSwitchLabel;
    private TextView picSwitchLabel;
    private TextView soundSwitchLabel;
    private final List<WebOsClient.AppItem> cachedInputsList = new ArrayList<>();
    private ImageView epgBtn;
    private ImageView kbBtn;
    private View remotePage;
    private static final int REQ_POST_NOTIFICATIONS = 1004;
    private EpgViewController epgController;
    private boolean epgSchedulesReceiverRegistered = false;
    private final android.content.BroadcastReceiver epgSchedulesReceiver = new android.content.BroadcastReceiver() {
        @Override
        public void onReceive(android.content.Context context, Intent intent) {
            if (epgController != null) epgController.refreshSchedules();
        }
    };
    private final XmltvGuideLoader.Listener xmltvBannerListener = count -> {
        if (epgController != null) epgController.onXmltvUpdated();
        renderBanner();
    };
    private boolean epgOpen = false;
    private boolean padMode = false;
    private boolean mediaDeckActive = false;
    private boolean keyboardAutoShown = false;
    private boolean lastAutoMediaContext = false;
    private boolean wasConnectedBeforeConfig = false;
    private Object backInvokedCallback = null;
    private boolean backInvokedRegistered = false;

    private static boolean initialConnectDone = false;
    private boolean updatingIme = false;
    private String lastSyncedImeText = "";
    private static final long HW_VOL_REPEAT_MS = 90L;
    private long lastHwVolStepAtMs = 0L;
    private int hwVolConsumedMask = 0;

    private static final String ACTION_LAUNCH_TV_APP = "dev.neon.lgremote.ACTION_LAUNCH_TV_APP";
    private static final String EXTRA_APP_ID = "app_id";
    private static final String EXTRA_APP_LABEL = "app_label";
    private static final String EXTRA_APP_INPUT = "app_input";
    private List<WebOsClient.AppItem> shortcutApps = new ArrayList<>();
    private String lastShortcutSig = "";

    private void initTheme() {
        android.content.SharedPreferences prefs = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE);
        int themeMode = prefs.getInt("theme_mode", 0);
        if (themeMode == 1) {
            isLight = false;
        } else if (themeMode == 2) {
            isLight = true;
        } else {
            int nightMask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            isLight = (nightMask != Configuration.UI_MODE_NIGHT_YES);
        }
        if (prefs.getBoolean("keep_awake", false)) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        if (isLight) {
            BG = 0xFFF1F5F9;
            SURF_TOP = 0xFFFFFFFF;
            SURF_BOT = 0xFFF8FAFC;
            SURF_ALT = 0xFFE2E8F0;
            STROKE = 0xFFCBD5E1;
            TEXT = 0xFF0F172A;
            TEXT_DIM = 0xFF475569;
            CYAN = 0xFF0284C7;
            GREEN = 0xFF16A34A;
            AMBER = 0xFFD97706;
            DPAD_TOP = 0xFFF1F5F9;
            DPAD_BOT = 0xFFE2E8F0;
            MODE_TRACK_TOP = 0xFFE2E8F0;
            MODE_TRACK_BOT = 0xFFDCE4EE;
            MODE_ACT_TOP = 0xFFFFFFFF;
            MODE_ACT_BOT = 0xFFF8FAFC;
            MODE_ACT_STROKE = 0xFFCBD5E1;
            RIPPLE_COLOR = 0x1F0F172A;
            HINT_COLOR = 0xB8334155;
        } else {
            BG = 0xFF0D1015;
            SURF_TOP = 0xFF1A2234;
            SURF_BOT = 0xFF121826;
            SURF_ALT = 0xFF212B42;
            STROKE = 0xFF2A3650;
            TEXT = 0xFFF8FAFC;
            TEXT_DIM = 0xFFAAB8CC;
            CYAN = 0xFF38BDF8;
            GREEN = 0xFF22C55E;
            AMBER = 0xFFF59E0B;
            DPAD_TOP = 0xFF253048;
            DPAD_BOT = 0xFF1B2336;
            MODE_TRACK_TOP = SURF_TOP;
            MODE_TRACK_BOT = SURF_BOT;
            MODE_ACT_TOP = 0xFF28344E;
            MODE_ACT_BOT = SURF_ALT;
            MODE_ACT_STROKE = 0xFF3A4A6B;
            RIPPLE_COLOR = 0x33FFFFFF;
            HINT_COLOR = 0xB8CBD5E1;
        }
        powerColor = CYAN;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        initTheme();
        tv = new WebOsClient(this, this);
        logoLoader = new ChannelLogoLoader(this);
        appIconResolver = new AppIconResolver(this);
        appIconResolver.setTvHost(tv.getSavedIp());
        xmltvLoader = new XmltvGuideLoader(this, logoLoader);
        android.content.SharedPreferences chPrefs = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE);
        prevChannelId = chPrefs.getString("prev_ch_id", "");
        prevChannelNumber = chPrefs.getString("prev_ch_num", "");
        prevChannelName = chPrefs.getString("prev_ch_name", "");
        jellyfinClient = new JellyfinNowPlayingClient(this, state -> {
            jellyfinState = state;
            if (currentBannerMode == 3 || isJellyfinForeground()) {
                renderBanner();
            }
        });
        jellyfinState = jellyfinClient.getLastState();
        setContentView(buildUi());
        applySystemBarAppearance();
        loadDefaultApps();
        renderBanner();
        xmltvLoader.addListener(xmltvBannerListener);
        xmltvLoader.loadAsync(false, null);
        EpgScheduleManager.rescheduleAll(this);
        registerEpgSchedulesReceiver();
        if (savedInstanceState != null) {
            if (savedInstanceState.getBoolean("padMode", false)) setPadMode(true);
            if (savedInstanceState.getBoolean("mediaDeckActive", false)) setMediaDeckActive(true);
            if (savedInstanceState.getBoolean("numPadExpanded", false)) setNumPadExpanded(true);
            if (savedInstanceState.getBoolean("kbOpen", false)) setKeyboardVisible(true, false);
            if (savedInstanceState.getBoolean("epgOpen", false)) setEpgPageOpen(true);
        }
        boolean resumeFromConfig = savedInstanceState != null && savedInstanceState.getBoolean("wasConnected", false);
        if (!initialConnectDone || resumeFromConfig) {
            initialConnectDone = true;
            tv.connect();
        }
        if (savedInstanceState == null) {
            if (!handleLaunchShortcutIntent(getIntent())) {
                handleShareIntent(getIntent());
            }
        }
        syncBackCallbackRegistration();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (!handleLaunchShortcutIntent(intent)) {
            handleShareIntent(intent);
        }
    }

    private boolean handleShareIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return false;
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        CharSequence rawExtra = intent.getCharSequenceExtra(Intent.EXTRA_TEXT);
        String text = rawExtra != null ? rawExtra.toString() : "";
        // Immediately consume so rotation/theme recreation never replays the share
        intent.setAction(null);
        intent.removeExtra(Intent.EXTRA_TEXT);
        if (epgOpen) setEpgPageOpen(false);
        String url = extractFirstUrl(text);
        if (url == null) {
            showHudOverlay(UiMaterials.createTvIconDrawable(AMBER, false),
                    "No link found to share", "", -1f, AMBER, AMBER);
            return true;
        }
        String hudMsg = tv.openSharedUrl(url);
        showHudOverlay(UiMaterials.createTvIconDrawable(CYAN, false),
                hudMsg, "", -1f, CYAN, CYAN);
        return true;
    }

    private static String extractFirstUrl(String text) {
        if (text == null || text.isEmpty()) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("https?://\\S+").matcher(text);
        if (!m.find()) return null;
        String url = m.group();
        while (!url.isEmpty()) {
            char last = url.charAt(url.length() - 1);
            if (last == '.' || last == ',' || last == ')' || last == ']'
                    || last == ';' || last == ':' || last == '\'' || last == '"') {
                url = url.substring(0, url.length() - 1);
            } else {
                break;
            }
        }
        return url.length() > 10 ? url : null;
    }

    private boolean handleLaunchShortcutIntent(Intent intent) {
        if (intent == null || !ACTION_LAUNCH_TV_APP.equals(intent.getAction())) return false;
        if ((intent.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        String appId = intent.getStringExtra(EXTRA_APP_ID);
        if (appId == null || appId.isEmpty()) return false;
        String appLabel = intent.getStringExtra(EXTRA_APP_LABEL);
        boolean isInput = intent.getBooleanExtra(EXTRA_APP_INPUT, false);
        intent.removeExtra(EXTRA_APP_ID);
        intent.removeExtra(EXTRA_APP_LABEL);
        intent.removeExtra(EXTRA_APP_INPUT);
        if (epgOpen) setEpgPageOpen(false);
        String label = (appLabel != null && !appLabel.isEmpty()) ? appLabel : appId;
        tv.launch(new WebOsClient.AppItem(appId, label, isInput));
        return true;
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("epgOpen", epgOpen);
        outState.putBoolean("padMode", padMode);
        outState.putBoolean("mediaDeckActive", mediaDeckActive);
        outState.putBoolean("numPadExpanded", numPadExpanded);
        outState.putBoolean("kbOpen", keyboardBar != null && keyboardBar.getVisibility() == View.VISIBLE);
        boolean active = wasConnectedBeforeConfig || (tv != null && tv.getState() != WebOsClient.State.DISCONNECTED);
        outState.putBoolean("wasConnected", isChangingConfigurations() && active);
    }

    private void applySystemBarAppearance() {
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController ctrl = decor.getWindowInsetsController();
            if (ctrl != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                ctrl.setSystemBarsAppearance(isLight ? mask : 0, mask);
            }
        } else {
            int flags = decor.getSystemUiVisibility();
            if (isLight) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
            decor.setSystemUiVisibility(flags);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        isStarted = true;
        registerWifiCallback();
        TvKeepAliveService.notifyAppForeground();
        if (tv != null) {
            if (tv.isWifiConnected()) {
                tv.reconnectNowIfNeeded();
            } else if (tv.getState() != WebOsClient.State.CONNECTED) {
                onStateChanged(tv.getState(), WebOsClient.STATUS_WIFI_OFF);
            }
        }
    }

    @Override
    protected void onStop() {
        isStarted = false;
        unregisterWifiCallback();
        hwVolConsumedMask = 0;
        boolean changingConfig = isChangingConfigurations();
        wasConnectedBeforeConfig = changingConfig && tv != null && tv.getState() != WebOsClient.State.DISCONNECTED;
        if (!changingConfig && TvKeepAliveService.isRunning()) {
            boolean disconnectedNoWake = tv == null
                    || (tv.getState() == WebOsClient.State.DISCONNECTED && !tv.hasPendingWakeTarget());
            if (disconnectedNoWake) {
                stopKeepAliveService();
            } else {
                TvKeepAliveService.notifyAppBackground();
            }
        }
        if (epgController != null) epgController.onPause();
        if (chShowView != null) chShowView.setSelected(false);
        super.onStop();
    }

    private void registerWifiCallback() {
        if (wifiCallbackRegistered) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return;
            wifiCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    runOnUiThread(() -> onWifiConnectivityChanged(true));
                }

                @Override
                public void onLost(Network network) {
                    runOnUiThread(() -> onWifiConnectivityChanged(WebOsClient.isWifiConnected(MainActivity.this)));
                }
            };
            NetworkRequest req = new NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .build();
            cm.registerNetworkCallback(req, wifiCallback);
            wifiCallbackRegistered = true;
        } catch (Exception ignored) {}
    }

    private void unregisterWifiCallback() {
        if (!wifiCallbackRegistered || wifiCallback == null) return;
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) cm.unregisterNetworkCallback(wifiCallback);
        } catch (Exception ignored) {}
        wifiCallbackRegistered = false;
    }

    private void onWifiConnectivityChanged(boolean wifiOn) {
        if (tv == null) return;
        if (!wifiOn) {
            if (tv.getState() != WebOsClient.State.CONNECTED) {
                updateStatusPill(tv.getState(), WebOsClient.STATUS_WIFI_OFF);
            }
        } else {
            if (tv.getState() == WebOsClient.State.DISCONNECTED && tv.shouldAutoStayConnected()) {
                tv.connect();
            } else if (tv.getState() == WebOsClient.State.DISCONNECTED) {
                updateStatusPill(tv.getState(), tv.getSavedIp().isEmpty() ? "Tap to find TV" : "TV offline or not found");
            }
        }
        if (activeTvDialog != null && activeTvDialog.isShowing() && activeTvDialogRefresh != null) {
            activeTvDialogRefresh.run();
        }
    }

    @Override
    protected void onPause() {
        isResumed = false;
        resetSwipeState();
        stopLiveLedPulse();
        bannerHandler.removeCallbacks(liveTvProgressTick);
        if (jellyfinClient != null) jellyfinClient.stopPolling();
        super.onPause();
    }

    private void syncBackCallbackRegistration() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean needCallback = epgOpen || numPadExpanded;
        android.window.OnBackInvokedDispatcher dispatcher = getOnBackInvokedDispatcher();
        if (needCallback && !backInvokedRegistered) {
            if (backInvokedCallback == null) {
                backInvokedCallback = (android.window.OnBackInvokedCallback) () -> {
                    if (epgOpen) {
                        setEpgPageOpen(false);
                    } else if (numPadExpanded) {
                        setNumPadExpanded(false);
                    }
                };
            }
            dispatcher.registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    (android.window.OnBackInvokedCallback) backInvokedCallback);
            backInvokedRegistered = true;
        } else if (!needCallback && backInvokedRegistered) {
            dispatcher.unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) backInvokedCallback);
            backInvokedRegistered = false;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (epgOpen) {
            setEpgPageOpen(false);
            return;
        }
        if (numPadExpanded) {
            setNumPadExpanded(false);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= 33 && backInvokedRegistered && backInvokedCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (android.window.OnBackInvokedCallback) backInvokedCallback);
            backInvokedRegistered = false;
        }
        bannerHandler.removeCallbacksAndMessages(null);
        unregisterEpgSchedulesReceiver();
        if (isFinishing()) initialConnectDone = false;
        if (!isChangingConfigurations()) stopKeepAliveService();
        if (jellyfinClient != null) jellyfinClient.shutdown();
        if (tv != null) tv.disconnect();
        if (xmltvLoader != null) {
            xmltvLoader.removeListener(xmltvBannerListener);
            xmltvLoader.shutdown();
        }
        if (logoLoader != null) logoLoader.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        isResumed = true;
        TvKeepAliveService.notifyAppForeground();
        if (tv != null && tv.isWifiConnected()) {
            tv.reconnectNowIfNeeded();
        }
        if (epgController != null) epgController.onResume();
        syncJellyfinPolling();
        renderBanner();
        bannerHandler.removeCallbacks(liveTvProgressTick);
        bannerHandler.postDelayed(liveTvProgressTick, 30_000L);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (handleHardwareVolumeKey(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    private static int hwVolumeMaskBit(int keyCode) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) return 1;
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return 2;
        if (keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) return 4;
        return 0;
    }

    /** Routes physical volume keys directly to TV audio across all foreground views when connected. */
    private boolean handleHardwareVolumeKey(KeyEvent event) {
        int keyCode = event.getKeyCode();
        int bit = hwVolumeMaskBit(keyCode);
        if (bit == 0) return false;

        int action = event.getAction();
        if (action == KeyEvent.ACTION_UP) {
            if ((hwVolConsumedMask & bit) != 0) {
                hwVolConsumedMask &= ~bit;
                return true;
            }
            return false;
        }
        if (action != KeyEvent.ACTION_DOWN) return false;
        if (tv == null || tv.getState() != WebOsClient.State.CONNECTED) return false;

        hwVolConsumedMask |= bit;
        View decor = getWindow() != null ? getWindow().getDecorView() : null;
        if (keyCode == KeyEvent.KEYCODE_VOLUME_MUTE) {
            if (event.getRepeatCount() == 0) {
                if (decor != null) haptic(decor);
                onMuteAction();
            }
            return true;
        }

        long now = event.getEventTime();
        if (event.getRepeatCount() == 0 || now - lastHwVolStepAtMs >= HW_VOL_REPEAT_MS) {
            lastHwVolStepAtMs = now;
            if (decor != null) haptic(decor);
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                onVolumeStep(1);
            } else {
                onVolumeStep(-1);
            }
        }
        return true;
    }

    /** Returns an effective sp size clamped so system fontScale never exceeds maxScale. */
    private float spClamped(float sp, float maxScale) {
        float fontScale = getResources().getConfiguration().fontScale;
        if (fontScale <= 0f || fontScale <= maxScale) return sp;
        return sp * (maxScale / fontScale);
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        rootView = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UiMaterials.createRootBackground(isLight));
        if (Build.VERSION.SDK_INT >= 29 && getWindow() != null) {
            getWindow().setNavigationBarContrastEnforced(false);
            getWindow().setStatusBarContrastEnforced(false);
        }
        if (Build.VERSION.SDK_INT >= 30 && getWindow() != null) {
            root.post(() -> {
                android.view.WindowInsetsController wic = getWindow().getInsetsController();
                if (wic != null) {
                    int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    wic.setSystemBarsAppearance(isLight ? mask : 0, mask);
                }
            });
        }

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bot, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets ins = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = ins.top;
                bot = ins.bottom;
                left = ins.left;
                right = ins.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bot = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(left + dp(16), top + dp(12), right + dp(16), bot + dp(10));
            v.post(() -> {
                applyAdaptiveLayout();
                updateSystemGestureExclusions();
            });
            return insets;
        });

        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (l != ol || t != ot || r != or || b != ob) {
                v.post(() -> {
                    applyAdaptiveLayout();
                    updateSystemGestureExclusions();
                });
            }
        });

        // 1. Top Header Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        powerBtn = makeIconRoundBtn(IC_POWER, 44, CYAN, BG, v -> tv.powerToggle());
        powerBtn.setContentDescription("Power on TV");
        stylePowerBtn(CYAN);
        topBar.addView(powerBtn);

        statusPillView = new LinearLayout(this);
        statusPillView.setOrientation(LinearLayout.HORIZONTAL);
        statusPillView.setGravity(Gravity.CENTER_VERTICAL);
        statusPillView.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 22));
        statusPillView.setPadding(dp(12), dp(0), dp(0), dp(0));
        statusPillView.setOnClickListener(v -> showTvConnectionDialog(null));
        UiMaterials.attachKeyPhysics(statusPillView, () -> UiMaterials.hapticPress(this, statusPillView));

        statusDot = new View(this);
        statusDot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(TEXT_DIM);
        statusDot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(9), dp(9));
        dotLp.rightMargin = dp(8);
        statusPillView.addView(statusDot, dotLp);

        statusLabel = new TextView(this);
        statusLabel.setTextColor(TEXT);
        statusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(13f, 1.15f));
        statusLabel.setTypeface(Typeface.DEFAULT_BOLD);
        statusLabel.setSingleLine(true);
        statusLabel.setEllipsize(TextUtils.TruncateAt.END);
        statusLabel.setText(tv.getSavedName());
        statusLabel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        statusPillView.addView(statusLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        statusChevron = new ImageView(this);
        int chevColor = (TEXT & 0x00FFFFFF) | 0x80000000;
        statusChevron.setImageDrawable(UiMaterials.createChevronDownIconDrawable(this, chevColor));
        statusChevron.setScaleType(ImageView.ScaleType.FIT_CENTER);
        statusChevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams chevLp = new LinearLayout.LayoutParams(dp(12), dp(12));
        chevLp.leftMargin = dp(6);
        chevLp.rightMargin = dp(10);
        statusPillView.addView(statusChevron, chevLp);
        statusPillView.setContentDescription("TV status: " + tv.getSavedName() + ". Tap to switch or troubleshoot TV");

        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        pillLp.leftMargin = dp(6);
        pillLp.rightMargin = dp(6);
        topBar.addView(statusPillView, pillLp);

        epgBtn = makeIconRoundBtn(IC_GUIDE, 44, SURF_TOP, TEXT, v -> setEpgPageOpen(!epgOpen));
        epgBtn.setContentDescription("Open TV Guide");
        LinearLayout.LayoutParams epgLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        epgLp.rightMargin = dp(6);
        topBar.addView(epgBtn, epgLp);

        ImageView settingsBtn = makeIconRoundBtn(IC_MODES, 44, SURF_TOP, TEXT, v -> showMainSettingsMenu());
        settingsBtn.setContentDescription("Settings");
        topBar.addView(settingsBtn);

        root.addView(topBar, lpMatchWrap(0, 12));

        // Main Content Stack (Remote Deck <-> Full EPG Guide Page)
        FrameLayout contentStack = new FrameLayout(this);
        contentStackView = contentStack;
        LinearLayout remote = new LinearLayout(this);
        remote.setOrientation(LinearLayout.VERTICAL);
        remotePage = remote;

        // Dedicated Recessed OLED Multi-State Now-Playing Banner Card (fixed 68dp height, zero layout jump)
        channelCard = buildChannelCard();
        chLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(68));
        chLp.bottomMargin = dp(8);
        remote.addView(channelCard, chLp);

        // Optional inline keyboard bar
        keyboardBar = buildKeyboardBar();
        keyboardBar.setVisibility(View.GONE);
        remote.addView(keyboardBar, lpMatchWrap(0, 8));

        // 2. Narrow Volume Rocker | 3x4 Numeric Keypad (with LIST / 0 / MUTE) | Narrow Channel Rocker
        LinearLayout midRow = new LinearLayout(this);
        midRow.setOrientation(LinearLayout.HORIZONTAL);

        volRockerView = makeSlimRocker(IC_PLUS, "VOL", IC_MINUS,
                "Volume Up", "Volume Down",
                v -> onVolumeStep(1),
                v -> onVolumeStep(-1));
        midRow.addView(volRockerView, new LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.MATCH_PARENT));

        FrameLayout midCenterBox = new FrameLayout(this);
        deckNormalContainer = new LinearLayout(this);
        deckNormalContainer.setOrientation(LinearLayout.VERTICAL);

        FrameLayout deckTopArea = new FrameLayout(this);
        compactMidBar = buildCompactMidBar();
        mediaPadView = buildMediaPad();
        mediaPadView.setVisibility(View.GONE);
        deckTopArea.addView(compactMidBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        deckTopArea.addView(mediaPadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams deckTopLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        deckTopLp.bottomMargin = dp(6);
        deckNormalContainer.addView(deckTopArea, deckTopLp);
        deckNormalContainer.addView(buildModeSwitchBar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));

        numPadView = buildNumericPad();
        numPadView.setVisibility(View.GONE);
        midCenterBox.addView(deckNormalContainer, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        midCenterBox.addView(numPadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        numLp.leftMargin = dp(10);
        numLp.rightMargin = dp(10);
        midRow.addView(midCenterBox, numLp);

        chRockerView = makeSlimRocker(IC_CH_UP, "CH", IC_CH_DOWN,
                "Channel Up", "Channel Down",
                v -> tv.sendButton("CHANNELUP"),
                v -> tv.sendButton("CHANNELDOWN"));
        midRow.addView(chRockerView, new LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.MATCH_PARENT));

        midRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(210));
        midRowLp.bottomMargin = dp(12);
        remote.addView(midRow, midRowLp);

        // 3. Center Interactive Zone (Open Magic Wheel D-Pad with Corner Keys, Touchpad, or Extra Keys)
        FrameLayout centerBox = new FrameLayout(this);
        dpadView = buildDpad();
        touchpadView = buildTouchpad();
        touchpadView.setVisibility(View.GONE);
        extraPanelView = buildExtraPanel();
        extraPanelView.setVisibility(View.GONE);
        centerBox.addView(dpadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        centerBox.addView(touchpadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        centerBox.addView(extraPanelView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        centerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        centerLp.topMargin = dp(2);
        centerLp.bottomMargin = dp(12);
        remote.addView(centerBox, centerLp);

        // 5. Centered 80dp Bottom Dock with 5 identical 60dp x 60dp tiles
        appsRow = new LinearLayout(this);
        appsRow.setOrientation(LinearLayout.HORIZONTAL);
        appsRow.setGravity(Gravity.CENTER);
        GradientDrawable dockBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                isLight ? new int[]{0xFFFFFFFF, 0xFFF1F5F9} : new int[]{0xFF1A1F29, 0xFF13171F});
        dockBg.setCornerRadius(dp(22));
        dockBg.setStroke(dp(1), isLight ? STROKE : 0xFF2E3748);
        appsRow.setBackground(dockBg);
        appsRow.setPadding(dp(12), dp(8), dp(12), dp(8));
        dockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(80));
        remote.addView(appsRow, dockLp);

        contentStack.addView(remote, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        EpgViewController.Palette epgPalette = new EpgViewController.Palette(
                isLight, BG, SURF_TOP, SURF_BOT, SURF_ALT, STROKE, TEXT, TEXT_DIM,
                CYAN, GREEN, AMBER, ACCENT, MODE_ACT_TOP, MODE_ACT_BOT, MODE_ACT_STROKE,
                RIPPLE_COLOR, HINT_COLOR);
        epgController = new EpgViewController(this, tv, logoLoader, xmltvLoader, epgPalette, () -> setEpgPageOpen(false));
        epgController.setOnOpenRegionSettings(this::showEpgRegionDialog);
        epgController.setOnRequestNotificationPermission(() -> {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                        REQ_POST_NOTIFICATIONS);
            }
        });
        View epgView = epgController.getView();
        epgView.setVisibility(View.GONE);
        contentStack.addView(epgView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(contentStack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    private static final class OledProgressBar extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float progress = 0f;
        private float cornerRadius = 0f;

        OledProgressBar(android.content.Context ctx, int trackColor, int fillColor, float cornerRadiusPx) {
            super(ctx);
            trackPaint.setColor(trackColor);
            fillPaint.setColor(fillColor);
            cornerRadius = cornerRadiusPx;
        }

        void setColors(int trackColor, int fillColor) {
            if (trackPaint.getColor() != trackColor || fillPaint.getColor() != fillColor) {
                trackPaint.setColor(trackColor);
                fillPaint.setColor(fillColor);
                invalidate();
            }
        }

        void setProgress(float p) {
            float clamped = Math.max(0f, Math.min(1f, p));
            if (Math.abs(clamped - progress) > 0.001f) {
                progress = clamped;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (cornerRadius > 0f) {
                RectF track = new RectF(0, 0, w, h);
                c.drawRoundRect(track, cornerRadius, cornerRadius, trackPaint);
                if (progress > 0f) {
                    float fw = Math.max(h, w * progress);
                    c.drawRoundRect(new RectF(0, 0, Math.min(w, fw), h), cornerRadius, cornerRadius, fillPaint);
                }
            } else {
                c.drawRect(0, 0, w, h, trackPaint);
                if (progress > 0f) {
                    c.drawRect(0, 0, w * progress, h, fillPaint);
                }
            }
        }
    }

    private FrameLayout buildChannelCard() {
        final FrameLayout card = new FrameLayout(this);
        UiMaterials.applyUniformTileMask(card, dp(16));

        // Unified 200dp-cap-aware gesture exclusion is registered on rootView (API 29+)
        if (Build.VERSION.SDK_INT >= 29) {
            card.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
                if (left != oldL || top != oldT || right != oldR || bottom != oldB) {
                    v.post(this::updateSystemGestureExclusions);
                }
            });
        }

        // Layer 0 (Bottom): Parallax "Live TV Reveal" Underlay (GONE at rest for zero overdraw)
        liveRevealUnderlay = new FrameLayout(this);
        liveRevealUnderlay.setBackground(UiMaterials.createSwipeRevealBackground(this, !isLight, false));
        liveRevealUnderlay.setVisibility(View.GONE);

        liveRevealContent = new LinearLayout(this);
        liveRevealContent.setOrientation(LinearLayout.HORIZONTAL);
        liveRevealContent.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        liveRevealContent.setPadding(dp(14), dp(8), dp(14), dp(8));

        liveRevealLogo = new ImageView(this);
        liveRevealLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams rlLp = new LinearLayout.LayoutParams(dp(34), dp(34));
        rlLp.setMarginEnd(dp(10));
        liveRevealContent.addView(liveRevealLogo, rlLp);

        LinearLayout revealTextCol = new LinearLayout(this);
        revealTextCol.setOrientation(LinearLayout.VERTICAL);
        revealTextCol.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        liveRevealTitle = new TextView(this);
        liveRevealTitle.setText("Swipe for Live TV");
        liveRevealTitle.setTextColor(isLight ? 0xFF0F172A : 0xFFF8FAFC);
        liveRevealTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(13.5f, 1.15f));
        liveRevealTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        liveRevealTitle.setSingleLine(true);
        liveRevealTitle.setIncludeFontPadding(false);
        revealTextCol.addView(liveRevealTitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        liveRevealSub = new TextView(this);
        liveRevealSub.setText("Broadcast Tuner");
        liveRevealSub.setTextColor(isLight ? 0xFF0369A1 : 0xFF7DD3FC);
        liveRevealSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(11.5f, 1.15f));
        liveRevealSub.setFontFeatureSettings("tnum");
        liveRevealSub.setSingleLine(true);
        liveRevealSub.setIncludeFontPadding(false);
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rsLp.topMargin = dp(2);
        revealTextCol.addView(liveRevealSub, rsLp);

        liveRevealContent.addView(revealTextCol, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        liveRevealIcon = new ImageView(this);
        liveRevealIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        liveRevealIcon.setImageDrawable(UiMaterials.createTvIconDrawable(isLight ? 0xFF0284C7 : 0xFF38BDF8, false));
        liveRevealIcon.setScaleX(0.88f);
        liveRevealIcon.setScaleY(0.88f);
        LinearLayout.LayoutParams riLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        riLp.setMarginStart(dp(10));
        liveRevealContent.addView(liveRevealIcon, riLp);

        liveRevealUnderlay.addView(liveRevealContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        card.addView(liveRevealUnderlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Layer 1 (Middle): Sliding Foreground Container (opaque recessed OLED bg + content + progress bar)
        chSlidingForeground = new FrameLayout(this);
        chSlidingForeground.setBackground(UiMaterials.createRecessedOledBackground(this, !isLight, CYAN));
        lastOledAccentColor = CYAN;
        lastOledIsDark = !isLight;

        chContentRow = new LinearLayout(this);
        chContentRow.setOrientation(LinearLayout.HORIZONTAL);
        chContentRow.setGravity(Gravity.CENTER_VERTICAL);
        chContentRow.setPadding(dp(12), dp(10), dp(12), dp(10));

        // Left Artwork Slot (fixed 44dp x 44dp, marginEnd 12dp)
        chLogoBox = new FrameLayout(this);
        chLogoBg = new GradientDrawable();
        chLogoBg.setColor(Color.TRANSPARENT);
        chLogoBg.setCornerRadius(dp(10));
        chLogoBox.setBackground(chLogoBg);

        chLogoFallback = new TextView(this);
        chLogoFallback.setTextColor(Color.WHITE);
        chLogoFallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(13f, 1.15f));
        chLogoFallback.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chLogoFallback.setGravity(Gravity.CENTER);
        chLogoBox.addView(chLogoFallback, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        chLogoImg = new ImageView(this);
        chLogoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        chLogoBox.addView(chLogoImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        lLp.setMarginEnd(dp(12));
        chContentRow.addView(chLogoBox, lLp);

        // Center Text Column
        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setGravity(Gravity.CENTER_VERTICAL);

        chNameView = new TextView(this);
        chNameView.setTextColor(isLight ? 0xFF0F172A : 0xFFF8FAFC);
        chNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(15f, 1.15f));
        chNameView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chNameView.setSingleLine(true);
        chNameView.setEllipsize(TextUtils.TruncateAt.END);
        chNameView.setIncludeFontPadding(false);
        infoCol.addView(chNameView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout showRow = new LinearLayout(this);
        showRow.setOrientation(LinearLayout.HORIZONTAL);
        showRow.setGravity(Gravity.CENTER_VERTICAL);

        chShowView = new TextView(this);
        chShowView.setTextColor(isLight ? 0xFF475569 : 0xFF94A3B8);
        chShowView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(12.5f, 1.15f));
        chShowView.setSingleLine(true);
        chShowView.setEllipsize(TextUtils.TruncateAt.END);
        chShowView.setFontFeatureSettings("tnum");
        chShowView.setIncludeFontPadding(false);
        showRow.addView(chShowView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        chShowTimeView = new TextView(this);
        chShowTimeView.setTextColor(isLight ? 0xFF0369A1 : 0xFF7DD3FC);
        chShowTimeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(11.5f, 1.15f));
        chShowTimeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chShowTimeView.setSingleLine(true);
        chShowTimeView.setFontFeatureSettings("tnum");
        chShowTimeView.setIncludeFontPadding(false);
        chShowTimeView.setVisibility(View.GONE);
        LinearLayout.LayoutParams showTimeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        showTimeLp.setMarginStart(dp(6));
        showRow.addView(chShowTimeView, showTimeLp);

        LinearLayout.LayoutParams showLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        showLp.topMargin = dp(2);
        infoCol.addView(showRow, showLp);

        // Floating inset micro-progress bar (1.5dp, pill caps) strictly inside center text column
        int trackCol = isLight ? 0x14000000 : 0x1AFFFFFF;
        int barH = Math.max(2, Math.round(1.5f * getResources().getDisplayMetrics().density));
        chProgressBar = new OledProgressBar(this, trackCol, isLight ? 0x730284C7 : 0x8538BDF8, barH / 2f);
        chProgressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, barH);
        progLp.topMargin = dp(5);
        infoCol.addView(chProgressBar, progLp);

        chContentRow.addView(infoCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Right Action / Meta Slot
        FrameLayout rightSlot = new FrameLayout(this);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.setMarginStart(dp(10));

        chRightMeta = new LinearLayout(this);
        chRightMeta.setOrientation(LinearLayout.VERTICAL);
        chRightMeta.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        LinearLayout badgeLine = new LinearLayout(this);
        badgeLine.setOrientation(LinearLayout.HORIZONTAL);
        badgeLine.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);

        chLiveDot = new View(this);
        chLiveDot.setBackground(UiMaterials.createStandbyRingDrawable(this, !isLight));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(10), dp(10));
        dotLp.setMarginEnd(dp(5));
        badgeLine.addView(chLiveDot, dotLp);

        chBadgeView = new TextView(this);
        chBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(10f, 1.15f));
        chBadgeView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chBadgeView.setLetterSpacing(0.14f);
        chBadgeView.setFontFeatureSettings("tnum");
        chBadgeView.setIncludeFontPadding(false);
        chBadgeView.setBackground(null);
        chBadgeView.setPadding(0, 0, 0, 0);
        badgeLine.addView(chBadgeView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        chRightMeta.addView(badgeLine, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        chNumView = new TextView(this);
        chNumView.setTextColor(isLight ? 0xFF64748B : 0xFF7D8DA3);
        chNumView.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(12f, 1.15f));
        chNumView.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chNumView.setFontFeatureSettings("tnum");
        chNumView.setIncludeFontPadding(false);
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        numLp.topMargin = dp(3);
        chRightMeta.addView(chNumView, numLp);

        rightSlot.addView(chRightMeta, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL));

        // Borderless Swipe-to-Live-TV hint (remaining time + chevron OR chevron + TV)
        chSwipeHint = new LinearLayout(this);
        chSwipeHint.setOrientation(LinearLayout.HORIZONTAL);
        chSwipeHint.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        chSwipeHint.setVisibility(View.GONE);

        chSwipeHintLeft = new TextView(this);
        chSwipeHintLeft.setFontFeatureSettings("tnum");
        chSwipeHintLeft.setSingleLine(true);
        chSwipeHintLeft.setIncludeFontPadding(false);
        chSwipeHint.addView(chSwipeHintLeft, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        chSwipeHintRight = new TextView(this);
        chSwipeHintRight.setFontFeatureSettings("tnum");
        chSwipeHintRight.setSingleLine(true);
        chSwipeHintRight.setIncludeFontPadding(false);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        srLp.setMarginStart(dp(5));
        chSwipeHint.addView(chSwipeHintRight, srLp);

        rightSlot.addView(chSwipeHint, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL));

        // Action Pill (used strictly for Screen Off WAKE button)
        chActionPill = new TextView(this);
        chActionPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(11f, 1.15f));
        chActionPill.setTypeface(Typeface.DEFAULT_BOLD);
        chActionPill.setLetterSpacing(0.03f);
        chActionPill.setFontFeatureSettings("tnum");
        chActionPill.setGravity(Gravity.CENTER);
        chActionPill.setSingleLine(true);
        chActionPill.setMinHeight(dp(28));
        chActionPill.setPadding(dp(10), dp(4), dp(10), dp(4));
        chActionPill.setTextColor(isLight ? 0xFF0F172A : 0xFFE2E8F0);
        chActionPill.setBackground(UiMaterials.createOledActionPill(this, !isLight, CYAN));
        chActionPill.setVisibility(View.GONE);
        UiMaterials.attachKeyPhysics(chActionPill, () -> UiMaterials.hapticPress(this, chActionPill));
        chActionPill.setOnClickListener(v -> handleBannerPillClick());
        rightSlot.addView(chActionPill, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL));

        chContentRow.addView(rightSlot, rLp);
        chSlidingForeground.addView(chContentRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        card.addView(chSlidingForeground, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Layer 2 (Top): Inline Temporary HUD Overlay (zero layout jump)
        chHudOverlay = new LinearLayout(this);
        chHudOverlay.setOrientation(LinearLayout.HORIZONTAL);
        chHudOverlay.setGravity(Gravity.CENTER_VERTICAL);
        chHudOverlay.setPadding(dp(14), dp(10), dp(14), dp(10));
        chHudOverlay.setVisibility(View.GONE);
        chHudOverlay.setAlpha(0f);

        hudIcon = new ImageView(this);
        hudIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams hiLp = new LinearLayout.LayoutParams(dp(24), dp(24));
        hiLp.setMarginEnd(dp(12));
        chHudOverlay.addView(hudIcon, hiLp);

        hudTitle = new TextView(this);
        hudTitle.setTextColor(isLight ? 0xFF0F172A : 0xFFF8FAFC);
        hudTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(14f, 1.15f));
        hudTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        hudTitle.setSingleLine(true);
        hudTitle.setEllipsize(TextUtils.TruncateAt.END);
        chHudOverlay.addView(hudTitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        hudBar = new OledProgressBar(this, isLight ? 0x22000000 : 0x2EFFFFFF, CYAN, dp(3));
        LinearLayout.LayoutParams hbLp = new LinearLayout.LayoutParams(0, dp(6), 1f);
        hbLp.setMarginStart(dp(14));
        hbLp.setMarginEnd(dp(12));
        chHudOverlay.addView(hudBar, hbLp);

        hudValue = new TextView(this);
        hudValue.setTextColor(isLight ? 0xFF0F172A : 0xFFF8FAFC);
        hudValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(18f, 1.15f));
        hudValue.setTypeface(Typeface.DEFAULT_BOLD);
        hudValue.setFontFeatureSettings("tnum");
        hudValue.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        hudValue.setSingleLine(true);
        chHudOverlay.addView(hudValue, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(chHudOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Custom Swipe-to-Live-TV physics with tap preservation
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        card.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private boolean eligible;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX();
                    downY = e.getRawY();
                    swipeDragging = false;
                    swipeArmed = false;
                    boolean canSwipeToLive = (currentBannerMode == 3 || currentBannerMode == 4 || currentBannerMode == 5);
                    boolean canSwipeToPrev = (currentBannerMode == 2 && hasValidPrevChannel());
                    swipeModeIsPrevChannel = canSwipeToPrev;
                    eligible = !swipeCommitting
                            && tv != null
                            && tv.getState() == WebOsClient.State.CONNECTED
                            && (canSwipeToLive || canSwipeToPrev)
                            && (chHudOverlay == null || chHudOverlay.getVisibility() != View.VISIBLE);
                    haptic(v);
                    return true;
                }
                if (action == MotionEvent.ACTION_MOVE) {
                    if (!eligible || swipeCommitting) return true;
                    float dx = e.getRawX() - downX;
                    float dy = e.getRawY() - downY;
                    if (!swipeDragging) {
                        if (dx < -touchSlop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                            swipeDragging = true;
                            peekAnimating = false;
                            if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                            chSlidingForeground.animate().cancel();
                            populateLiveRevealUnderlay(swipeModeIsPrevChannel);
                            liveRevealUnderlay.setBackground(UiMaterials.createSwipeRevealBackground(MainActivity.this, !isLight, false));
                            liveRevealUnderlay.setVisibility(View.VISIBLE);
                            liveRevealTitle.setText(swipeModeIsPrevChannel ? "Swipe for Previous" : "Swipe for Live TV");
                            liveRevealIcon.setScaleX(0.88f);
                            liveRevealIcon.setScaleY(0.88f);
                        } else {
                            return true;
                        }
                    }

                    int cardW = Math.max(1, v.getWidth());
                    float thresholdPx = Math.min(cardW * 0.38f, dp(150));
                    float appliedDx;
                    if (dx >= 0f) {
                        appliedDx = 0f;
                    } else {
                        float absDx = -dx;
                        float linearLimit = thresholdPx * 1.15f;
                        if (absDx <= linearLimit) {
                            appliedDx = -absDx;
                        } else {
                            float extra = absDx - linearLimit;
                            appliedDx = -(linearLimit + extra * 0.32f);
                        }
                        appliedDx = Math.max(-cardW * 0.78f, appliedDx);
                    }

                    chSlidingForeground.setTranslationX(appliedDx);
                    float progress = Math.max(0f, Math.min(1f, -appliedDx / thresholdPx));
                    liveRevealContent.setTranslationX(dp(24) * (1f - progress));
                    liveRevealContent.setAlpha(0.35f + 0.65f * progress);

                    boolean nowArmed = (-appliedDx >= thresholdPx);
                    if (nowArmed != swipeArmed) {
                        swipeArmed = nowArmed;
                        if (nowArmed) {
                            UiMaterials.hapticConfirm(MainActivity.this, v);
                            liveRevealUnderlay.setBackground(UiMaterials.createSwipeRevealBackground(MainActivity.this, !isLight, true));
                            liveRevealTitle.setText(swipeModeIsPrevChannel ? "Release for Previous" : "Release for Live TV");
                            liveRevealIcon.animate().cancel();
                            liveRevealIcon.animate().scaleX(1.12f).scaleY(1.12f).setDuration(110)
                                    .setInterpolator(new OvershootInterpolator(2.0f)).start();
                        } else {
                            UiMaterials.hapticTick(MainActivity.this, v);
                            liveRevealUnderlay.setBackground(UiMaterials.createSwipeRevealBackground(MainActivity.this, !isLight, false));
                            liveRevealTitle.setText(swipeModeIsPrevChannel ? "Swipe for Previous" : "Swipe for Live TV");
                            liveRevealIcon.animate().cancel();
                            liveRevealIcon.animate().scaleX(0.88f).scaleY(0.88f).setDuration(100).start();
                        }
                    }
                    return true;
                }
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    if (swipeDragging) {
                        swipeDragging = false;
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(false);
                        if (action == MotionEvent.ACTION_UP && swipeArmed && !swipeCommitting) {
                            swipeCommitting = true;
                            swipeArmed = false;
                            UiMaterials.hapticConfirm(MainActivity.this, v);
                            if (swipeModeIsPrevChannel) {
                                String targetLabel = !prevChannelName.isEmpty() ? prevChannelName : ("CH " + prevChannelNumber);
                                liveRevealTitle.setText("Switching to " + targetLabel + "…");
                            } else {
                                liveRevealTitle.setText("Switching to Live TV…");
                            }
                            int cardW = Math.max(1, v.getWidth());
                            chSlidingForeground.animate().cancel();
                            chSlidingForeground.animate()
                                    .translationX(-cardW)
                                    .alpha(0f)
                                    .setDuration(180)
                                    .setInterpolator(new DecelerateInterpolator())
                                    .start();
                            if (tv != null) {
                                if (swipeModeIsPrevChannel) {
                                    tv.openChannel(new WebOsClient.EpgChannel(
                                            prevChannelId, prevChannelNumber, prevChannelName, "", false, ""));
                                } else {
                                    tv.switchBackToLiveTv();
                                }
                            }
                            bannerHandler.removeCallbacks(resetSwipeSafetyRunnable);
                            bannerHandler.postDelayed(resetSwipeSafetyRunnable, 1200L);
                        } else {
                            swipeArmed = false;
                            chSlidingForeground.animate().cancel();
                            chSlidingForeground.animate()
                                    .translationX(0f)
                                    .alpha(1f)
                                    .setDuration(220)
                                    .setInterpolator(new OvershootInterpolator(1.1f))
                                    .withEndAction(() -> {
                                        if (!swipeDragging && !swipeCommitting && liveRevealUnderlay != null) {
                                            liveRevealUnderlay.setVisibility(View.GONE);
                                        }
                                    })
                                    .start();
                        }
                        return true;
                    }
                    if (action == MotionEvent.ACTION_UP && !swipeCommitting) {
                        handleBannerCardClick();
                    }
                    return true;
                }
                return false;
            }
        });

        return card;
    }

    private LinearLayout buildKeyboardBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(cardBg(18));
        bar.setPadding(dp(12), dp(6), dp(6), dp(6));

        keyboardInput = new EditText(this);
        keyboardInput.setHint("Type on TV...");
        keyboardInput.setHintTextColor(TEXT_DIM);
        keyboardInput.setTextColor(TEXT);
        keyboardInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        keyboardInput.setBackground(null);
        keyboardInput.setSingleLine(true);
        keyboardInput.setImeOptions(EditorInfo.IME_ACTION_SEND);
        keyboardInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyboardInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (updatingIme) return;
                String next = s != null ? s.toString() : "";
                int common = 0;
                int maxCommon = Math.min(lastSyncedImeText.length(), next.length());
                while (common < maxCommon && lastSyncedImeText.charAt(common) == next.charAt(common)) {
                    common++;
                }
                int delCount = lastSyncedImeText.length() - common;
                String added = next.substring(common);
                lastSyncedImeText = next;
                if (delCount > 0) tv.backspaceText(delCount);
                if (!added.isEmpty()) tv.insertText(added, false);
            }
        });
        keyboardInput.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_DEL
                    && event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && keyboardInput.getText().length() == 0) {
                tv.backspaceText(1);
                return true;
            }
            return false;
        });
        keyboardInput.setOnEditorActionListener((v, actionId, event) -> {
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            submitKeyboardLine();
            return true;
        });
        bar.addView(keyboardInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView delBtn = makeKey("DEL", TEXT_DIM, 12, v -> {
            Editable ed = keyboardInput.getText();
            if (ed != null && ed.length() > 0) {
                ed.delete(ed.length() - 1, ed.length());
            } else {
                tv.backspaceText(1);
            }
        });
        delBtn.setBackground(rippleBg(SURF_ALT, 12));
        bar.addView(delBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));

        TextView enterBtn = makeKey("SEND", CYAN, 12, v -> submitKeyboardLine());
        enterBtn.setBackground(rippleBg(SURF_ALT, 12));
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(dp(56), dp(48));
        eLp.leftMargin = dp(6);
        bar.addView(enterBtn, eLp);
        return bar;
    }

    private void submitKeyboardLine() {
        tv.enterText();
        updatingIme = true;
        lastSyncedImeText = "";
        keyboardInput.setText("");
        updatingIme = false;
    }

    private LinearLayout homeCornerTile, menuCornerTile, backCornerTile, exitCornerTile;
    private TextView screenOffBtn;

    private View buildDpad() {
        FrameLayout card = new FrameLayout(this);
        card.setPadding(0, 0, 0, 0);
        dpadWheelView = new MagicWheelView();
        card.addView(dpadWheelView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        int priNavFg = isLight ? 0xFF0F172A : 0xFFF8FAFC;
        int secNavFg = isLight ? 0xFF334155 : 0xFFCBD5E1;
        homeCornerTile = addDpadCornerBtn(card, IC_HOME, "HOME", "Home", priNavFg, Gravity.TOP | Gravity.START, v -> tv.sendButton("HOME"));
        menuCornerTile = addDpadCornerBtn(card, IC_MENU, "MENU", "Menu", secNavFg, Gravity.TOP | Gravity.END, v -> tv.sendButton("MENU"));
        backCornerTile = addDpadCornerBtn(card, IC_BACK, "BACK", "Back", priNavFg, Gravity.BOTTOM | Gravity.START, v -> tv.sendButton("BACK"));
        exitCornerTile = addDpadCornerBtn(card, IC_EXIT, "EXIT", "Exit", secNavFg, Gravity.BOTTOM | Gravity.END, this::handleExitPressed);
        updateCornerTileInsets();
        return card;
    }

    private void handleExitPressed(View v) {
        boolean guardOn = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE)
                .getBoolean("confirm_exit_double_tap", true);
        boolean connected = tv != null && tv.getState() == WebOsClient.State.CONNECTED;
        if (connected && guardOn && !exitConfirmPending) {
            exitConfirmPending = true;
            UiMaterials.hapticTick(this, v);
            showHudOverlay(makeVectorIcon(IC_EXIT, AMBER),
                    "Tap EXIT again to close TV app", "", -1f, AMBER, AMBER, 1500L);
            bannerHandler.removeCallbacks(clearExitConfirmRunnable);
            bannerHandler.postDelayed(clearExitConfirmRunnable, 1500L);
            return;
        }
        exitConfirmPending = false;
        bannerHandler.removeCallbacks(clearExitConfirmRunnable);
        if (connected && guardOn) {
            UiMaterials.hapticConfirm(this, v);
            hideHudOverlay();
        }
        tv.sendButton("EXIT");
    }

    private void applyAdaptiveLayout() {
        if (contentStackView == null || remotePage == null || epgOpen) return;
        int availH = contentStackView.getHeight();
        if (availH <= 0) return;

        int kbH = (keyboardBar != null && keyboardBar.getVisibility() == View.VISIBLE)
                ? (keyboardBar.getHeight() + dp(8)) : 0;
        int bannerH = dp(68);
        int dockH = dp(80);
        int nominalMidH = dp(210);
        int minMidH = dp(184);
        int nominalGaps = dp(8) + dp(12) + dp(12); // ch + mid + center
        int minGaps = dp(6) + dp(6) + dp(6);
        int nominalDpadH = dp(256); // 252dp wheel + breathing room

        int remainingNominal = availH - kbH - bannerH - dockH - nominalMidH - nominalGaps;
        int targetBannerGap = dp(8);
        int targetMidGap = dp(12);
        int targetCenterGap = dp(12);
        int targetMidH = nominalMidH;

        if (remainingNominal < nominalDpadH) {
            int deficit = nominalDpadH - remainingNominal;
            int gapSavings = nominalGaps - minGaps;
            float gapFrac = Math.min(1f, (float) deficit / Math.max(1, gapSavings));
            targetBannerGap = Math.round(dp(8) - (dp(2) * gapFrac));
            targetMidGap = Math.round(dp(12) - (dp(6) * gapFrac));
            targetCenterGap = Math.round(dp(12) - (dp(6) * gapFrac));

            int afterGaps = availH - kbH - bannerH - dockH - targetMidH
                    - (targetBannerGap + targetMidGap + targetCenterGap);
            if (afterGaps < dp(196)) {
                int midDeficit = Math.min(nominalMidH - minMidH, dp(196) - afterGaps);
                targetMidH = nominalMidH - midDeficit;
            }
        }

        boolean layoutChanged = false;
        if (chLp != null && chLp.bottomMargin != targetBannerGap) {
            chLp.bottomMargin = targetBannerGap;
            channelCard.setLayoutParams(chLp);
            layoutChanged = true;
        }
        if (midRowLp != null && (midRowLp.height != targetMidH || midRowLp.bottomMargin != targetMidGap)) {
            midRowLp.height = targetMidH;
            midRowLp.bottomMargin = targetMidGap;
            if (volRockerView != null && volRockerView.getParent() instanceof View) {
                ((View) volRockerView.getParent()).setLayoutParams(midRowLp);
            }
            layoutChanged = true;
        }
        if (centerLp != null && centerLp.bottomMargin != targetCenterGap) {
            centerLp.bottomMargin = targetCenterGap;
            if (dpadView != null && dpadView.getParent() instanceof View) {
                ((View) dpadView.getParent()).setLayoutParams(centerLp);
            }
            layoutChanged = true;
        }

        int finalCenterH = availH - kbH - bannerH - dockH - targetMidH
                - (targetBannerGap + targetMidGap + targetCenterGap) - dp(2);
        int floorDiam = dp(164);
        int ceilDiam = dp(252);
        int targetDiam = Math.max(floorDiam, Math.min(ceilDiam, finalCenterH - dp(4)));
        int targetMaxR = targetDiam / 2;
        boolean wantCompactCorners = targetDiam < dp(210);
        if (compactCornerTiles != wantCompactCorners) {
            compactCornerTiles = wantCompactCorners;
            updateCornerTileInsets();
        }
        if (dpadWheelView != null && Math.abs(targetMaxR - lastAppliedDpadMaxRadiusPx) >= dp(2)) {
            lastAppliedDpadMaxRadiusPx = targetMaxR;
            dpadWheelView.setMaxRadiusPx(targetMaxR);
        }
        if (layoutChanged) {
            remotePage.requestLayout();
        }
    }

    /**
     * Unified API 29+ system gesture exclusion respecting Android's hard 200dp per-edge budget:
     * - Left edge: up to 184dp covering VOL rocker touch bounds.
     * - Right edge: 68dp OLED banner + up to 124dp centered on CH rocker (total <= 192dp <= 200dp).
     */
    private void updateSystemGestureExclusions() {
        if (Build.VERSION.SDK_INT < 29 || rootView == null) return;
        if (epgOpen || rootView.getWidth() <= 0 || rootView.getHeight() <= 0) {
            if (!"empty".equals(lastGestureKey)) {
                lastGestureKey = "empty";
                rootView.setSystemGestureExclusionRects(Collections.emptyList());
            }
            return;
        }
        int rootW = rootView.getWidth();
        int rootH = rootView.getHeight();
        List<android.graphics.Rect> rects = new ArrayList<>(3);

        // Left edge budget: max 184dp covering VOL rocker
        if (volRockerView != null && volRockerView.getWidth() > 0 && volRockerView.getHeight() > 0) {
            android.graphics.Rect vr = rectInAncestor(volRockerView, rootView);
            int maxLeftH = dp(184);
            int h = Math.min(vr.height(), maxLeftH);
            int cy = vr.centerY();
            int top = Math.max(0, cy - h / 2);
            int bot = Math.min(rootH, top + h);
            rects.add(new android.graphics.Rect(0, top, Math.min(rootW, Math.max(dp(56), vr.right)), bot));
        }

        // Right edge budget: 68dp OLED banner + 124dp CH rocker = 192dp <= 200dp
        int rightUsed = 0;
        if (channelCard != null && channelCard.getWidth() > 0 && channelCard.getHeight() > 0) {
            android.graphics.Rect br = rectInAncestor(channelCard, rootView);
            int bh = Math.min(br.height(), dp(68));
            int cy = br.centerY();
            int top = Math.max(0, cy - bh / 2);
            int bot = Math.min(rootH, top + bh);
            rects.add(new android.graphics.Rect(Math.max(0, br.right - dp(56)), top, rootW, bot));
            rightUsed += (bot - top);
        }
        if (chRockerView != null && chRockerView.getWidth() > 0 && chRockerView.getHeight() > 0) {
            android.graphics.Rect cr = rectInAncestor(chRockerView, rootView);
            int maxChH = Math.min(dp(124), Math.max(0, dp(200) - rightUsed));
            if (maxChH > 0) {
                int h = Math.min(cr.height(), maxChH);
                int cy = cr.centerY();
                int top = Math.max(0, cy - h / 2);
                int bot = Math.min(rootH, top + h);
                rects.add(new android.graphics.Rect(Math.max(0, Math.min(cr.left, rootW - dp(56))), top, rootW, bot));
            }
        }

        StringBuilder sb = new StringBuilder();
        for (android.graphics.Rect r : rects) {
            sb.append(r.left).append(',').append(r.top).append(',').append(r.right).append(',').append(r.bottom).append(';');
        }
        String key = sb.toString();
        if (!key.equals(lastGestureKey)) {
            lastGestureKey = key;
            rootView.setSystemGestureExclusionRects(rects);
        }
    }

    private static android.graphics.Rect rectInAncestor(View child, View ancestor) {
        android.graphics.Rect r = new android.graphics.Rect(0, 0, child.getWidth(), child.getHeight());
        if (ancestor instanceof ViewGroup) {
            try {
                ((ViewGroup) ancestor).offsetDescendantRectToMyCoords(child, r);
            } catch (IllegalArgumentException ignored) {}
        }
        return r;
    }

    private void updateCornerTileInsets() {
        int topM = dp(2);
        int sideM = dp(0);
        int tileW = compactCornerTiles ? dp(50) : dp(54);
        int tileH = compactCornerTiles ? dp(44) : dp(48);
        LinearLayout[] tiles = {homeCornerTile, menuCornerTile, backCornerTile, exitCornerTile};
        for (LinearLayout t : tiles) {
            if (t != null && t.getLayoutParams() instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) t.getLayoutParams();
                lp.width = tileW;
                lp.height = tileH;
                lp.setMargins(sideM, topM, sideM, topM);
                t.setLayoutParams(lp);
            }
        }
    }

    private LinearLayout addDpadCornerBtn(FrameLayout parent, int icon, String label, String a11yDesc,
                                          int fg, int gravity, View.OnClickListener click) {
        LinearLayout tile = makeNavTile(icon, label, fg, click);
        tile.setContentDescription(a11yDesc);
        tile.setBackground(UiMaterials.createKeycapDrawable(this, isLight, 12, false));
        UiMaterials.applyKeyElevation(this, tile);
        UiMaterials.attachKeyPhysics(tile, () -> UiMaterials.hapticPress(this, tile));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(54), dp(48), gravity);
        lp.setMargins(dp(0), dp(2), dp(0), dp(2));
        parent.addView(tile, lp);
        return tile;
    }

    /** Glossy Magic Remote wheel + D-pad ring adapted to LG Remote's dark/light palette. */
    private final class MagicWheelView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint brushPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bevelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wellPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wheelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ridgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ridgeHiPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint wheelRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private int activeZone = -1; // 0=UP, 1=RIGHT, 2=DOWN, 3=LEFT, 4=OK
        private float downY, lastY, ribPhase = 0f;
        private final android.widget.OverScroller scroller = new android.widget.OverScroller(getContext());
        private android.view.VelocityTracker velTracker;
        private int lastFlingY = 0;
        private final Runnable flingRunnable = new Runnable() {
            @Override
            public void run() {
                if (scroller.computeScrollOffset()) {
                    int curY = scroller.getCurrY();
                    int dy = curY - lastFlingY;
                    lastFlingY = curY;
                    ribPhase += dy;
                    if (Math.abs(dy) >= dp(8)) {
                        UiMaterials.hapticTick(getContext(), MagicWheelView.this);
                        tv.scrollPointer(dy > 0 ? 1 : -1);
                    }
                    invalidate();
                    postOnAnimation(this);
                }
            }
        };
        private boolean scrolled;
        private int maxRadiusPx = dp(126);
        private AccessibilityNodeProvider a11yProvider;

        void setMaxRadiusPx(int px) {
            int clamped = Math.max(dp(82), Math.min(dp(126), px));
            if (clamped != maxRadiusPx) {
                maxRadiusPx = clamped;
                if (getWidth() > 0 && getHeight() > 0) {
                    updateShaders(getWidth(), getHeight());
                }
                invalidate();
            }
        }

        private float computeOuterRadius(int w, int h) {
            float cx = w / 2f, cy = h / 2f;
            float avail = Math.min(cx - dp(22), cy - dp(2));
            return Math.max(dp(82), Math.min(avail, maxRadiusPx));
        }

        private void updateShaders(int w, int h) {
            float cx = w / 2f, cy = h / 2f;
            float r = computeOuterRadius(w, h);
            float scale = Math.min(1f, r / Math.max(1f, dp(126)));
            int[] sweep = isLight
                    ? new int[]{0xFFE2E8F0, 0xFFFFFFFF, 0xFFCBD5E1, 0xFFF8FAFC, 0xFFE2E8F0}
                    : new int[]{0xFF1D222B, 0xFF3E4756, 0xFF181C23, 0xFF495466, 0xFF1D222B};
            SweepGradient sg = new SweepGradient(cx, cy, sweep, null);
            Matrix m = new Matrix();
            m.postRotate(-45f, cx, cy);
            sg.setLocalMatrix(m);
            ringPaint.setShader(sg);
            bevelPaint.setColor(isLight ? STROKE : 0xFF556175);

            float wellR = dp(57) * scale;
            wellPaint.setShader(new RadialGradient(cx, cy, wellR,
                    isLight ? new int[]{0xFFF1F5F9, 0xFFCBD5E1} : new int[]{0xFF171B24, 0xFF080A0E},
                    new float[]{0.35f, 1f}, Shader.TileMode.CLAMP));

            float ww = dp(23) * scale;
            wheelPaint.setShader(new LinearGradient(cx - ww, cy, cx + ww, cy,
                    new int[]{0xFF6E1414, 0xFFDC2626, 0xFFF87171, 0xFFB91C1C, 0xFF5C1010},
                    new float[]{0f, 0.24f, 0.38f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        }

        MagicWheelView() {
            super(MainActivity.this);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            bevelPaint.setStyle(Paint.Style.STROKE);
            bevelPaint.setColor(STROKE);
            wellPaint.setColor(isLight ? 0xFFCBD5E1 : 0xFF151F30);
            ridgePaint.setColor(0xB858061C);
            ridgePaint.setStrokeCap(Paint.Cap.ROUND);
            ridgeHiPaint.setColor(0x38FFFFFF);
            ridgeHiPaint.setStrokeCap(Paint.Cap.ROUND);
            wheelRimPaint.setStyle(Paint.Style.STROKE);
            wheelRimPaint.setColor(0x55FDA4AF);
            arrowPaint.setColor(isLight ? 0xFF334155 : 0xFFCBD5E1);
            arrowPaint.setStyle(Paint.Style.FILL);
            activePaint.setColor(RIPPLE_COLOR);
        }

        @Override
        public AccessibilityNodeProvider getAccessibilityNodeProvider() {
            if (a11yProvider == null) {
                a11yProvider = new AccessibilityNodeProvider() {
                    private final String[] labels = {"Up", "Right", "Down", "Left", "OK"};
                    private final String[] buttons = {"UP", "RIGHT", "DOWN", "LEFT", "ENTER"};

                    @Override
                    public AccessibilityNodeInfo createAccessibilityNodeInfo(int virtualViewId) {
                        if (virtualViewId == HOST_VIEW_ID) {
                            AccessibilityNodeInfo host = AccessibilityNodeInfo.obtain(MagicWheelView.this);
                            onInitializeAccessibilityNodeInfo(host);
                            host.setContentDescription("D-Pad navigation wheel");
                            for (int i = 0; i < 5; i++) {
                                host.addChild(MagicWheelView.this, i + 1);
                            }
                            return host;
                        }
                        int idx = virtualViewId - 1;
                        if (idx < 0 || idx >= 5) return null;
                        AccessibilityNodeInfo node = AccessibilityNodeInfo.obtain(MagicWheelView.this, virtualViewId);
                        node.setParent(MagicWheelView.this);
                        node.setPackageName(getContext().getPackageName());
                        node.setClassName(Button.class.getName());
                        node.setContentDescription(labels[idx]);
                        node.setClickable(true);
                        node.setFocusable(true);
                        node.setEnabled(true);
                        node.setVisibleToUser(getVisibility() == View.VISIBLE);
                        node.addAction(AccessibilityNodeInfo.ACTION_CLICK);

                        int w = getWidth(), h = getHeight();
                        int cx = w / 2, cy = h / 2;
                        int r = Math.round(computeOuterRadius(w, h));
                        int d = Math.round(r * 0.72f);
                        int box = Math.max(dp(26), Math.round(r * 0.28f));
                        android.graphics.Rect local;
                        if (idx == 0) local = new android.graphics.Rect(cx - box, cy - d - box, cx + box, cy - d + box);
                        else if (idx == 1) local = new android.graphics.Rect(cx + d - box, cy - box, cx + d + box, cy + box);
                        else if (idx == 2) local = new android.graphics.Rect(cx - box, cy + d - box, cx + box, cy + d + box);
                        else if (idx == 3) local = new android.graphics.Rect(cx - d - box, cy - box, cx - d + box, cy + box);
                        else {
                            int okR = Math.round(r * 0.42f);
                            local = new android.graphics.Rect(cx - okR, cy - okR, cx + okR, cy + okR);
                        }
                        node.setBoundsInParent(local);
                        int[] loc = new int[2];
                        getLocationOnScreen(loc);
                        android.graphics.Rect screen = new android.graphics.Rect(
                                local.left + loc[0], local.top + loc[1],
                                local.right + loc[0], local.bottom + loc[1]);
                        node.setBoundsInScreen(screen);
                        return node;
                    }

                    @Override
                    public boolean performAction(int virtualViewId, int action, Bundle arguments) {
                        if (action == AccessibilityNodeInfo.ACTION_CLICK && virtualViewId >= 1 && virtualViewId <= 5) {
                            haptic(MagicWheelView.this);
                            tv.sendButton(buttons[virtualViewId - 1]);
                            return true;
                        }
                        return performAccessibilityAction(action, arguments);
                    }
                };
            }
            return a11yProvider;
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            updateShaders(w, h);
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = computeOuterRadius(getWidth(), getHeight());
            if (r <= 0) return;
            float scale = Math.min(1f, r / Math.max(1f, dp(126)));

            c.drawCircle(cx, cy, r, ringPaint);
            bevelPaint.setStrokeWidth(dp(1));
            c.drawCircle(cx, cy, r, bevelPaint);

            if (activeZone >= 0 && activeZone <= 3) {
                RectF arcRect = new RectF(cx - r, cy - r, cx + r, cy + r);
                float start = activeZone == 0 ? 225f : activeZone == 1 ? 315f : activeZone == 2 ? 45f : 135f;
                c.drawArc(arcRect, start, 90f, true, activePaint);
            }

            // Deep recessed center well scaled proportionally
            float wellR = dp(57) * scale;
            c.drawCircle(cx, cy, wellR, wellPaint);
            Paint wellRim = new Paint(Paint.ANTI_ALIAS_FLAG);
            wellRim.setStyle(Paint.Style.STROKE);
            wellRim.setStrokeWidth(dp(2));
            wellRim.setColor(isLight ? 0xFF94A3B8 : 0xFF3D4657);
            c.drawCircle(cx, cy, wellR, wellRim);
            wellRim.setStyle(Paint.Style.STROKE);
            wellRim.setStrokeWidth(dp(1));
            wellRim.setColor(isLight ? STROKE : 0xFF0A0D14);
            c.drawCircle(cx, cy, wellR, wellRim);

            // Directional chevrons centered on the brushed metallic ring
            float d = r * 0.74f;
            float a = Math.max(dp(4), r * 0.052f);
            drawChevron(c, cx, cy - d, a, 0);
            drawChevron(c, cx + d, cy, a, 1);
            drawChevron(c, cx, cy + d, a, 2);
            drawChevron(c, cx - d, cy, a, 3);

            // 3D Cylindrical Crimson Knurled Wheel scaled proportionally
            float ww = dp(23) * scale;
            float wh = dp(42) * scale;
            RectF pill = new RectF(cx - ww, cy - wh, cx + ww, cy + wh);
            Paint drop = new Paint(Paint.ANTI_ALIAS_FLAG);
            drop.setColor(0x99000000);
            c.drawRoundRect(new RectF(pill.left, pill.top + dp(3) * scale, pill.right, pill.bottom + dp(3) * scale), ww, ww, drop);
            c.drawRoundRect(pill, ww, ww, wheelPaint);

            float grooveW = Math.max(1.5f, dp(2) * scale);
            ridgePaint.setColor(0xFF3F0707);
            ridgePaint.setStrokeWidth(grooveW);
            ridgeHiPaint.setColor(0xFFFCA5A5);
            ridgeHiPaint.setStrokeWidth(Math.max(1f, dp(1) * scale));
            float step = (wh * 1.7f) / 11f;
            float phaseOffset = ((ribPhase % step) + step) % step;
            for (int k = -5; k <= 5; k++) {
                float ry = cy + k * step + phaseOffset - step * 0.5f;
                if (ry < cy - wh + dp(5) * scale || ry > cy + wh - dp(5) * scale) continue;
                float halfW = ww * 0.68f;
                c.drawLine(cx - halfW, ry, cx + halfW, ry, ridgePaint);
                c.drawLine(cx - halfW, ry + grooveW, cx + halfW, ry + grooveW, ridgeHiPaint);
            }

            if (activeZone == 4) {
                c.drawRoundRect(pill, ww, ww, activePaint);
            }
        }

        private void drawChevron(Canvas c, float x, float y, float s, int dir) {
            Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
            cp.setColor(arrowPaint.getColor());
            cp.setStyle(Paint.Style.STROKE);
            cp.setStrokeWidth(Math.max(3f, dp(2)));
            cp.setStrokeCap(Paint.Cap.ROUND);
            cp.setStrokeJoin(Paint.Join.ROUND);
            Path p = new Path();
            if (dir == 0) {
                p.moveTo(x - s, y + s * 0.45f); p.lineTo(x, y - s * 0.55f); p.lineTo(x + s, y + s * 0.45f);
            } else if (dir == 2) {
                p.moveTo(x - s, y - s * 0.45f); p.lineTo(x, y + s * 0.55f); p.lineTo(x + s, y - s * 0.45f);
            } else if (dir == 1) {
                p.moveTo(x - s * 0.45f, y - s); p.lineTo(x + s * 0.55f, y); p.lineTo(x - s * 0.45f, y + s);
            } else {
                p.moveTo(x + s * 0.45f, y - s); p.lineTo(x - s * 0.55f, y); p.lineTo(x + s * 0.45f, y + s);
            }
            c.drawPath(p, cp);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy);
            float dx = e.getX() - cx, dy = e.getY() - cy;
            float dist = (float) Math.hypot(dx, dy);

            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                float outerR = computeOuterRadius(getWidth(), getHeight());
                float scale = Math.min(1f, outerR / Math.max(1f, dp(126)));
                downY = lastY = e.getY();
                scrolled = false;
                if (dist < outerR * 0.48f || (Math.abs(dx) <= dp(23) * scale && Math.abs(dy) <= outerR * 0.48f)) {
                    activeZone = 4;
                } else if (dist <= outerR + dp(8)) {
                    if (Math.abs(dx) > Math.abs(dy)) activeZone = dx > 0 ? 1 : 3;
                    else activeZone = dy > 0 ? 2 : 0;
                } else {
                    activeZone = -1;
                }
                invalidate();
                if (activeZone != -1) {
                    haptic(this);
                    return true;
                }
                return false;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (activeZone == 4 && Math.abs(e.getY() - downY) > dp(6)) {
                    scrolled = true;
                    float step = e.getY() - lastY;
                    if (Math.abs(step) >= dp(22)) {
                        hapticTick(this);
                        tv.scrollPointer(step > 0 ? 1 : -1);
                        lastY = e.getY();
                    }
                }
                return true;
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                if (!scrolled && activeZone != -1) {
                    if (activeZone == 4) tv.sendButton("ENTER");
                    else if (activeZone == 0) tv.sendButton("UP");
                    else if (activeZone == 1) tv.sendButton("RIGHT");
                    else if (activeZone == 2) tv.sendButton("DOWN");
                    else if (activeZone == 3) tv.sendButton("LEFT");
                }
                activeZone = -1;
                invalidate();
                return true;
            } else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                activeZone = -1;
                invalidate();
                return true;
            }
            return super.onTouchEvent(e);
        }
    }

    private View buildTouchpad() {
        FrameLayout pad = new FrameLayout(this);
        pad.setBackground(touchpadBg(26));
        pad.setContentDescription("Touchpad. Drag to move cursor, tap to click, two-finger scroll");

        TextView hint = new TextView(this);
        hint.setText("Touchpad\nDrag to move cursor • Tap to click • 2-finger scroll");
        hint.setTextColor(HINT_COLOR);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setLineSpacing(dp(3), 1f);
        hint.setGravity(Gravity.CENTER);
        pad.addView(hint, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        final float[] spot = new float[]{-1f, -1f, 0f}; // x, y, rippleRadius
        final Paint spotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint ripplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        ripplePaint.setStyle(Paint.Style.STROKE);
        ripplePaint.setStrokeWidth(dp(2));
        final View spotlight = new View(this) {
            @Override
            protected void onDraw(Canvas c) {
                if (spot[0] >= 0f && spot[1] >= 0f) {
                    spotPaint.setShader(new RadialGradient(spot[0], spot[1], dp(56),
                            new int[]{0x2838BDF8, 0x0038BDF8}, null, Shader.TileMode.CLAMP));
                    c.drawCircle(spot[0], spot[1], dp(56), spotPaint);
                }
                if (spot[2] > 0f) {
                    int alpha = Math.max(0, Math.min(255, (int) (200 * (1f - spot[2] / dp(42)))));
                    ripplePaint.setColor((alpha << 24) | 0x38BDF8);
                    c.drawCircle(spot[0], spot[1], spot[2], ripplePaint);
                    if (spot[2] < dp(42)) {
                        spot[2] += dp(4);
                        postInvalidateOnAnimation();
                    } else {
                        spot[2] = 0f;
                        spot[0] = -1f;
                    }
                }
            }
        };
        pad.addView(spotlight, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView padKbBtn = makeIconRoundBtn(IC_KEYBOARD, 34, SURF_ALT, TEXT, v -> toggleKeyboard());
        FrameLayout.LayoutParams padKbLp = new FrameLayout.LayoutParams(
                dp(34), dp(34), Gravity.TOP | Gravity.END);
        padKbLp.topMargin = dp(10);
        padKbLp.rightMargin = dp(10);
        pad.addView(padKbBtn, padKbLp);

        pad.setOnTouchListener(new View.OnTouchListener() {
            private float lastX, lastY, downX, downY;
            private long downTime;
            private boolean moved;
            private float scrollAccum;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                int action = e.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    lastX = downX = e.getX();
                    lastY = downY = e.getY();
                    downTime = System.currentTimeMillis();
                    moved = false;
                    scrollAccum = 0;
                    spot[0] = downX;
                    spot[1] = downY;
                    spot[2] = 0f;
                    spotlight.invalidate();
                    return true;
                } else if (action == MotionEvent.ACTION_POINTER_DOWN) {
                    lastX = e.getX();
                    lastY = e.getY();
                    return true;
                } else if (action == MotionEvent.ACTION_POINTER_UP) {
                    int remIdx = (e.getActionIndex() == 0 && e.getPointerCount() > 1) ? 1 : 0;
                    lastX = e.getX(remIdx);
                    lastY = e.getY(remIdx);
                    return true;
                } else if (action == MotionEvent.ACTION_MOVE) {
                    float dx = e.getX() - lastX;
                    float dy = e.getY() - lastY;
                    lastX = e.getX();
                    lastY = e.getY();
                    if (Math.hypot(e.getX() - downX, e.getY() - downY) > dp(6)) {
                        moved = true;
                    }
                    if (e.getPointerCount() >= 2) {
                        scrollAccum += dy;
                        if (Math.abs(scrollAccum) > dp(12)) {
                            hapticTick(v);
                            tv.scrollPointer(scrollAccum > 0 ? 1 : -1);
                            scrollAccum = 0;
                        }
                    } else if (moved) {
                        tv.movePointer(dx * 1.4f, dy * 1.4f);
                    }
                    spot[0] = e.getX();
                    spot[1] = e.getY();
                    spotlight.invalidate();
                    return true;
                } else if (action == MotionEvent.ACTION_UP) {
                    if (!moved && (System.currentTimeMillis() - downTime) < 280) {
                        spot[2] = dp(6);
                        spotlight.invalidate();
                        haptic(v);
                        tv.clickPointer();
                    } else {
                        spot[0] = -1f;
                        spotlight.invalidate();
                    }
                    return true;
                }
                return false;
            }
        });
        return pad;
    }

    private void setPadMode(boolean pad) {
        setCenterTabMode(pad ? 1 : 0);
    }

    private void setCenterTabMode(int mode) {
        if (mode < 0 || mode > 2) mode = 0;
        centerTabMode = mode;
        padMode = (mode == 1);
        final View[] views = {dpadView, touchpadView, extraPanelView};
        for (int i = 0; i < views.length; i++) {
            final View v = views[i];
            if (v == null) continue;
            if (i == mode) {
                if (v.getVisibility() != View.VISIBLE) {
                    v.setAlpha(0f);
                    v.setVisibility(View.VISIBLE);
                    v.animate().alpha(1f).setDuration(120).start();
                } else {
                    v.setAlpha(1f);
                }
                if (i == 1) v.requestLayout();
            } else if (v.getVisibility() == View.VISIBLE) {
                v.animate().alpha(0f).setDuration(120).withEndAction(() -> {
                    if (centerTabMode != getIndexForCenterView(v)) {
                        v.setVisibility(View.GONE);
                    }
                }).start();
            }
        }
        styleModeTab(modeDpadBtn, mode == 0);
        styleModeTab(modePadBtn, mode == 1);
        styleModeTab(modeExtraBtn, mode == 2);
    }

    private int getIndexForCenterView(View v) {
        if (v == dpadView) return 0;
        if (v == touchpadView) return 1;
        if (v == extraPanelView) return 2;
        return -1;
    }

    private View buildExtraPanel() {
        FrameLayout wrapper = new FrameLayout(this);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setGravity(Gravity.CENTER);
        grid.setPadding(dp(16), dp(8), dp(16), dp(8));

        // Row 1: LG Color Keys
        LinearLayout r1 = new LinearLayout(this);
        r1.setOrientation(LinearLayout.HORIZONTAL);
        addExtraColorKey(r1, "RED", "Red button", 0xFFEF4444, v -> tv.sendButton("RED"), false);
        addExtraColorKey(r1, "GREEN", "Green button", 0xFF22C55E, v -> tv.sendButton("GREEN"), true);
        addExtraColorKey(r1, "YELLOW", "Yellow button", 0xFFEAB308, v -> tv.sendButton("YELLOW"), true);
        addExtraColorKey(r1, "BLUE", "Blue button", 0xFF3B82F6, v -> tv.sendButton("BLUE"), true);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.bottomMargin = dp(8);
        grid.addView(r1, r1Lp);

        // Row 2: TV System & AV Controls
        LinearLayout r2 = new LinearLayout(this);
        r2.setOrientation(LinearLayout.HORIZONTAL);
        addExtraTextKey(r2, "ALL APPS", "All TV apps", v -> showAllAppsDialog(), false);
        addExtraTextKey(r2, "TV SETUP", "TV setup", v -> {
            if (tv != null && tv.isConnected()) {
                tv.launchApp("com.palm.app.settings");
            } else {
                tv.sendButton("MENU");
            }
        }, true);
        addExtraTextKey(r2, "AUDIO", "Audio output", v -> showPresetModeDialog(
                "Audio Output", "Tap to switch speaker • Long-press toggles TV Spk ↔ ARC",
                SOUND_OUTPUTS, tv.getSoundOutput(),
                (k, t) -> tv.setSoundOutput(k, t)), true);
        addExtraTextKey(r2, "PICTURE", "Picture mode", v -> showPresetModeDialog(
                "Picture Mode", "Tap to switch preset • Long-press toggles Filmmaker ↔ Game",
                PICTURE_MODES, tv.getPictureMode(),
                (k, t) -> tv.setPictureMode(k, t)), true);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.bottomMargin = dp(8);
        grid.addView(r2, r2Lp);

        // Row 3: Quick Shortcuts
        LinearLayout r3 = new LinearLayout(this);
        r3.setOrientation(LinearLayout.HORIZONTAL);
        addExtraTextKey(r3, "OPEN URL", "Open URL on TV", v -> showOpenUrlDialog(), false);
        addExtraTextKey(r3, "KEYBOARD", "TV keyboard", v -> setKeyboardVisible(true, false), true);
        addExtraTextKey(r3, "LAST CH", "Last channel", v -> {
            if (prevChannelId.isEmpty() && prevChannelNumber.isEmpty()) {
                UiMaterials.hapticReject(this, v);
                showHudOverlay(UiMaterials.createTvIconDrawable(AMBER, false),
                        "No previous channel", "", -1f, AMBER, AMBER);
            } else {
                String targetLabel = !prevChannelName.isEmpty() ? prevChannelName : ("CH " + prevChannelNumber);
                showHudOverlay(UiMaterials.createTvIconDrawable(CYAN, false),
                        "Switching to " + targetLabel, "", -1f, CYAN, CYAN);
                tv.openChannel(new WebOsClient.EpgChannel(
                        prevChannelId, prevChannelNumber, prevChannelName, "", false, ""));
            }
        }, true);
        addExtraTextKey(r3, "INPUTS", "HDMI inputs", v -> showInputPickerDialog(), true);
        grid.addView(r3, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        wrapper.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return wrapper;
    }

    private void addExtraColorKey(LinearLayout row, String label, String a11yDesc, int dotColor,
                                  View.OnClickListener click, boolean leftMargin) {
        LinearLayout btn = new LinearLayout(this);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER);
        btn.setContentDescription(a11yDesc);
        btn.setBackground(UiMaterials.createKeycapDrawable(this, isLight, 12, false));
        UiMaterials.attachKeyPhysics(btn, () -> UiMaterials.hapticPress(this, btn));
        btn.setOnClickListener(click);

        View dot = new View(this);
        dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(dotColor);
        dot.setBackground(dotBg);
        btn.addView(dot, new LinearLayout.LayoutParams(dp(7), dp(7)));

        TextView tvLbl = new TextView(this);
        tvLbl.setText(label);
        tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(10.5f, 1.15f));
        tvLbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tvLbl.setTextColor(isLight ? TEXT : 0xFFE6ECF5);
        tvLbl.setSingleLine(true);
        tvLbl.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.leftMargin = dp(5);
        btn.addView(tvLbl, lLp);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        if (leftMargin) lp.leftMargin = dp(8);
        row.addView(btn, lp);
    }

    private void addExtraTextKey(LinearLayout row, String label, String a11yDesc,
                                 View.OnClickListener click, boolean leftMargin) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setContentDescription(a11yDesc);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(10.5f, 1.15f));
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        btn.setTextColor(isLight ? TEXT : 0xFFE6ECF5);
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        btn.setPadding(dp(2), 0, dp(2), 0);
        btn.setBackground(UiMaterials.createKeycapDrawable(this, isLight, 12, false));
        UiMaterials.attachKeyPhysics(btn, () -> UiMaterials.hapticPress(this, btn));
        btn.setOnClickListener(click);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        if (leftMargin) lp.leftMargin = dp(8);
        row.addView(btn, lp);
    }

    private void showAllAppsDialog() {
        if (tv != null && tv.isConnected()) {
            tv.refreshLaunchPoints();
        }
        showAppPickerDialog("All TV Apps", "Tap any app to launch on TV", app -> tv.launch(app));
    }

    private void showAppPickerDialog(String dialogTitle, String subtitle,
            final java.util.function.Consumer<WebOsClient.AppItem> onPicked) {
        List<WebOsClient.AppItem> source = new ArrayList<>();
        if (tv != null) {
            List<WebOsClient.AppItem> live = tv.getCachedApps();
            if (live != null && !live.isEmpty()) source.addAll(live);
        }
        if (source.isEmpty()) {
            source.addAll(allLaunchPointsCache);
        }
        if (source.isEmpty()) {
            source.addAll(loadAppsListFromPref(PREF_CACHED_LAUNCH_POINTS));
        }
        java.util.Collections.sort(source, (a, b) -> {
            String la = a.label != null ? a.label : "";
            String lb = b.label != null ? b.label : "";
            return la.compareToIgnoreCase(lb);
        });
        final List<WebOsClient.AppItem> allApps = source;

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(SURF_TOP);
        bg.setStroke(dp(1), STROKE);
        sheet.setBackground(bg);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(dialogTitle);
        title.setTextColor(TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(this);
            sub.setText(subtitle);
            sub.setTextColor(TEXT_DIM);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            titleCol.addView(sub);
        }
        hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView closeX = new TextView(this);
        closeX.setText("✕");
        closeX.setContentDescription("Close");
        closeX.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        closeX.setTextColor(TEXT_DIM);
        closeX.setGravity(Gravity.CENTER);
        closeX.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(closeX, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(10);
        sheet.addView(hdr, hdrLp);

        // Lightweight search filter
        EditText search = new EditText(this);
        search.setHint("Search apps…");
        search.setHintTextColor(HINT_COLOR);
        search.setTextColor(TEXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        search.setSingleLine(true);
        search.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable sBg = new GradientDrawable();
        sBg.setCornerRadius(dp(12));
        sBg.setColor(SURF_ALT);
        sBg.setStroke(dp(1), STROKE);
        search.setBackground(sBg);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = dp(10);
        sheet.addView(search, sLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        final Runnable[] renderRef = new Runnable[1];
        final String[] filterRef = {""};
        renderRef[0] = () -> {
            list.removeAllViews();
            String q = filterRef[0].trim().toLowerCase(java.util.Locale.US);
            int shown = 0;
            for (final WebOsClient.AppItem app : allApps) {
                if (app == null || app.isInput) continue;
                String lbl = app.label == null ? "" : app.label;
                String id = app.id == null ? "" : app.id;
                if (!q.isEmpty() && !lbl.toLowerCase(java.util.Locale.US).contains(q)
                        && !id.toLowerCase(java.util.Locale.US).contains(q)) {
                    continue;
                }
                shown++;
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(12), dp(8));
                row.setBackground(rippleBg(SURF_ALT, 12));

                ImageView ic = new ImageView(this);
                appIconResolver.bindAppIcon(ic, app, dp(8));
                row.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));

                LinearLayout txtCol = new LinearLayout(this);
                txtCol.setOrientation(LinearLayout.VERTICAL);
                TextView name = new TextView(this);
                name.setText(lbl.isEmpty() ? id : lbl);
                name.setTextColor(TEXT);
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                name.setTypeface(Typeface.DEFAULT_BOLD);
                name.setSingleLine(true);
                name.setEllipsize(TextUtils.TruncateAt.END);
                txtCol.addView(name);
                LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                nLp.leftMargin = dp(12);
                row.addView(txtCol, nLp);

                row.setOnClickListener(v -> {
                    UiMaterials.hapticConfirm(this, v);
                    if (onPicked != null) onPicked.accept(app);
                    dlg.dismiss();
                });
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(6);
                list.addView(row, rLp);
            }
            if (shown == 0) {
                TextView empty = new TextView(this);
                empty.setText(allApps.isEmpty()
                        ? "No apps cached yet — connect to TV and try again"
                        : "No apps match \"" + filterRef[0].trim() + "\"");
                empty.setTextColor(TEXT_DIM);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                empty.setPadding(dp(4), dp(16), dp(4), dp(16));
                list.addView(empty);
            }
        };
        renderRef[0].run();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                filterRef[0] = s == null ? "" : s.toString();
                renderRef[0].run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        scroll.addView(list);
        int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.55f);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.min(maxH, dp(420))));

        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    private LinearLayout buildCompactMidBar() {
        LinearLayout stack = new LinearLayout(this);
        stack.setOrientation(LinearLayout.VERTICAL);

        // Row 1: INFO | SUB | SCREEN OFF
        LinearLayout topPill = makeStadiumPillRow();
        TextView infoBtn = makePillKey("INFO", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> tv.sendButton("INFO"));
        infoBtn.setContentDescription("Info");
        topPill.addView(infoBtn, weightLp(0, 1f, dp(3)));

        TextView subBtn = makePillKey("SUB", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> tv.sendButton("CC"));
        subBtn.setContentDescription("Subtitles");
        topPill.addView(subBtn, weightLp(dp(3), 1f, dp(3)));

        screenOffBtn = makePillKey("SCREEN OFF", isLight ? TEXT : 0xFFE6ECF5, 10.5f, v -> {
            tv.toggleScreenOff();
            boolean off = tv.isScreenOff();
            UiMaterials.hapticToggle(this, v, off);
            syncScreenOffBtnVisual();
            showScreenStateHud(off);
            renderBanner();
        });
        screenOffBtn.setContentDescription("Turn TV screen off");
        syncScreenOffBtnVisual();
        topPill.addView(screenOffBtn, weightLp(dp(3), 1f, 0));
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        r1Lp.bottomMargin = dp(6);
        stack.addView(topPill, r1Lp);

        // Row 2: 123 | LIST | MUTE
        LinearLayout midPill = makeStadiumPillRow();
        TextView numBtn = makePillKey("123", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> setNumPadExpanded(true));
        numBtn.setContentDescription("Number pad");
        midPill.addView(numBtn, weightLp(0, 1f, dp(3)));

        TextView listBtn = makePillKey("LIST", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> tv.sendButton("LIST"));
        listBtn.setContentDescription("Channel list");
        midPill.addView(listBtn, weightLp(dp(3), 1f, dp(3)));

        compactMuteBtn = makePillKey("MUTE", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> {
            onMuteAction();
            UiMaterials.hapticToggle(this, v, tv.isMuted());
        });
        compactMuteBtn.setContentDescription("Mute");
        midPill.addView(compactMuteBtn, weightLp(dp(3), 1f, 0));
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        r2Lp.bottomMargin = dp(6);
        stack.addView(midPill, r2Lp);

        // Row 3: ◀◀ | ▶‖ | ▶▶
        LinearLayout botPill = makeStadiumPillRow();
        TextView rewBtn = makePillKey("◀◀", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> tv.sendMediaRewind());
        rewBtn.setContentDescription("Rewind");
        botPill.addView(rewBtn, weightLp(0, 1f, dp(3)));

        TextView playPauseBtn = makePillKey("▶‖", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> tv.sendMediaPlayPause());
        playPauseBtn.setContentDescription("Play or Pause");
        botPill.addView(playPauseBtn, weightLp(dp(3), 1f, dp(3)));

        TextView ffBtn = makePillKey("▶▶", isLight ? TEXT : 0xFFE6ECF5, 11.5f, v -> tv.sendMediaFastForward());
        ffBtn.setContentDescription("Fast Forward");
        botPill.addView(ffBtn, weightLp(dp(3), 1f, 0));
        stack.addView(botPill, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return stack;
    }

    private LinearLayout buildModeSwitchBar() {
        LinearLayout modeSwitch = new LinearLayout(this);
        modeSwitch.setOrientation(LinearLayout.HORIZONTAL);
        modeSwitch.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(isLight ? SURF_ALT : 0xFF141820);
        trackBg.setCornerRadius(dp(12));
        trackBg.setStroke(dp(1), isLight ? STROKE : 0xFF2A3240);
        modeSwitch.setBackground(trackBg);
        modeSwitch.setPadding(dp(3), dp(3), dp(3), dp(3));

        modeDpadBtn = makeModeTab("D-PAD", centerTabMode == 0, v -> setCenterTabMode(0));
        modePadBtn = makeModeTab("TOUCHPAD", centerTabMode == 1, v -> setCenterTabMode(1));
        modeExtraBtn = makeModeTab("EXTRA", centerTabMode == 2, v -> setCenterTabMode(2));
        modeSwitch.addView(modeDpadBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        modeSwitch.addView(modePadBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        modeSwitch.addView(modeExtraBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return modeSwitch;
    }

    private LinearLayout makeStadiumPillRow() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        return bar;
    }

    private TextView makePillKey(String text, int color, float sp, View.OnClickListener click) {
        TextView btn = makeKey(text, color, spClamped(10.5f, 1.15f), click);
        btn.setBackground(UiMaterials.createKeycapDrawable(this, isLight, 12, false));
        UiMaterials.applyKeyElevation(this, btn);
        UiMaterials.attachKeyPhysics(btn, () -> UiMaterials.hapticPress(this, btn));
        btn.setLetterSpacing(0.04f);
        btn.setMaxLines(1);
        btn.setEllipsize(TextUtils.TruncateAt.END);
        btn.setPadding(dp(2), 0, dp(2), 0);
        return btn;
    }

    private void setNumPadExpanded(boolean expanded) {
        numPadExpanded = expanded;
        syncMidCenterVisibility();
        syncBackCallbackRegistration();
    }

    private void syncMidCenterVisibility() {
        View showOuter = numPadExpanded ? numPadView : deckNormalContainer;
        View hideOuter = numPadExpanded ? deckNormalContainer : numPadView;
        if (hideOuter != null) hideOuter.setVisibility(View.GONE);
        if (showOuter != null && showOuter.getVisibility() != View.VISIBLE) {
            showOuter.setVisibility(View.VISIBLE);
            showOuter.setAlpha(0f);
            showOuter.setScaleX(0.97f);
            showOuter.setScaleY(0.97f);
            showOuter.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(110).start();
        }
        View showTop = mediaDeckActive ? mediaPadView : compactMidBar;
        View hideTop = mediaDeckActive ? compactMidBar : mediaPadView;
        if (hideTop != null) hideTop.setVisibility(View.GONE);
        if (showTop != null) {
            if (!numPadExpanded && showTop.getVisibility() != View.VISIBLE) {
                showTop.setVisibility(View.VISIBLE);
                showTop.setAlpha(0f);
                showTop.setScaleX(0.98f);
                showTop.setScaleY(0.98f);
                showTop.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(110).start();
            } else {
                showTop.setVisibility(View.VISIBLE);
            }
        }
        updateCornerTileInsets();
    }

    private void setMediaDeckActive(boolean media) {
        mediaDeckActive = media;
        syncMidCenterVisibility();
    }

    private void syncMediaContext() {
        boolean autoMedia = tv != null && tv.isMediaContext();
        if (autoMedia != lastAutoMediaContext) {
            lastAutoMediaContext = autoMedia;
            setMediaDeckActive(autoMedia);
        }
    }

    private void toggleKeyboard() {
        boolean show = keyboardDialog == null || !keyboardDialog.isShowing();
        setKeyboardVisible(show, false);
    }

    private void setKeyboardVisible(boolean show, boolean autoShown) {
        keyboardAutoShown = show && autoShown;
        if (kbBtn != null) styleRoundToggleBtn(kbBtn, IC_KEYBOARD, show);
        if (show) {
            boolean wasShowing = keyboardDialog != null && keyboardDialog.isShowing();
            if (keyboardDialog == null) {
                keyboardDialog = buildKeyboardRemoteDialog();
            }
            if (!wasShowing && autoShown) {
                updatingIme = true;
                lastSyncedImeText = "";
                if (keyboardInput != null) keyboardInput.setText("");
                updatingIme = false;
            }
            if (!keyboardDialog.isShowing()) {
                keyboardDialog.show();
            }
            if (keyboardInput != null) {
                keyboardInput.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) {
                    keyboardInput.post(() -> {
                        if (keyboardDialog != null && keyboardDialog.isShowing()) {
                            imm.showSoftInput(keyboardInput, InputMethodManager.SHOW_IMPLICIT);
                        }
                    });
                }
            }
        } else {
            if (keyboardInput != null) {
                InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(keyboardInput.getWindowToken(), 0);
                }
            }
            if (keyboardDialog != null && keyboardDialog.isShowing()) {
                keyboardDialog.dismiss();
            }
        }
    }

    private Dialog buildKeyboardRemoteDialog() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadii(new float[]{dp(22), dp(22), dp(22), dp(22), 0, 0, 0, 0});
        bg.setColor(isLight ? 0xFFF8FAFC : 0xFF141923);
        bg.setStroke(dp(1), isLight ? STROKE : 0xFF2A3447);
        sheet.setBackground(bg);

        // Top Header Bar
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        hdr.setPadding(dp(16), dp(12), dp(10), dp(6));

        ImageView kbIcon = new ImageView(this);
        kbIcon.setImageDrawable(UiMaterials.createKeyboardIconDrawable(isLight ? 0xFF64748B : 0xFF94A3B8));
        kbIcon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        hdr.addView(kbIcon, new LinearLayout.LayoutParams(dp(18), dp(18)));

        TextView hdrLbl = new TextView(this);
        hdrLbl.setText("KEYBOARD REMOTE");
        hdrLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        hdrLbl.setTypeface(Typeface.DEFAULT_BOLD);
        hdrLbl.setLetterSpacing(0.14f);
        hdrLbl.setTextColor(isLight ? 0xFF64748B : 0xFF94A3B8);
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lblLp.leftMargin = dp(8);
        hdr.addView(hdrLbl, lblLp);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setContentDescription("Close keyboard");
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        closeBtn.setTextColor(TEXT_DIM);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setOnClickListener(v -> {
            UiMaterials.hapticTick(this, v);
            setKeyboardVisible(false, false);
        });
        hdr.addView(closeBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));
        sheet.addView(hdr);

        // Minimalist Typing Area
        keyboardInput = new EditText(this);
        keyboardInput.setHint("Start typing…");
        keyboardInput.setHintTextColor(HINT_COLOR);
        keyboardInput.setContentDescription("Text to send to TV");
        keyboardInput.setTextColor(isLight ? 0xFF0F172A : 0xFFF8FAFC);
        keyboardInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f);
        keyboardInput.setBackground(null);
        keyboardInput.setMinLines(2);
        keyboardInput.setMaxLines(4);
        keyboardInput.setGravity(Gravity.TOP | Gravity.START);
        keyboardInput.setPadding(dp(18), dp(14), dp(18), dp(18));
        keyboardInput.setImeOptions(EditorInfo.IME_ACTION_SEND | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        keyboardInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        keyboardInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (updatingIme) return;
                String next = s != null ? s.toString() : "";
                int common = 0;
                int maxCommon = Math.min(lastSyncedImeText.length(), next.length());
                while (common < maxCommon && lastSyncedImeText.charAt(common) == next.charAt(common)) {
                    common++;
                }
                int delCount = lastSyncedImeText.length() - common;
                String added = next.substring(common);
                lastSyncedImeText = next;
                if (delCount > 0) tv.backspaceText(delCount);
                if (!added.isEmpty()) tv.insertText(added, false);
            }
        });
        keyboardInput.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_DEL
                    && event != null && event.getAction() == KeyEvent.ACTION_DOWN
                    && keyboardInput.getText().length() == 0) {
                tv.backspaceText(1);
                return true;
            }
            return false;
        });
        keyboardInput.setOnEditorActionListener((v, actionId, event) -> {
            if (event != null && event.getAction() != KeyEvent.ACTION_DOWN) return true;
            submitKeyboardLine();
            return true;
        });
        sheet.addView(keyboardInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Divider above quick-chips bar
        View div = new View(this);
        div.setBackgroundColor(isLight ? 0xFFE2E8F0 : 0xFF232B3A);
        sheet.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        // Quick-Chips Bar
        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        chipsScroll.setPadding(dp(12), dp(8), dp(12), dp(8));

        LinearLayout chipsRow = new LinearLayout(this);
        chipsRow.setOrientation(LinearLayout.HORIZONTAL);
        chipsRow.setGravity(Gravity.CENTER_VERTICAL);

        int accentCol = isLight ? 0xFF0284C7 : 0xFF38BDF8;
        int chipBgCol = isLight ? 0xFFFFFFFF : 0xFF1C2331;
        int chipStrokeCol = isLight ? 0xFFCBD5E1 : 0xFF2D3748;
        int chipTextCol = isLight ? 0xFF0F172A : 0xFFE2E8F0;

        // 1. PASTE chip (highlighted)
        LinearLayout pasteChip = new LinearLayout(this);
        pasteChip.setOrientation(LinearLayout.HORIZONTAL);
        pasteChip.setGravity(Gravity.CENTER);
        pasteChip.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable pasteBg = new GradientDrawable();
        pasteBg.setCornerRadius(dp(17));
        pasteBg.setColor(isLight ? 0xFFE0F2FE : 0xFF132536);
        pasteBg.setStroke(dp(1), accentCol);
        pasteChip.setBackground(pasteBg);
        ImageView pIcon = new ImageView(this);
        pIcon.setImageDrawable(UiMaterials.createClipboardPasteIconDrawable(accentCol));
        pasteChip.addView(pIcon, new LinearLayout.LayoutParams(dp(14), dp(14)));
        TextView pLbl = new TextView(this);
        pLbl.setText("PASTE");
        pLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        pLbl.setTypeface(Typeface.DEFAULT_BOLD);
        pLbl.setTextColor(accentCol);
        LinearLayout.LayoutParams pLblLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLblLp.leftMargin = dp(5);
        pasteChip.addView(pLbl, pLblLp);
        UiMaterials.attachKeyPhysics(pasteChip, () -> UiMaterials.hapticTick(this, pasteChip));
        pasteChip.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            CharSequence clip = null;
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                clip = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            }
            if (clip != null && clip.length() > 0 && keyboardInput != null) {
                int start = Math.max(0, keyboardInput.getSelectionStart());
                int end = Math.max(0, keyboardInput.getSelectionEnd());
                if (start > end) { int tmp = start; start = end; end = tmp; }
                keyboardInput.getText().replace(start, end, clip);
            }
        });
        LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        pcLp.rightMargin = dp(8);
        chipsRow.addView(pasteChip, pcLp);

        // 2-6. Token chips
        String[] tokens = {"https://", "www.", ".ro", ".com", "@gmail.com"};
        for (final String token : tokens) {
            TextView chip = new TextView(this);
            chip.setText(token);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setTextColor(chipTextCol);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(dp(12), 0, dp(12), 0);
            GradientDrawable cBg = new GradientDrawable();
            cBg.setCornerRadius(dp(17));
            cBg.setColor(chipBgCol);
            cBg.setStroke(dp(1), chipStrokeCol);
            chip.setBackground(cBg);
            UiMaterials.attachKeyPhysics(chip, () -> UiMaterials.hapticTick(this, chip));
            chip.setOnClickListener(v -> {
                if (keyboardInput == null) return;
                int start = Math.max(0, keyboardInput.getSelectionStart());
                int end = Math.max(0, keyboardInput.getSelectionEnd());
                if (start > end) { int tmp = start; start = end; end = tmp; }
                keyboardInput.getText().replace(start, end, token);
            });
            LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
            cLp.rightMargin = dp(8);
            chipsRow.addView(chip, cLp);
        }

        // 7. CLEAR chip
        TextView clearChip = new TextView(this);
        clearChip.setText("CLEAR");
        clearChip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        clearChip.setTypeface(Typeface.DEFAULT_BOLD);
        clearChip.setTextColor(isLight ? 0xFF64748B : 0xFF94A3B8);
        clearChip.setGravity(Gravity.CENTER);
        clearChip.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable clrBg = new GradientDrawable();
        clrBg.setCornerRadius(dp(17));
        clrBg.setColor(isLight ? 0xFFE2E8F0 : 0xFF1F2735);
        clearChip.setBackground(clrBg);
        UiMaterials.attachKeyPhysics(clearChip, () -> UiMaterials.hapticTick(this, clearChip));
        clearChip.setOnClickListener(v -> {
            if (keyboardInput != null && keyboardInput.getText() != null && keyboardInput.getText().length() > 0) {
                keyboardInput.getText().clear();
            }
        });
        chipsRow.addView(clearChip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)));

        chipsScroll.addView(chipsRow);
        sheet.addView(chipsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dlg.setContentView(sheet);
        dlg.setOnDismissListener(d -> {
            keyboardAutoShown = false;
            if (kbBtn != null) styleRoundToggleBtn(kbBtn, IC_KEYBOARD, false);
        });
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        return dlg;
    }

    private void loadDefaultApps() {
        List<WebOsClient.AppItem> cached = loadAppsListFromPref(PREF_CACHED_LAUNCH_POINTS);
        allLaunchPointsCache.clear();
        allLaunchPointsCache.addAll(cached);

        List<WebOsClient.AppItem> savedDock = loadAppsListFromPref(PREF_DOCK_SLOTS);
        if (savedDock.size() >= 4) {
            dockSlots.clear();
            dockSlots.addAll(savedDock.subList(0, 4));
        } else {
            dockSlots.clear();
            dockSlots.addAll(getUniversalDefaultDock());
        }
        populateLauncherRow(appsRow, dockSlots);
        updateLauncherShortcuts(dockSlots, false);
        onAppsLoaded(tv.getCachedAppsAndInputs());
    }

    private List<WebOsClient.AppItem> getUniversalDefaultDock() {
        List<WebOsClient.AppItem> defs = new ArrayList<>();
        defs.add(new WebOsClient.AppItem("youtube.leanback.v4", "YouTube", false));
        defs.add(new WebOsClient.AppItem("netflix", "Netflix", false));
        defs.add(new WebOsClient.AppItem("amazon", "Prime Video", false));
        defs.add(new WebOsClient.AppItem("com.webos.app.browser", "Web Browser", false));
        return defs;
    }

    private List<WebOsClient.AppItem> loadAppsListFromPref(String prefKey) {
        List<WebOsClient.AppItem> out = new ArrayList<>();
        String raw = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).getString(prefKey, "");
        if (raw == null || raw.isEmpty()) return out;
        try {
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String id = o.optString("id", "").trim();
                String title = o.optString("title", o.optString("label", "")).trim();
                String icon = o.optString("icon", o.optString("iconUrl", "")).trim();
                String largeIcon = o.optString("largeIcon", icon).trim();
                String iconColor = o.optString("iconColor", "").trim();
                String bgColor = o.optString("bgColor", "").trim();
                if (!id.isEmpty() && !title.isEmpty()) {
                    out.add(new WebOsClient.AppItem(id, title, false, icon, largeIcon, iconColor, bgColor));
                }
            }
        } catch (Exception ignored) {}
        return out;
    }

    private void saveAppsListToPref(String prefKey, List<WebOsClient.AppItem> items) {
        org.json.JSONArray arr = new org.json.JSONArray();
        try {
            for (WebOsClient.AppItem it : items) {
                if (it == null || it.id.isEmpty()) continue;
                org.json.JSONObject o = new org.json.JSONObject()
                        .put("id", it.id)
                        .put("title", it.label)
                        .put("icon", it.iconUrl)
                        .put("largeIcon", it.largeIcon)
                        .put("iconColor", it.iconColor)
                        .put("bgColor", it.bgColor);
                arr.put(o);
            }
        } catch (Exception ignored) {}
        getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).edit().putString(prefKey, arr.toString()).apply();
    }

    private List<WebOsClient.AppItem> autoSelectTop4Apps(List<WebOsClient.AppItem> installedApps) {
        int[] priorityRes = {
                R.drawable.ic_app_jellyfin,
                R.drawable.ic_app_youtube,
                R.drawable.ic_app_netflix,
                R.drawable.ic_app_hbo,
                R.drawable.ic_app_disney_plus,
                R.drawable.ic_app_prime_video,
                R.drawable.ic_app_plex,
                R.drawable.ic_app_apple_tv,
                R.drawable.ic_app_skyshowtime,
                R.drawable.ic_app_voyo,
                R.drawable.ic_app_digi_online,
                R.drawable.ic_app_spotify,
                R.drawable.ic_app_stremio,
                R.drawable.ic_app_kodi,
                R.drawable.ic_app_crunchyroll,
                R.drawable.ic_app_twitch,
                R.drawable.ic_app_browser
        };
        List<WebOsClient.AppItem> chosen = new ArrayList<>(4);
        java.util.Set<String> usedIds = new java.util.HashSet<>();
        java.util.Set<Integer> usedRes = new java.util.HashSet<>();

        for (int pRes : priorityRes) {
            if (chosen.size() >= 4) break;
            for (WebOsClient.AppItem app : installedApps) {
                if (app == null || app.isInput || usedIds.contains(app.id)) continue;
                int res = AppIconResolver.resolveBundledIconRes(app.id, app.label);
                if (res == pRes && !usedRes.contains(res)) {
                    chosen.add(app);
                    usedIds.add(app.id);
                    usedRes.add(res);
                    break;
                }
            }
        }
        // Fill remaining slots with non-system user apps
        for (WebOsClient.AppItem app : installedApps) {
            if (chosen.size() >= 4) break;
            if (app == null || app.isInput || usedIds.contains(app.id)) continue;
            String idLow = app.id.toLowerCase(java.util.Locale.US);
            if (idLow.startsWith("com.webos.app.") && !idLow.contains("browser")) continue;
            chosen.add(app);
            usedIds.add(app.id);
        }
        // Final fallback if TV returned fewer than 4 apps
        for (WebOsClient.AppItem def : getUniversalDefaultDock()) {
            if (chosen.size() >= 4) break;
            if (!usedIds.contains(def.id)) {
                chosen.add(def);
                usedIds.add(def.id);
            }
        }
        return chosen;
    }

    private WebOsClient.AppItem findMatchingApp(List<WebOsClient.AppItem> pool, WebOsClient.AppItem target) {
        if (pool == null || target == null) return null;
        for (WebOsClient.AppItem a : pool) {
            if (a != null && a.id.equals(target.id)) return a;
        }
        int targetRes = AppIconResolver.resolveBundledIconRes(target.id, target.label);
        if (targetRes != 0) {
            for (WebOsClient.AppItem a : pool) {
                if (a != null && !a.isInput
                        && AppIconResolver.resolveBundledIconRes(a.id, a.label) == targetRes) {
                    return a;
                }
            }
        }
        return null;
    }

    private void showTvSettingsDialog(List<SsdpDiscovery.TvInfo> discovered) {
        showTvConnectionDialog(discovered);
    }

    private void showTvConnectionDialog(List<SsdpDiscovery.TvInfo> discovered) {
        if (discovered != null && !discovered.isEmpty()) {
            activeDiscoveredTvs.clear();
            activeDiscoveredTvs.addAll(discovered);
        }
        if (activeTvDialog != null && activeTvDialog.isShowing() && activeTvDialogRefresh != null) {
            activeTvDialogRefresh.run();
            return;
        }

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        activeTvDialog = dlg;

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout badge = new FrameLayout(this);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(SURF_ALT);
        badgeBg.setCornerRadius(dp(10));
        badge.setBackground(badgeBg);
        ImageView tvIc = new ImageView(this);
        tvIc.setImageDrawable(UiMaterials.createTvIconDrawable(CYAN, false));
        badge.addView(tvIc, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        hdr.addView(badge, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText("TV Connection & Switcher");
        titleTv.setTextColor(TEXT);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(titleTv);

        final TextView subTv = new TextView(this);
        subTv.setTextColor(TEXT_DIM);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        titleCol.addView(subTv);

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.leftMargin = dp(10);
        hdr.addView(titleCol, tcLp);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setContentDescription("Close TV switcher");
        closeBtn.setTextColor(TEXT_DIM);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        closeBtn.setGravity(Gravity.CENTER);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(SURF_ALT);
        closeBtn.setBackground(new android.graphics.drawable.InsetDrawable(closeBg, dp(6)));
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(closeBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));
        sheet.addView(hdr, lpMatchWrap(0, 12));

        // Wi-Fi Off Warning Card
        final LinearLayout wifiOffCard = new LinearLayout(this);
        wifiOffCard.setOrientation(LinearLayout.VERTICAL);
        wifiOffCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable wifiBg = new GradientDrawable();
        wifiBg.setCornerRadius(dp(14));
        wifiBg.setColor(isLight ? 0x22D97706 : 0x26F59E0B);
        wifiBg.setStroke(dp(1), isLight ? 0x66D97706 : 0x66F59E0B);
        wifiOffCard.setBackground(wifiBg);

        TextView wifiTitle = new TextView(this);
        wifiTitle.setText("Wi-Fi is turned off");
        wifiTitle.setTextColor(isLight ? 0xFF92400E : 0xFFFCD34D);
        wifiTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        wifiTitle.setTypeface(Typeface.DEFAULT_BOLD);
        wifiOffCard.addView(wifiTitle);

        TextView wifiDesc = new TextView(this);
        wifiDesc.setText("Connect your phone to the same Wi-Fi network as your LG TV to discover and control it.");
        wifiDesc.setTextColor(isLight ? 0xFF78350F : 0xFFFDE68A);
        wifiDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        LinearLayout.LayoutParams wdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wdLp.topMargin = dp(3);
        wdLp.bottomMargin = dp(10);
        wifiOffCard.addView(wifiDesc, wdLp);

        TextView openWifiBtn = new TextView(this);
        openWifiBtn.setText("Open Wi-Fi Settings");
        openWifiBtn.setTextColor(Color.WHITE);
        openWifiBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        openWifiBtn.setTypeface(Typeface.DEFAULT_BOLD);
        openWifiBtn.setGravity(Gravity.CENTER);
        GradientDrawable owBg = new GradientDrawable();
        owBg.setCornerRadius(dp(10));
        owBg.setColor(0xFFD97706);
        openWifiBtn.setBackground(owBg);
        openWifiBtn.setOnClickListener(v -> {
            UiMaterials.hapticPress(this, v);
            try {
                startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
            } catch (Exception ignored) {
                onToast("Could not open Wi-Fi settings");
            }
        });
        wifiOffCard.addView(openWifiBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));
        sheet.addView(wifiOffCard, lpMatchWrap(0, 12));

        // LAN TV Switcher section
        final TextView tvSectionHdr = makeSectionHeader("AVAILABLE & RECENT TVS");
        sheet.addView(tvSectionHdr);

        final LinearLayout tvListCard = makeSettingsCard();
        sheet.addView(tvListCard, lpMatchWrap(0, 10));

        // Quick Actions row: Rescan LAN | Enter IP manually
        LinearLayout actionsRow = new LinearLayout(this);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);

        final TextView rescanBtn = new TextView(this);
        rescanBtn.setText("Rescan LAN");
        rescanBtn.setTextColor(Color.WHITE);
        rescanBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        rescanBtn.setTypeface(Typeface.DEFAULT_BOLD);
        rescanBtn.setGravity(Gravity.CENTER);
        rescanBtn.setBackground(gradRippleOutlinedBg(0xFF0284C7, 0xFF0369A1, 0xFF38BDF8, 12));
        UiMaterials.attachKeyPhysics(rescanBtn, () -> UiMaterials.hapticPress(this, rescanBtn));
        LinearLayout.LayoutParams rsLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        rsLp.rightMargin = dp(6);
        actionsRow.addView(rescanBtn, rsLp);

        TextView manualBtn = new TextView(this);
        manualBtn.setText("Enter IP manually");
        manualBtn.setTextColor(TEXT);
        manualBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        manualBtn.setTypeface(Typeface.DEFAULT_BOLD);
        manualBtn.setGravity(Gravity.CENTER);
        manualBtn.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 12));
        UiMaterials.attachKeyPhysics(manualBtn, () -> UiMaterials.hapticPress(this, manualBtn));
        manualBtn.setOnClickListener(v -> {
            dlg.dismiss();
            showManualTvDialog();
        });
        LinearLayout.LayoutParams mnLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        mnLp.leftMargin = dp(6);
        actionsRow.addView(manualBtn, mnLp);
        sheet.addView(actionsRow, lpMatchWrap(0, 12));

        // Contextual Pairing & Wake Troubleshooting Card
        WebOsClient.State initState = tv.getState();
        boolean initProblem = initState != WebOsClient.State.CONNECTED || !tv.isWifiConnected();
        final boolean[] guideExpanded = {initProblem};

        final LinearLayout guideCard = makeSettingsCard();
        LinearLayout guideHdr = new LinearLayout(this);
        guideHdr.setOrientation(LinearLayout.HORIZONTAL);
        guideHdr.setGravity(Gravity.CENTER_VERTICAL);
        guideHdr.setPadding(dp(12), dp(11), dp(12), dp(11));

        TextView guideTitle = new TextView(this);
        guideTitle.setText("LG webOS Setup & Troubleshooting");
        guideTitle.setTextColor(TEXT);
        guideTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        guideTitle.setTypeface(Typeface.DEFAULT_BOLD);
        guideHdr.addView(guideTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView guideChevron = new TextView(this);
        guideChevron.setText(guideExpanded[0] ? "▾" : "›");
        guideChevron.setTextColor(TEXT_DIM);
        guideChevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        guideHdr.addView(guideChevron);
        guideCard.addView(guideHdr);

        final LinearLayout guideBody = new LinearLayout(this);
        guideBody.setOrientation(LinearLayout.VERTICAL);
        guideBody.setPadding(dp(12), 0, dp(12), dp(12));
        guideBody.setVisibility(guideExpanded[0] ? View.VISIBLE : View.GONE);

        guideBody.addView(makeCardDivider());
        String[] tips = {
                "1. Phone and TV must be on the same Wi-Fi network.",
                "2. On TV: enable LG Connect Apps (Settings → Network → LG Connect Apps).",
                "3. For Wake-on-LAN: enable Mobile TV On / Turn on via Wi-Fi (Settings → General → External Devices)."
        };
        for (int i = 0; i < tips.length; i++) {
            TextView tip = new TextView(this);
            tip.setText(tips[i]);
            tip.setTextColor(isLight ? TEXT_DIM : 0xFFCBD5E1);
            tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            tip.setLineSpacing(dp(2), 1f);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tLp.topMargin = i == 0 ? dp(8) : dp(6);
            guideBody.addView(tip, tLp);
        }
        guideCard.addView(guideBody);

        guideHdr.setOnClickListener(v -> {
            UiMaterials.hapticPress(this, v);
            guideExpanded[0] = !guideExpanded[0];
            guideBody.setVisibility(guideExpanded[0] ? View.VISIBLE : View.GONE);
            guideChevron.setText(guideExpanded[0] ? "▾" : "›");
        });
        sheet.addView(guideCard, lpMatchWrap(0, 12));

        // Done button
        TextView doneBtn = new TextView(this);
        doneBtn.setText("Close");
        doneBtn.setTextColor(isLight ? TEXT : 0xFFE2E8F0);
        doneBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        doneBtn.setTypeface(Typeface.DEFAULT_BOLD);
        doneBtn.setGravity(Gravity.CENTER);
        doneBtn.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 12));
        doneBtn.setOnClickListener(v -> dlg.dismiss());
        sheet.addView(doneBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42)));

        final Runnable renderTvList = () -> {
            boolean wifiOn = WebOsClient.isWifiConnected(this);
            wifiOffCard.setVisibility(wifiOn ? View.GONE : View.VISIBLE);
            WebOsClient.State st = tv.getState();
            String savedIp = tv.getSavedIp();
            if (!wifiOn) {
                subTv.setText(WebOsClient.STATUS_WIFI_OFF);
            } else if (st == WebOsClient.State.CONNECTED) {
                subTv.setText("Connected to " + tv.getSavedName() + (savedIp.isEmpty() ? "" : " · " + savedIp));
            } else if (activeTvScanning) {
                subTv.setText("Scanning local Wi-Fi for LG TVs…");
            } else {
                subTv.setText(lastStatusText.isEmpty() ? "Tap a TV below to connect" : lastStatusText);
            }
            rescanBtn.setText(activeTvScanning ? "Scanning…" : "Rescan LAN");
            rescanBtn.setEnabled(!activeTvScanning && wifiOn);
            rescanBtn.setAlpha((activeTvScanning || !wifiOn) ? 0.6f : 1f);

            tvListCard.removeAllViews();
            // Merge live SSDP results + recent saved TVs without duplicates
            Map<String, SsdpDiscovery.TvInfo> liveByIp = new LinkedHashMap<>();
            for (SsdpDiscovery.TvInfo info : activeDiscoveredTvs) {
                if (info != null && info.ip != null && !info.ip.isEmpty()) {
                    liveByIp.put(info.ip, info);
                }
            }
            List<WebOsClient.RecentTv> recents = tv.getRecentTvs();
            int added = 0;

            for (final SsdpDiscovery.TvInfo info : liveByIp.values()) {
                if (added > 0) tvListCard.addView(makeCardDivider());
                boolean isActive = info.ip.equals(savedIp);
                boolean isConnected = isActive && st == WebOsClient.State.CONNECTED;
                String badgeText = isConnected ? "CONNECTED" : "ON LAN";
                int badgeColor = isConnected ? GREEN : CYAN;
                LinearLayout row = makeTvSwitcherRow(info.name, info.ip, badgeText, badgeColor, v -> {
                    dlg.dismiss();
                    tv.selectTv(info);
                });
                tvListCard.addView(row);
                added++;
            }

            for (final WebOsClient.RecentTv r : recents) {
                if (liveByIp.containsKey(r.ip)) continue;
                if (added > 0) tvListCard.addView(makeCardDivider());
                boolean isActive = r.ip.equals(savedIp);
                boolean isConnected = isActive && st == WebOsClient.State.CONNECTED;
                String badgeText = isConnected ? "CONNECTED" : (isActive ? "SAVED" : "RECENT");
                int badgeColor = isConnected ? GREEN : TEXT_DIM;
                LinearLayout row = makeTvSwitcherRow(r.name, r.ip, badgeText, badgeColor, v -> {
                    dlg.dismiss();
                    tv.selectRecentTv(r);
                });
                tvListCard.addView(row);
                added++;
            }

            if (added == 0) {
                TextView empty = new TextView(this);
                empty.setText(activeTvScanning
                        ? "Searching your Wi-Fi for LG webOS TVs…"
                        : (wifiOn ? "No LG webOS TV found yet. Tap Rescan LAN or enter IP manually."
                                  : "Turn on Wi-Fi to discover TVs on your network."));
                empty.setTextColor(isLight ? TEXT_DIM : 0xFF94A3B8);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                empty.setPadding(dp(12), dp(14), dp(12), dp(14));
                tvListCard.addView(empty);
            }
        };
        activeTvDialogRefresh = renderTvList;

        final Runnable triggerScan = () -> {
            if (!WebOsClient.isWifiConnected(this) || activeTvScanning) {
                renderTvList.run();
                return;
            }
            activeTvScanning = true;
            renderTvList.run();
            new Thread(() -> {
                List<SsdpDiscovery.TvInfo> found = SsdpDiscovery.discover(MainActivity.this, 2200);
                runOnUiThread(() -> {
                    activeTvScanning = false;
                    activeDiscoveredTvs.clear();
                    if (found != null) activeDiscoveredTvs.addAll(found);
                    if (activeTvDialog == dlg && dlg.isShowing()) {
                        renderTvList.run();
                    }
                });
            }, "tv-switcher-ssdp").start();
        };
        rescanBtn.setOnClickListener(v -> triggerScan.run());

        renderTvList.run();
        scroll.addView(sheet);
        dlg.setContentView(scroll);

        Window w = dlg.getWindow();
        if (w != null) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.BOTTOM;
            lp.width = getResources().getDisplayMetrics().widthPixels - dp(24);
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.y = dp(12);

            final GradientDrawable winBg = new GradientDrawable();
            winBg.setCornerRadius(dp(24));
            winBg.setStroke(dp(1), isLight ? STROKE : 0xFF2A3344);

            Runnable applyBlurState = () -> {
                boolean blurOn = Build.VERSION.SDK_INT >= 31 && getWindowManager().isCrossWindowBlurEnabled();
                if (blurOn) {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    lp.setBlurBehindRadius(24);
                    w.setBackgroundBlurRadius(64);
                    lp.dimAmount = 0.42f;
                    winBg.setColor(isLight ? 0xCCF1F5F9 : 0xCC13171F);
                } else {
                    w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    if (Build.VERSION.SDK_INT >= 31) {
                        lp.setBlurBehindRadius(0);
                        w.setBackgroundBlurRadius(0);
                    }
                    lp.dimAmount = 0.65f;
                    winBg.setColor(isLight ? 0xF7F1F5F9 : 0xF713171F);
                }
                w.setAttributes(lp);
                w.setBackgroundDrawable(winBg);
            };
            applyBlurState.run();

            if (Build.VERSION.SDK_INT >= 31) {
                final java.util.function.Consumer<Boolean> blurListener = enabled -> applyBlurState.run();
                getWindowManager().addCrossWindowBlurEnabledListener(blurListener);
                dlg.setOnDismissListener(d -> {
                    getWindowManager().removeCrossWindowBlurEnabledListener(blurListener);
                    if (activeTvDialog == dlg) {
                        activeTvDialog = null;
                        activeTvDialogRefresh = null;
                    }
                });
            } else {
                dlg.setOnDismissListener(d -> {
                    if (activeTvDialog == dlg) {
                        activeTvDialog = null;
                        activeTvDialogRefresh = null;
                    }
                });
            }
        }
        dlg.show();
        // Immediately trigger live SSDP scan on open
        triggerScan.run();
    }

    private LinearLayout makeTvSwitcherRow(String name, String ip, String badgeText,
                                           int badgeColor, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setMinimumHeight(dp(54));
        row.setBackground(rippleBg(Color.TRANSPARENT, 0));
        row.setOnClickListener(click);
        UiMaterials.attachKeyPhysics(row, () -> UiMaterials.hapticPress(this, row));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView nameTv = new TextView(this);
        nameTv.setText(name);
        nameTv.setTextColor(isLight ? TEXT : 0xFFF1F5F9);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(nameTv);

        TextView ipTv = new TextView(this);
        ipTv.setText(ip);
        ipTv.setTextColor(isLight ? TEXT_DIM : 0xFF94A3B8);
        ipTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        ipTv.setFontFeatureSettings("tnum");
        textCol.addView(ipTv);
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = new TextView(this);
        pill.setText(badgeText);
        pill.setTextColor(badgeColor);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setPadding(dp(8), dp(4), dp(8), dp(4));
        pill.setBackground(pillOutlined((0x1E << 24) | (badgeColor & 0x00FFFFFF),
                (0x66 << 24) | (badgeColor & 0x00FFFFFF), 8));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pLp.leftMargin = dp(8);
        row.addView(pill, pLp);

        row.setContentDescription(name + ", " + ip + ", " + badgeText + ". Tap to connect");
        return row;
    }

    private void showManualTvDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(6));

        EditText ipEdit = new EditText(this);
        ipEdit.setHint("TV Local IP (e.g. 192.168.1.50)");
        ipEdit.setText(tv.getSavedIp());
        box.addView(ipEdit);

        EditText macEdit = new EditText(this);
        macEdit.setHint("TV MAC for Wake-on-LAN (AA:BB:CC:DD:EE:FF)");
        macEdit.setText(tv.getSavedMac());
        box.addView(macEdit);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("Enter TV IP Manually")
                .setView(box)
                .setPositiveButton("Connect", (d, w) -> {
                    tv.setManualTv(ipEdit.getText().toString(), macEdit.getText().toString());
                    tv.connect();
                })
                .setNegativeButton("Cancel", null)
                .show();
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
            Button btn = dlg.getButton(which);
            if (btn != null) attachPressHaptic(btn);
        }
    }

    // --- WebOsClient.Callback ---

    private void updateStatusPill(WebOsClient.State state, String statusText) {
        String display = statusText;
        int dotColor = TEXT_DIM;
        if (state != WebOsClient.State.CONNECTED && !WebOsClient.isWifiConnected(this)) {
            display = WebOsClient.STATUS_WIFI_OFF;
            dotColor = AMBER;
        } else if (state == WebOsClient.State.CONNECTED) {
            dotColor = GREEN;
        } else if (state == WebOsClient.State.PAIRING) {
            dotColor = AMBER;
        } else if (state == WebOsClient.State.CONNECTING || state == WebOsClient.State.DISCOVERING) {
            dotColor = CYAN;
        }
        lastStatusText = display;
        if (statusLabel != null) statusLabel.setText(display);
        if (statusDot != null && statusDot.getBackground() instanceof GradientDrawable) {
            ((GradientDrawable) statusDot.getBackground()).setColor(dotColor);
        }
        if (statusPillView != null) {
            statusPillView.setContentDescription("TV status: " + display + ". Tap to switch or troubleshoot TV");
        }
    }

    @Override
    public void onStateChanged(WebOsClient.State state, String statusText) {
        updateStatusPill(state, statusText);

        if (powerBtn != null) {
            if (state == WebOsClient.State.CONNECTED) {
                powerBtn.setContentDescription("Power off TV");
            } else if (state == WebOsClient.State.CONNECTING || state == WebOsClient.State.PAIRING) {
                powerBtn.setContentDescription("Connecting to TV");
            } else {
                powerBtn.setContentDescription("Power on TV");
            }
        }

        int nextPowerColor;
        if (state == WebOsClient.State.CONNECTED) {
            nextPowerColor = ACCENT;
        } else if (state == WebOsClient.State.CONNECTING || state == WebOsClient.State.PAIRING) {
            nextPowerColor = GREEN;
        } else {
            nextPowerColor = CYAN;
        }
        if (nextPowerColor != powerColor) {
            powerColor = nextPowerColor;
        }
        stylePowerBtn(powerColor);
        if (state == WebOsClient.State.CONNECTED) {
            if (isStarted) {
                startKeepAliveService(tv.getSavedName(), null);
            }
            android.content.SharedPreferences hintPrefs = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE);
            if (!hintPrefs.getBoolean("hint_banner_gestures_shown", false) && chContentRow != null) {
                hintPrefs.edit().putBoolean("hint_banner_gestures_shown", true).apply();
                chContentRow.postDelayed(() -> {
                    Toast.makeText(this, "Tip: Tap banner for EPG · Swipe left to switch", Toast.LENGTH_SHORT).show();
                    if (chContentRow != null) {
                        chContentRow.animate().translationX(-dp(28)).setDuration(260)
                                .withEndAction(() -> chContentRow.animate().translationX(0f).setDuration(320).start())
                                .start();
                    }
                }, 900L);
            }
        } else if (state == WebOsClient.State.CONNECTING && tv.isWakeInProgress()) {
            if (isStarted) {
                startKeepAliveService(tv.getSavedName(), "Waking " + tv.getSavedName() + "...");
            }
        } else if (state == WebOsClient.State.DISCONNECTED && !tv.hasPendingWakeTarget()) {
            stopKeepAliveService();
        }
        if (state != WebOsClient.State.CONNECTED) {
            updateMuteButtons(-1, false);
            syncScreenOffBtnVisual();
        }
        syncJellyfinPolling();
        renderBanner();
        syncMediaContext();
        refreshQuickSwitchLabels();
        if (epgController != null) {
            epgController.onConnectionStateChanged(state);
        }
        if (activeTvDialog != null && activeTvDialog.isShowing() && activeTvDialogRefresh != null) {
            activeTvDialogRefresh.run();
        }
    }

    private void onStateChangedPowerHelper() {}
    private android.animation.ObjectAnimator powerPulseAnim;
    private int dockTapWithoutLongPress = 0;

    private void stylePowerBtn(int bgColor) {
        if (powerBtn == null) return;
        if (powerPulseAnim != null) {
            powerPulseAnim.cancel();
            powerPulseAnim = null;
            powerBtn.setAlpha(1f);
        }
        WebOsClient.State st = tv != null ? tv.getState() : WebOsClient.State.DISCONNECTED;
        boolean screenOff = tv != null && tv.isScreenOff();
        if (screenOff) {
            powerBtn.setImageDrawable(makeVectorIcon(IC_POWER, isLight ? Color.WHITE : BG));
            GradientDrawable shape = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{AMBER, AMBER});
            shape.setShape(GradientDrawable.OVAL);
            shape.setStroke(dp(1), (0x55 << 24) | (AMBER & 0x00FFFFFF));
            powerBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), shape, shape));
            powerBtn.setElevation(dp(8));
            if (Build.VERSION.SDK_INT >= 28) {
                powerBtn.setOutlineAmbientShadowColor(AMBER);
                powerBtn.setOutlineSpotShadowColor(AMBER);
            }
        } else if (st == WebOsClient.State.CONNECTED) {
            int activeTop = 0xFFF43F5E;
            int activeBot = 0xFFE11D48;
            powerBtn.setImageDrawable(makeVectorIcon(IC_POWER, Color.WHITE));
            GradientDrawable shape = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{activeTop, activeBot});
            shape.setShape(GradientDrawable.OVAL);
            shape.setStroke(dp(1), 0x55F43F5E);
            powerBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), shape, shape));
            powerBtn.setElevation(dp(8));
            if (Build.VERSION.SDK_INT >= 28) {
                powerBtn.setOutlineAmbientShadowColor(activeBot);
                powerBtn.setOutlineSpotShadowColor(activeBot);
            }
        } else if (st == WebOsClient.State.CONNECTING || st == WebOsClient.State.PAIRING || st == WebOsClient.State.DISCOVERING) {
            int fill = isLight ? 0xFFE2E8F0 : 0xFF232A36;
            int ring = isLight ? 0xFF0284C7 : 0xFF38BDF8;
            int glyph = isLight ? 0xFF0369A1 : 0xFF7DD3FC;
            powerBtn.setImageDrawable(makeVectorIcon(IC_POWER, glyph));
            GradientDrawable shape = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{fill, fill});
            shape.setShape(GradientDrawable.OVAL);
            shape.setStroke(dp(1), ring);
            powerBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2238BDF8), shape, shape));
            powerBtn.setElevation(dp(3));
            if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                powerPulseAnim = android.animation.ObjectAnimator.ofFloat(powerBtn, "alpha", 1f, 0.55f);
                powerPulseAnim.setDuration(750L);
                powerPulseAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                powerPulseAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                powerPulseAnim.start();
            } else {
                powerBtn.setAlpha(1f);
            }
        } else {
            int fill = isLight ? 0xFFE2E8F0 : 0xFF232A36;
            int ring = isLight ? 0xFFCBD5E1 : 0xFF3B4659;
            int glyph = isLight ? 0xFF475569 : 0xFF94A3B8;
            powerBtn.setImageDrawable(makeVectorIcon(IC_POWER, glyph));
            GradientDrawable shape = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{fill, fill});
            shape.setShape(GradientDrawable.OVAL);
            shape.setStroke(dp(1), ring);
            powerBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), shape, shape));
            powerBtn.setElevation(dp(2));
        }
    }

    private void registerEpgSchedulesReceiver() {
        if (epgSchedulesReceiverRegistered) return;
        android.content.IntentFilter filter =
                new android.content.IntentFilter(EpgScheduleManager.ACTION_SCHEDULES_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(epgSchedulesReceiver, filter, android.content.Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(epgSchedulesReceiver, filter);
        }
        epgSchedulesReceiverRegistered = true;
    }

    private void unregisterEpgSchedulesReceiver() {
        if (!epgSchedulesReceiverRegistered) return;
        try {
            unregisterReceiver(epgSchedulesReceiver);
        } catch (IllegalArgumentException ignored) {}
        epgSchedulesReceiverRegistered = false;
    }

    private void startKeepAliveService(String tvName, String statusText) {
        if (!isStarted) return;
        if (!getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).getBoolean("keepalive_enabled", true)) {
            return;
        }
        try {
            Intent svc = new Intent(this, TvKeepAliveService.class);
            svc.setAction(TvKeepAliveService.ACTION_START);
            svc.putExtra(TvKeepAliveService.EXTRA_TV_NAME, tvName);
            if (statusText != null && !statusText.isEmpty()) {
                svc.putExtra(TvKeepAliveService.EXTRA_STATUS_TEXT, statusText);
            }
            startForegroundService(svc);
        } catch (Exception ignored) {}
    }

    private void stopKeepAliveService() {
        TvKeepAliveService.stopIfRunning(this);
    }

    private void setEpgPageOpen(boolean open) {
        epgOpen = open;
        if (remotePage != null) remotePage.setVisibility(open ? View.GONE : View.VISIBLE);
        if (epgController != null) {
            epgController.getView().setVisibility(open ? View.VISIBLE : View.GONE);
            if (open) epgController.onOpen();
            else epgController.onClose();
        }
        if (epgBtn != null) {
            styleRoundToggleBtn(epgBtn, IC_GUIDE, open);
            epgBtn.setContentDescription(open ? "Return to Remote" : "Open TV Guide");
        }
        updateSystemGestureExclusions();
        syncBackCallbackRegistration();
        if (!open) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) {
                imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
            }
        }
    }

    private void styleRoundToggleBtn(ImageView btn, int iconType, boolean active) {
        btn.setImageDrawable(makeVectorIcon(iconType, active ? CYAN : TEXT));
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{active ? MODE_ACT_TOP : SURF_TOP, active ? MODE_ACT_BOT : SURF_BOT});
        shape.setShape(GradientDrawable.OVAL);
        shape.setStroke(dp(1), active ? CYAN : STROKE);
        btn.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), shape, shape));
    }

    @Override
    public void onTvKeyboardFocusChanged(boolean focused) {
        if (focused) {
            if (!hasWindowFocus() || epgOpen) return;
            setKeyboardVisible(true, true);
        } else if (keyboardAutoShown) {
            setKeyboardVisible(false, false);
        }
    }

    @Override
    public void onMediaModesChanged(String pictureMode, String soundOutput) {
        refreshQuickSwitchLabels();
    }

    @Override
    public void onChannelChanged(WebOsClient.ChannelInfo info) {
        if (!digitBuffer.isEmpty()) {
            bannerHandler.removeCallbacks(clearDigitBufferRunnable);
            digitBuffer = "";
        }
        String appId = tv.getCurrentAppId();
        boolean isLiveNow = tv.getState() == WebOsClient.State.CONNECTED
                && (appId == null || appId.isEmpty() || appId.toLowerCase(java.util.Locale.US).contains("livetv"));
        if (isLiveNow && info != null) {
            updatePreviousChannelTracking(tv.getCurChannelId(), info.number, info.name);
        }
        syncJellyfinPolling();
        renderBanner();
        syncMediaContext();
        refreshQuickSwitchLabels();
        if (epgController != null) {
            epgController.onActiveChannelUpdated(
                    tv.getCurChannelId(),
                    info != null ? info.number : "",
                    info != null ? info.name : "");
        }
    }

    @Override
    public void onChannelListLoaded(List<WebOsClient.EpgChannel> channels) {
        if (epgController != null) {
            epgController.onChannelListLoaded(channels);
        }
    }

    @Override
    public void onChannelProgramsLoaded(String channelId, List<WebOsClient.EpgProgram> programs) {
        if (epgController != null) {
            epgController.onChannelProgramsLoaded(channelId, programs);
        }
    }

    private boolean isJellyfinForeground() {
        if (tv == null) return false;
        String appId = tv.getCurrentAppId();
        if (appId == null || appId.isEmpty()) return false;
        String lower = appId.toLowerCase(java.util.Locale.US);
        return lower.contains("jellyfin") || lower.contains("litefin");
    }

    private boolean isExternalInputApp(String appId) {
        if (appId == null || appId.isEmpty()) return false;
        String lower = appId.toLowerCase(java.util.Locale.US);
        if (lower.contains("hdmi") || lower.startsWith("com.webos.app.externalinput")
                || lower.startsWith("av_") || lower.startsWith("comp_")) {
            return true;
        }
        for (WebOsClient.AppItem item : cachedInputsList) {
            if (item.id != null && lower.equals(item.id.toLowerCase(java.util.Locale.US))) {
                return true;
            }
        }
        return false;
    }

    private void syncJellyfinPolling() {
        if (jellyfinClient == null || tv == null) return;
        boolean shouldPoll = isResumed
                && tv.getState() == WebOsClient.State.CONNECTED
                && isJellyfinForeground()
                && jellyfinClient.isConfigured();
        if (shouldPoll) {
            jellyfinClient.startPolling(tv.getSavedName());
        } else {
            jellyfinClient.stopPolling();
        }
    }

    private void syncScreenOffBtnVisual() {
        if (screenOffBtn == null) return;
        boolean off = tv != null && tv.isScreenOff();
        int fg = off ? (isLight ? 0xFF0284C7 : CYAN) : (isLight ? TEXT : 0xFFE6ECF5);
        screenOffBtn.setTextColor(fg);
        screenOffBtn.setBackground(off
                ? UiMaterials.createTintedKeycapDrawable(this, isLight, 12, true, isLight ? 0xFF0284C7 : 0xAA38BDF8)
                : UiMaterials.createKeycapDrawable(this, isLight, 12, false));
        screenOffBtn.setContentDescription(off ? "Turn TV screen on" : "Turn TV screen off");
    }

    private void attachInlineIcon(TextView view, Drawable icon) {
        if (view == null || icon == null) return;
        int sz = dp(14);
        icon.setBounds(0, 0, sz, sz);
        view.setCompoundDrawables(icon, null, null, null);
        view.setCompoundDrawablePadding(dp(4));
    }

    private void updatePreviousChannelTracking(String chId, String chNum, String chName) {
        String id = chId != null ? chId.trim() : "";
        String num = chNum != null ? chNum.trim() : "";
        String name = chName != null ? chName.trim() : "";
        if (id.isEmpty() && num.isEmpty()) return;

        boolean hasTracked = !trackedLiveChId.isEmpty() || !trackedLiveChNum.isEmpty();
        boolean sameAsTracked;
        if (!id.isEmpty() && !trackedLiveChId.isEmpty()) {
            sameAsTracked = id.equals(trackedLiveChId);
        } else {
            sameAsTracked = !num.isEmpty() && num.equals(trackedLiveChNum);
        }
        if (hasTracked && !sameAsTracked) {
            prevChannelId = trackedLiveChId;
            prevChannelNumber = trackedLiveChNum;
            prevChannelName = trackedLiveChName;
            getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).edit()
                    .putString("prev_ch_id", prevChannelId)
                    .putString("prev_ch_num", prevChannelNumber)
                    .putString("prev_ch_name", prevChannelName)
                    .apply();
        }
        if (!id.isEmpty()) trackedLiveChId = id;
        if (!num.isEmpty()) trackedLiveChNum = num;
        if (!name.isEmpty()) trackedLiveChName = name;
    }

    private boolean hasValidPrevChannel() {
        if (prevChannelId.isEmpty() && prevChannelNumber.isEmpty()) return false;
        String curId = tv != null && tv.getCurChannelId() != null ? tv.getCurChannelId().trim() : "";
        String curNum = tv != null && tv.getCurChannelNumber() != null ? tv.getCurChannelNumber().trim() : "";
        if (!prevChannelId.isEmpty() && !curId.isEmpty()) {
            return !prevChannelId.equals(curId);
        }
        if (!prevChannelNumber.isEmpty() && !curNum.isEmpty()) {
            return !prevChannelNumber.equals(curNum);
        }
        return true;
    }

    private void triggerPeekNudge() {
        if (chSlidingForeground == null || liveRevealUnderlay == null) return;
        if (swipeDragging || swipeCommitting) return;
        if (chHudOverlay != null && chHudOverlay.getVisibility() == View.VISIBLE) return;
        chSlidingForeground.animate().cancel();
        peekAnimating = true;

        populateLiveRevealUnderlay(false);
        liveRevealUnderlay.setBackground(UiMaterials.createSwipeRevealBackground(this, !isLight, false));
        liveRevealTitle.setText("Swipe for Live TV");
        liveRevealContent.setTranslationX(0f);
        liveRevealContent.setAlpha(0.78f);
        liveRevealIcon.setScaleX(0.88f);
        liveRevealIcon.setScaleY(0.88f);
        liveRevealUnderlay.setVisibility(View.VISIBLE);

        UiMaterials.hapticTick(this, channelCard);

        final float shiftPx = -dp(28);
        chSlidingForeground.animate()
                .translationX(shiftPx)
                .setDuration(115)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    if (swipeDragging || swipeCommitting || !peekAnimating || chSlidingForeground == null) return;
                    chSlidingForeground.animate()
                            .translationX(0f)
                            .setDuration(210)
                            .setInterpolator(new OvershootInterpolator(1.35f))
                            .withEndAction(() -> {
                                peekAnimating = false;
                                if (!swipeDragging && !swipeCommitting && liveRevealUnderlay != null) {
                                    liveRevealUnderlay.setVisibility(View.GONE);
                                }
                            })
                            .start();
                })
                .start();
    }

    private void handleBannerCardClick() {
        if (tv == null) return;
        if (currentBannerMode == 0) {
            // Standby / Offline / Reconnecting -> open offline EPG view focused on last channel
            UiMaterials.hapticPress(this, channelCard);
            setEpgPageOpen(true);
            if (epgController != null) epgController.focusActiveChannel();
            return;
        }
        if (currentBannerMode == 1) {
            // Screen Off -> explicit WAKE pill handles turning screen on
            return;
        }
        if (currentBannerMode == 2) {
            // Live TV -> open EPG scrolled/focused on current channel
            setEpgPageOpen(true);
            if (epgController != null) epgController.focusActiveChannel();
            return;
        }
        if (currentBannerMode == 3) {
            // Jellyfin active: unconfigured opens setup dialog; configured peeks Swipe-to-Live-TV
            if (jellyfinClient != null && !jellyfinClient.isConfigured()) {
                showJellyfinConfigDialog();
            } else {
                triggerPeekNudge();
            }
            return;
        }
        if (currentBannerMode == 4 || currentBannerMode == 5) {
            // External Input / Other Apps -> elastic peek nudge showing Swipe-to-Live-TV
            triggerPeekNudge();
            return;
        }
        tv.onChannelCardClicked();
    }

    private void handleBannerPillClick() {
        if (tv == null) return;
        if (currentBannerMode == 0) {
            // Standby / Disconnected -> Wake-on-LAN (Wake-Into-Channel when last channel is known)
            WebOsClient.ChannelInfo lastCh = tv.getLastChannel();
            String lastName = lastCh.name != null ? lastCh.name.trim() : "";
            String lastNum = lastCh.number != null ? lastCh.number.trim() : "";
            if (!lastName.isEmpty() || !lastNum.isEmpty()) {
                tv.openChannel(new WebOsClient.EpgChannel("", lastNum, lastName, "", false, lastCh.imgUrl));
                String msg = !lastName.isEmpty() ? ("Waking TV · " + lastName + "…") : ("Waking TV · CH " + lastNum + "…");
                showHudOverlay(UiMaterials.createTvIconDrawable(CYAN, false), msg, "", -1f, CYAN, CYAN);
            } else {
                tv.wakeOnLan();
                showHudOverlay(UiMaterials.createTvIconDrawable(CYAN, false), "Waking TV…", "", -1f, CYAN, CYAN);
            }
            return;
        }
        if (currentBannerMode == 1) {
            tv.turnOnScreen();
            syncScreenOffBtnVisual();
            stylePowerBtn(powerColor);
            showScreenStateHud(false);
            renderBanner();
        } else if (currentBannerMode == 3 || currentBannerMode == 4 || currentBannerMode == 5) {
            tv.switchBackToLiveTv();
        }
    }

    private void resetSwipeState() {
        bannerHandler.removeCallbacks(resetSwipeSafetyRunnable);
        swipeDragging = false;
        swipeArmed = false;
        swipeCommitting = false;
        peekAnimating = false;
        if (chSlidingForeground != null) {
            chSlidingForeground.animate().cancel();
            chSlidingForeground.setTranslationX(0f);
            chSlidingForeground.setAlpha(1f);
        }
        if (liveRevealUnderlay != null) {
            liveRevealUnderlay.setVisibility(View.GONE);
        }
        if (liveRevealContent != null) {
            liveRevealContent.setTranslationX(0f);
            liveRevealContent.setAlpha(1f);
        }
        if (liveRevealIcon != null) {
            liveRevealIcon.animate().cancel();
            liveRevealIcon.setScaleX(0.88f);
            liveRevealIcon.setScaleY(0.88f);
        }
    }

    private void populateLiveRevealUnderlay(boolean forPrevChannel) {
        if (liveRevealUnderlay == null || tv == null) return;
        String chName;
        String chNum;
        if (forPrevChannel) {
            chName = prevChannelName != null ? prevChannelName : "";
            chNum = prevChannelNumber != null ? prevChannelNumber : "";
        } else {
            WebOsClient.ChannelInfo lastCh = tv.getLastChannel();
            chName = !tv.getCurChannelName().isEmpty() ? tv.getCurChannelName() : lastCh.name;
            chNum = !tv.getCurChannelNumber().isEmpty() ? tv.getCurChannelNumber() : lastCh.number;
        }

        if (!chName.isEmpty() && !chNum.isEmpty()) {
            liveRevealSub.setText(chName + " · CH " + chNum);
        } else if (!chName.isEmpty()) {
            liveRevealSub.setText(chName);
        } else if (!chNum.isEmpty()) {
            liveRevealSub.setText("CH " + chNum);
        } else {
            liveRevealSub.setText(forPrevChannel ? "Previous Channel" : "Broadcast Tuner");
        }

        Bitmap logo = !chName.isEmpty() ? logoLoader.loadCachedExact(chName) : null;
        if (logo == null && !chName.isEmpty()) logo = logoLoader.loadCached(chName);
        if (logo != null) {
            liveRevealLogo.setImageBitmap(logo);
        } else {
            liveRevealLogo.setImageDrawable(UiMaterials.createTvIconDrawable(isLight ? 0xFF0284C7 : 0xFF38BDF8, false));
        }
    }

    private void applyOledBackground(int accentColor) {
        if (chSlidingForeground == null) return;
        boolean isDark = !isLight;
        if (accentColor != lastOledAccentColor || isDark != lastOledIsDark || chSlidingForeground.getBackground() == null) {
            lastOledAccentColor = accentColor;
            lastOledIsDark = isDark;
            chSlidingForeground.setBackground(UiMaterials.createRecessedOledBackground(this, isDark, accentColor));
        }
    }

    private void startLiveLedPulse() {
        if (chLiveDot == null || !isResumed) return;
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            chLiveDot.setAlpha(1f);
            return;
        }
        if (liveLedPulseAnim != null && liveLedPulseAnim.isRunning()) return;
        stopLiveLedPulse();
        liveLedPulseAnim = android.animation.ObjectAnimator.ofFloat(chLiveDot, View.ALPHA, 1.0f, 0.45f);
        liveLedPulseAnim.setDuration(1400L);
        liveLedPulseAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        liveLedPulseAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        liveLedPulseAnim.start();
    }

    private void stopLiveLedPulse() {
        if (liveLedPulseAnim != null) {
            liveLedPulseAnim.cancel();
            liveLedPulseAnim = null;
        }
        if (chLiveDot != null) {
            chLiveDot.setAlpha(1f);
        }
    }

    private void crossFadeBannerIfKeyChanged(String nextKey) {
        if (chContentRow == null) return;
        boolean changed = !lastBannerRenderKey.isEmpty() && !lastBannerRenderKey.equals(nextKey);
        lastBannerRenderKey = nextKey;
        if (changed) {
            chContentRow.animate().cancel();
            chContentRow.setAlpha(0.32f);
            chContentRow.animate().alpha(1f).setDuration(140).start();
        }
    }

    private void setLogoBoxClipped(boolean clipped, int radiusDp) {
        chLogoBox.setBackground(chLogoBg);
        chLogoBox.setClipToOutline(clipped);
        if (clipped) {
            UiMaterials.applyUniformTileMask(chLogoBox, dp(radiusDp));
        } else {
            chLogoBox.setOutlineProvider(null);
        }
        chLogoBg.setCornerRadius(dp(radiusDp));
    }

    private void showBannerVectorIcon(Drawable icon, int bgFill) {
        setLogoBoxClipped(true, 10);
        chLogoBox.setPadding(dp(8), dp(8), dp(8), dp(8));
        chLogoBg.setColor(bgFill);
        chLogoBg.setStroke(0, 0);
        chLogoFallback.setVisibility(View.GONE);
        chLogoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        chLogoImg.setImageDrawable(icon);
        chLogoImg.setVisibility(View.VISIBLE);
    }

    private void showBannerBundledIcon(int resId, int radiusDp) {
        Bitmap raw = android.graphics.BitmapFactory.decodeResource(getResources(), resId);
        Bitmap trimmed = UiMaterials.trimTransparentBounds(raw);
        int edgeColor = Color.TRANSPARENT;
        if (trimmed != null && trimmed.getWidth() > 0 && trimmed.getHeight() > 0) {
            int sample = trimmed.getPixel(trimmed.getWidth() / 2, Math.min(2, trimmed.getHeight() - 1));
            if (((sample >>> 24) & 0xFF) > 200) edgeColor = sample;
        }
        setLogoBoxClipped(true, radiusDp);
        chLogoBox.setPadding(0, 0, 0, 0);
        chLogoBg.setColor(edgeColor);
        chLogoBg.setStroke(0, 0);
        chLogoFallback.setVisibility(View.GONE);
        chLogoImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (trimmed != null) chLogoImg.setImageBitmap(trimmed);
        else chLogoImg.setImageResource(resId);
        chLogoImg.setVisibility(View.VISIBLE);
    }

    private void showActionPill(String text, int strokeAccent) {
        chRightMeta.setVisibility(View.GONE);
        chSwipeHint.setVisibility(View.GONE);
        chActionPill.setVisibility(View.VISIBLE);
        chActionPill.setText(text);
        chActionPill.setTextColor(isLight ? 0xFF0F172A : 0xFFE2E8F0);
        chActionPill.setBackground(UiMaterials.createOledActionPill(this, !isLight, strokeAccent));
    }

    private void showSwipeRemainingHint(String remainingText) {
        chRightMeta.setVisibility(View.GONE);
        chActionPill.setVisibility(View.GONE);
        chSwipeHint.setVisibility(View.VISIBLE);
        int textCol = isLight ? 0xFF475569 : 0xFF94A3B8;
        int chevCol = (0x73 << 24) | (textCol & 0x00FFFFFF); // ~45% alpha
        chSwipeHintLeft.setText(remainingText);
        chSwipeHintLeft.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(12f, 1.15f));
        chSwipeHintLeft.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chSwipeHintLeft.setTextColor(textCol);
        chSwipeHintRight.setText("‹");
        chSwipeHintRight.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(15f, 1.15f));
        chSwipeHintRight.setTypeface(Typeface.DEFAULT);
        chSwipeHintRight.setTextColor(chevCol);
    }

    private void showSwipeMicroHint() {
        chRightMeta.setVisibility(View.GONE);
        chActionPill.setVisibility(View.GONE);
        chSwipeHint.setVisibility(View.VISIBLE);
        int baseCol = isLight ? 0xFF475569 : 0xFF94A3B8;
        int hintCol = (0x6B << 24) | (baseCol & 0x00FFFFFF); // ~42% alpha
        chSwipeHintLeft.setText("‹");
        chSwipeHintLeft.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(14f, 1.15f));
        chSwipeHintLeft.setTypeface(Typeface.DEFAULT);
        chSwipeHintLeft.setTextColor(hintCol);
        chSwipeHintRight.setText("TV");
        chSwipeHintRight.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(11f, 1.15f));
        chSwipeHintRight.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chSwipeHintRight.setTextColor(hintCol);
    }

    private static String formatRemainingTicks(long positionTicks, long runTimeTicks) {
        if (runTimeTicks <= 0L || runTimeTicks <= positionTicks) return "";
        long secs = (runTimeTicks - positionTicks) / 10_000_000L;
        if (secs < 60L) return "-<1m";
        long totalMins = secs / 60L;
        if (secs >= 3600L) {
            long h = totalMins / 60L;
            long m = totalMins % 60L;
            return "-" + h + "h " + m + "m";
        }
        return "-" + totalMins + "m";
    }

    private String getLastTvPillLabel() {
        String num = tv != null ? tv.getCurChannelNumber() : "";
        if ((num == null || num.isEmpty()) && tv != null) {
            num = tv.getLastChannel().number;
        }
        return (num != null && !num.isEmpty()) ? ("TV · " + num) : "LIVE TV";
    }

    private WebOsClient.EpgProgram findCurrentLiveTvProgram(String chId, String chName, String chNum) {
        if (xmltvLoader != null) {
            if (chName != null && !chName.isEmpty()) {
                WebOsClient.EpgProgram p = xmltvLoader.getCurrentProgram(chName);
                if (p != null) return p;
            }
            if (tv != null && chNum != null && !chNum.isEmpty()) {
                for (WebOsClient.EpgChannel c : tv.getCachedChannelList()) {
                    if (chNum.equals(c.number) && c.name != null && !c.name.isEmpty()) {
                        WebOsClient.EpgProgram p = xmltvLoader.getCurrentProgram(c.name);
                        if (p != null) return p;
                        break;
                    }
                }
            }
        }
        if (tv != null && chId != null && !chId.isEmpty()) {
            List<WebOsClient.EpgProgram> cached = tv.getCachedPrograms(chId);
            if (cached != null && !cached.isEmpty()) {
                long now = System.currentTimeMillis();
                for (WebOsClient.EpgProgram p : cached) {
                    if (p.startMs > 0L && p.endMs > p.startMs && now >= p.startMs && now < p.endMs) {
                        return p;
                    }
                    if (p.isLive) return p;
                }
            }
        }
        return null;
    }

    private static String[] splitWebOsShow(String raw) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String s = raw.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("^(.*?)\\s*\\((\\d{1,2}:\\d{2}[–-]\\d{1,2}:\\d{2})\\)\\s*$").matcher(s);
        if (m.matches()) {
            return new String[]{m.group(1).trim(), m.group(2).replace('-', '–')};
        }
        return new String[]{s, ""};
    }

    private void renderBanner() {
        if (channelCard == null || tv == null) return;
        int prevMode = currentBannerMode;
        WebOsClient.State connState = tv.getState();
        WebOsClient.ChannelInfo lastCh = tv.getLastChannel();
        int trackCol = isLight ? 0x1A000000 : 0x22FFFFFF;
        int subMuted = isLight ? 0xFF475569 : 0xFF94A3B8;
        int titleCol = isLight ? 0xFF0F172A : 0xFFF8FAFC;
        int subtleIconBg = isLight ? 0x12000000 : 0x1FFFFFFF;
        // Reset resting/standby alpha overrides before rendering current mode
        chNameView.setTextColor(titleCol);
        chShowView.setTextColor(subMuted);
        chBadgeView.setBackground(null);
        chBadgeView.setPadding(0, 0, 0, 0);
        if (chShowTimeView != null) {
            chShowTimeView.setTextColor(isLight ? 0xFF0369A1 : 0xFF7DD3FC);
            chShowTimeView.setVisibility(View.GONE);
        }
        // Only stop breathing LED pulse when not actively on Live TV
        boolean stayLive = connState == WebOsClient.State.CONNECTED
                && !tv.isScreenOff()
                && !isJellyfinForeground()
                && (tv.getCurrentAppId() == null || tv.getCurrentAppId().isEmpty()
                    || tv.getCurrentAppId().toLowerCase(java.util.Locale.US).contains("livetv"));
        if (!stayLive) {
            stopLiveLedPulse();
            chLogoBox.animate().cancel();
            chLogoBox.setAlpha(1f);
            chNameView.animate().cancel();
            chNameView.setAlpha(1f);
            chProgressBar.animate().cancel();
            chProgressBar.setAlpha(1f);
        }

        // 1. Screen Off State
        if (connState == WebOsClient.State.CONNECTED && tv.isScreenOff()) {
            currentBannerMode = 1;
            if (prevMode != currentBannerMode) resetSwipeState();
            activeChannelKey = "";
            crossFadeBannerIfKeyChanged("screenoff");
            chNameView.setText("Screen Off");
            chShowView.setText("Tap Wake to restore display");
            showBannerVectorIcon(UiMaterials.createTvIconDrawable(isLight ? 0xFF64748B : 0xFF94A3B8, true), subtleIconBg);
            showActionPill("WAKE", AMBER);
            chProgressBar.setVisibility(View.GONE);
            applyOledBackground(AMBER);
            return;
        }

        // 2. Standby / Offline / Reconnecting States (borderless STANDBY telemetry)
        if (connState != WebOsClient.State.CONNECTED) {
            currentBannerMode = 0;
            boolean animateFromLive = (prevMode == 2);
            if (prevMode != currentBannerMode) resetSwipeState();
            stopLiveLedPulse();

            String lastName = lastCh.name != null ? lastCh.name.trim() : "";
            String lastNum = lastCh.number != null ? lastCh.number.trim() : "";
            String lastImg = lastCh.imgUrl != null ? lastCh.imgUrl : "";
            boolean hasLastChannel = !lastName.isEmpty() || !lastNum.isEmpty();

            if (animateFromLive) {
                chNameView.animate().alpha(0.85f).setDuration(180).start();
                chLogoBox.animate().alpha(0.78f).setDuration(180).start();
            } else {
                chNameView.setAlpha(0.85f);
                chLogoBox.setAlpha(0.78f);
            }
            chActionPill.setVisibility(View.GONE);
            chSwipeHint.setVisibility(View.GONE);
            chRightMeta.setVisibility(View.VISIBLE);
            chLiveDot.setVisibility(View.VISIBLE);
            chLiveDot.setAlpha(1f);
            chLiveDot.setBackground(UiMaterials.createStandbyRingDrawable(this, !isLight));
            chBadgeView.setBackground(null);
            chBadgeView.setPadding(0, 0, 0, 0);
            chBadgeView.setText("STANDBY");
            chBadgeView.setTextColor(isLight ? 0xFF64748B : 0xFF8C9BB0);
            chNumView.setTextColor(isLight ? 0xFF64748B : 0xFF7D8DA3);

            if (hasLastChannel) {
                if (xmltvLoader != null && !xmltvLoader.hasGuideData() && !xmltvLoader.isLoading()) {
                    xmltvLoader.loadAsync(false, null);
                }
                WebOsClient.EpgProgram curProg = findCurrentLiveTvProgram("", lastName, lastNum);
                String line1 = !lastName.isEmpty() ? lastName : ("Channel " + lastNum);
                crossFadeBannerIfKeyChanged("standby|" + lastNum + "|" + line1);
                chNameView.setText(line1);

                if (curProg != null && curProg.title != null && !curProg.title.isEmpty()) {
                    chShowView.setText(curProg.title);
                    if (chShowTimeView != null) {
                        if (curProg.startTime != null && !curProg.startTime.isEmpty()
                                && curProg.endTime != null && !curProg.endTime.isEmpty()) {
                            chShowTimeView.setText(curProg.startTime + "–" + curProg.endTime);
                            chShowTimeView.setTextColor(subMuted);
                            chShowTimeView.setVisibility(View.VISIBLE);
                        } else {
                            chShowTimeView.setVisibility(View.GONE);
                        }
                    }
                    if (curProg.startMs > 0L && curProg.endMs > curProg.startMs) {
                        float p = (float) ((double) (System.currentTimeMillis() - curProg.startMs)
                                / (double) (curProg.endMs - curProg.startMs));
                        int microTrack = isLight ? 0x14000000 : 0x1AFFFFFF;
                        int standbyFill = isLight ? 0x4564748B : 0x4D94A3B8;
                        chProgressBar.setColors(microTrack, standbyFill);
                        if (animateFromLive) {
                            chProgressBar.setAlpha(0.55f);
                            chProgressBar.animate().alpha(1f).setDuration(180).start();
                        } else {
                            chProgressBar.setAlpha(1f);
                        }
                        chProgressBar.setProgress(Math.max(0f, Math.min(1f, p)));
                        chProgressBar.setVisibility(View.VISIBLE);
                    } else {
                        chProgressBar.setVisibility(View.GONE);
                    }
                } else {
                    chShowView.setText("Last watched");
                    if (chShowTimeView != null) chShowTimeView.setVisibility(View.GONE);
                    chProgressBar.setVisibility(View.GONE);
                }

                if (!lastNum.isEmpty()) {
                    chNumView.setText("CH " + lastNum);
                    chNumView.setVisibility(View.VISIBLE);
                } else {
                    chNumView.setVisibility(View.GONE);
                }

                // Actual HD channel logo, dimmed slightly for Standby with ~6% ambient tint
                String key = ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(lastName));
                activeChannelKey = key;
                Bitmap cached = !lastName.isEmpty() ? logoLoader.loadCachedExact(lastName) : null;
                if (cached != null) {
                    chLogoBox.setBackground(chLogoBg);
                    chLogoBox.setClipToOutline(false);
                    chLogoBox.setOutlineProvider(null);
                    ChannelLogoLoader.bindLogo(chLogoBox, chLogoBg, chLogoImg, chLogoFallback, cached, 10, isLight);
                    int dom = UiMaterials.extractDominantAccent(cached, 0xFF64748B);
                    applyOledBackground((0x0F << 24) | (dom & 0x00FFFFFF));
                } else if (!lastName.isEmpty()) {
                    showBannerVectorIcon(UiMaterials.createTvIconDrawable(0xFF64748B, false), Color.TRANSPARENT);
                    applyOledBackground(0xFF475569);
                    logoLoader.loadAsync(lastName, lastImg, (loadedKey, bmp) -> {
                        if (loadedKey.equals(activeChannelKey) && currentBannerMode == 0 && bmp != null) {
                            chLogoBox.setBackground(chLogoBg);
                            chLogoBox.setClipToOutline(false);
                            chLogoBox.setOutlineProvider(null);
                            chLogoBox.setAlpha(0.78f);
                            ChannelLogoLoader.bindLogo(chLogoBox, chLogoBg, chLogoImg, chLogoFallback, bmp, 10, isLight);
                            int dom = UiMaterials.extractDominantAccent(bmp, 0xFF64748B);
                            applyOledBackground((0x0F << 24) | (dom & 0x00FFFFFF));
                        }
                    });
                } else {
                    showBannerVectorIcon(UiMaterials.createTvIconDrawable(0xFF64748B, false), Color.TRANSPARENT);
                    applyOledBackground(0xFF475569);
                }
            } else {
                activeChannelKey = "";
                String savedTvName = tv.getSavedName();
                String heading = (savedTvName != null && !savedTvName.isEmpty()) ? savedTvName : "LG webOS TV";
                crossFadeBannerIfKeyChanged("standby_empty|" + heading);
                chNameView.setText(heading);
                chShowView.setText("Ready to wake");
                if (chShowTimeView != null) chShowTimeView.setVisibility(View.GONE);
                showBannerVectorIcon(UiMaterials.createTvIconDrawable(0xFF64748B, false), Color.TRANSPARENT);
                chNumView.setVisibility(View.GONE);
                chProgressBar.setVisibility(View.GONE);
                applyOledBackground(0xFF475569);
            }
            return;
        }

        String appId = tv.getCurrentAppId();
        boolean isLiveTv = appId == null || appId.isEmpty() || appId.toLowerCase(java.util.Locale.US).contains("livetv");

        // 3. Jellyfin Active Mode
        if (isJellyfinForeground()) {
            currentBannerMode = 3;
            activeChannelKey = "";
            JellyfinNowPlayingClient.NowPlayingState np = jellyfinState;
            int jfFallbackAccent = 0xFF8B5CF6;

            if (np != null && np.isActiveMedia() && !np.title.isEmpty()) {
                crossFadeBannerIfKeyChanged("jf|" + np.itemId + "|" + np.status.name());
                chNameView.setText(np.title);
                chShowView.setText(np.subtitle);
                int accent = jfFallbackAccent;
                if (np.posterBitmap != null && !np.posterBitmap.isRecycled()) {
                    setLogoBoxClipped(true, 8);
                    chLogoBox.setPadding(0, 0, 0, 0);
                    chLogoBg.setColor(0xFF141824);
                    chLogoBg.setStroke(0, 0);
                    chLogoFallback.setVisibility(View.GONE);
                    chLogoImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    chLogoImg.setImageBitmap(np.posterBitmap);
                    chLogoImg.setVisibility(View.VISIBLE);
                    accent = UiMaterials.extractDominantAccent(np.posterBitmap, jfFallbackAccent);
                } else {
                    showBannerBundledIcon(R.drawable.ic_app_jellyfin, 10);
                }
                String rem = formatRemainingTicks(np.positionTicks, np.runTimeTicks);
                if (!rem.isEmpty()) {
                    showSwipeRemainingHint(rem);
                } else {
                    showSwipeMicroHint();
                }
                if (np.runTimeTicks > 0L) {
                    int microTrack = isLight ? 0x14000000 : 0x1AFFFFFF;
                    int jfFill = isLight ? 0x734F46E5 : 0x85818CF8;
                    chProgressBar.setColors(microTrack, jfFill);
                    chProgressBar.setProgress(np.progress);
                    chProgressBar.setVisibility(View.VISIBLE);
                } else {
                    chProgressBar.setVisibility(View.GONE);
                }
                applyOledBackground(accent);
            } else {
                String sub;
                if (jellyfinClient == null || !jellyfinClient.isConfigured()) {
                    sub = "Tap to set up Now Playing";
                } else if (np != null && np.status == JellyfinNowPlayingClient.Status.IDLE_BROWSING) {
                    sub = "Browsing library";
                } else {
                    sub = "Active on TV";
                }
                crossFadeBannerIfKeyChanged("jf_idle|" + sub);
                chNameView.setText("Jellyfin");
                chShowView.setText(sub);
                showBannerBundledIcon(R.drawable.ic_app_jellyfin, 10);
                showSwipeMicroHint();
                chProgressBar.setVisibility(View.GONE);
                applyOledBackground(jfFallbackAccent);
            }
            return;
        }

        // 4. Live TV Mode
        if (isLiveTv) {
            currentBannerMode = 2;
            if (prevMode != currentBannerMode) resetSwipeState();
            String chId = !tv.getCurChannelId().isEmpty() ? tv.getCurChannelId() : "";
            String chName = !tv.getCurChannelName().isEmpty() ? tv.getCurChannelName() : lastCh.name;
            String chNum = !tv.getCurChannelNumber().isEmpty() ? tv.getCurChannelNumber() : lastCh.number;
            String chImg = !tv.getCurChannelImg().isEmpty() ? tv.getCurChannelImg() : lastCh.imgUrl;
            String tvShow = !tv.getCurChannelShow().isEmpty() ? tv.getCurChannelShow() : "";

            if (xmltvLoader != null && !xmltvLoader.hasGuideData() && !xmltvLoader.isLoading()) {
                xmltvLoader.loadAsync(false, null);
            }

            WebOsClient.EpgProgram curProg = findCurrentLiveTvProgram(chId, chName, chNum);
            String line1 = !chName.isEmpty() ? chName : (!chNum.isEmpty() ? ("Channel " + chNum) : "Live TV");
            String line2Title;
            String line2Hours = "";
            if (curProg != null && curProg.title != null && !curProg.title.isEmpty()) {
                line2Title = curProg.title;
                if (curProg.startTime != null && !curProg.startTime.isEmpty()
                        && curProg.endTime != null && !curProg.endTime.isEmpty()) {
                    line2Hours = curProg.startTime + "–" + curProg.endTime;
                }
            } else if (!tvShow.isEmpty()) {
                String[] split = splitWebOsShow(tvShow);
                line2Title = split != null ? split[0] : tvShow;
                line2Hours = split != null ? split[1] : "";
            } else {
                line2Title = "Live TV";
            }

            crossFadeBannerIfKeyChanged("livetv|" + chNum + "|" + line1);
            chNameView.setText(line1);
            chShowView.setText(line2Title);
            if (chShowTimeView != null) {
                if (!line2Hours.isEmpty()) {
                    chShowTimeView.setText(line2Hours);
                    chShowTimeView.setVisibility(View.VISIBLE);
                } else {
                    chShowTimeView.setVisibility(View.GONE);
                }
            }

            if (prevMode == 0) {
                chNameView.animate().alpha(1f).setDuration(180).start();
                chLogoBox.animate().alpha(1f).setDuration(180).start();
                chProgressBar.animate().alpha(1f).setDuration(180).start();
            } else {
                chNameView.setAlpha(1f);
                chLogoBox.setAlpha(1f);
                chProgressBar.setAlpha(1f);
            }
            chActionPill.setVisibility(View.GONE);
            chSwipeHint.setVisibility(View.GONE);
            chRightMeta.setVisibility(View.VISIBLE);
            chLiveDot.setVisibility(View.VISIBLE);
            chLiveDot.setBackground(UiMaterials.createLiveLedDrawable(this, !isLight));
            startLiveLedPulse();
            chBadgeView.setBackground(null);
            chBadgeView.setPadding(0, 0, 0, 0);
            chBadgeView.setText("LIVE");
            chBadgeView.setTextColor(isLight ? 0xFF15803D : 0xFF4ADE80);
            chNumView.setTextColor(isLight ? 0xFF0284C7 : 0xFF38BDF8);
            if (!chNum.isEmpty()) {
                chNumView.setText("CH " + chNum);
                chNumView.setVisibility(View.VISIBLE);
            } else {
                chNumView.setVisibility(View.GONE);
            }

            if (curProg != null && curProg.startMs > 0L && curProg.endMs > curProg.startMs) {
                float p = (float) ((double) (System.currentTimeMillis() - curProg.startMs)
                        / (double) (curProg.endMs - curProg.startMs));
                int microTrack = isLight ? 0x14000000 : 0x1AFFFFFF;
                int liveFill = isLight ? 0x730284C7 : 0x8538BDF8;
                chProgressBar.setColors(microTrack, liveFill);
                chProgressBar.setProgress(Math.max(0f, Math.min(1f, p)));
                chProgressBar.setVisibility(View.VISIBLE);
            } else {
                chProgressBar.setVisibility(View.GONE);
            }

            String key = ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(chName));
            activeChannelKey = key;
            Bitmap cached = !chName.isEmpty() ? logoLoader.loadCachedExact(chName) : null;
            if (cached != null) {
                chLogoBox.setBackground(chLogoBg);
                chLogoBox.setClipToOutline(false);
                chLogoBox.setOutlineProvider(null);
                ChannelLogoLoader.bindLogo(chLogoBox, chLogoBg, chLogoImg, chLogoFallback, cached, 10, isLight);
                applyOledBackground(UiMaterials.extractDominantAccent(cached, CYAN));
            } else if (!chName.isEmpty()) {
                setLogoBoxClipped(true, 10);
                ChannelLogoLoader.showLogoFallback(chLogoBox, chLogoBg, chLogoImg, chLogoFallback,
                        makeInitials(chName, chNum), pickChannelColor(chName), 10);
                applyOledBackground(pickChannelColor(chName));
                logoLoader.loadAsync(chName, chImg, (loadedKey, bmp) -> {
                    if (loadedKey.equals(activeChannelKey) && currentBannerMode == 2 && bmp != null) {
                        chLogoBox.setBackground(chLogoBg);
                        chLogoBox.setClipToOutline(false);
                        chLogoBox.setOutlineProvider(null);
                        ChannelLogoLoader.bindLogo(chLogoBox, chLogoBg, chLogoImg, chLogoFallback, bmp, 10, isLight);
                        applyOledBackground(UiMaterials.extractDominantAccent(bmp, CYAN));
                    }
                });
            } else {
                showBannerVectorIcon(UiMaterials.createTvIconDrawable(CYAN, false), subtleIconBg);
                applyOledBackground(CYAN);
            }
            return;
        }

        // 5. External Input Mode (HDMI 1/2/3, AV, etc.)
        if (isExternalInputApp(appId)) {
            currentBannerMode = 4;
            activeChannelKey = "";
            String inputLabel = tv.resolveFriendlyAppName(appId);
            if (inputLabel == null || inputLabel.isEmpty()) inputLabel = appId;
            crossFadeBannerIfKeyChanged("hdmi|" + appId);
            chNameView.setText(inputLabel);
            chShowView.setText("External Input");
            showBannerVectorIcon(UiMaterials.createHdmiIconDrawable(CYAN), subtleIconBg);
            showSwipeMicroHint();
            chProgressBar.setVisibility(View.GONE);
            applyOledBackground(CYAN);
            return;
        }

        // 6. Other Apps Mode (All 150+ bundled icons + Tier 2 live TV icon + Tier 3 monogram)
        currentBannerMode = 5;
        activeChannelKey = "";
        String appName = tv.resolveFriendlyAppName(appId);
        if (appName == null || appName.isEmpty()) appName = appId;
        crossFadeBannerIfKeyChanged("app|" + appId);
        chNameView.setText(appName);
        chShowView.setText("Active on TV");

        WebOsClient.AppItem meta = findAppMetaById(appId, appName);
        int accent = CYAN;
        int bundledRes = AppIconResolver.resolveBundledIconRes(appId, appName);
        if (bundledRes != 0) {
            showBannerBundledIcon(bundledRes, 10);
            Bitmap bmp = appIconResolver.getBundledBitmap(bundledRes);
            if (bmp != null) accent = UiMaterials.extractDominantAccent(bmp, CYAN);
        } else {
            final String expectedBannerAppId = appId;
            setLogoBoxClipped(true, 10);
            chLogoBox.setPadding(0, 0, 0, 0);
            chLogoBg.setColor(subtleIconBg);
            chLogoBg.setStroke(0, 0);
            chLogoFallback.setVisibility(View.GONE);
            chLogoImg.setVisibility(View.VISIBLE);
            appIconResolver.bindAppIcon(chLogoImg, meta, dp(10), (loadedId, bmp, fromBundled) -> {
                if (currentBannerMode == 5 && expectedBannerAppId.equals(loadedId) && bmp != null) {
                    applyOledBackground(UiMaterials.extractDominantAccent(bmp, CYAN));
                }
            });
            Bitmap cur = appIconResolver.getBitmapForShortcut(meta);
            if (cur != null) accent = UiMaterials.extractDominantAccent(cur, CYAN);
        }
        showSwipeMicroHint();
        chProgressBar.setVisibility(View.GONE);
        applyOledBackground(accent);
    }

    // --- Inline Temporary HUD Overlay inside OLED Banner ---

    private void onVolumeStep(int dir) {
        lastUserVolActionMs = System.currentTimeMillis();
        lastVolDir = dir;
        if (dir > 0) tv.volumeUp();
        else tv.volumeDown();
        showVolumeHud(tv.getVolume(), tv.isMuted(), dir);
    }

    private void onMuteAction() {
        lastUserVolActionMs = System.currentTimeMillis();
        tv.toggleMute();
        boolean muted = tv.isMuted();
        showMuteHud(muted);
    }

    private void onDigitPressed(String digit) {
        tv.sendButton(digit);
        if (digitBuffer.length() >= 4) {
            digitBuffer = digit;
        } else {
            digitBuffer = digitBuffer + digit;
        }
        bannerHandler.removeCallbacks(clearDigitBufferRunnable);
        bannerHandler.postDelayed(clearDigitBufferRunnable, 2600L);
        showDigitEntryHud(digitBuffer);
    }

    private void showVolumeHud(int volume, boolean muted, int dir) {
        if (tv != null && (!tv.isVolumeSupported() || (volume < 0 && isExternalAudioOutput(tv.getSoundOutput())))) {
            String dirLabel = dir > 0 ? "Volume +" : (dir < 0 ? "Volume −" : "Volume");
            showHudOverlay(
                    UiMaterials.createSpeakerIconDrawable(CYAN, false),
                    "HDMI ARC",
                    dirLabel,
                    -1f,
                    CYAN,
                    CYAN);
            return;
        }
        if (volume < 0) {
            String dirLabel = dir > 0 ? "Volume +" : (dir < 0 ? "Volume −" : "Volume");
            showHudOverlay(
                    UiMaterials.createSpeakerIconDrawable(CYAN, muted),
                    "Volume",
                    dirLabel,
                    -1f,
                    CYAN,
                    CYAN);
            return;
        }
        int accent = muted ? ACCENT : CYAN;
        showHudOverlay(
                UiMaterials.createSpeakerIconDrawable(accent, muted),
                muted ? "Muted" : "Volume",
                String.valueOf(volume),
                Math.max(0f, Math.min(1f, volume / 100f)),
                accent,
                accent);
    }

    private static boolean isExternalAudioOutput(String out) {
        if (out == null) return false;
        String low = out.toLowerCase(java.util.Locale.US);
        return low.contains("arc") || low.contains("optical") || low.contains("bt") || low.contains("bluetooth") || low.contains("lineout");
    }

    private void showMuteHud(boolean muted) {
        int accent = muted ? ACCENT : CYAN;
        showHudOverlay(
                UiMaterials.createSpeakerIconDrawable(accent, muted),
                muted ? "Audio Muted" : "Audio Unmuted",
                "",
                -1f,
                accent,
                accent);
    }

    private void showDigitEntryHud(String digits) {
        StringBuilder formatted = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0) formatted.append(' ');
            formatted.append(digits.charAt(i));
        }
        if (digits.length() < 3) {
            formatted.append(" _");
        }
        showHudOverlay(
                UiMaterials.createTvIconDrawable(CYAN, false),
                "Tune Channel",
                formatted.toString(),
                -1f,
                CYAN,
                CYAN);
    }

    private void showScreenStateHud(boolean screenOff) {
        int accent = screenOff ? AMBER : CYAN;
        showHudOverlay(
                UiMaterials.createTvIconDrawable(accent, screenOff),
                screenOff ? "Screen Off" : "Display On",
                "",
                -1f,
                accent,
                accent);
    }

    private void showHudOverlay(Drawable icon, String label, String valueText,
                                float barFraction, int barColor, int borderColor) {
        showHudOverlay(icon, label, valueText, barFraction, barColor, borderColor, 1800L);
    }

    private void showHudOverlay(Drawable icon, String label, String valueText,
                                float barFraction, int barColor, int borderColor, long durationMs) {
        if (chHudOverlay == null) return;
        resetSwipeState();
        GradientDrawable hudBg = new GradientDrawable();
        hudBg.setCornerRadius(dp(16));
        hudBg.setColor(isLight ? 0xF2EEF4FB : 0xF00B1018);
        hudBg.setStroke(dp(1), (0x88 << 24) | (borderColor & 0x00FFFFFF));
        chHudOverlay.setBackground(hudBg);

        hudIcon.setImageDrawable(icon);
        hudTitle.setText(label);

        if (barFraction >= 0f) {
            hudBar.setVisibility(View.VISIBLE);
            hudBar.setColors(isLight ? 0x22000000 : 0x2EFFFFFF, barColor);
            hudBar.setProgress(barFraction);
            LinearLayout.LayoutParams tLp = (LinearLayout.LayoutParams) hudTitle.getLayoutParams();
            tLp.weight = 0f;
            tLp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            hudTitle.setLayoutParams(tLp);
        } else {
            hudBar.setVisibility(View.GONE);
            LinearLayout.LayoutParams tLp = (LinearLayout.LayoutParams) hudTitle.getLayoutParams();
            tLp.weight = 1f;
            tLp.width = 0;
            hudTitle.setLayoutParams(tLp);
        }

        if (valueText != null && !valueText.isEmpty()) {
            hudValue.setVisibility(View.VISIBLE);
            hudValue.setText(valueText);
            hudValue.setTextColor(barFraction >= 0f ? (isLight ? 0xFF0F172A : 0xFFF8FAFC) : barColor);
            hudValue.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(barFraction >= 0f ? 18f : 16f, 1.15f));
        } else {
            hudValue.setVisibility(View.GONE);
        }

        bannerHandler.removeCallbacks(dismissHudRunnable);
        chHudOverlay.animate().cancel();
        if (chHudOverlay.getVisibility() != View.VISIBLE) {
            chHudOverlay.setAlpha(0f);
            chHudOverlay.setVisibility(View.VISIBLE);
            chHudOverlay.animate().alpha(1f).setDuration(110).start();
        } else if (chHudOverlay.getAlpha() < 1f) {
            chHudOverlay.animate().alpha(1f).setDuration(110).start();
        }
        bannerHandler.postDelayed(dismissHudRunnable, durationMs);
    }

    private void hideHudOverlay() {
        if (chHudOverlay == null || chHudOverlay.getVisibility() != View.VISIBLE) return;
        chHudOverlay.animate().cancel();
        chHudOverlay.animate().alpha(0f).setDuration(160).withEndAction(() -> {
            if (chHudOverlay != null) chHudOverlay.setVisibility(View.GONE);
        }).start();
    }

    private void setShowText(String next, boolean active) {
        if (!next.equals(chShowView.getText().toString())) {
            chShowView.setText(next);
        }
        chShowView.setTextColor(active ? TEXT : TEXT_DIM);
    }

    private GradientDrawable pillSolid(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable pillOutlined(int color, int strokeColor, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), strokeColor);
        return d;
    }

    private static String makeInitials(String name, String num) {
        if (name == null || name.isEmpty()) return num.isEmpty() ? "TV" : num;
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(3, parts[0].length())).toUpperCase();
        return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase();
    }

    private static int pickChannelColor(String name) {
        int[] palette = {0xFF0284C7, 0xFF2563EB, 0xFF7C3AED, 0xFFDB2777, 0xFFEA580C, 0xFF0D9488};
        return palette[Math.abs((name != null ? name : "").hashCode()) % palette.length];
    }

    @Override
    public void onVolumeChanged(int volume, boolean muted) {
        updateMuteButtons(volume, muted);
        if (System.currentTimeMillis() - lastUserVolActionMs < 2500L) {
            showVolumeHud(volume, muted, lastVolDir);
        }
    }

    private void updateMuteButtons(int volume, boolean muted) {
        String label = muted ? "MUTED" : (volume >= 0 ? ("VOL " + volume) : "MUTE");
        String desc = muted ? "Unmute TV audio" : (volume >= 0 ? ("Mute TV audio, current volume " + volume) : "Mute TV audio");
        int fg = muted ? 0xFFF43F5E : TEXT_DIM;
        int border = muted ? 0xAAF59E0B : 0;
        if (muteBtn != null) {
            muteBtn.setText(label);
            muteBtn.setTextColor(fg);
            muteBtn.setBackground(muted
                    ? UiMaterials.createTintedKeycapDrawable(this, isLight, 12, false, border)
                    : UiMaterials.createKeycapDrawable(this, isLight, 12, false));
            muteBtn.setContentDescription(desc);
        }
        if (mediaMuteBtn != null) {
            mediaMuteBtn.setText(label);
            mediaMuteBtn.setTextColor(fg);
            mediaMuteBtn.setBackground(muted
                    ? UiMaterials.createTintedKeycapDrawable(this, isLight, 12, false, border)
                    : UiMaterials.createKeycapDrawable(this, isLight, 12, false));
            mediaMuteBtn.setContentDescription(desc);
        }
        if (compactMuteBtn != null) {
            compactMuteBtn.setText(label);
            compactMuteBtn.setTextColor(fg);
            compactMuteBtn.setBackground(muted
                    ? UiMaterials.createTintedKeycapDrawable(this, isLight, 12, false, border)
                    : UiMaterials.createKeycapDrawable(this, isLight, 12, false));
            compactMuteBtn.setContentDescription(desc);
        }
    }

    private WebOsClient.AppItem findAppMetaById(String appId, String fallbackLabel) {
        if (appId != null) {
            for (WebOsClient.AppItem a : allLaunchPointsCache) {
                if (a != null && appId.equals(a.id)) return a;
            }
            for (WebOsClient.AppItem a : dockSlots) {
                if (a != null && appId.equals(a.id)) return a;
            }
            if (tv != null) {
                for (WebOsClient.AppItem a : tv.getCachedApps()) {
                    if (a != null && appId.equals(a.id)) return a;
                }
            }
        }
        return new WebOsClient.AppItem(appId == null ? "" : appId,
                fallbackLabel == null ? "" : fallbackLabel, false);
    }

    @Override
    public void onAppsLoaded(List<WebOsClient.AppItem> items) {
        if (appIconResolver != null && tv != null) {
            appIconResolver.setTvHost(tv.getSavedIp());
        }
        List<WebOsClient.AppItem> apps = new ArrayList<>();
        List<WebOsClient.AppItem> inputs = new ArrayList<>();
        for (WebOsClient.AppItem item : items) {
            if (item.isInput) inputs.add(item);
            else apps.add(item);
        }
        if (inputs.isEmpty()) {
            inputs.add(new WebOsClient.AppItem("HDMI_1", "HDMI 1", true));
            inputs.add(new WebOsClient.AppItem("HDMI_2", "HDMI 2", true));
            inputs.add(new WebOsClient.AppItem("HDMI_3", "HDMI 3", true));
        }

        cachedInputsList.clear();
        cachedInputsList.addAll(inputs);

        if (!apps.isEmpty()) {
            allLaunchPointsCache.clear();
            allLaunchPointsCache.addAll(apps);
            saveAppsListToPref(PREF_CACHED_LAUNCH_POINTS, apps);

            boolean userCustomized = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).getBoolean(PREF_DOCK_CUSTOMIZED, false);
            if (!userCustomized && tv != null && tv.isConnected()) {
                List<WebOsClient.AppItem> picked = autoSelectTop4Apps(apps);
                dockSlots.clear();
                dockSlots.addAll(picked);
                saveAppsListToPref(PREF_DOCK_SLOTS, dockSlots);
            } else {
                // Refresh metadata & real TV appIds for existing dock slots
                boolean changed = false;
                if (dockSlots.size() < 4) {
                    List<WebOsClient.AppItem> saved = loadAppsListFromPref(PREF_DOCK_SLOTS);
                    dockSlots.clear();
                    dockSlots.addAll(saved.size() >= 4 ? saved.subList(0, 4) : getUniversalDefaultDock());
                    changed = true;
                }
                for (int i = 0; i < dockSlots.size(); i++) {
                    WebOsClient.AppItem cur = dockSlots.get(i);
                    WebOsClient.AppItem match = findMatchingApp(apps, cur);
                    if (match != null) {
                        if (!match.id.equals(cur.id) || !match.largeIcon.equals(cur.largeIcon)
                                || !match.iconColor.equals(cur.iconColor) || !match.label.equals(cur.label)) {
                            dockSlots.set(i, match);
                            changed = true;
                        }
                    }
                }
                if (changed) saveAppsListToPref(PREF_DOCK_SLOTS, dockSlots);
            }
        } else if (dockSlots.size() < 4) {
            List<WebOsClient.AppItem> saved = loadAppsListFromPref(PREF_DOCK_SLOTS);
            dockSlots.clear();
            dockSlots.addAll(saved.size() >= 4 ? saved.subList(0, 4) : getUniversalDefaultDock());
        }

        populateLauncherRow(appsRow, dockSlots);
        refreshQuickSwitchLabels();
        updateLauncherShortcuts(dockSlots, false);
    }

    private void updateLauncherShortcuts(List<WebOsClient.AppItem> apps, boolean force) {
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || apps == null) return;
        int max = Math.min(4, sm.getMaxShortcutCountPerActivity());
        if (max <= 0) return;

        List<WebOsClient.AppItem> selected = new ArrayList<>();
        for (WebOsClient.AppItem item : apps) {
            if (item == null || item.isInput || item.id.isEmpty()) continue;
            if (item.id.contains("livetv")) continue;
            selected.add(item);
            if (selected.size() >= max) break;
        }
        if (selected.isEmpty()) {
            for (WebOsClient.AppItem item : apps) {
                if (item != null && !item.isInput && !item.id.isEmpty()) {
                    selected.add(item);
                    if (selected.size() >= max) break;
                }
            }
        }

        StringBuilder sig = new StringBuilder();
        for (WebOsClient.AppItem item : selected) {
            sig.append(item.id).append('|').append(item.label).append(';');
        }
        String nextSig = sig.toString();
        if (!force && nextSig.equals(lastShortcutSig)) return;
        lastShortcutSig = nextSig;
        shortcutApps = new ArrayList<>(selected);

        List<ShortcutInfo> shortcuts = new ArrayList<>(selected.size());
        for (int i = 0; i < selected.size(); i++) {
            WebOsClient.AppItem item = selected.get(i);
            Intent launchIntent = new Intent(this, MainActivity.class)
                    .setAction(ACTION_LAUNCH_TV_APP)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(EXTRA_APP_ID, item.id)
                    .putExtra(EXTRA_APP_LABEL, item.label)
                    .putExtra(EXTRA_APP_INPUT, item.isInput);
            ShortcutInfo.Builder b = new ShortcutInfo.Builder(this, "tv_app_" + item.id)
                    .setShortLabel(item.label)
                    .setLongLabel("Open " + item.label)
                    .setRank(i)
                    .setIntent(launchIntent);
            Bitmap iconBmp = createShortcutIconBitmap(item);
            if (iconBmp != null) {
                b.setIcon(Icon.createWithBitmap(iconBmp));
            }
            shortcuts.add(b.build());
        }
        try {
            sm.setDynamicShortcuts(shortcuts);
        } catch (Exception ignored) {}
    }

    private Bitmap createShortcutIconBitmap(WebOsClient.AppItem item) {
        int size = Math.max(96, Math.min(192, dp(48)));
        Bitmap src = appIconResolver != null ? appIconResolver.getBitmapForShortcut(item) : null;
        if (src != null) {
            Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            float r = size * 0.22f;
            android.graphics.Path clip = new android.graphics.Path();
            clip.addRoundRect(new RectF(0f, 0f, size, size), r, r, android.graphics.Path.Direction.CW);
            c.clipPath(clip);
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(src, null, new RectF(0f, 0f, size, size), bp);
            return out;
        }
        return null;
    }

    private void populateLauncherRow(LinearLayout row, List<WebOsClient.AppItem> items) {
        row.removeAllViews();
        int count = Math.min(items.size(), 4);
        for (int i = 0; i < count; i++) {
            final WebOsClient.AppItem item = items.get(i);
            FrameLayout slot = new FrameLayout(this);
            View btn = buildAppButton(i, item);
            slot.addView(btn, new FrameLayout.LayoutParams(dp(62), dp(62), Gravity.CENTER));
            row.addView(slot, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        if (count > 0) {
            View div = new View(this);
            div.setBackgroundColor(isLight ? 0x240F172A : 0x28FFFFFF);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(1), dp(32));
            dLp.gravity = Gravity.CENTER_VERTICAL;
            dLp.leftMargin = dp(4);
            dLp.rightMargin = dp(4);
            row.addView(div, dLp);
        }
        FrameLayout modesSlot = new FrameLayout(this);
        FrameLayout modesBtn = new FrameLayout(this);
        modesBtn.setBackground(UiMaterials.createDockSlot5Background(this, isLight));
        UiMaterials.applyKeyElevation(this, modesBtn);
        UiMaterials.attachKeyPhysics(modesBtn, () -> UiMaterials.hapticPress(this, modesBtn));
        UiMaterials.applyUniformTileMask(modesBtn, dp(14));
        modesBtn.setContentDescription("Inputs and Modes");

        ImageView plug = new ImageView(this);
        plug.setScaleType(ImageView.ScaleType.FIT_CENTER);
        plug.setImageDrawable(makeInputIconDrawable("HDMI", "Inputs"));
        modesBtn.addView(plug, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));

        modesBtn.setOnClickListener(v -> showUnifiedModesDialog());
        modesSlot.addView(modesBtn, new FrameLayout.LayoutParams(dp(62), dp(62), Gravity.CENTER));
        row.addView(modesSlot, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    }

    private void showUnifiedModesDialog() {
        String[][] entries = {
                {"input", "HDMI Inputs (" + resolveActiveInputPillLabel() + ")"},
                {"picture", "Picture Mode (" + lookupPresetLabel(PICTURE_MODES, tv != null ? tv.getPictureMode() : "", 2, "Auto") + ")"},
                {"sound", "Audio Output (" + lookupPresetLabel(SOUND_OUTPUTS, tv != null ? tv.getSoundOutput() : "", 2, "Auto") + ")"},
                {"keyboard", "TV Keyboard (IME)"}
        };
        showPresetModeDialog("Inputs & Modes", "Choose a category to switch without opening TV settings",
                entries, "", (key, title) -> {
                    if ("input".equals(key)) {
                        showInputPickerDialog();
                    } else if ("picture".equals(key)) {
                        showPresetModeDialog("Picture Mode", "Tap to switch preset • Long-press toggles Filmmaker ↔ Game",
                                PICTURE_MODES, tv.getPictureMode(),
                                (k, t) -> tv.setPictureMode(k, t));
                    } else if ("sound".equals(key)) {
                        showPresetModeDialog("Audio Output", "Tap to switch speaker • Long-press toggles TV Spk ↔ ARC",
                                SOUND_OUTPUTS, tv.getSoundOutput(),
                                (k, t) -> tv.setSoundOutput(k, t));
                    } else if ("keyboard".equals(key)) {
                        toggleKeyboard();
                    }
                });
    }

    private void showEpgRegionDialog() {
        if (xmltvLoader == null) return;
        final boolean[] enabledRef = {xmltvLoader.isEnabled()};
        final String[] primaryRef = {xmltvLoader.getPrimaryCountry()};
        final String[] secondaryRef = {xmltvLoader.getSecondaryCountry()};
        final boolean[] customOnlyRef = {xmltvLoader.isUseCustomOnly()};
        final String autoCode = XmltvGuideLoader.autoDetectCountryCode();

        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(SURF_TOP);
        bg.setStroke(dp(1), STROKE);
        sheet.setBackground(bg);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("EPG Guide Region");
        title.setTextColor(TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView closeX = new TextView(this);
        closeX.setText("✕");
        closeX.setContentDescription("Close");
        closeX.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        closeX.setTextColor(TEXT_DIM);
        closeX.setGravity(Gravity.CENTER);
        closeX.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(closeX, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(10);
        sheet.addView(hdr, hLp);

        LinearLayout card = makeSettingsCard();
        card.addView(makeSwitchRow("Enable TV Guide (EPG)", "Fetch 12h schedules & logos",
                enabledRef[0], (sw, checked) -> enabledRef[0] = checked));
        card.addView(makeCardDivider());

        XmltvGuideLoader.CountrySpec pSpec = XmltvGuideLoader.findCountryByCode(primaryRef[0]);
        final LinearLayout primaryRow = makeActionRow("Primary Country",
                pSpec != null ? pSpec.name : primaryRef[0], "PICK", false, null);
        final TextView primarySub = (TextView) ((LinearLayout) primaryRow.getChildAt(0)).getChildAt(1);
        primaryRow.setOnClickListener(v -> showCountryPickerDialog("Primary Country", false, autoCode, code -> {
            primaryRef[0] = code;
            XmltvGuideLoader.CountrySpec sp = XmltvGuideLoader.findCountryByCode(code);
            primarySub.setText(sp != null ? sp.name : code);
        }));
        card.addView(primaryRow);
        card.addView(makeCardDivider());

        XmltvGuideLoader.CountrySpec sSpec = XmltvGuideLoader.findCountryByCode(secondaryRef[0]);
        final LinearLayout secondaryRow = makeActionRow("Secondary Country",
                sSpec != null ? sSpec.name : "None", "PICK", false, null);
        final TextView secondarySub = (TextView) ((LinearLayout) secondaryRow.getChildAt(0)).getChildAt(1);
        secondaryRow.setOnClickListener(v -> showCountryPickerDialog("Secondary Country", true, autoCode, code -> {
            secondaryRef[0] = code;
            XmltvGuideLoader.CountrySpec sp = XmltvGuideLoader.findCountryByCode(code);
            secondarySub.setText(sp != null ? sp.name : "None");
        }));
        card.addView(secondaryRow);
        card.addView(makeCardDivider());

        LinearLayout urlBox = new LinearLayout(this);
        urlBox.setOrientation(LinearLayout.VERTICAL);
        urlBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView urlLbl = new TextView(this);
        urlLbl.setText("Custom XMLTV URL (Optional)");
        urlLbl.setTextColor(TEXT);
        urlLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        urlLbl.setTypeface(Typeface.DEFAULT_BOLD);
        urlBox.addView(urlLbl);

        final EditText urlInput = new EditText(this);
        urlInput.setHint("https://example.com/guide.xml.gz");
        urlInput.setHintTextColor(HINT_COLOR);
        urlInput.setTextColor(TEXT);
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        urlInput.setSingleLine(true);
        urlInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setText(xmltvLoader.getCustomUrl());
        urlBox.addView(urlInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(urlBox);
        card.addView(makeCardDivider());

        card.addView(makeSwitchRow("Use custom URL only", "Skip built-in country feeds",
                customOnlyRef[0], (sw, checked) -> customOnlyRef[0] = checked));
        sheet.addView(card, lpMatchWrap(0, 12));

        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancelBtn = new TextView(this);
        cancelBtn.setText("Cancel");
        cancelBtn.setTextColor(TEXT_DIM);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setPadding(dp(12), dp(11), dp(12), dp(11));
        cancelBtn.setBackground(rippleBg(SURF_ALT, 12));
        cancelBtn.setOnClickListener(v -> dlg.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.rightMargin = dp(8);
        footer.addView(cancelBtn, cLp);

        TextView saveBtn = new TextView(this);
        saveBtn.setText("Save & Sync");
        saveBtn.setTextColor(Color.WHITE);
        saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setPadding(dp(12), dp(11), dp(12), dp(11));
        GradientDrawable sBg = new GradientDrawable();
        sBg.setCornerRadius(dp(12));
        sBg.setColor(0xFF2563EB);
        saveBtn.setBackground(sBg);
        saveBtn.setOnClickListener(v -> {
            UiMaterials.hapticConfirm(this, v);
            String customUrl = urlInput.getText() == null ? "" : urlInput.getText().toString().trim();
            xmltvLoader.applyConfig(enabledRef[0], primaryRef[0], secondaryRef[0], customUrl, customOnlyRef[0]);
            if (epgRegionSubView != null) {
                epgRegionSubView.setText(xmltvLoader.getRegionSummary());
            }
            if (epgController != null) epgController.onXmltvUpdated();
            renderBanner();
            if (enabledRef[0]) {
                Toast.makeText(this, "Syncing EPG…", Toast.LENGTH_SHORT).show();
                final XmltvGuideLoader.Listener[] once = new XmltvGuideLoader.Listener[1];
                once[0] = count -> {
                    xmltvLoader.removeListener(once[0]);
                    Toast.makeText(MainActivity.this, "EPG updated", Toast.LENGTH_SHORT).show();
                };
                xmltvLoader.addListener(once[0]);
            } else {
                Toast.makeText(this, "EPG disabled", Toast.LENGTH_SHORT).show();
            }
            dlg.dismiss();
        });
        footer.addView(saveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(footer, lpMatchWrap(0, 0));

        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.92f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.getAttributes().setBlurBehindRadius(dp(18));
            }
        }
        dlg.show();
    }

    private void showCountryPickerDialog(String dialogTitle, final boolean includeNone,
            final String autoCode, final java.util.function.Consumer<String> onSelected) {
        final List<XmltvGuideLoader.CountrySpec> catalog = XmltvGuideLoader.getCountryCatalog();
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(14));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(SURF_TOP);
        bg.setStroke(dp(1), STROKE);
        sheet.setBackground(bg);

        TextView title = new TextView(this);
        title.setText(dialogTitle);
        title.setTextColor(TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.bottomMargin = dp(8);
        sheet.addView(title, tLp);

        EditText search = new EditText(this);
        search.setHint("Search country…");
        search.setHintTextColor(HINT_COLOR);
        search.setTextColor(TEXT);
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        search.setSingleLine(true);
        search.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable sBg = new GradientDrawable();
        sBg.setCornerRadius(dp(12));
        sBg.setColor(SURF_ALT);
        sBg.setStroke(dp(1), STROKE);
        search.setBackground(sBg);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.bottomMargin = dp(10);
        sheet.addView(search, sLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        final Runnable[] renderRef = new Runnable[1];
        final String[] qRef = {""};
        renderRef[0] = () -> {
            list.removeAllViews();
            String q = qRef[0].trim().toLowerCase(java.util.Locale.US);
            if (includeNone && (q.isEmpty() || "none".contains(q))) {
                TextView noneRow = new TextView(this);
                noneRow.setText("None");
                noneRow.setTextColor(TEXT);
                noneRow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                noneRow.setPadding(dp(12), dp(11), dp(12), dp(11));
                noneRow.setBackground(rippleBg(SURF_ALT, 10));
                noneRow.setOnClickListener(v -> {
                    onSelected.accept("");
                    dlg.dismiss();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(5);
                list.addView(noneRow, lp);
            }
            for (final XmltvGuideLoader.CountrySpec c : catalog) {
                if (!q.isEmpty() && !c.name.toLowerCase(java.util.Locale.US).contains(q)
                        && !c.iso2.toLowerCase(java.util.Locale.US).contains(q)
                        && !c.code.toLowerCase(java.util.Locale.US).contains(q)) {
                    continue;
                }
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                row.setBackground(rippleBg(SURF_ALT, 10));
                TextView name = new TextView(this);
                name.setText(c.name);
                name.setTextColor(TEXT);
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                row.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                TextView tag = new TextView(this);
                tag.setText(c.code.equals(autoCode) ? (c.iso2 + " · Auto") : c.iso2);
                tag.setTextColor(c.code.equals(autoCode) ? CYAN : (TEXT_DIM));
                tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                tag.setTypeface(Typeface.DEFAULT_BOLD);
                row.addView(tag);
                row.setOnClickListener(v -> {
                    onSelected.accept(c.code);
                    dlg.dismiss();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(5);
                list.addView(row, lp);
            }
        };
        renderRef[0].run();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                qRef[0] = s == null ? "" : s.toString();
                renderRef[0].run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        scroll.addView(list);
        int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.52f);
        sheet.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.min(maxH, dp(380))));

        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.88f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    private void showMainSettingsMenu() {
        final android.content.SharedPreferences prefs = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE);
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(16), dp(16), dp(16), dp(16));

        // Header
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout badge = new FrameLayout(this);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(SURF_ALT);
        badgeBg.setCornerRadius(dp(10));
        badge.setBackground(badgeBg);
        ImageView tvIcon = new ImageView(this);
        tvIcon.setImageDrawable(makeVectorIcon(IC_MODES, 0xFF60A5FA));
        badge.addView(tvIcon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        hdr.addView(badge, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText("Settings");
        titleTv.setTextColor(TEXT);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(titleTv);

        TextView subTv = new TextView(this);
        String tvName = tv != null ? tv.getSavedName() : "LG webOS TV";
        boolean connected = tv != null && tv.getState() == WebOsClient.State.CONNECTED;
        subTv.setText(connected ? tvName + " • Connected" : tvName + " • Offline");
        subTv.setTextColor(TEXT_DIM);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        titleCol.addView(subTv);

        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.leftMargin = dp(10);
        hdr.addView(titleCol, tcLp);

        TextView closeBtn = new TextView(this);
        closeBtn.setText("✕");
        closeBtn.setContentDescription("Close settings");
        closeBtn.setTextColor(TEXT_DIM);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        closeBtn.setGravity(Gravity.CENTER);
        GradientDrawable closeBg = new GradientDrawable();
        closeBg.setShape(GradientDrawable.OVAL);
        closeBg.setColor(SURF_ALT);
        closeBtn.setBackground(new android.graphics.drawable.InsetDrawable(closeBg, dp(6)));
        closeBtn.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(closeBtn, new LinearLayout.LayoutParams(dp(48), dp(48)));
        sheet.addView(hdr, lpMatchWrap(0, 12));

        // 1. TV & CONNECTION
        sheet.addView(makeSectionHeader("TV & CONNECTION"));
        LinearLayout connCard = makeSettingsCard();
        connCard.addView(makeActionRow("TV Keyboard (IME)", "Sync soft keyboard text", "OPEN", false, v -> {
            dlg.dismiss();
            if (epgOpen) setEpgPageOpen(false);
            toggleKeyboard();
        }));
        connCard.addView(makeCardDivider());
        connCard.addView(makeActionRow("Reconnect / Scan LAN", "Search local network", "SCAN NOW", true, v -> {
            tv.scanNetwork();
            Toast.makeText(this, "Scanning LAN for LG TV...", Toast.LENGTH_SHORT).show();
        }));
        connCard.addView(makeCardDivider());
        connCard.addView(makeActionRow("TV Setup & Pairing", "Configure IP, MAC & Wake-on-LAN", "›", false, v -> {
            dlg.dismiss();
            showTvSettingsDialog(null);
        }));
        connCard.addView(makeCardDivider());
        String epgUpdated = xmltvLoader != null ? xmltvLoader.getUpdatedLabel() : "";
        String syncSub = (xmltvLoader != null && !xmltvLoader.isEnabled())
                ? "EPG disabled"
                : (epgUpdated.isEmpty() ? "Not synced yet" : ("Updated at " + epgUpdated));
        connCard.addView(makeActionRow("EPG Guide Sync", syncSub, "SYNC NOW", false, v -> {
            if (xmltvLoader != null && !xmltvLoader.isEnabled()) {
                showEpgRegionDialog();
                return;
            }
            if (xmltvLoader != null) xmltvLoader.loadAsync(true, null);
            if (epgController != null) epgController.onOpen();
            Toast.makeText(this, "Syncing EPG guide...", Toast.LENGTH_SHORT).show();
        }));
        connCard.addView(makeCardDivider());
        String regionSummary = xmltvLoader != null ? xmltvLoader.getRegionSummary() : "Auto";
        final LinearLayout epgRegionRow = makeActionRow("EPG Guide Region", regionSummary, "CHANGE", false, v -> {
            showEpgRegionDialog();
        });
        epgRegionSubView = (TextView) ((LinearLayout) epgRegionRow.getChildAt(0)).getChildAt(1);
        connCard.addView(epgRegionRow);
        connCard.addView(makeCardDivider());
        String jfUrl = jellyfinClient != null ? jellyfinClient.getUrl() : "";
        boolean jfReady = jellyfinClient != null && jellyfinClient.isConfigured();
        String jfSub = jfReady ? JellyfinNowPlayingClient.getHostLabel(jfUrl) : "Not configured";
        LinearLayout jfRow = makeActionRow("Jellyfin Now Playing", jfSub, jfReady ? "EDIT" : "SET UP", false, v -> {
            showJellyfinConfigDialog();
        });
        LinearLayout jfTextCol = (LinearLayout) jfRow.getChildAt(0);
        jfSettingsSubView = (TextView) jfTextCol.getChildAt(1);
        jfSettingsPillView = (TextView) jfRow.getChildAt(1);
        connCard.addView(jfRow);
        sheet.addView(connCard, lpMatchWrap(0, 10));

        // 2. PREFERENCES
        sheet.addView(makeSectionHeader("PREFERENCES"));
        LinearLayout prefCard = makeSettingsCard();
        prefCard.addView(makeSwitchRow("Keep Screen Awake", "Prevent display timeout",
                prefs.getBoolean("keep_awake", false), (sw, checked) -> {
                    prefs.edit().putBoolean("keep_awake", checked).apply();
                    if (checked) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }));
        prefCard.addView(makeCardDivider());
        prefCard.addView(makeSwitchRow("Haptic Feedback", "Vibrates on button press",
                prefs.getBoolean("haptics_enabled", true), (sw, checked) ->
                        prefs.edit().putBoolean("haptics_enabled", checked).apply()));
        prefCard.addView(makeCardDivider());
        prefCard.addView(makeSwitchRow("Button Click Sound", "Subtle mechanical key sound",
                prefs.getBoolean("click_sound_enabled", false), (sw, checked) ->
                        prefs.edit().putBoolean("click_sound_enabled", checked).apply()));
        prefCard.addView(makeCardDivider());
        prefCard.addView(makeSwitchRow("Confirm EXIT (double-tap)", "Prevent accidental playback exit",
                prefs.getBoolean("confirm_exit_double_tap", true), (sw, checked) ->
                        prefs.edit().putBoolean("confirm_exit_double_tap", checked).apply()));
        prefCard.addView(makeCardDivider());
        prefCard.addView(makeSwitchRow("Background Keepalive Service", "Keep connection in background",
                prefs.getBoolean("keepalive_enabled", true), (sw, checked) -> {
                    prefs.edit().putBoolean("keepalive_enabled", checked).apply();
                    if (!checked) stopService(new Intent(this, TvKeepAliveService.class));
                }));
        sheet.addView(prefCard, lpMatchWrap(0, 10));

        // 3. APPEARANCE
        sheet.addView(makeSectionHeader("APPEARANCE"));
        LinearLayout appCard = makeSettingsCard();
        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        themeRow.setGravity(Gravity.CENTER_VERTICAL);
        themeRow.setPadding(dp(12), dp(10), dp(12), dp(10));
        themeRow.setMinimumHeight(dp(52));

        LinearLayout themeText = new LinearLayout(this);
        themeText.setOrientation(LinearLayout.VERTICAL);
        TextView tTitle = new TextView(this);
        tTitle.setText("Theme");
        tTitle.setTextColor(TEXT);
        tTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tTitle.setTypeface(Typeface.DEFAULT_BOLD);
        themeText.addView(tTitle);
        TextView tSub = new TextView(this);
        tSub.setText("Interface appearance");
        tSub.setTextColor(TEXT_DIM);
        tSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        themeText.addView(tSub);
        themeRow.addView(themeText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable segBg = new GradientDrawable();
        segBg.setColor(SURF_BOT);
        segBg.setCornerRadius(dp(9));
        seg.setBackground(segBg);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        int curTheme = prefs.getInt("theme_mode", 0);
        String[] modes = {"System", "Dark", "Light"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView pill = new TextView(this);
            pill.setText(modes[i]);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setPadding(dp(8), dp(5), dp(8), dp(5));
            pill.setGravity(Gravity.CENTER);
            if (curTheme == i) {
                GradientDrawable act = new GradientDrawable();
                act.setColor(0xFF3B82F6);
                act.setCornerRadius(dp(7));
                pill.setBackground(act);
                pill.setTextColor(Color.WHITE);
            } else {
                pill.setTextColor(TEXT_DIM);
            }
            pill.setOnClickListener(v -> {
                if (curTheme != idx) {
                    prefs.edit().putInt("theme_mode", idx).apply();
                    dlg.dismiss();
                    recreate();
                }
            });
            seg.addView(pill);
        }
        themeRow.addView(seg);
        appCard.addView(themeRow);
        appCard.addView(makeCardDivider());
        appCard.addView(makeActionRow("Customize App Dock", "Pick 4 bottom shortcuts or auto-detect", "EDIT", false, v -> {
            dlg.dismiss();
            showDockManagerDialog();
        }));
        sheet.addView(appCard, lpMatchWrap(0, 10));

        // 4. ABOUT
        sheet.addView(makeSectionHeader("ABOUT"));
        LinearLayout aboutCard = makeSettingsCard();
        String verName = "2.5";
        try {
            verName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {}
        aboutCard.addView(makeActionRow("LG Magic v" + verName, "Pure Java Native • Zero Bloat", "GH", false, v ->
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/caniculabv/lg-magic-remote")))));
        sheet.addView(aboutCard, lpMatchWrap(0, 14));

        // Footer Done button
        TextView doneBtn = new TextView(this);
        doneBtn.setText("Done");
        doneBtn.setTextColor(Color.WHITE);
        doneBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        doneBtn.setTypeface(Typeface.DEFAULT_BOLD);
        doneBtn.setGravity(Gravity.CENTER);
        GradientDrawable doneBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF4A7BB5, 0xFF386499});
        doneBg.setCornerRadius(dp(12));
        doneBtn.setBackground(doneBg);
        doneBtn.setOnClickListener(v -> dlg.dismiss());
        sheet.addView(doneBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        scroll.addView(sheet);
        dlg.setContentView(scroll);

        Window w = dlg.getWindow();
        if (w != null) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.BOTTOM;
            lp.width = getResources().getDisplayMetrics().widthPixels - dp(24);
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.y = dp(12);

            final GradientDrawable winBg = new GradientDrawable();
            winBg.setCornerRadius(dp(24));
            winBg.setStroke(dp(1), STROKE);

            Runnable applyBlurState = () -> {
                boolean blurOn = Build.VERSION.SDK_INT >= 31 && getWindowManager().isCrossWindowBlurEnabled();
                if (blurOn) {
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    lp.setBlurBehindRadius(24);
                    w.setBackgroundBlurRadius(64);
                    lp.dimAmount = 0.42f;
                    winBg.setColor(isLight ? 0xCCF1F5F9 : 0xCC13171F);
                } else {
                    w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                    if (Build.VERSION.SDK_INT >= 31) {
                        lp.setBlurBehindRadius(0);
                        w.setBackgroundBlurRadius(0);
                    }
                    lp.dimAmount = 0.65f;
                    winBg.setColor(isLight ? 0xF7F1F5F9 : 0xF713171F);
                }
                w.setAttributes(lp);
                w.setBackgroundDrawable(winBg);
            };
            applyBlurState.run();

            if (Build.VERSION.SDK_INT >= 31) {
                final java.util.function.Consumer<Boolean> blurListener = enabled -> applyBlurState.run();
                getWindowManager().addCrossWindowBlurEnabledListener(blurListener);
                dlg.setOnDismissListener(d -> {
                    getWindowManager().removeCrossWindowBlurEnabledListener(blurListener);
                    jfSettingsSubView = null;
                    jfSettingsPillView = null;
                });
            } else {
                dlg.setOnDismissListener(d -> {
                    jfSettingsSubView = null;
                    jfSettingsPillView = null;
                });
            }
        }
        dlg.show();
    }

    private void refreshJellyfinSettingsRow() {
        if (jellyfinClient == null) return;
        boolean ready = jellyfinClient.isConfigured();
        if (jfSettingsSubView != null) {
            jfSettingsSubView.setText(ready
                    ? JellyfinNowPlayingClient.getHostLabel(jellyfinClient.getUrl())
                    : "Not configured");
        }
        if (jfSettingsPillView != null) {
            jfSettingsPillView.setText(ready ? "EDIT" : "SET UP");
        }
    }

    private void showOpenUrlDialog() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(18), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(SURF_TOP);
        bg.setStroke(dp(1), STROKE);
        sheet.setBackground(bg);

        // Header row: globe icon + title/subtitle + close X
        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout badge = new FrameLayout(this);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(isLight ? 0xFFE0F2FE : 0xFF132536);
        badgeBg.setCornerRadius(dp(10));
        badge.setBackground(badgeBg);
        ImageView globeIv = new ImageView(this);
        globeIv.setImageDrawable(UiMaterials.createGlobeIconDrawable(CYAN));
        badge.addView(globeIv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        hdr.addView(badge, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = new TextView(this);
        titleTv.setText("Open URL on TV");
        titleTv.setTextColor(TEXT);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(titleTv);

        TextView subTv = new TextView(this);
        subTv.setText("Send a web or YouTube link straight to your TV");
        subTv.setTextColor(TEXT_DIM);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        titleCol.addView(subTv);
        LinearLayout.LayoutParams tcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tcLp.leftMargin = dp(10);
        hdr.addView(titleCol, tcLp);

        TextView closeX = new TextView(this);
        closeX.setText("✕");
        closeX.setContentDescription("Close");
        closeX.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        closeX.setTextColor(TEXT_DIM);
        closeX.setGravity(Gravity.CENTER);
        closeX.setOnClickListener(v -> {
            UiMaterials.hapticTick(this, v);
            dlg.dismiss();
        });
        hdr.addView(closeX, new LinearLayout.LayoutParams(dp(48), dp(48)));

        LinearLayout.LayoutParams hdrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hdrLp.bottomMargin = dp(14);
        sheet.addView(hdr, hdrLp);

        // Input box container with 1-Tap Paste button
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(SURF_BOT);
        inputBg.setCornerRadius(dp(12));
        inputBg.setStroke(dp(1), CYAN);
        inputRow.setBackground(inputBg);
        inputRow.setPadding(dp(12), dp(2), dp(4), dp(2));

        final EditText urlInput = new EditText(this);
        urlInput.setHint("https://youtube.com");
        urlInput.setTextColor(TEXT);
        urlInput.setHintTextColor(HINT_COLOR);
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        urlInput.setSingleLine(true);
        urlInput.setBackground(null);
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        inputRow.addView(urlInput, new LinearLayout.LayoutParams(0, dp(42), 1f));

        final TextView helperTv = new TextView(this);
        helperTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        helperTv.setTextColor(AMBER);
        helperTv.setVisibility(View.GONE);

        ImageView pasteBtn = new ImageView(this);
        pasteBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        pasteBtn.setImageDrawable(UiMaterials.createClipboardPasteIconDrawable(CYAN));
        pasteBtn.setContentDescription("Paste URL from clipboard");
        pasteBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        pasteBtn.setBackground(rippleBg(isLight ? 0xFFE0F2FE : 0xFF1A2535, 10));
        pasteBtn.setOnClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            CharSequence clip = null;
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                clip = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            }
            String txt = clip != null ? clip.toString().trim() : "";
            if (txt.isEmpty()) {
                UiMaterials.hapticReject(this, v);
                helperTv.setText("Clipboard is empty");
                helperTv.setTextColor(AMBER);
                helperTv.setVisibility(View.VISIBLE);
            } else {
                UiMaterials.hapticTick(this, v);
                urlInput.setText(txt);
                urlInput.setSelection(txt.length());
                helperTv.setVisibility(View.GONE);
            }
        });
        inputRow.addView(pasteBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));
        sheet.addView(inputRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.topMargin = dp(6);
        sheet.addView(helperTv, hLp);

        final Runnable submit = () -> {
            String raw = urlInput.getText() != null ? urlInput.getText().toString().trim() : "";
            if (raw.isEmpty()) {
                UiMaterials.hapticReject(this, urlInput);
                helperTv.setText("Enter a URL first");
                helperTv.setTextColor(AMBER);
                helperTv.setVisibility(View.VISIBLE);
                return;
            }
            String lower = raw.toLowerCase(java.util.Locale.US);
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
                raw = "https://" + raw;
            }
            UiMaterials.hapticConfirm(this, urlInput);
            String hudMsg = tv.openSharedUrl(raw);
            showHudOverlay(UiMaterials.createGlobeIconDrawable(CYAN),
                    hudMsg, "", -1f, CYAN, CYAN);
            dlg.dismiss();
        };

        urlInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                submit.run();
                return true;
            }
            return false;
        });

        // Action buttons row
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(16);

        TextView cancelBtn = new TextView(this);
        cancelBtn.setText("Cancel");
        cancelBtn.setTextColor(isLight ? 0xFF475569 : 0xFF94A3B8);
        cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        cancelBtn.setBackground(rippleBg(isLight ? 0xFFE2E8F0 : 0xFF1F2937, 12));
        cancelBtn.setOnClickListener(v -> {
            UiMaterials.hapticTick(this, v);
            dlg.dismiss();
        });
        actions.addView(cancelBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));

        TextView openBtn = new TextView(this);
        openBtn.setText("Open on TV");
        openBtn.setTextColor(0xFFFFFFFF);
        openBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        openBtn.setTypeface(Typeface.DEFAULT_BOLD);
        openBtn.setGravity(Gravity.CENTER);
        openBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        GradientDrawable openBg = new GradientDrawable();
        openBg.setCornerRadius(dp(12));
        openBg.setColor(isLight ? 0xFF0284C7 : 0xFF0EA5E9);
        openBtn.setBackground(openBg);
        UiMaterials.attachKeyPhysics(openBtn, () -> UiMaterials.hapticPress(this, openBtn));
        openBtn.setOnClickListener(v -> submit.run());
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        oLp.leftMargin = dp(10);
        actions.addView(openBtn, oLp);

        sheet.addView(actions, actLp);

        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
            if (Build.VERSION.SDK_INT >= 31) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                w.getAttributes().setBlurBehindRadius(dp(16));
            }
        }
        dlg.show();
        urlInput.requestFocus();
    }

    private void showJellyfinConfigDialog() {
        if (jellyfinClient == null) return;
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(18), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(SURF_TOP);
        bg.setStroke(dp(1), STROKE);
        sheet.setBackground(bg);

        TextView title = new TextView(this);
        title.setText("Jellyfin Now Playing");
        title.setTextColor(TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        sheet.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Show active poster, episode & progress on the banner");
        sub.setTextColor(TEXT_DIM);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        subLp.bottomMargin = dp(14);
        sheet.addView(sub, subLp);

        int fieldBgCol = SURF_BOT;
        int fieldStrokeCol = STROKE;

        TextView urlLbl = new TextView(this);
        urlLbl.setText("SERVER URL");
        urlLbl.setTextColor(TEXT_DIM);
        urlLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        urlLbl.setTypeface(Typeface.DEFAULT_BOLD);
        urlLbl.setLetterSpacing(0.06f);
        sheet.addView(urlLbl);

        final EditText urlInput = new EditText(this);
        urlInput.setHint("http://192.168.1.100:8096");
        urlInput.setText(jellyfinClient.getUrl());
        urlInput.setTextColor(TEXT);
        urlInput.setHintTextColor(HINT_COLOR);
        urlInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        urlInput.setSingleLine(true);
        urlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable urlBg = new GradientDrawable();
        urlBg.setColor(fieldBgCol);
        urlBg.setCornerRadius(dp(11));
        urlBg.setStroke(dp(1), fieldStrokeCol);
        urlInput.setBackground(urlBg);
        LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        urlLp.topMargin = dp(4);
        urlLp.bottomMargin = dp(12);
        sheet.addView(urlInput, urlLp);

        TextView keyLbl = new TextView(this);
        keyLbl.setText("API KEY");
        keyLbl.setTextColor(TEXT_DIM);
        keyLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        keyLbl.setTypeface(Typeface.DEFAULT_BOLD);
        keyLbl.setLetterSpacing(0.06f);
        sheet.addView(keyLbl);

        final EditText keyInput = new EditText(this);
        keyInput.setHint("Dashboard → API Keys");
        keyInput.setText(jellyfinClient.getApiKey());
        keyInput.setTextColor(TEXT);
        keyInput.setHintTextColor(HINT_COLOR);
        keyInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        keyInput.setTypeface(Typeface.MONOSPACE);
        keyInput.setSingleLine(true);
        keyInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        keyInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable keyBg = new GradientDrawable();
        keyBg.setColor(fieldBgCol);
        keyBg.setCornerRadius(dp(11));
        keyBg.setStroke(dp(1), fieldStrokeCol);
        keyInput.setBackground(keyBg);
        LinearLayout.LayoutParams keyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        keyLp.topMargin = dp(4);
        keyLp.bottomMargin = dp(8);
        sheet.addView(keyInput, keyLp);

        final TextView statusTv = new TextView(this);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        statusTv.setTextColor(TEXT_DIM);
        statusTv.setMinHeight(dp(20));
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stLp.bottomMargin = dp(12);
        sheet.addView(statusTv, stLp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView testBtn = makeJellyfinDialogBtn("Test", false, false);
        testBtn.setOnClickListener(v -> {
            UiMaterials.hapticPress(this, v);
            statusTv.setTextColor(CYAN);
            statusTv.setText("Testing…");
            jellyfinClient.testConnection(
                    urlInput.getText().toString(),
                    keyInput.getText().toString(),
                    new JellyfinNowPlayingClient.TestCallback() {
                        @Override
                        public void onSuccess(String serverName) {
                            statusTv.setTextColor(GREEN);
                            statusTv.setText("✓ Connected to " + serverName);
                        }

                        @Override
                        public void onError(String reason) {
                            statusTv.setTextColor(ACCENT);
                            statusTv.setText("✕ " + reason);
                        }
                    });
        });
        btnRow.addView(testBtn, weightLp(0, 1f, dp(4)));

        TextView clearBtn = makeJellyfinDialogBtn("Clear", false, true);
        clearBtn.setOnClickListener(v -> {
            UiMaterials.hapticPress(this, v);
            jellyfinClient.clearConfig();
            jellyfinState = jellyfinClient.getLastState();
            refreshJellyfinSettingsRow();
            renderBanner();
            dlg.dismiss();
        });
        btnRow.addView(clearBtn, weightLp(dp(4), 1f, dp(4)));

        TextView saveBtn = makeJellyfinDialogBtn("Save", true, false);
        saveBtn.setOnClickListener(v -> {
            UiMaterials.hapticConfirm(this, v);
            String u = JellyfinNowPlayingClient.normalizeUrl(urlInput.getText().toString());
            String k = keyInput.getText().toString().trim();
            if (!u.isEmpty() && !JellyfinNowPlayingClient.isValidHttpUrl(u)) {
                statusTv.setTextColor(ACCENT);
                statusTv.setText("✕ URL must start with http:// or https://");
                return;
            }
            jellyfinClient.saveConfig(u, k);
            jellyfinState = jellyfinClient.getLastState();
            refreshJellyfinSettingsRow();
            syncJellyfinPolling();
            if (isJellyfinForeground() && jellyfinClient.isConfigured()) {
                jellyfinClient.pollNow(tv != null ? tv.getSavedName() : "");
            }
            renderBanner();
            dlg.dismiss();
        });
        btnRow.addView(saveBtn, weightLp(dp(4), 1.1f, 0));

        sheet.addView(btnRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(40)));

        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = getResources().getDisplayMetrics().widthPixels - dp(32);
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            w.setAttributes(lp);
        }
        dlg.show();
    }

    private TextView makeJellyfinDialogBtn(String label, boolean primary, boolean destructive) {
        TextView btn = new TextView(this);
        btn.setText(label);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(10));
        if (primary) {
            d.setColor(0xFF3B82F6);
            btn.setTextColor(Color.WHITE);
        } else if (destructive) {
            d.setColor(isLight ? 0xFFFEE2E2 : 0xFF2B1820);
            d.setStroke(dp(1), isLight ? 0xFFFCA5A5 : 0xFF5A2533);
            btn.setTextColor(isLight ? 0xFFDC2626 : 0xFFFCA5A5);
        } else {
            d.setColor(SURF_ALT);
            d.setStroke(dp(1), STROKE);
            btn.setTextColor(TEXT);
        }
        btn.setBackground(d);
        UiMaterials.attachKeyPhysics(btn, null);
        return btn;
    }

    private TextView makeSectionHeader(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFF64748B);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setLetterSpacing(0.06f);
        tv.setPadding(dp(4), 0, 0, dp(4));
        return tv;
    }

    private LinearLayout makeSettingsCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(isLight ? SURF_TOP : 0xFF191E28);
        bg.setCornerRadius(dp(14));
        bg.setStroke(dp(1), isLight ? STROKE : 0xFF263040);
        card.setBackground(bg);
        return card;
    }

    private View makeCardDivider() {
        View d = new View(this);
        d.setBackgroundColor(isLight ? STROKE : 0xFF232C3B);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.leftMargin = dp(12);
        lp.rightMargin = dp(12);
        d.setLayoutParams(lp);
        return d;
    }

    private LinearLayout makeActionRow(String title, String sub, String pillText, boolean accent, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setMinimumHeight(dp(52));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(isLight ? TEXT : 0xFFF1F5F9);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(t);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(TEXT_DIM);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        textCol.addView(s);
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView pill = new TextView(this);
        pill.setText(pillText);
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        if ("›".equals(pillText)) {
            pill.setTextColor(TEXT_DIM);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            pill.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        } else {
            pill.setPadding(dp(10), dp(5), dp(10), dp(5));
            GradientDrawable pBg = new GradientDrawable();
            pBg.setCornerRadius(dp(12));
            if (accent) {
                pBg.setColor(0xFF3B82F6);
                pill.setTextColor(Color.WHITE);
            } else {
                pBg.setColor(isLight ? SURF_ALT : 0xFF252E3F);
                pBg.setStroke(dp(1), isLight ? STROKE : 0xFF374359);
                pill.setTextColor(isLight ? TEXT : 0xFFE6ECF5);
            }
            pill.setBackground(pBg);
        }
        row.addView(pill);
        row.setOnClickListener(v -> {
            UiMaterials.hapticPress(this, v);
            click.onClick(v);
        });
        return row;
    }

    private LinearLayout makeSwitchRow(String title, String sub, boolean checked, android.widget.CompoundButton.OnCheckedChangeListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setMinimumHeight(dp(52));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(isLight ? TEXT : 0xFFF1F5F9);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(t);

        TextView s = new TextView(this);
        s.setText(sub);
        s.setTextColor(TEXT_DIM);
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        textCol.addView(s);
        row.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = UiMaterials.createModernSwitch(this, checked);
        sw.setOnCheckedChangeListener((btn, isChecked) -> {
            UiMaterials.hapticToggle(this, btn, isChecked);
            listener.onCheckedChanged(btn, isChecked);
        });
        row.addView(sw);
        row.setOnClickListener(v -> sw.setChecked(!sw.isChecked()));
        return row;
    }

    private LinearLayout buildQuickSwitchRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        TextView[] lblOut = new TextView[1];
        LinearLayout inputPill = makeQuickSwitchPill(
                makeInputIconDrawable("HDMI", "Inputs"), "Inputs", lblOut,
                v -> showInputPickerDialog(),
                v -> toggleQuickInput());
        inputSwitchLabel = lblOut[0];
        row.addView(inputPill, quickPillLp(0, dp(4)));

        LinearLayout picPill = makeQuickSwitchPill(
                makeVectorIcon(IC_PICTURE, CYAN), "Picture", lblOut,
                v -> showPresetModeDialog("Picture Mode", "Tap to switch preset • Long-press toggles Filmmaker ↔ Game",
                        PICTURE_MODES, tv.getPictureMode(),
                        (key, title) -> tv.setPictureMode(key, title)),
                v -> toggleQuickPictureMode());
        picSwitchLabel = lblOut[0];
        row.addView(picPill, quickPillLp(dp(4), dp(4)));

        LinearLayout soundPill = makeQuickSwitchPill(
                makeVectorIcon(IC_SOUND, CYAN), "Sound", lblOut,
                v -> showPresetModeDialog("Audio Output", "Tap to switch speaker • Long-press toggles TV Spk ↔ ARC",
                        SOUND_OUTPUTS, tv.getSoundOutput(),
                        (key, title) -> tv.setSoundOutput(key, title)),
                v -> toggleQuickSoundOutput());
        soundSwitchLabel = lblOut[0];
        row.addView(soundPill, quickPillLp(dp(4), 0));

        return row;
    }

    private LinearLayout.LayoutParams quickPillLp(int leftPx, int rightPx) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        lp.leftMargin = leftPx;
        lp.rightMargin = rightPx;
        return lp;
    }

    private LinearLayout makeQuickSwitchPill(Drawable iconDrawable, String initialLabel, TextView[] labelRef,
                                             View.OnClickListener onTap, View.OnLongClickListener onLongTap) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(8), 0, dp(8), 0);
        pill.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 18));
        pill.setClipToOutline(true);

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setImageDrawable(iconDrawable);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(16), dp(14));
        iLp.rightMargin = dp(6);
        pill.addView(icon, iLp);

        TextView label = new TextView(this);
        label.setText(initialLabel);
        label.setTextColor(TEXT);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        pill.addView(label);
        labelRef[0] = label;

        pill.setOnClickListener(onTap);
        pill.setOnLongClickListener(v -> {
            haptic(v);
            return onLongTap.onLongClick(v);
        });
        attachPressHaptic(pill);
        return pill;
    }

    private void refreshQuickSwitchLabels() {
        if (inputSwitchLabel != null) {
            inputSwitchLabel.setText(resolveActiveInputPillLabel());
        }
        if (picSwitchLabel != null) {
            String pm = lookupPresetLabel(PICTURE_MODES, tv != null ? tv.getPictureMode() : "", 2, "Picture");
            picSwitchLabel.setText(pm);
        }
        if (soundSwitchLabel != null) {
            String so = lookupPresetLabel(SOUND_OUTPUTS, tv != null ? tv.getSoundOutput() : "", 2, "Sound");
            soundSwitchLabel.setText(so);
        }
    }

    private String resolveActiveInputPillLabel() {
        String appId = tv != null ? tv.getCurrentAppId() : "";
        if (appId.contains("livetv")) return "Live TV";
        String lower = appId.toLowerCase(java.util.Locale.US);
        if (lower.contains("hdmi")) {
            for (WebOsClient.AppItem in : cachedInputsList) {
                String cleanId = in.id.toLowerCase(java.util.Locale.US).replace("_", "");
                if (lower.contains(cleanId)) return in.label;
            }
        }
        return "Inputs";
    }

    private static String lookupPresetLabel(String[][] table, String key, int col, String fallback) {
        if (key == null || key.isEmpty()) return fallback;
        for (String[] row : table) {
            if (row[0].equalsIgnoreCase(key)) return row[col];
        }
        return fallback;
    }

    private void showInputPickerDialog() {
        List<WebOsClient.AppItem> choices = new ArrayList<>();
        choices.add(new WebOsClient.AppItem("com.webos.app.livetv", "Live TV", false));
        choices.addAll(cachedInputsList);

        String activeId = tv.getCurrentAppId().toLowerCase(java.util.Locale.US);
        String[][] rows = new String[choices.size()][2];
        String activeKey = "";
        for (int i = 0; i < choices.size(); i++) {
            WebOsClient.AppItem item = choices.get(i);
            rows[i][0] = item.id;
            rows[i][1] = item.label;
            if (!activeId.isEmpty() && (activeId.equals(item.id.toLowerCase(java.util.Locale.US))
                    || (item.isInput && activeId.contains(item.id.toLowerCase(java.util.Locale.US).replace("_", ""))))) {
                activeKey = item.id;
            }
        }
        showPresetModeDialog("Switch Input", "Tap source • Long-press pill toggles Live TV ↔ HDMI",
                rows, activeKey, (key, title) -> {
                    for (WebOsClient.AppItem item : choices) {
                        if (item.id.equals(key)) {
                            tv.launch(item);
                            return;
                        }
                    }
                });
    }

    private boolean toggleQuickInput() {
        String cur = tv.getCurrentAppId().toLowerCase(java.util.Locale.US);
        if (!cur.isEmpty() && !cur.contains("livetv")) {
            tv.launch(new WebOsClient.AppItem("com.webos.app.livetv", "Live TV", false));
            return true;
        }
        if (!cachedInputsList.isEmpty()) {
            tv.launch(cachedInputsList.get(0));
            return true;
        }
        return false;
    }

    private boolean toggleQuickPictureMode() {
        String cur = tv.getPictureMode();
        boolean isFilmmaker = "filmMaker".equalsIgnoreCase(cur);
        String nextKey = isFilmmaker ? "game" : "filmMaker";
        String nextTitle = isFilmmaker ? "Game Optimizer" : "Filmmaker Mode";
        tv.setPictureMode(nextKey, nextTitle);
        return true;
    }

    private boolean toggleQuickSoundOutput() {
        String cur = tv.getSoundOutput();
        boolean isArc = "external_arc".equalsIgnoreCase(cur);
        String nextKey = isArc ? "tv_speaker" : "external_arc";
        String nextTitle = isArc ? "TV Speaker" : "HDMI ARC / eARC";
        tv.setSoundOutput(nextKey, nextTitle);
        return true;
    }

    private interface ModePickListener {
        void onPick(String key, String label);
    }

    private void showPresetModeDialog(String title, String subtitle, String[][] options, String activeKey,
                                      ModePickListener onPick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBg(22));
        card.setPadding(dp(16), dp(16), dp(16), dp(14));

        TextView hdr = new TextView(this);
        hdr.setText(title);
        hdr.setTextColor(TEXT);
        hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        hdr.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(hdr);

        TextView sub = new TextView(this);
        sub.setText(subtitle);
        sub.setTextColor(TEXT_DIM);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = dp(2);
        sLp.bottomMargin = dp(12);
        card.addView(sub, sLp);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] dlgRef = new AlertDialog[1];

        for (int i = 0; i < options.length; i++) {
            final String key = options[i][0];
            final String label = options[i][1];
            boolean isActive = !activeKey.isEmpty() && activeKey.equalsIgnoreCase(key);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            row.setBackground(gradRippleBg(isActive ? MODE_ACT_TOP : SURF_ALT, isActive ? MODE_ACT_BOT : SURF_BOT, 14));

            TextView tvLbl = new TextView(this);
            tvLbl.setText(label);
            tvLbl.setTextColor(isActive ? CYAN : TEXT);
            tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tvLbl.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(tvLbl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (isActive) {
                TextView badge = new TextView(this);
                badge.setText("ACTIVE");
                badge.setTextColor(CYAN);
                badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                row.addView(badge);
            }

            row.setOnClickListener(v -> {
                if (dlgRef[0] != null) dlgRef[0].dismiss();
                onPick.onPick(key, label);
            });
            attachPressHaptic(row);

            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) rLp.topMargin = dp(6);
            list.addView(row, rLp);
        }
        scroll.addView(list);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(card)
                .create();
        dlgRef[0] = dlg;
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
    }

    /** Crisp native-DPI HDMI/source connector icon matching top-bar and Quick App vector linework. */
    private Drawable makeInputIconDrawable(String rawId, String rawLabel) {
        final String id = rawId == null ? "" : rawId.toLowerCase(java.util.Locale.US);
        final String label = rawLabel == null ? "" : rawLabel.toLowerCase(java.util.Locale.US);
        final boolean isUsb = id.contains("usb") || label.contains("usb");

        return new Drawable() {
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                stroke.setColor(CYAN);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                stroke.setStrokeJoin(Paint.Join.ROUND);
                fill.setColor(CYAN);
                fill.setStyle(Paint.Style.FILL);
            }

            @Override
            public void draw(Canvas c) {
                android.graphics.Rect b = getBounds();
                float w = b.width(), h = b.height();
                if (w <= 0 || h <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                stroke.setStrokeWidth(Math.max(2f, Math.min(w, h) * 0.13f));

                if (isUsb) {
                    float r = Math.min(w, h) * 0.36f;
                    c.drawCircle(cx, cy + r * 0.45f, r * 0.28f, fill);
                    c.drawLine(cx, cy + r * 0.45f, cx, cy - r * 0.9f, stroke);
                    Path tip = new Path();
                    tip.moveTo(cx, cy - r * 1.05f);
                    tip.lineTo(cx - r * 0.25f, cy - r * 0.65f);
                    tip.lineTo(cx + r * 0.25f, cy - r * 0.65f);
                    tip.close();
                    c.drawPath(tip, fill);
                } else {
                    // Clean geometric HDMI connector trapezoid + interior pin contact bar
                    float hwTop = w * 0.43f;
                    float hwBot = w * 0.31f;
                    float hh = h * 0.37f;
                    float notchY = cy + hh * 0.12f;
                    Path p = new Path();
                    p.moveTo(cx - hwTop, cy - hh);
                    p.lineTo(cx + hwTop, cy - hh);
                    p.lineTo(cx + hwTop, notchY);
                    p.lineTo(cx + hwBot, cy + hh);
                    p.lineTo(cx - hwBot, cy + hh);
                    p.lineTo(cx - hwTop, notchY);
                    p.close();
                    c.drawPath(p, stroke);
                    c.drawLine(cx - hwBot * 0.68f, cy - hh * 0.08f, cx + hwBot * 0.68f, cy - hh * 0.08f, stroke);
                }
            }

            @Override public void setAlpha(int alpha) { stroke.setAlpha(alpha); fill.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { stroke.setColorFilter(cf); fill.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private FrameLayout buildAppButton(final int slotIndex, final WebOsClient.AppItem item) {
        FrameLayout box = new FrameLayout(this);
        box.setContentDescription("Launch " + item.label);
        UiMaterials.applyUniformTileMask(box, dp(14));
        UiMaterials.applyKeyElevation(this, box);
        UiMaterials.attachKeyPhysics(box, () -> UiMaterials.hapticPress(this, box));

        ImageView iconImg = new ImageView(this);
        iconImg.setAdjustViewBounds(false);
        box.addView(iconImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        appIconResolver.bindAppIcon(iconImg, item, dp(14), (loadedId, bmp, fromBundled) -> {
            if (!fromBundled && bmp != null) {
                for (WebOsClient.AppItem sc : shortcutApps) {
                    if (loadedId.equals(sc.id)) {
                        updateLauncherShortcuts(dockSlots, true);
                        break;
                    }
                }
            }
        });

        box.setOnClickListener(click -> {
            tv.launch(item);
            android.content.SharedPreferences hintPrefs = getSharedPreferences("lg_remote_prefs", MODE_PRIVATE);
            if (!hintPrefs.getBoolean("hint_dock_customize_shown", false)) {
                dockTapWithoutLongPress++;
                if (dockTapWithoutLongPress >= 3) {
                    hintPrefs.edit().putBoolean("hint_dock_customize_shown", true).apply();
                    Toast.makeText(this, "Tip: Long-press any dock app to customize", Toast.LENGTH_SHORT).show();
                }
            }
        });
        box.setOnLongClickListener(v -> {
            getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).edit()
                    .putBoolean("hint_dock_customize_shown", true).apply();
            UiMaterials.hapticConfirm(this, v);
            showDockSlotContextDialog(slotIndex, item);
            return true;
        });
        return box;
    }

    private void showDockSlotContextDialog(final int slotIndex, final WebOsClient.AppItem current) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(SURF_TOP);
        bg.setStroke(dp(1), STROKE);
        sheet.setBackground(bg);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        ImageView ic = new ImageView(this);
        appIconResolver.bindAppIcon(ic, current, dp(10));
        hdr.addView(ic, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout tCol = new LinearLayout(this);
        tCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(current.label);
        t.setTextColor(TEXT);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        tCol.addView(t);
        TextView sub = new TextView(this);
        sub.setText("Dock Slot " + (slotIndex + 1));
        sub.setTextColor(TEXT_DIM);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tCol.addView(sub);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.leftMargin = dp(12);
        hdr.addView(tCol, tLp);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(14);
        sheet.addView(hdr, hLp);

        LinearLayout card = makeSettingsCard();
        card.addView(makeActionRow("Replace Shortcut…", "Choose another installed TV app", "SWAP", false, v -> {
            dlg.dismiss();
            if (tv != null && tv.isConnected()) tv.refreshLaunchPoints();
            showAppPickerDialog("Replace Slot " + (slotIndex + 1), "Pick an app for this dock slot", picked -> {
                assignDockSlot(slotIndex, picked);
            });
        }));
        String idLow = current.id == null ? "" : current.id.toLowerCase(java.util.Locale.US);
        String lblLow = current.label == null ? "" : current.label.toLowerCase(java.util.Locale.US);
        if (idLow.contains("browser") || lblLow.contains("browser")) {
            card.addView(makeCardDivider());
            card.addView(makeActionRow("Open URL on TV…", "Send any web link directly", "URL", false, v -> {
                dlg.dismiss();
                showOpenUrlDialog();
            }));
        }
        sheet.addView(card, lpMatchWrap(0, 0));

        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.88f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    private void assignDockSlot(int slotIndex, WebOsClient.AppItem picked) {
        if (slotIndex < 0 || picked == null) return;
        while (dockSlots.size() < 4) {
            dockSlots.add(getUniversalDefaultDock().get(dockSlots.size()));
        }
        dockSlots.set(slotIndex, picked);
        getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).edit().putBoolean(PREF_DOCK_CUSTOMIZED, true).apply();
        saveAppsListToPref(PREF_DOCK_SLOTS, dockSlots);
        populateLauncherRow(appsRow, dockSlots);
        updateLauncherShortcuts(dockSlots, true);
    }

    private void showDockManagerDialog() {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(SURF_TOP);
        bg.setStroke(dp(1), STROKE);
        sheet.setBackground(bg);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Customize App Dock");
        title.setTextColor(TEXT);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView closeX = new TextView(this);
        closeX.setText("✕");
        closeX.setContentDescription("Close");
        closeX.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        closeX.setTextColor(TEXT_DIM);
        closeX.setGravity(Gravity.CENTER);
        closeX.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(closeX, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(10);
        sheet.addView(hdr, hLp);

        LinearLayout card = makeSettingsCard();
        for (int i = 0; i < Math.min(4, dockSlots.size()); i++) {
            final int slotIdx = i;
            final WebOsClient.AppItem item = dockSlots.get(i);
            if (i > 0) card.addView(makeCardDivider());
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackground(rippleBg(Color.TRANSPARENT, 0));

            ImageView ic = new ImageView(this);
            appIconResolver.bindAppIcon(ic, item, dp(8));
            row.addView(ic, new LinearLayout.LayoutParams(dp(36), dp(36)));

            LinearLayout tCol = new LinearLayout(this);
            tCol.setOrientation(LinearLayout.VERTICAL);
            TextView lbl = new TextView(this);
            lbl.setText(item.label);
            lbl.setTextColor(TEXT);
            lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            lbl.setTypeface(Typeface.DEFAULT_BOLD);
            tCol.addView(lbl);
            TextView sub = new TextView(this);
            sub.setText("Slot " + (slotIdx + 1) + " • Tap to replace");
            sub.setTextColor(TEXT_DIM);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            tCol.addView(sub);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tLp.leftMargin = dp(12);
            row.addView(tCol, tLp);

            TextView badge = new TextView(this);
            badge.setText("EDIT");
            badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            badge.setTypeface(Typeface.DEFAULT_BOLD);
            badge.setTextColor(CYAN);
            row.addView(badge);

            row.setOnClickListener(v -> {
                dlg.dismiss();
                if (tv != null && tv.isConnected()) tv.refreshLaunchPoints();
                showAppPickerDialog("Replace Slot " + (slotIdx + 1), "Pick an app for this dock slot", picked -> {
                    assignDockSlot(slotIdx, picked);
                    showDockManagerDialog();
                });
            });
            card.addView(row);
        }
        sheet.addView(card, lpMatchWrap(0, 12));

        TextView autoBtn = new TextView(this);
        autoBtn.setText("Auto-Detect from TV");
        autoBtn.setTextColor(Color.WHITE);
        autoBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        autoBtn.setTypeface(Typeface.DEFAULT_BOLD);
        autoBtn.setGravity(Gravity.CENTER);
        autoBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setCornerRadius(dp(12));
        btnBg.setColor(0xFF2563EB);
        autoBtn.setBackground(btnBg);
        autoBtn.setOnClickListener(v -> {
            UiMaterials.hapticConfirm(this, v);
            getSharedPreferences("lg_remote_prefs", MODE_PRIVATE).edit().putBoolean(PREF_DOCK_CUSTOMIZED, false).apply();
            List<WebOsClient.AppItem> pool = !allLaunchPointsCache.isEmpty()
                    ? allLaunchPointsCache : loadAppsListFromPref(PREF_CACHED_LAUNCH_POINTS);
            if (!pool.isEmpty()) {
                List<WebOsClient.AppItem> picked = autoSelectTop4Apps(pool);
                dockSlots.clear();
                dockSlots.addAll(picked);
                saveAppsListToPref(PREF_DOCK_SLOTS, dockSlots);
                populateLauncherRow(appsRow, dockSlots);
                updateLauncherShortcuts(dockSlots, true);
            }
            if (tv != null && tv.isConnected()) tv.refreshLaunchPoints();
            dlg.dismiss();
        });
        sheet.addView(autoBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f),
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    /** Resolution-independent brand logos drawn at native DPI cleanly integrated into the frosted pill style. */
    private Drawable makeAppLogoDrawable(String rawId, String rawLabel) {
        final String id = rawId == null ? "" : rawId.toLowerCase(java.util.Locale.US);
        final String label = rawLabel == null ? "" : rawLabel.toLowerCase(java.util.Locale.US);

        final int brand;
        if (id.contains("jellyfin") || id.contains("litefin") || label.contains("jellyfin") || label.contains("litefin")) {
            brand = 1;
        } else if (id.contains("hbo") || id.contains("wbd") || label.contains("hbo") || label.equals("max")) {
            brand = 2;
        } else if (id.contains("youtube") || label.contains("youtube")) {
            brand = 3;
        } else if (id.contains("browser") || label.contains("browser")) {
            brand = 4;
        } else if (id.contains("livetv") || label.contains("live tv")) {
            brand = 5;
        } else {
            return null;
        }

        return new Drawable() {
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                fill.setStyle(Paint.Style.FILL);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                stroke.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                android.graphics.Rect b = getBounds();
                float w = b.width(), h = b.height();
                if (w <= 0 || h <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                float u = Math.min(w, h);

                if (brand == 1) {
                    // Jellyfin crystal mark (rounded triangular loop + nested inner cutout)
                    float r = u * 0.44f;
                    fill.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                            new int[]{0xFF9333EA, 0xFF06B6D4}, null, Shader.TileMode.CLAMP));
                    Path p = new Path();
                    p.setFillType(Path.FillType.EVEN_ODD);
                    addRoundedTri(p, cx, cy - r * 0.94f, cx + r * 0.96f, cy + r * 0.72f, cx - r * 0.96f, cy + r * 0.72f, r * 0.34f);
                    float ir = r * 0.44f;
                    float iy = cy + r * 0.16f;
                    addRoundedTri(p, cx, iy - ir * 0.9f, cx + ir * 0.96f, iy + ir * 0.72f, cx - ir * 0.96f, iy + ir * 0.72f, ir * 0.32f);
                    c.drawPath(p, fill);
                    fill.setShader(null);
                } else if (brand == 2) {
                    // HBO Max wordmark in crisp theme ink with iconic dot inside 'O'
                    textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
                    textPaint.setTextAlign(Paint.Align.CENTER);
                    textPaint.setColor(Color.WHITE);
                    textPaint.setTextSize(u * 0.56f);
                    float hbY = cy + u * 0.04f;
                    c.drawText("HBO", cx, hbY, textPaint);
                    float oCenterX = cx + textPaint.measureText("HBO") * 0.315f;
                    float oCenterY = hbY - u * 0.20f;
                    fill.setColor(Color.WHITE);
                    c.drawCircle(oCenterX, oCenterY, u * 0.068f, fill);

                    textPaint.setTextSize(u * 0.36f);
                    textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
                    textPaint.setColor(Color.WHITE);
                    textPaint.setLetterSpacing(0.06f);
                    c.drawText("max", cx, cy + u * 0.41f, textPaint);
                    textPaint.setLetterSpacing(0f);
                } else if (brand == 3) {
                    // YouTube crisp red rounded badge + centered white play triangle
                    float pw = u * 0.66f;
                    float ph = u * 0.46f;
                    RectF rect = new RectF(cx - pw, cy - ph, cx + pw, cy + ph);
                    fill.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                            new int[]{0xFFFF1F3D, 0xFFDC2626}, null, Shader.TileMode.CLAMP));
                    c.drawRoundRect(rect, ph * 0.52f, ph * 0.52f, fill);
                    fill.setShader(null);

                    fill.setColor(Color.WHITE);
                    float ts = ph * 0.48f;
                    Path tri = new Path();
                    tri.moveTo(cx - ts * 0.42f, cy - ts * 0.85f);
                    tri.lineTo(cx + ts * 0.92f, cy);
                    tri.lineTo(cx - ts * 0.42f, cy + ts * 0.85f);
                    tri.close();
                    c.drawPath(tri, fill);
                } else if (brand == 4) {
                    // Web Browser globe in crisp white over cyan tile
                    float r = u * 0.41f;
                    stroke.setColor(Color.WHITE);
                    stroke.setStrokeWidth(Math.max(2f, u * 0.075f));
                    c.drawCircle(cx, cy, r, stroke);
                    c.drawOval(new RectF(cx - r * 0.48f, cy - r, cx + r * 0.48f, cy + r), stroke);
                    c.drawLine(cx - r, cy, cx + r, cy, stroke);
                    float hy = r * 0.50f;
                    float hw = (float) Math.sqrt(Math.max(0f, r * r - hy * hy));
                    c.drawLine(cx - hw, cy - hy, cx + hw, cy - hy, stroke);
                    c.drawLine(cx - hw, cy + hy, cx + hw, cy + hy, stroke);
                } else {
                    textPaint.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
                    textPaint.setTextAlign(Paint.Align.CENTER);
                    textPaint.setColor(GREEN);
                    textPaint.setTextSize(u * 0.5f);
                    c.drawText("TV", cx, cy + u * 0.18f, textPaint);
                }
            }

            private void addRoundedTri(Path p, float x0, float y0, float x1, float y1, float x2, float y2, float r) {
                float[][] pts = {{x0, y0}, {x1, y1}, {x2, y2}};
                for (int i = 0; i < 3; i++) {
                    float[] prev = pts[(i + 2) % 3];
                    float[] cur = pts[i];
                    float[] next = pts[(i + 1) % 3];
                    float dx1 = cur[0] - prev[0], dy1 = cur[1] - prev[1];
                    float dx2 = next[0] - cur[0], dy2 = next[1] - cur[1];
                    float len1 = (float) Math.hypot(dx1, dy1);
                    float len2 = (float) Math.hypot(dx2, dy2);
                    float sx = cur[0] - dx1 / len1 * r, sy = cur[1] - dy1 / len1 * r;
                    float ex = cur[0] + dx2 / len2 * r, ey = cur[1] + dy2 / len2 * r;
                    if (i == 0) p.moveTo(sx, sy);
                    else p.lineTo(sx, sy);
                    p.quadTo(cur[0], cur[1], ex, ey);
                }
                p.close();
            }

            @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); stroke.setAlpha(alpha); textPaint.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); stroke.setColorFilter(cf); textPaint.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    @Override
    public void onTvListDiscovered(List<SsdpDiscovery.TvInfo> tvs) {
        activeDiscoveredTvs.clear();
        if (tvs != null) activeDiscoveredTvs.addAll(tvs);
        if (activeTvDialog != null && activeTvDialog.isShowing() && activeTvDialogRefresh != null) {
            activeTvDialogRefresh.run();
            return;
        }
        if (tvs == null || tvs.isEmpty()) {
            onToast("No LG webOS TV found on Wi-Fi");
        } else if (tvs.size() == 1 && tv.getSavedIp().isEmpty()) {
            tv.selectTv(tvs.get(0));
        } else {
            showTvConnectionDialog(tvs);
        }
    }

    @Override
    public void onToast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // --- UI Helpers ---

    private LinearLayout makeSlimRocker(int topIcon, String axisLabel, int botIcon,
                                        String topDesc, String botDesc,
                                        View.OnClickListener onTop, View.OnClickListener onBot) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setBackground(UiMaterials.createBrushedRockerBackground(this, isLight, 20));
        col.setClipToOutline(true);
        col.setCameraDistance(4000f * getResources().getDisplayMetrics().density);
        col.setPadding(dp(4), dp(5), dp(4), dp(5));

        if (Build.VERSION.SDK_INT >= 29) {
            col.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (l != ol || t != ot || r != or || b != ob) {
                    v.post(this::updateSystemGestureExclusions);
                }
            });
        }

        int glyphFg = isLight ? 0xFF334155 : 0xFFCBD5E1;
        View topKey = makeRockerGlyphKey(topIcon, glyphFg, onTop);
        topKey.setContentDescription(topDesc);
        topKey.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                col.animate().rotationX(2.5f).setDuration(60).start();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                col.animate().rotationX(0f).setDuration(140).start();
            }
            return false;
        });
        col.addView(topKey, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView tag = new TextView(this);
        tag.setText(axisLabel);
        tag.setTextColor(isLight ? 0xFF475569 : TEXT_DIM);
        if (isLight) {
            tag.setShadowLayer(1f, 0f, 1f, 0x80FFFFFF);
        }
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(9.5f, 1.15f));
        tag.setTypeface(Typeface.DEFAULT_BOLD);
        tag.setLetterSpacing(0.08f);
        tag.setGravity(Gravity.CENTER);
        tag.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(2);
        tLp.bottomMargin = dp(2);
        col.addView(tag, tLp);

        View botKey = makeRockerGlyphKey(botIcon, glyphFg, onBot);
        botKey.setContentDescription(botDesc);
        botKey.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                col.animate().rotationX(-2.5f).setDuration(60).start();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                col.animate().rotationX(0f).setDuration(140).start();
            }
            return false;
        });
        col.addView(botKey, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return col;
    }

    private TextView makeBevelKey(String label, int color, float sp, View.OnClickListener click) {
        TextView tvBtn = new TextView(this);
        tvBtn.setText(label);
        tvBtn.setTextColor(color);
        tvBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(sp, 1.15f));
        tvBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tvBtn.setGravity(Gravity.CENTER);
        tvBtn.setBackground(UiMaterials.createKeycapDrawable(this, isLight, 12, false));
        UiMaterials.applyKeyElevation(this, tvBtn);
        UiMaterials.attachKeyPhysics(tvBtn, () -> UiMaterials.hapticPress(this, tvBtn));
        tvBtn.setOnClickListener(click);
        return tvBtn;
    }

    private LinearLayout buildNumericPad() {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);

        int keyFg = isLight ? TEXT : 0xFFE6ECF5;
        String[][] rows = {
                {"1", "2", "3"},
                {"4", "5", "6"},
                {"7", "8", "9"}
        };
        for (int r = 0; r < rows.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 3; c++) {
                final String digit = rows[r][c];
                TextView btn = makeBevelKey(digit, keyFg, 16f, v -> onDigitPressed(digit));
                row.addView(btn, weightLp(c > 0 ? dp(3) : 0, 1f, c < 2 ? dp(3) : 0));
            }
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (r > 0) rLp.topMargin = dp(6);
            pad.addView(row, rLp);
        }

        // Bottom row: ✕ (left) | 0 (center) | MUTE (right)
        LinearLayout botRow = new LinearLayout(this);
        botRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView closeBtn = makeBevelKey("✕", TEXT_DIM, 13f, v -> setNumPadExpanded(false));
        closeBtn.setSingleLine(true);
        closeBtn.setContentDescription("Close number pad");
        botRow.addView(closeBtn, weightLp(0, 1f, dp(3)));

        TextView zeroBtn = makeBevelKey("0", keyFg, 16f, v -> onDigitPressed("0"));
        zeroBtn.setSingleLine(true);
        zeroBtn.setContentDescription("0");
        botRow.addView(zeroBtn, weightLp(dp(3), 1f, dp(3)));

        muteBtn = makeBevelKey("MUTE", TEXT_DIM, 11.5f, v -> onMuteAction());
        muteBtn.setSingleLine(true);
        botRow.addView(muteBtn, weightLp(dp(3), 1f, 0));

        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bLp.topMargin = dp(6);
        pad.addView(botRow, bLp);
        return pad;
    }

    /** Context-aware media transport deck occupying the top 3 rows above the shared D-PAD | TOUCHPAD toggle. */
    private LinearLayout buildMediaPad() {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);

        int keyFg = isLight ? TEXT : 0xFFE6ECF5;

        LinearLayout topRow = makeStadiumPillRow();
        LinearLayout playTile = makeMediaTile(IC_PLAY, "PLAY", CYAN, v -> tv.sendButton("PLAY"));
        playTile.setContentDescription("Play");
        topRow.addView(playTile, weightLp(0, 1f, dp(3)));
        LinearLayout pauseTile = makeMediaTile(IC_PAUSE, "PAUSE", keyFg, v -> tv.sendButton("PAUSE"));
        pauseTile.setContentDescription("Pause");
        topRow.addView(pauseTile, weightLp(dp(3), 1f, 0));
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        r1Lp.bottomMargin = dp(6);
        pad.addView(topRow, r1Lp);

        LinearLayout midRow = makeStadiumPillRow();
        LinearLayout rewTile = makeMediaTile(IC_REW, "REW", keyFg, v -> tv.sendButton("REWIND"));
        rewTile.setContentDescription("Rewind");
        midRow.addView(rewTile, weightLp(0, 1f, dp(3)));
        LinearLayout stopTile = makeMediaTile(IC_STOP, "STOP", TEXT_DIM, v -> tv.sendButton("STOP"));
        stopTile.setContentDescription("Stop");
        midRow.addView(stopTile, weightLp(dp(3), 1f, dp(3)));
        LinearLayout ffTile = makeMediaTile(IC_FF, "FF", keyFg, v -> tv.sendButton("FASTFORWARD"));
        ffTile.setContentDescription("Fast Forward");
        midRow.addView(ffTile, weightLp(dp(3), 1f, 0));
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        r2Lp.bottomMargin = dp(6);
        pad.addView(midRow, r2Lp);

        LinearLayout botRow = makeStadiumPillRow();
        mediaMuteBtn = makePillKey("MUTE", keyFg, 11.5f, v -> {
            onMuteAction();
            UiMaterials.hapticToggle(this, v, tv.isMuted());
        });
        mediaMuteBtn.setContentDescription("Mute");
        botRow.addView(mediaMuteBtn, weightLp(0, 1f, dp(3)));

        TextView numToggle = makePillKey("123", keyFg, 11.5f, v -> setNumPadExpanded(true));
        numToggle.setContentDescription("Number pad");
        botRow.addView(numToggle, weightLp(dp(3), 1f, 0));
        pad.addView(botRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return pad;
    }

    private LinearLayout makeMediaTile(int iconType, String label, int fg, View.OnClickListener click) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(UiMaterials.createKeycapDrawable(this, isLight, 12, false));
        UiMaterials.applyKeyElevation(this, tile);
        UiMaterials.attachKeyPhysics(tile, () -> UiMaterials.hapticPress(this, tile));

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageDrawable(makeVectorIcon(iconType, fg));
        tile.addView(iv, new LinearLayout.LayoutParams(dp(18), dp(18)));

        TextView tvLbl = new TextView(this);
        tvLbl.setText(label);
        tvLbl.setTextColor(fg);
        tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(9f, 1.15f));
        tvLbl.setTypeface(Typeface.DEFAULT_BOLD);
        tvLbl.setLetterSpacing(0.05f);
        tvLbl.setGravity(Gravity.CENTER);
        tvLbl.setIncludeFontPadding(false);
        tvLbl.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(2);
        tile.addView(tvLbl, tLp);

        tile.setOnClickListener(click);
        return tile;
    }

    private ImageView makeRockerGlyphKey(int iconType, int fg, View.OnClickListener click) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setImageDrawable(fixedSizeVectorIcon(iconType, fg, dp(18)));
        iv.setBackground(rippleBg(Color.TRANSPARENT, 18));
        iv.setOnClickListener(click);
        attachPressHaptic(iv);
        return iv;
    }

    private LinearLayout makeNavTile(int iconType, String label, int fg, View.OnClickListener click) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(sculptedCapBg(16));

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageDrawable(makeVectorIcon(iconType, fg));
        tile.addView(iv, new LinearLayout.LayoutParams(dp(16), dp(16)));

        TextView tvLbl = new TextView(this);
        tvLbl.setText(label);
        tvLbl.setTextColor(fg);
        tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(9f, 1.15f));
        tvLbl.setTypeface(Typeface.DEFAULT_BOLD);
        tvLbl.setLetterSpacing(0.04f);
        tvLbl.setGravity(Gravity.CENTER);
        tvLbl.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(2);
        tile.addView(tvLbl, tLp);

        tile.setOnClickListener(click);
        attachPressHaptic(tile);
        return tile;
    }

    private Drawable fixedSizeVectorIcon(int type, int color, final int sizePx) {
        final Drawable inner = makeVectorIcon(type, color);
        return new Drawable() {
            @Override public void draw(Canvas c) {
                android.graphics.Rect b = getBounds();
                int l = b.centerX() - sizePx / 2;
                int t = b.centerY() - sizePx / 2;
                inner.setBounds(l, t, l + sizePx, t + sizePx);
                inner.draw(c);
            }
            @Override public int getIntrinsicWidth() { return sizePx; }
            @Override public int getIntrinsicHeight() { return sizePx; }
            @Override public void setAlpha(int a) { inner.setAlpha(a); }
            @Override public void setColorFilter(ColorFilter cf) { inner.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private Drawable brushedPodBg(int radiusDp) {
        int[] cols = isLight
                ? new int[]{0xFFF8FAFC, 0xFFE2E8F0, 0xFFF1F5F9}
                : new int[]{0xFF282E3A, 0xFF475060, 0xFF232833};
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, cols);
        base.setCornerRadius(dp(radiusDp));
        base.setStroke(dp(1), isLight ? STROKE : 0xFF5A6375);

        int sz = 128;
        Bitmap tex = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas tc = new Canvas(tex);
        Paint tp = new Paint();
        tp.setStrokeWidth(1.2f);
        int seed = 4242;
        for (int x = 0; x < sz; x += 2) {
            seed = seed * 1103515245 + 12345;
            int v = (seed >>> 16) & 0xFF;
            tp.setColor((v & 1) == 0 ? 0x10FFFFFF : 0x14000000);
            tc.drawLine(x, 0, x, sz, tp);
        }
        android.graphics.drawable.BitmapDrawable grain = new android.graphics.drawable.BitmapDrawable(getResources(), tex);
        grain.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new Drawable[]{base, grain});
        return ld;
    }

    private RippleDrawable sculptedCapBg(int radiusDp) {
        GradientDrawable content = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{MODE_ACT_TOP, MODE_ACT_BOT});
        content.setCornerRadius(dp(radiusDp));
        content.setStroke(dp(1), isLight ? 0xFFB8C4D4 : 0xFF475569);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), content, mask);
    }

    private GradientDrawable touchpadBg(int radiusDp) {
        int[] cols = isLight
                ? new int[]{0xFFFFFFFF, 0xFFF1F5F9}
                : new int[]{0xFF1F293D, 0xFF141B2B};
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, cols);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), isLight ? 0xFFB8C4D4 : 0xFF475569);
        return d;
    }

    private TextView makeKey(String label, int color, float sp, View.OnClickListener click) {
        TextView tvBtn = new TextView(this);
        tvBtn.setText(label);
        tvBtn.setTextColor(color);
        tvBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tvBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tvBtn.setGravity(Gravity.CENTER);
        tvBtn.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 18));
        tvBtn.setOnClickListener(click);
        attachPressHaptic(tvBtn);
        return tvBtn;
    }

    private TextView makeDpadDir(String arrow, View.OnClickListener click) {
        TextView b = makeKey(arrow, TEXT, 22, click);
        b.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 20));
        return b;
    }

    private TextView makeRoundBtn(String label, int sizeDp, int topBg, int botBg, int fg, View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(fg);
        b.setGravity(Gravity.CENTER);
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topBg, botBg});
        shape.setShape(GradientDrawable.OVAL);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), shape, shape));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        b.setOnClickListener(click);
        attachPressHaptic(b);
        return b;
    }

    private ImageView makeIconRoundBtn(int iconType, int sizeDp, int bg, int fg, View.OnClickListener click) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(dp(11), dp(11), dp(11), dp(11));
        iv.setImageDrawable(makeVectorIcon(iconType, fg));
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{bg, SURF_BOT});
        shape.setShape(GradientDrawable.OVAL);
        shape.setStroke(dp(1), STROKE);
        iv.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), shape, shape));
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        iv.setOnClickListener(click);
        attachPressHaptic(iv);
        return iv;
    }

    private Drawable makeVectorIcon(int type, int color) {
        return new Drawable() {
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                fill.setColor(color);
                fill.setStyle(Paint.Style.FILL);
                stroke.setColor(color);
                stroke.setStyle(Paint.Style.STROKE);
                stroke.setStrokeCap(Paint.Cap.ROUND);
                stroke.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                android.graphics.Rect b = getBounds();
                float s = Math.min(b.width(), b.height());
                if (s <= 0) return;
                float cx = b.exactCenterX();
                float cy = b.exactCenterY();
                float r = s * 0.42f;
                stroke.setStrokeWidth(Math.max(2f, s * 0.11f));

                if (type == IC_POWER) {
                    RectF oval = new RectF(cx - r, cy - r * 0.85f, cx + r, cy + r * 1.15f);
                    c.drawArc(oval, -52f, 284f, false, stroke);
                    c.drawLine(cx, cy - r * 1.15f, cx, cy - r * 0.05f, stroke);
                } else if (type == IC_KEYBOARD) {
                    RectF box = new RectF(cx - r * 1.15f, cy - r * 0.72f, cx + r * 1.15f, cy + r * 0.72f);
                    c.drawRoundRect(box, s * 0.12f, s * 0.12f, stroke);
                    float d = r * 0.25f;
                    for (int row = -1; row <= 0; row++) {
                        float y = cy + (row == -1 ? -d : 0);
                        for (int col = -2; col <= 2; col++) {
                            c.drawCircle(cx + col * r * 0.38f, y, s * 0.045f, fill);
                        }
                    }
                    c.drawLine(cx - r * 0.5f, cy + d * 1.35f, cx + r * 0.5f, cy + d * 1.35f, stroke);
                } else if (type == IC_REFRESH) {
                    RectF oval = new RectF(cx - r, cy - r, cx + r, cy + r);
                    c.drawArc(oval, -35f, 285f, false, stroke);
                    Path tip = new Path();
                    float ax = cx + r * 0.82f;
                    float ay = cy - r * 0.55f;
                    tip.moveTo(ax, ay + s * 0.14f);
                    tip.lineTo(ax + s * 0.12f, ay - s * 0.16f);
                    tip.lineTo(ax - s * 0.18f, ay - s * 0.06f);
                    tip.close();
                    c.drawPath(tip, fill);
                } else if (type == IC_GUIDE) {
                    float left = cx - r * 1.05f;
                    float right = cx + r * 1.05f;
                    float[] ys = {cy - r * 0.62f, cy, cy + r * 0.62f};
                    for (float y : ys) {
                        c.drawCircle(left + s * 0.04f, y, s * 0.07f, fill);
                        c.drawLine(left + s * 0.22f, y, right, y, stroke);
                    }
                } else if (type == IC_PLUS) {
                    float len = r * 0.85f;
                    stroke.setStrokeWidth(Math.max(2f, s * 0.14f));
                    c.drawLine(cx - len, cy, cx + len, cy, stroke);
                    c.drawLine(cx, cy - len, cx, cy + len, stroke);
                } else if (type == IC_MINUS) {
                    float len = r * 0.85f;
                    stroke.setStrokeWidth(Math.max(2f, s * 0.14f));
                    c.drawLine(cx - len, cy, cx + len, cy, stroke);
                } else if (type == IC_CH_UP || type == IC_CH_DOWN) {
                    // Identical filled chevron silhouette to MagicWheelView
                    float cr = r * 0.82f;
                    Path p = new Path();
                    if (type == IC_CH_UP) {
                        p.moveTo(cx, cy - cr);
                        p.lineTo(cx + cr, cy + cr * 0.65f);
                        p.lineTo(cx - cr, cy + cr * 0.65f);
                    } else {
                        p.moveTo(cx, cy + cr);
                        p.lineTo(cx + cr, cy - cr * 0.65f);
                        p.lineTo(cx - cr, cy - cr * 0.65f);
                    }
                    p.close();
                    c.drawPath(p, fill);
                } else if (type == IC_HOME) {
                    float hr = r * 0.95f;
                    Path p = new Path();
                    p.moveTo(cx, cy - hr * 0.95f);
                    p.lineTo(cx + hr, cy - hr * 0.12f);
                    p.moveTo(cx, cy - hr * 0.95f);
                    p.lineTo(cx - hr, cy - hr * 0.12f);
                    p.moveTo(cx - hr * 0.72f, cy - hr * 0.28f);
                    p.lineTo(cx - hr * 0.72f, cy + hr * 0.88f);
                    p.lineTo(cx + hr * 0.72f, cy + hr * 0.88f);
                    p.lineTo(cx + hr * 0.72f, cy - hr * 0.28f);
                    c.drawPath(p, stroke);
                    c.drawLine(cx, cy + hr * 0.28f, cx, cy + hr * 0.88f, stroke);
                } else if (type == IC_BACK) {
                    float br = r * 0.9f;
                    Path p = new Path();
                    p.moveTo(cx - br * 0.85f, cy - br * 0.3f);
                    p.lineTo(cx + br * 0.25f, cy - br * 0.3f);
                    c.drawPath(p, stroke);
                    RectF arc = new RectF(cx - br * 0.2f, cy - br * 0.3f, cx + br * 0.85f, cy + br * 0.8f);
                    c.drawArc(arc, -90f, 180f, false, stroke);
                    c.drawLine(cx - br * 0.4f, cy + br * 0.8f, cx + br * 0.32f, cy + br * 0.8f, stroke);
                    Path tip = new Path();
                    tip.moveTo(cx - br * 0.95f, cy - br * 0.3f);
                    tip.lineTo(cx - br * 0.42f, cy - br * 0.78f);
                    tip.moveTo(cx - br * 0.95f, cy - br * 0.3f);
                    tip.lineTo(cx - br * 0.42f, cy + br * 0.18f);
                    c.drawPath(tip, stroke);
                } else if (type == IC_MENU) {
                    float lw = r * 0.9f;
                    float dy = r * 0.58f;
                    c.drawLine(cx - lw, cy - dy, cx + lw, cy - dy, stroke);
                    c.drawLine(cx - lw, cy, cx + lw, cy, stroke);
                    c.drawLine(cx - lw, cy + dy, cx + lw, cy + dy, stroke);
                } else if (type == IC_EXIT) {
                    float er = r * 0.9f;
                    Path frame = new Path();
                    frame.moveTo(cx + er * 0.1f, cy - er * 0.85f);
                    frame.lineTo(cx - er * 0.82f, cy - er * 0.85f);
                    frame.lineTo(cx - er * 0.82f, cy + er * 0.85f);
                    frame.lineTo(cx + er * 0.1f, cy + er * 0.85f);
                    c.drawPath(frame, stroke);
                    c.drawLine(cx - er * 0.18f, cy, cx + er * 0.92f, cy, stroke);
                    Path arr = new Path();
                    arr.moveTo(cx + er * 0.48f, cy - er * 0.44f);
                    arr.lineTo(cx + er * 0.95f, cy);
                    arr.lineTo(cx + er * 0.48f, cy + er * 0.44f);
                    c.drawPath(arr, stroke);
                } else if (type == IC_PLAY) {
                    float pr = r * 0.88f;
                    Path p = new Path();
                    p.moveTo(cx - pr * 0.55f, cy - pr * 0.88f);
                    p.lineTo(cx + pr * 0.92f, cy);
                    p.lineTo(cx - pr * 0.55f, cy + pr * 0.88f);
                    p.close();
                    c.drawPath(p, fill);
                } else if (type == IC_PAUSE) {
                    float pw = r * 0.28f;
                    float ph = r * 0.82f;
                    float gap = r * 0.26f;
                    c.drawRoundRect(new RectF(cx - gap - pw, cy - ph, cx - gap, cy + ph), pw * 0.35f, pw * 0.35f, fill);
                    c.drawRoundRect(new RectF(cx + gap, cy - ph, cx + gap + pw, cy + ph), pw * 0.35f, pw * 0.35f, fill);
                } else if (type == IC_STOP) {
                    float sr = r * 0.68f;
                    c.drawRoundRect(new RectF(cx - sr, cy - sr, cx + sr, cy + sr), sr * 0.24f, sr * 0.24f, fill);
                } else if (type == IC_REW || type == IC_FF) {
                    float wr = r * 0.96f;
                    float dir = (type == IC_FF) ? 1f : -1f;
                    for (int k = 0; k < 2; k++) {
                        float ox = cx + dir * (k == 0 ? -wr * 0.42f : wr * 0.38f);
                        Path p = new Path();
                        p.moveTo(ox + dir * wr * 0.52f, cy);
                        p.lineTo(ox - dir * wr * 0.34f, cy - wr * 0.62f);
                        p.lineTo(ox - dir * wr * 0.34f, cy + wr * 0.62f);
                        p.close();
                        c.drawPath(p, fill);
                    }
                } else if (type == IC_PICTURE) {
                    RectF frame = new RectF(cx - r * 1.1f, cy - r * 0.78f, cx + r * 1.1f, cy + r * 0.78f);
                    c.drawRoundRect(frame, s * 0.1f, s * 0.1f, stroke);
                    c.drawCircle(cx - r * 0.45f, cy - r * 0.22f, s * 0.08f, fill);
                    Path hills = new Path();
                    hills.moveTo(cx - r * 0.78f, cy + r * 0.48f);
                    hills.lineTo(cx - r * 0.18f, cy - r * 0.02f);
                    hills.lineTo(cx + r * 0.15f, cy + r * 0.25f);
                    hills.lineTo(cx + r * 0.52f, cy - r * 0.18f);
                    hills.lineTo(cx + r * 0.82f, cy + r * 0.48f);
                    c.drawPath(hills, stroke);
                } else if (type == IC_SOUND) {
                    Path cone = new Path();
                    cone.moveTo(cx - r * 0.95f, cy - r * 0.32f);
                    cone.lineTo(cx - r * 0.48f, cy - r * 0.32f);
                    cone.lineTo(cx - r * 0.05f, cy - r * 0.74f);
                    cone.lineTo(cx - r * 0.05f, cy + r * 0.74f);
                    cone.lineTo(cx - r * 0.48f, cy + r * 0.32f);
                    cone.lineTo(cx - r * 0.95f, cy + r * 0.32f);
                    cone.close();
                    c.drawPath(cone, fill);
                    RectF arc1 = new RectF(cx - r * 0.02f, cy - r * 0.44f, cx + r * 0.46f, cy + r * 0.44f);
                    c.drawArc(arc1, -55f, 110f, false, stroke);
                    RectF arc2 = new RectF(cx + r * 0.08f, cy - r * 0.78f, cx + r * 0.88f, cy + r * 0.78f);
                    c.drawArc(arc2, -55f, 110f, false, stroke);
                } else if (type == IC_MODES) {
                    float innerR = r * 0.38f;
                    float bodyR = r * 0.66f;
                    c.drawCircle(cx, cy, innerR, stroke);
                    c.drawCircle(cx, cy, bodyR, stroke);
                    for (int k = 0; k < 8; k++) {
                        double ang = Math.PI / 4.0 * k;
                        float x1 = cx + (float) Math.cos(ang) * (bodyR + 1f);
                        float y1 = cy + (float) Math.sin(ang) * (bodyR + 1f);
                        float x2 = cx + (float) Math.cos(ang) * (r * 0.94f);
                        float y2 = cy + (float) Math.sin(ang) * (r * 0.94f);
                        c.drawLine(x1, y1, x2, y2, stroke);
                    }
                }
            }

            @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); stroke.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); stroke.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private TextView makeModeTab(String label, boolean active, View.OnClickListener click) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, spClamped(11f, 1.15f));
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setSingleLine(true);
        t.setPadding(0, 0, 0, 0);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(label + " mode");
        t.setOnClickListener(click);
        attachPressHaptic(t);
        styleModeTab(t, active);
        return t;
    }

    private void styleModeTab(TextView t, boolean active) {
        if (t == null) return;
        t.setTextColor(active ? CYAN : TEXT_DIM);
        if (active) {
            t.setBackground(UiMaterials.createActiveTabDrawable(this, isLight, 10));
        } else {
            t.setBackground(null);
        }
    }

    private GradientDrawable cardBg(int radiusDp) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{SURF_TOP, SURF_BOT});
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), STROKE);
        return d;
    }

    private RippleDrawable gradRippleBg(int topColor, int botColor, int radiusDp) {
        return gradRippleOutlinedBg(topColor, botColor, STROKE, radiusDp);
    }

    private RippleDrawable gradRippleOutlinedBg(int topColor, int botColor, int strokeColor, int radiusDp) {
        GradientDrawable content = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topColor, botColor});
        content.setCornerRadius(dp(radiusDp));
        content.setStroke(dp(1), strokeColor);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), content, mask);
    }

    private RippleDrawable rippleBg(int fill, int radiusDp) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(fill);
        content.setCornerRadius(dp(radiusDp));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), content, mask);
    }

    private LinearLayout.LayoutParams lpMatchWrap(int topDp, int botDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        lp.bottomMargin = dp(botDp);
        return lp;
    }

    private LinearLayout.LayoutParams weightLp(int leftDp, float w, int rightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, w);
        lp.leftMargin = leftDp;
        lp.rightMargin = rightDp;
        return lp;
    }

    private void attachPressHaptic(View v) {
        v.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) haptic(view);
            return false;
        });
    }

    private void haptic(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void hapticTick(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
