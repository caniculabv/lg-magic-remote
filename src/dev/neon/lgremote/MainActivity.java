package dev.neon.lgremote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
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
import android.view.ViewGroup;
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
import java.util.List;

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

    private WebOsClient tv;
    private ChannelLogoLoader logoLoader;
    private XmltvGuideLoader xmltvLoader;
    private View statusDot;
    private TextView statusLabel;
    private ImageView powerBtn;
    private LinearLayout channelCard;
    private FrameLayout chLogoBox;
    private GradientDrawable chLogoBg;
    private ImageView chLogoImg;
    private TextView chLogoFallback;
    private TextView chNameView;
    private TextView chNumView;
    private TextView chShowView;
    private TextView chBadgeView;
    private String activeChannelKey = "";
    private int powerColor;
    private TextView muteBtn;
    private TextView mediaMuteBtn;
    private TextView compactMuteBtn;
    private View compactMidBar;
    private View numPadView;
    private View mediaPadView;
    private LinearLayout.LayoutParams midRowLp;
    private boolean numPadExpanded = false;
    private LinearLayout keyboardBar;
    private EditText keyboardInput;
    private View dpadView;
    private View touchpadView;
    private TextView modeDpadBtn;
    private TextView modePadBtn;
    private LinearLayout appsRow;
    private TextView inputSwitchLabel;
    private TextView picSwitchLabel;
    private TextView soundSwitchLabel;
    private final List<WebOsClient.AppItem> cachedInputsList = new ArrayList<>();
    private ImageView epgBtn;
    private ImageView kbBtn;
    private View remotePage;
    private EpgViewController epgController;
    private boolean epgOpen = false;
    private boolean padMode = false;
    private boolean mediaDeckActive = false;
    private boolean keyboardAutoShown = false;
    private boolean lastAutoMediaContext = false;
    private boolean wasConnectedBeforeConfig = false;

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
        int nightMask = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        isLight = (nightMask != Configuration.UI_MODE_NIGHT_YES);
        if (isLight) {
            BG = 0xFFF1F5F9;
            SURF_TOP = 0xFFFFFFFF;
            SURF_BOT = 0xFFF8FAFC;
            SURF_ALT = 0xFFE2E8F0;
            STROKE = 0xFFCBD5E1;
            TEXT = 0xFF0F172A;
            TEXT_DIM = 0xFF64748B;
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
            BG = 0xFF090C12;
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
        xmltvLoader = new XmltvGuideLoader(this, logoLoader);
        setContentView(buildUi());
        applySystemBarAppearance();
        loadDefaultApps();
        renderChannel(tv.getLastChannel(), false);
        xmltvLoader.loadAsync(false, count -> {
            if (epgController != null) epgController.onXmltvUpdated();
        });
        if (savedInstanceState != null) {
            if (savedInstanceState.getBoolean("padMode", false)) setPadMode(true);
            if (savedInstanceState.getBoolean("mediaDeckActive", false)) setMediaDeckActive(true);
            if (savedInstanceState.getBoolean("kbOpen", false)) setKeyboardVisible(true, false);
            if (savedInstanceState.getBoolean("epgOpen", false)) setEpgPageOpen(true);
        }
        boolean resumeFromConfig = savedInstanceState != null && savedInstanceState.getBoolean("wasConnected", false);
        if (!initialConnectDone || resumeFromConfig) {
            initialConnectDone = true;
            tv.connect();
        }
        if (savedInstanceState == null) {
            handleLaunchShortcutIntent(getIntent());
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLaunchShortcutIntent(intent);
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
        if (tv != null && tv.getState() == WebOsClient.State.DISCONNECTED && tv.shouldAutoStayConnected()) {
            tv.connect();
        }
    }

    @Override
    protected void onStop() {
        hwVolConsumedMask = 0;
        wasConnectedBeforeConfig = isChangingConfigurations() && tv != null && tv.getState() != WebOsClient.State.DISCONNECTED;
        if (epgController != null) epgController.onPause();
        if (chShowView != null) chShowView.setSelected(false);
        super.onStop();
    }

    @Override
    public void onBackPressed() {
        if (epgOpen) {
            setEpgPageOpen(false);
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) initialConnectDone = false;
        if (!isChangingConfigurations()) stopKeepAliveService();
        if (tv != null) tv.disconnect();
        if (xmltvLoader != null) xmltvLoader.shutdown();
        if (logoLoader != null) logoLoader.shutdown();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (epgController != null) epgController.onResume();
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
                tv.toggleMute();
            }
            return true;
        }

        long now = event.getEventTime();
        if (event.getRepeatCount() == 0 || now - lastHwVolStepAtMs >= HW_VOL_REPEAT_MS) {
            lastHwVolStepAtMs = now;
            if (decor != null) haptic(decor);
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                tv.volumeUp();
            } else {
                tv.volumeDown();
            }
        }
        return true;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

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
            v.setPadding(left + dp(14), top + dp(8), right + dp(14), bot + dp(10));
            return insets;
        });

        // 1. Top Header Bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);

        powerBtn = makeIconRoundBtn(IC_POWER, 44, CYAN, BG, v -> tv.powerToggle());
        stylePowerBtn(CYAN);
        topBar.addView(powerBtn);

        LinearLayout statusPill = new LinearLayout(this);
        statusPill.setOrientation(LinearLayout.HORIZONTAL);
        statusPill.setGravity(Gravity.CENTER_VERTICAL);
        statusPill.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 22));
        statusPill.setPadding(dp(12), dp(0), dp(12), dp(0));
        statusPill.setOnClickListener(v -> showTvSettingsDialog(null));
        attachPressHaptic(statusPill);

        statusDot = new View(this);
        GradientDrawable dotBg = new GradientDrawable();
        dotBg.setShape(GradientDrawable.OVAL);
        dotBg.setColor(TEXT_DIM);
        statusDot.setBackground(dotBg);
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(9), dp(9));
        dotLp.rightMargin = dp(8);
        statusPill.addView(statusDot, dotLp);

        statusLabel = new TextView(this);
        statusLabel.setTextColor(TEXT);
        statusLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusLabel.setTypeface(Typeface.DEFAULT_BOLD);
        statusLabel.setSingleLine(true);
        statusLabel.setEllipsize(TextUtils.TruncateAt.END);
        statusLabel.setText(tv.getSavedName());
        statusPill.addView(statusLabel);

        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        pillLp.leftMargin = dp(6);
        pillLp.rightMargin = dp(6);
        topBar.addView(statusPill, pillLp);

        epgBtn = makeIconRoundBtn(IC_GUIDE, 44, SURF_TOP, TEXT, v -> setEpgPageOpen(!epgOpen));
        LinearLayout.LayoutParams epgLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        epgLp.rightMargin = dp(6);
        topBar.addView(epgBtn, epgLp);

        kbBtn = makeIconRoundBtn(IC_KEYBOARD, 44, SURF_TOP, TEXT, v -> {
            if (epgOpen) setEpgPageOpen(false);
            toggleKeyboard();
        });
        LinearLayout.LayoutParams kbLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        kbLp.rightMargin = dp(6);
        topBar.addView(kbBtn, kbLp);

        ImageView scanBtn = makeIconRoundBtn(IC_REFRESH, 44, SURF_TOP, CYAN, v -> tv.scanNetwork());
        topBar.addView(scanBtn);

        root.addView(topBar, lpMatchWrap(0, 10));

        // Main Content Stack (Remote Deck <-> Full EPG Guide Page)
        FrameLayout contentStack = new FrameLayout(this);
        LinearLayout remote = new LinearLayout(this);
        remote.setOrientation(LinearLayout.VERTICAL);
        remotePage = remote;

        // Dedicated "Now Playing / Last Channel" Card (64dp height with original inner content sizes preserved)
        channelCard = buildChannelCard();
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64));
        chLp.bottomMargin = dp(8);
        remote.addView(channelCard, chLp);

        // Optional inline keyboard bar
        keyboardBar = buildKeyboardBar();
        keyboardBar.setVisibility(View.GONE);
        remote.addView(keyboardBar, lpMatchWrap(0, 8));

        // 2. Narrow Volume Rocker | 3x4 Numeric Keypad (with LIST / 0 / MUTE) | Narrow Channel Rocker
        LinearLayout midRow = new LinearLayout(this);
        midRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout volCol = makeSlimRocker(IC_PLUS, "VOL", IC_MINUS,
                v -> tv.volumeUp(),
                v -> tv.volumeDown());
        midRow.addView(volCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.56f));

        FrameLayout midCenterBox = new FrameLayout(this);
        compactMidBar = buildCompactMidBar();
        numPadView = buildNumericPad();
        numPadView.setVisibility(View.GONE);
        mediaPadView = buildMediaPad();
        mediaPadView.setVisibility(View.GONE);
        midCenterBox.addView(compactMidBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46), Gravity.CENTER));
        midCenterBox.addView(numPadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        midCenterBox.addView(mediaPadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.88f);
        numLp.leftMargin = dp(7);
        numLp.rightMargin = dp(7);
        midRow.addView(midCenterBox, numLp);

        LinearLayout chCol = makeSlimRocker(IC_CH_UP, "CH", IC_CH_DOWN,
                v -> tv.sendButton("CHANNELUP"),
                v -> tv.sendButton("CHANNELDOWN"));
        midRow.addView(chCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.56f));

        midRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.78f);
        midRowLp.bottomMargin = dp(8);
        remote.addView(midRow, midRowLp);

        // 3. Center Interactive Zone (Open Magic Wheel D-Pad with Corner Keys, or Touchpad)
        FrameLayout centerBox = new FrameLayout(this);
        dpadView = buildDpad();
        touchpadView = buildTouchpad();
        touchpadView.setVisibility(View.GONE);
        centerBox.addView(dpadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        centerBox.addView(touchpadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams centerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.85f);
        centerLp.bottomMargin = dp(10);
        remote.addView(centerBox, centerLp);

        // 4. Mode Toggle (D-Pad | Touchpad) with transparent outlined track & center divider
        LinearLayout modeSwitch = new LinearLayout(this);
        modeSwitch.setOrientation(LinearLayout.HORIZONTAL);
        modeSwitch.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(Color.TRANSPARENT);
        trackBg.setCornerRadius(dp(22));
        trackBg.setStroke(dp(1), isLight ? STROKE : 0xFF3E475B);
        modeSwitch.setBackground(trackBg);
        modeSwitch.setPadding(dp(4), dp(4), dp(4), dp(4));

        modeDpadBtn = makeModeTab("D-PAD", true, v -> setPadMode(false));
        modePadBtn = makeModeTab("TOUCHPAD", false, v -> setPadMode(true));
        modeSwitch.addView(modeDpadBtn, new LinearLayout.LayoutParams(0, dp(32), 1f));

        View divider = new View(this);
        divider.setBackgroundColor(isLight ? STROKE : 0xFF475569);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(dp(1), dp(14));
        divLp.leftMargin = dp(4);
        divLp.rightMargin = dp(4);
        modeSwitch.addView(divider, divLp);

        modeSwitch.addView(modePadBtn, new LinearLayout.LayoutParams(0, dp(32), 1f));
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT);
        modeLp.gravity = Gravity.CENTER_HORIZONTAL;
        modeLp.bottomMargin = dp(10);
        remote.addView(modeSwitch, modeLp);

        // 5. Merged Bottom Dock (Taller frosted container holding 5 square app & mode tiles)
        HorizontalScrollView appsScroll = new HorizontalScrollView(this);
        appsScroll.setHorizontalScrollBarEnabled(false);
        appsScroll.setFillViewport(true);
        GradientDrawable dockBg = new GradientDrawable();
        dockBg.setColor(isLight ? SURF_TOP : 0xFF151D2B);
        dockBg.setCornerRadius(dp(24));
        dockBg.setStroke(dp(1), isLight ? STROKE : 0xFF384459);
        appsScroll.setBackground(dockBg);
        appsScroll.setPadding(dp(8), dp(8), dp(8), dp(8));
        appsRow = new LinearLayout(this);
        appsRow.setOrientation(LinearLayout.HORIZONTAL);
        appsScroll.addView(appsRow);
        remote.addView(appsScroll, lpMatchWrap(0, 0));

        contentStack.addView(remote, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        EpgViewController.Palette epgPalette = new EpgViewController.Palette(
                isLight, BG, SURF_TOP, SURF_BOT, SURF_ALT, STROKE, TEXT, TEXT_DIM,
                CYAN, GREEN, AMBER, ACCENT, MODE_ACT_TOP, MODE_ACT_BOT, MODE_ACT_STROKE,
                RIPPLE_COLOR, HINT_COLOR);
        epgController = new EpgViewController(this, tv, logoLoader, xmltvLoader, epgPalette, () -> setEpgPageOpen(false));
        View epgView = epgController.getView();
        epgView.setVisibility(View.GONE);
        contentStack.addView(epgView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        root.addView(contentStack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    private LinearLayout buildChannelCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 20));
        card.setPadding(dp(10), dp(5), dp(12), dp(5));
        card.setOnClickListener(v -> tv.onChannelCardClicked());
        attachPressHaptic(card);

        // Full-bleed adaptive logo pill (edge-matched background or transparent framing, clipped to rounded corners)
        chLogoBox = new FrameLayout(this);
        chLogoBg = new GradientDrawable();
        chLogoBg.setColor(SURF_ALT);
        chLogoBg.setCornerRadius(dp(12));
        chLogoBox.setBackground(chLogoBg);
        chLogoBox.setClipToOutline(true);

        chLogoFallback = new TextView(this);
        chLogoFallback.setTextColor(Color.WHITE);
        chLogoFallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        chLogoFallback.setTypeface(Typeface.DEFAULT_BOLD);
        chLogoFallback.setGravity(Gravity.CENTER);
        chLogoBox.addView(chLogoFallback, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        chLogoImg = new ImageView(this);
        chLogoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        chLogoBox.addView(chLogoImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(72), dp(52));
        lLp.rightMargin = dp(12);
        card.addView(chLogoBox, lLp);

        // Center column: Channel Name + Running TV Show
        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setGravity(Gravity.CENTER_VERTICAL);

        chNameView = new TextView(this);
        chNameView.setTextColor(TEXT);
        chNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        chNameView.setTypeface(Typeface.DEFAULT_BOLD);
        chNameView.setSingleLine(true);
        chNameView.setEllipsize(TextUtils.TruncateAt.END);
        infoCol.addView(chNameView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        chShowView = new TextView(this);
        chShowView.setTextColor(TEXT_DIM);
        chShowView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        chShowView.setMaxLines(2);
        chShowView.setLineSpacing(0f, 0.94f);
        chShowView.setEllipsize(TextUtils.TruncateAt.END);
        chShowView.setPadding(0, dp(2), 0, 0);
        infoCol.addView(chShowView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(infoCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Right column: Status Badge (LIVE / LAST / SWITCH) + Channel Number centered together
        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);
        rightCol.setGravity(Gravity.CENTER);

        chBadgeView = new TextView(this);
        chBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        chBadgeView.setTypeface(Typeface.DEFAULT_BOLD);
        chBadgeView.setGravity(Gravity.CENTER);
        chBadgeView.setPadding(dp(9), dp(3), dp(9), dp(3));
        rightCol.addView(chBadgeView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        chNumView = new TextView(this);
        chNumView.setTextColor(CYAN);
        chNumView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        chNumView.setTypeface(Typeface.DEFAULT_BOLD);
        chNumView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        numLp.topMargin = dp(4);
        rightCol.addView(chNumView, numLp);

        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.leftMargin = dp(10);
        card.addView(rightCol, rLp);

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
        bar.addView(delBtn, new LinearLayout.LayoutParams(dp(48), dp(36)));

        TextView enterBtn = makeKey("SEND", CYAN, 12, v -> submitKeyboardLine());
        enterBtn.setBackground(rippleBg(SURF_ALT, 12));
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(dp(56), dp(36));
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

    private View buildDpad() {
        FrameLayout card = new FrameLayout(this);
        card.setPadding(dp(4), dp(4), dp(4), dp(4));
        card.addView(new MagicWheelView(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        int priNavFg = isLight ? 0xFF0F172A : 0xFFF8FAFC;
        int secNavFg = isLight ? 0xFF334155 : 0xFFCBD5E1;
        addDpadCornerBtn(card, IC_HOME, "HOME", priNavFg, Gravity.TOP | Gravity.START, v -> tv.sendButton("HOME"));
        addDpadCornerBtn(card, IC_MENU, "MENU", secNavFg, Gravity.TOP | Gravity.END, v -> tv.sendButton("MENU"));
        addDpadCornerBtn(card, IC_BACK, "BACK", priNavFg, Gravity.BOTTOM | Gravity.START, v -> tv.sendButton("BACK"));
        addDpadCornerBtn(card, IC_EXIT, "EXIT", secNavFg, Gravity.BOTTOM | Gravity.END, v -> tv.sendButton("EXIT"));
        return card;
    }

    private void addDpadCornerBtn(FrameLayout parent, int icon, String label, int fg, int gravity, View.OnClickListener click) {
        LinearLayout tile = makeNavTile(icon, label, fg, click);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(62), dp(50), gravity);
        lp.setMargins(dp(6), dp(6), dp(6), dp(6));
        parent.addView(tile, lp);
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
        private float downY, lastY;
        private boolean scrolled;

        MagicWheelView() {
            super(MainActivity.this);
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
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(cx, cy) - dp(48);
            int[] sweep = isLight
                    ? new int[]{0xFFE2E8F0, 0xFFFFFFFF, 0xFFD5DEE9, 0xFFE8EEF5, 0xFFFFFFFF, 0xFFE2E8F0}
                    : new int[]{0xFF232833, 0xFF565E6E, 0xFF282E3B, 0xFF1B2029, 0xFF474F5E, 0xFF232833};
            SweepGradient sg = new SweepGradient(cx, cy, sweep,
                    new float[]{0f, 0.14f, 0.35f, 0.55f, 0.78f, 1f});
            Matrix m = new Matrix();
            m.postRotate(-35f, cx, cy);
            sg.setLocalMatrix(m);
            ringPaint.setShader(sg);
            bevelPaint.setColor(isLight ? STROKE : 0xFF5A6375);

            int d = Math.max(2, (int) (r * 2f));
            Bitmap grain = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888);
            Canvas gc = new Canvas(grain);
            Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
            gp.setStyle(Paint.Style.STROKE);
            gp.setStrokeWidth(1.2f);
            float gcx = d / 2f, gcy = d / 2f;
            int seed = 1337;
            for (float rr = r * 0.48f; rr < r - 1f; rr += 2.0f) {
                seed = seed * 1103515245 + 12345;
                int v = (seed >>> 16) & 0xFF;
                gp.setColor((v & 1) == 0 ? 0x12FFFFFF : 0x14000000);
                gc.drawCircle(gcx, gcy, rr, gp);
            }
            brushPaint.setShader(new android.graphics.BitmapShader(grain, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));

            wheelPaint.setShader(new LinearGradient(cx - r * 0.088f, cy, cx + r * 0.088f, cy,
                    new int[]{0xFF6B0B24, 0xFFD61F4B, 0xFFFF527D, 0xFFD61F4B, 0xFF6B0B24},
                    new float[]{0f, 0.24f, 0.5f, 0.76f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - dp(48);
            if (r <= 0) return;

            c.drawCircle(cx, cy, r, ringPaint);
            if (brushPaint.getShader() != null) {
                c.save();
                c.translate(cx - r, cy - r);
                c.drawCircle(r, r, r, brushPaint);
                c.restore();
            }
            bevelPaint.setStrokeWidth(dp(1));
            c.drawCircle(cx, cy, r, bevelPaint);

            if (activeZone >= 0 && activeZone <= 3) {
                RectF arcRect = new RectF(cx - r, cy - r, cx + r, cy + r);
                float start = activeZone == 0 ? 225f : activeZone == 1 ? 315f : activeZone == 2 ? 45f : 135f;
                c.drawArc(arcRect, start, 90f, true, activePaint);
            }

            // Center wheel dark navy recess matching mockup diameter & crisp dark bezel
            float wellR = r * 0.48f;
            c.drawCircle(cx, cy, wellR, wellPaint);
            Paint wellRim = new Paint(Paint.ANTI_ALIAS_FLAG);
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

            // Slim Magic Remote cylindrical ribbed scroll-wheel roller
            float ww = r * 0.088f;
            float wh = r * 0.355f;
            RectF pill = new RectF(cx - ww, cy - wh, cx + ww, cy + wh);
            c.drawRoundRect(pill, ww, ww, wheelPaint);
            Paint wheelShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
            wheelShadow.setStyle(Paint.Style.STROKE);
            wheelShadow.setStrokeWidth(dp(1));
            wheelShadow.setColor(0xCC090B10);
            c.drawRoundRect(pill, ww, ww, wheelShadow);

            float grooveW = Math.max(1.5f, dp(1));
            ridgePaint.setStrokeWidth(grooveW);
            ridgeHiPaint.setStrokeWidth(Math.max(1f, grooveW * 0.65f));
            float step = wh * 0.125f;
            for (int k = -6; k <= 6; k++) {
                float ry = cy + k * step;
                float halfW = ww * (Math.abs(k) >= 5 ? 0.48f : 0.68f);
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
                float outerR = r - dp(48);
                downY = lastY = e.getY();
                scrolled = false;
                if (dist < outerR * 0.48f) {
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
                if (activeZone == 4 && Math.abs(e.getY() - downY) > dp(10)) {
                    scrolled = true;
                    float step = e.getY() - lastY;
                    if (Math.abs(step) > dp(10)) {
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
        if (Build.VERSION.SDK_INT >= 29) {
            pad.addOnLayoutChangeListener((v, left, top, right, bottom, oldL, oldT, oldR, oldB) -> {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w <= 0 || h <= 0) return;
                int edgeW = Math.min(dp(44), w / 4);
                int exclH = Math.min(h, dp(200));
                int topY = (h - exclH) / 2;
                v.setSystemGestureExclusionRects(Arrays.asList(
                        new android.graphics.Rect(0, topY, edgeW, topY + exclH),
                        new android.graphics.Rect(w - edgeW, topY, w, topY + exclH)));
            });
        }

        TextView hint = new TextView(this);
        hint.setText("Touchpad\nDrag to move cursor • Tap to click • 2-finger scroll");
        hint.setTextColor(HINT_COLOR);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        hint.setLineSpacing(dp(3), 1f);
        hint.setGravity(Gravity.CENTER);
        pad.addView(hint, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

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
                    return true;
                } else if (action == MotionEvent.ACTION_UP) {
                    if (!moved && (System.currentTimeMillis() - downTime) < 280) {
                        haptic(v);
                        tv.clickPointer();
                    }
                    return true;
                }
                return false;
            }
        });
        return pad;
    }

    private void setPadMode(boolean pad) {
        padMode = pad;
        dpadView.setVisibility(pad ? View.GONE : View.VISIBLE);
        touchpadView.setVisibility(pad ? View.VISIBLE : View.GONE);
        if (pad) touchpadView.requestLayout();
        styleModeTab(modeDpadBtn, !pad);
        styleModeTab(modePadBtn, pad);
    }

    private LinearLayout buildCompactMidBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(cardBg(23));
        bar.setPadding(dp(5), dp(5), dp(5), dp(5));

        TextView numBtn = makeKey("123", TEXT, 12.5f, v -> setNumPadExpanded(true));
        numBtn.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 18));
        numBtn.setSingleLine(true);
        bar.addView(numBtn, weightLp(0, 1f, dp(3)));

        TextView listBtn = makeKey("LIST", TEXT_DIM, 11.5f, v -> tv.sendButton("LIST"));
        listBtn.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 18));
        listBtn.setSingleLine(true);
        listBtn.setOnLongClickListener(v -> {
            haptic(v);
            setNumPadExpanded(false);
            return true;
        });
        bar.addView(listBtn, weightLp(dp(3), 1f, dp(3)));

        compactMuteBtn = makeKey("MUTE", TEXT_DIM, 11.5f, v -> tv.toggleMute());
        compactMuteBtn.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 18));
        compactMuteBtn.setSingleLine(true);
        bar.addView(compactMuteBtn, weightLp(dp(3), 1f, 0));
        return bar;
    }

    private void setNumPadExpanded(boolean expanded) {
        numPadExpanded = expanded;
        syncMidCenterVisibility();
    }

    private void syncMidCenterVisibility() {
        if (mediaDeckActive) {
            if (compactMidBar != null) compactMidBar.setVisibility(View.GONE);
            if (numPadView != null) numPadView.setVisibility(View.GONE);
            if (mediaPadView != null) mediaPadView.setVisibility(View.VISIBLE);
        } else if (numPadExpanded) {
            if (compactMidBar != null) compactMidBar.setVisibility(View.GONE);
            if (numPadView != null) numPadView.setVisibility(View.VISIBLE);
            if (mediaPadView != null) mediaPadView.setVisibility(View.GONE);
        } else {
            if (compactMidBar != null) compactMidBar.setVisibility(View.VISIBLE);
            if (numPadView != null) numPadView.setVisibility(View.GONE);
            if (mediaPadView != null) mediaPadView.setVisibility(View.GONE);
        }
        if (midRowLp != null) {
            midRowLp.weight = (mediaDeckActive || numPadExpanded) ? 1.15f : 0.78f;
            if (compactMidBar != null && compactMidBar.getParent() != null) {
                compactMidBar.getParent().requestLayout();
            }
        }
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
        boolean show = keyboardBar.getVisibility() != View.VISIBLE;
        setKeyboardVisible(show, false);
    }

    private void setKeyboardVisible(boolean show, boolean autoShown) {
        if (keyboardBar == null || keyboardInput == null) return;
        boolean wasVisible = keyboardBar.getVisibility() == View.VISIBLE;
        keyboardAutoShown = show && autoShown;
        keyboardBar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (kbBtn != null) styleRoundToggleBtn(kbBtn, IC_KEYBOARD, show);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (show) {
            if (!wasVisible && autoShown) {
                updatingIme = true;
                lastSyncedImeText = "";
                keyboardInput.setText("");
                updatingIme = false;
            }
            keyboardInput.requestFocus();
            if (imm != null) {
                keyboardInput.post(() -> {
                    if (keyboardBar.getVisibility() == View.VISIBLE) {
                        imm.showSoftInput(keyboardInput, InputMethodManager.SHOW_IMPLICIT);
                    }
                });
            }
        } else if (imm != null) {
            imm.hideSoftInputFromWindow(keyboardInput.getWindowToken(), 0);
        }
    }

    private void loadDefaultApps() {
        onAppsLoaded(tv.getCachedAppsAndInputs());
    }

    private void showTvSettingsDialog(List<SsdpDiscovery.TvInfo> discovered) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(14), dp(20), dp(6));

        final AlertDialog[] dlgRef = new AlertDialog[1];

        if (discovered != null && !discovered.isEmpty()) {
            TextView hdr = new TextView(this);
            hdr.setText("Discovered TVs (tap to connect):");
            hdr.setTextColor(TEXT_DIM);
            hdr.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            box.addView(hdr);

            for (SsdpDiscovery.TvInfo info : discovered) {
                Button b = new Button(this);
                b.setText(info.name + "  (" + info.ip + ")");
                b.setAllCaps(false);
                box.addView(b);
                attachPressHaptic(b);
                b.setOnClickListener(v -> {
                    if (dlgRef[0] != null) dlgRef[0].dismiss();
                    tv.selectTv(info);
                });
            }
        }

        EditText ipEdit = new EditText(this);
        ipEdit.setHint("TV Local IP (e.g. 192.168.1.50)");
        ipEdit.setText(tv.getSavedIp());
        box.addView(ipEdit);

        EditText macEdit = new EditText(this);
        macEdit.setHint("TV MAC for Wake-on-LAN (AA:BB:CC:DD:EE:FF)");
        macEdit.setText(tv.getSavedMac());
        box.addView(macEdit);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle("LG webOS TV")
                .setView(box)
                .setPositiveButton("Connect", (d, w) -> {
                    tv.setManualTv(ipEdit.getText().toString(), macEdit.getText().toString());
                    tv.connect();
                })
                .setNeutralButton("Scan Wi-Fi", (d, w) -> {
                    onToast("Scanning Wi-Fi for LG TVs...");
                    tv.scanNetwork();
                })
                .setNegativeButton("Cancel", null)
                .show();
        dlgRef[0] = dlg;
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEUTRAL, AlertDialog.BUTTON_NEGATIVE}) {
            Button btn = dlg.getButton(which);
            if (btn != null) attachPressHaptic(btn);
        }
    }

    // --- WebOsClient.Callback ---

    @Override
    public void onStateChanged(WebOsClient.State state, String statusText) {
        statusLabel.setText(statusText);
        int dotColor = TEXT_DIM;
        if (state == WebOsClient.State.CONNECTED) dotColor = GREEN;
        else if (state == WebOsClient.State.PAIRING) dotColor = AMBER;
        else if (state == WebOsClient.State.CONNECTING || state == WebOsClient.State.DISCOVERING) dotColor = CYAN;
        ((GradientDrawable) statusDot.getBackground()).setColor(dotColor);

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
            stylePowerBtn(powerColor);
        }
        if (state == WebOsClient.State.CONNECTED) {
            startKeepAliveService(tv.getSavedName());
        } else if (state == WebOsClient.State.DISCONNECTED) {
            stopKeepAliveService();
        }
        if (state != WebOsClient.State.CONNECTED) {
            updateMuteButtons(-1, false);
            renderChannel(tv.getLastChannel(), false);
        }
        syncMediaContext();
        refreshQuickSwitchLabels();
        if (epgController != null) {
            epgController.onConnectionStateChanged(state);
        }
    }

    private void stylePowerBtn(int bgColor) {
        if (powerBtn == null) return;
        powerBtn.setImageDrawable(makeVectorIcon(IC_POWER, isLight ? Color.WHITE : BG));
        GradientDrawable shape = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{bgColor, bgColor});
        shape.setShape(GradientDrawable.OVAL);
        powerBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), shape, shape));
    }

    private void startKeepAliveService(String tvName) {
        try {
            Intent svc = new Intent(this, TvKeepAliveService.class);
            svc.putExtra(TvKeepAliveService.EXTRA_TV_NAME, tvName);
            startForegroundService(svc);
        } catch (Exception ignored) {}
    }

    private void stopKeepAliveService() {
        try {
            stopService(new Intent(this, TvKeepAliveService.class));
        } catch (Exception ignored) {}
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
        }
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
        renderChannel(info, tv.getState() == WebOsClient.State.CONNECTED);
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

    private void renderChannel(WebOsClient.ChannelInfo info, boolean connected) {
        if (info == null || (info.name.isEmpty() && info.number.isEmpty())) {
            chNameView.setText("No channel yet");
            chNumView.setText("");
            chNumView.setVisibility(View.GONE);
            chShowView.setText(connected ? "Waiting for TV channel..." : "Turn on TV to sync channel");
            chBadgeView.setText("TV");
            chBadgeView.setTextColor(TEXT_DIM);
            chBadgeView.setBackground(pillSolid(SURF_ALT, 9));
            ChannelLogoLoader.showLogoFallback(chLogoBox, chLogoBg, chLogoImg, chLogoFallback, "TV", 0xFF475569, 12);
            return;
        }

        chNameView.setText(info.name.isEmpty() ? ("Channel " + info.number) : info.name);
        if (info.number.isEmpty()) {
            chNumView.setText("");
            chNumView.setVisibility(View.GONE);
        } else {
            chNumView.setText("CH " + info.number);
            chNumView.setVisibility(View.VISIBLE);
        }

        if (!connected) {
            setShowText(info.show.isEmpty() ? "Last channel • TV off" : ("Last: " + info.show), false);
            chBadgeView.setText("LAST");
            chBadgeView.setTextColor(TEXT);
            chBadgeView.setBackground(pillSolid(SURF_ALT, 9));
        } else if (info.isLive) {
            setShowText(info.show.isEmpty() ? "Live TV" : info.show, true);
            chBadgeView.setText("LIVE");
            chBadgeView.setTextColor(Color.WHITE);
            chBadgeView.setBackground(pillSolid(GREEN, 9));
        } else {
            setShowText(info.show.isEmpty() ? "Last TV channel" : info.show, false);
            chBadgeView.setText("SWITCH");
            chBadgeView.setTextColor(CYAN);
            chBadgeView.setBackground(pillOutlined(SURF_ALT, CYAN, 9));
        }

        String key = ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(info.name));
        activeChannelKey = key;
        Bitmap cached = logoLoader.loadCachedExact(info.name);
        if (cached == null && !connected) cached = logoLoader.loadCached(info.name);
        if (cached != null) {
            ChannelLogoLoader.bindLogo(chLogoBox, chLogoBg, chLogoImg, chLogoFallback, cached, 12, isLight);
        } else {
            ChannelLogoLoader.showLogoFallback(chLogoBox, chLogoBg, chLogoImg, chLogoFallback,
                    makeInitials(info.name, info.number), pickChannelColor(info.name), 12);
            logoLoader.loadAsync(info.name, info.imgUrl, (loadedKey, bmp) -> {
                if (loadedKey.equals(activeChannelKey) && bmp != null) {
                    ChannelLogoLoader.bindLogo(chLogoBox, chLogoBg, chLogoImg, chLogoFallback, bmp, 12, isLight);
                }
            });
        }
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
    }

    private void updateMuteButtons(int volume, boolean muted) {
        String label = muted ? "MUTED" : (volume >= 0 ? ("VOL " + volume) : "MUTE");
        int fg = muted ? ACCENT : TEXT_DIM;
        if (muteBtn != null) {
            muteBtn.setText(label);
            muteBtn.setTextColor(fg);
        }
        if (mediaMuteBtn != null) {
            mediaMuteBtn.setText(label);
            mediaMuteBtn.setTextColor(fg);
        }
        if (compactMuteBtn != null) {
            compactMuteBtn.setText(label);
            compactMuteBtn.setTextColor(fg);
        }
    }

    @Override
    public void onAppsLoaded(List<WebOsClient.AppItem> items) {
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
        populateLauncherRow(appsRow, apps);
        refreshQuickSwitchLabels();
        updateLauncherShortcuts(apps, false);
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
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        float r = size * 0.24f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0f, 0f, 0f, size,
                new int[]{SURF_TOP, SURF_BOT}, null, Shader.TileMode.CLAMP));
        RectF box = new RectF(1f, 1f, size - 1f, size - 1f);
        c.drawRoundRect(box, r, r, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, size * 0.02f));
        p.setColor(STROKE);
        c.drawRoundRect(box, r, r, p);

        int pad = Math.round(size * 0.16f);
        Bitmap cached = logoLoader != null ? logoLoader.loadCachedAppIcon(item.id) : null;
        if (cached != null) {
            float scale = Math.min((float) (size - pad * 2) / Math.max(1, cached.getWidth()),
                    (float) (size - pad * 2) / Math.max(1, cached.getHeight()));
            float dw = cached.getWidth() * scale;
            float dh = cached.getHeight() * scale;
            RectF dst = new RectF((size - dw) / 2f, (size - dh) / 2f, (size + dw) / 2f, (size + dh) / 2f);
            Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(cached, null, dst, bp);
            return out;
        }
        Drawable logo = makeAppLogoDrawable(item.id, item.label);
        if (logo != null) {
            logo.setBounds(pad, pad, size - pad, size - pad);
            logo.draw(c);
            return out;
        }
        Paint badge = new Paint(Paint.ANTI_ALIAS_FLAG);
        badge.setColor(pickChannelColor(item.label));
        RectF inner = new RectF(pad, pad, size - pad, size - pad);
        c.drawRoundRect(inner, size * 0.18f, size * 0.18f, badge);
        Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        tp.setColor(Color.WHITE);
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTypeface(Typeface.DEFAULT_BOLD);
        tp.setTextSize(size * 0.34f);
        Paint.FontMetrics fm = tp.getFontMetrics();
        float ty = size / 2f - (fm.ascent + fm.descent) / 2f;
        c.drawText(makeInitials(item.label, "TV"), size / 2f, ty, tp);
        return out;
    }

    private void populateLauncherRow(LinearLayout row, List<WebOsClient.AppItem> items) {
        row.removeAllViews();
        int count = Math.min(items.size(), 4);
        for (int i = 0; i < count; i++) {
            final WebOsClient.AppItem item = items.get(i);
            View btn = buildAppButton(item);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(64), 1f);
            if (i > 0) lp.leftMargin = dp(7);
            row.addView(btn, lp);
        }
        LinearLayout modesBtn = new LinearLayout(this);
        modesBtn.setOrientation(LinearLayout.VERTICAL);
        modesBtn.setGravity(Gravity.CENTER);
        modesBtn.setBackground(gradRippleOutlinedBg(
                isLight ? SURF_ALT : 0xFF101724,
                isLight ? SURF_BOT : 0xFF0C121D,
                isLight ? STROKE : 0xFF283244, 17));
        modesBtn.setClipToOutline(true);
        modesBtn.setContentDescription("Inputs and Modes");

        ImageView gear = new ImageView(this);
        gear.setScaleType(ImageView.ScaleType.FIT_CENTER);
        gear.setImageDrawable(makeVectorIcon(IC_MODES, isLight ? TEXT_DIM : 0xFFCBD5E1));
        modesBtn.addView(gear, new LinearLayout.LayoutParams(dp(20), dp(20)));

        TextView lbl = new TextView(this);
        lbl.setText("Inputs &\nModes");
        lbl.setTextColor(isLight ? TEXT_DIM : 0xFFCBD5E1);
        lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        lbl.setTypeface(Typeface.DEFAULT_BOLD);
        lbl.setGravity(Gravity.CENTER);
        lbl.setLineSpacing(0f, 0.94f);
        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lLp.topMargin = dp(4);
        modesBtn.addView(lbl, lLp);

        modesBtn.setOnClickListener(v -> showUnifiedModesDialog());
        attachPressHaptic(modesBtn);
        LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(0, dp(64), 1f);
        if (count > 0) mLp.leftMargin = dp(7);
        row.addView(modesBtn, mLp);
    }

    private void showUnifiedModesDialog() {
        String[][] entries = {
                {"input", "HDMI Inputs (" + resolveActiveInputPillLabel() + ")"},
                {"picture", "Picture Mode (" + lookupPresetLabel(PICTURE_MODES, tv != null ? tv.getPictureMode() : "", 2, "Auto") + ")"},
                {"sound", "Audio Output (" + lookupPresetLabel(SOUND_OUTPUTS, tv != null ? tv.getSoundOutput() : "", 2, "Auto") + ")"}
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
                    }
                });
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

    private static int resolveBundledAppIconRes(String rawId, String rawLabel) {
        String id = rawId == null ? "" : rawId.toLowerCase(java.util.Locale.US);
        String lbl = rawLabel == null ? "" : rawLabel.toLowerCase(java.util.Locale.US);
        if (id.contains("jellyfin") || id.contains("litefin") || lbl.contains("jellyfin") || lbl.contains("litefin")) {
            return R.drawable.ic_app_jellyfin;
        }
        if (id.contains("hbo") || id.contains("wbd") || lbl.contains("hbo") || lbl.equals("max")) {
            return R.drawable.ic_app_hbo;
        }
        if (id.contains("youtube") || lbl.contains("youtube")) {
            return R.drawable.ic_app_youtube;
        }
        if (id.contains("browser") || lbl.contains("browser")) {
            return R.drawable.ic_app_browser;
        }
        return 0;
    }

    private FrameLayout buildAppButton(final WebOsClient.AppItem item) {
        FrameLayout box = new FrameLayout(this);
        box.setContentDescription(item.label);

        int bundledRes = resolveBundledAppIconRes(item.id, item.label);
        if (bundledRes != 0) {
            box.setBackground(rippleBg(Color.TRANSPARENT, 17));
            ImageView iconImg = new ImageView(this);
            iconImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iconImg.setImageResource(bundledRes);
            box.addView(iconImg, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            box.setOnClickListener(click -> tv.launch(item));
            attachPressHaptic(box);
            return box;
        }

        box.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 17));
        box.setClipToOutline(true);

        TextView fallback = new TextView(this);
        fallback.setText(item.label);
        fallback.setTextColor(TEXT);
        fallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        fallback.setTypeface(Typeface.DEFAULT_BOLD);
        fallback.setGravity(Gravity.CENTER);
        fallback.setSingleLine(true);
        fallback.setEllipsize(TextUtils.TruncateAt.END);
        fallback.setPadding(dp(6), 0, dp(6), 0);
        box.addView(fallback, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView iconImg = new ImageView(this);
        iconImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(iconImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final String key = "_app_" + ChannelLogoLoader.normalize(item.id);
        iconImg.setTag(key);
        Bitmap cached = logoLoader.loadCachedAppIcon(item.id);
        if (cached != null) {
            iconImg.setImageBitmap(cached);
            iconImg.setPadding(dp(5), dp(5), dp(5), dp(5));
            fallback.setVisibility(View.GONE);
        } else {
            iconImg.setVisibility(View.GONE);
            fallback.setVisibility(View.VISIBLE);
            logoLoader.loadAppIcon(item.id, item.label, item.iconUrl, (loadedKey, bmp) -> {
                if (loadedKey.equals(iconImg.getTag()) && bmp != null) {
                    iconImg.setImageBitmap(bmp);
                    iconImg.setPadding(dp(5), dp(5), dp(5), dp(5));
                    iconImg.setVisibility(View.VISIBLE);
                    fallback.setVisibility(View.GONE);
                    for (WebOsClient.AppItem sc : shortcutApps) {
                        if (item.id.equals(sc.id)) {
                            updateLauncherShortcuts(shortcutApps, true);
                            break;
                        }
                    }
                }
            });
        }

        box.setOnClickListener(click -> tv.launch(item));
        attachPressHaptic(box);
        return box;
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
        if (tvs.isEmpty()) {
            onToast("No LG webOS TV found on Wi-Fi");
        } else if (tvs.size() == 1 && tv.getSavedIp().isEmpty()) {
            tv.selectTv(tvs.get(0));
        } else {
            showTvSettingsDialog(tvs);
        }
    }

    @Override
    public void onToast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    // --- UI Helpers ---

    private LinearLayout makeSlimRocker(int topIcon, String axisLabel, int botIcon,
                                        View.OnClickListener onTop, View.OnClickListener onBot) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setBackground(brushedPodBg(24));
        col.setClipToOutline(true);
        col.setPadding(dp(4), dp(5), dp(4), dp(5));

        int glyphFg = isLight ? 0xFF334155 : 0xFFCBD5E1;
        col.addView(makeRockerGlyphKey(topIcon, glyphFg, onTop),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView tag = new TextView(this);
        tag.setText(axisLabel);
        tag.setTextColor(TEXT_DIM);
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tag.setTypeface(Typeface.DEFAULT_BOLD);
        tag.setLetterSpacing(0.08f);
        tag.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(2);
        tLp.bottomMargin = dp(2);
        col.addView(tag, tLp);

        col.addView(makeRockerGlyphKey(botIcon, glyphFg, onBot),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return col;
    }

    private LinearLayout buildNumericPad() {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(0, dp(1), 0, dp(1));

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
                TextView btn = makeKey(digit, TEXT, 16f, v -> tv.sendButton(digit));
                btn.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 24));
                row.addView(btn, weightLp(c > 0 ? dp(3) : 0, 1f, c < 2 ? dp(3) : 0));
            }
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (r > 0) rLp.topMargin = dp(6);
            pad.addView(row, rLp);
        }

        // Bottom row: LIST (left) | 0 (center) | MUTE (right)
        LinearLayout botRow = new LinearLayout(this);
        botRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView listBtn = makeKey("LIST", TEXT_DIM, 11.5f, v -> tv.sendButton("LIST"));
        listBtn.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 24));
        listBtn.setSingleLine(true);
        listBtn.setOnLongClickListener(v -> {
            haptic(v);
            setNumPadExpanded(false);
            return true;
        });
        botRow.addView(listBtn, weightLp(0, 1f, dp(3)));

        TextView zeroBtn = makeKey("0", TEXT, 16f, v -> tv.sendButton("0"));
        zeroBtn.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 24));
        botRow.addView(zeroBtn, weightLp(dp(3), 1f, dp(3)));

        muteBtn = makeKey("MUTE", TEXT_DIM, 11.5f, v -> tv.toggleMute());
        muteBtn.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 24));
        muteBtn.setSingleLine(true);
        botRow.addView(muteBtn, weightLp(dp(3), 1f, 0));

        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        bLp.topMargin = dp(6);
        pad.addView(botRow, bLp);
        return pad;
    }

    /** Context-aware media transport deck shown when a streaming app or HDMI input is active. */
    private LinearLayout buildMediaPad() {
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(0, dp(1), 0, dp(1));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.addView(makeMediaTile(IC_PLAY, "PLAY", CYAN, v -> tv.sendButton("PLAY")), weightLp(0, 1f, dp(4)));
        topRow.addView(makeMediaTile(IC_PAUSE, "PAUSE", TEXT, v -> tv.sendButton("PAUSE")), weightLp(dp(4), 1f, 0));
        pad.addView(topRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.45f));

        LinearLayout midRow = new LinearLayout(this);
        midRow.setOrientation(LinearLayout.HORIZONTAL);
        midRow.addView(makeMediaTile(IC_REW, "REW", TEXT, v -> tv.sendButton("REWIND")), weightLp(0, 1f, dp(3)));
        midRow.addView(makeMediaTile(IC_STOP, "STOP", TEXT_DIM, v -> tv.sendButton("STOP")), weightLp(dp(3), 1f, dp(3)));
        midRow.addView(makeMediaTile(IC_FF, "FF", TEXT, v -> tv.sendButton("FASTFORWARD")), weightLp(dp(3), 1f, 0));
        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.15f);
        midLp.topMargin = dp(6);
        pad.addView(midRow, midLp);

        LinearLayout botRow = new LinearLayout(this);
        botRow.setOrientation(LinearLayout.HORIZONTAL);
        mediaMuteBtn = makeKey("MUTE", TEXT_DIM, 11.5f, v -> tv.toggleMute());
        mediaMuteBtn.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 24));
        mediaMuteBtn.setSingleLine(true);
        botRow.addView(mediaMuteBtn, weightLp(0, 1f, dp(3)));

        TextView numToggle = makeKey("123", TEXT_DIM, 11.5f, v -> setMediaDeckActive(false));
        numToggle.setBackground(gradRippleBg(DPAD_TOP, DPAD_BOT, 24));
        numToggle.setSingleLine(true);
        botRow.addView(numToggle, weightLp(dp(3), 1f, 0));

        LinearLayout.LayoutParams botLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        botLp.topMargin = dp(6);
        pad.addView(botRow, botLp);
        return pad;
    }

    private LinearLayout makeMediaTile(int iconType, String label, int fg, View.OnClickListener click) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 24));

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setImageDrawable(makeVectorIcon(iconType, fg));
        tile.addView(iv, new LinearLayout.LayoutParams(dp(19), dp(19)));

        TextView tvLbl = new TextView(this);
        tvLbl.setText(label);
        tvLbl.setTextColor(fg);
        tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        tvLbl.setTypeface(Typeface.DEFAULT_BOLD);
        tvLbl.setLetterSpacing(0.05f);
        tvLbl.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tLp.topMargin = dp(3);
        tile.addView(tvLbl, tLp);

        tile.setOnClickListener(click);
        attachPressHaptic(tile);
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
        tvLbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9f);
        tvLbl.setTypeface(Typeface.DEFAULT_BOLD);
        tvLbl.setLetterSpacing(0.04f);
        tvLbl.setGravity(Gravity.CENTER);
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
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(click);
        attachPressHaptic(t);
        styleModeTab(t, active);
        return t;
    }

    private void styleModeTab(TextView t, boolean active) {
        t.setTextColor(active ? CYAN : TEXT_DIM);
        if (active) {
            GradientDrawable d = new GradientDrawable();
            d.setColor(isLight ? MODE_ACT_TOP : 0xFF1E2636);
            d.setCornerRadius(dp(18));
            t.setBackground(d);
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
