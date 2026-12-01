package dev.neon.lgremote;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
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
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Modern, full-screen zero-bloat LG webOS TV remote UI. */
public final class MainActivity extends Activity implements WebOsClient.Callback {
    private static final int ACCENT = 0xFFFF2E63;
    private static final int ACCENT_DARK = 0xFFE11D48;
    private static final int JELLY_PURPLE = 0xFF8B5CF6;
    private static final int JELLY_BLUE = 0xFF00A4DC;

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
    private static final int IC_REWIND = 4;
    private static final int IC_PLAY = 5;
    private static final int IC_PAUSE = 6;
    private static final int IC_STOP = 7;
    private static final int IC_FF = 8;
    private static final int IC_GUIDE = 9;

    private WebOsClient tv;
    private ChannelLogoLoader logoLoader;
    private XmltvGuideLoader xmltvLoader;
    private View statusDot;
    private TextView statusLabel;
    private ImageView powerBtn;
    private LinearLayout channelCard;
    private ImageView chLogoImg;
    private TextView chLogoFallback;
    private TextView chNameView;
    private TextView chNumView;
    private TextView chShowView;
    private TextView chBadgeView;
    private String activeChannelKey = "";
    private int powerColor;
    private TextView muteBtn;
    private LinearLayout keyboardBar;
    private EditText keyboardInput;
    private View dpadView;
    private View touchpadView;
    private TextView modeDpadBtn;
    private TextView modePadBtn;
    private LinearLayout appsRow;
    private LinearLayout inputsRow;
    private ImageView epgBtn;
    private View remotePage;
    private EpgViewController epgController;
    private boolean epgOpen = false;

    private static boolean initialConnectDone = false;
    private boolean updatingIme = false;
    private String lastSyncedImeText = "";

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
            HINT_COLOR = 0x99475569;
        } else {
            BG = 0xFF090C12;
            SURF_TOP = 0xFF1A2234;
            SURF_BOT = 0xFF121826;
            SURF_ALT = 0xFF212B42;
            STROKE = 0xFF2A3650;
            TEXT = 0xFFF8FAFC;
            TEXT_DIM = 0xFF94A3B8;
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
            HINT_COLOR = 0x6694A3B8;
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
        if (!initialConnectDone) {
            initialConnectDone = true;
            tv.connect();
        }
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
    }

    @Override
    protected void onStop() {
        if (epgController != null) epgController.onPause();
        if (chShowView != null) chShowView.setSelected(false);
        if (tv != null && tv.getState() != WebOsClient.State.DISCONNECTED) {
            tv.disconnect();
        }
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
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (tv.getState() == WebOsClient.State.CONNECTED) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
                tv.volumeUp();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
                tv.volumeDown();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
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

        powerBtn = makeIconRoundBtn(IC_POWER, 44, SURF_ALT, CYAN, v -> tv.powerToggle());
        topBar.addView(powerBtn);

        LinearLayout statusPill = new LinearLayout(this);
        statusPill.setOrientation(LinearLayout.HORIZONTAL);
        statusPill.setGravity(Gravity.CENTER_VERTICAL);
        statusPill.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 22));
        statusPill.setPadding(dp(12), dp(0), dp(12), dp(0));
        statusPill.setOnClickListener(v -> { haptic(v); showTvSettingsDialog(null); });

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

        ImageView kbBtn = makeIconRoundBtn(IC_KEYBOARD, 44, SURF_TOP, TEXT, v -> {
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

        // Dedicated "Now Playing / Last Channel" Card (fixed height so long titles never shift layout)
        channelCard = buildChannelCard();
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        chLp.bottomMargin = dp(10);
        remote.addView(channelCard, chLp);

        // Optional inline keyboard bar
        keyboardBar = buildKeyboardBar();
        keyboardBar.setVisibility(View.GONE);
        remote.addView(keyboardBar, lpMatchWrap(0, 10));

        // 2. Volume / Navigation / Channel Deck
        LinearLayout midRow = new LinearLayout(this);
        midRow.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout volCol = makeRocker("VOL +", "MUTE", "VOL −",
                v -> tv.volumeUp(),
                v -> tv.toggleMute(),
                v -> tv.volumeDown());
        muteBtn = (TextView) volCol.getChildAt(1);
        midRow.addView(volCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout utilCol = new LinearLayout(this);
        utilCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams utilLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.38f);
        utilLp.leftMargin = dp(8);
        utilLp.rightMargin = dp(8);

        LinearLayout uRow1 = new LinearLayout(this);
        uRow1.addView(makeKey("HOME", TEXT, 14, v -> tv.sendButton("HOME")), weightLp(0, 1f, dp(4)));
        uRow1.addView(makeKey("BACK", TEXT, 14, v -> tv.sendButton("BACK")), weightLp(dp(4), 1f, 0));
        utilCol.addView(uRow1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout uRow2 = new LinearLayout(this);
        uRow2.addView(makeKey("MENU", TEXT_DIM, 13, v -> tv.sendButton("MENU")), weightLp(0, 1f, dp(4)));
        uRow2.addView(makeKey("EXIT", TEXT_DIM, 13, v -> tv.sendButton("EXIT")), weightLp(dp(4), 1f, 0));
        LinearLayout.LayoutParams u2Lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        u2Lp.topMargin = dp(6);
        utilCol.addView(uRow2, u2Lp);

        midRow.addView(utilCol, utilLp);

        LinearLayout chCol = makeRocker("CH +", "LIST", "CH −",
                v -> tv.sendButton("CHANNELUP"),
                v -> tv.sendButton("LIST"),
                v -> tv.sendButton("CHANNELDOWN"));
        midRow.addView(chCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout.LayoutParams midLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.94f);
        midLp.bottomMargin = dp(10);
        remote.addView(midRow, midLp);

        // 3. Mode Toggle (D-Pad | Touchpad)
        LinearLayout modeSwitch = new LinearLayout(this);
        modeSwitch.setOrientation(LinearLayout.HORIZONTAL);
        GradientDrawable trackBg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{MODE_TRACK_TOP, MODE_TRACK_BOT});
        trackBg.setCornerRadius(dp(20));
        trackBg.setStroke(dp(1), STROKE);
        modeSwitch.setBackground(trackBg);
        modeSwitch.setPadding(dp(4), dp(4), dp(4), dp(4));

        modeDpadBtn = makeModeTab("D-PAD", true, v -> setPadMode(false));
        modePadBtn = makeModeTab("TOUCHPAD", false, v -> setPadMode(true));
        modeSwitch.addView(modeDpadBtn, new LinearLayout.LayoutParams(0, dp(32), 1f));
        modeSwitch.addView(modePadBtn, new LinearLayout.LayoutParams(0, dp(32), 1f));
        remote.addView(modeSwitch, lpMatchWrap(0, 10));

        // 4. Center Interactive Zone (Magic Wheel D-Pad or Touchpad)
        FrameLayout centerBox = new FrameLayout(this);
        dpadView = buildDpad();
        touchpadView = buildTouchpad();
        touchpadView.setVisibility(View.GONE);
        centerBox.addView(dpadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        centerBox.addView(touchpadView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams centerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.56f);
        centerLp.bottomMargin = dp(10);
        remote.addView(centerBox, centerLp);

        // 5. Media Transport Bar
        LinearLayout mediaRow = new LinearLayout(this);
        mediaRow.setOrientation(LinearLayout.HORIZONTAL);
        mediaRow.setBackground(cardBg(20));
        mediaRow.setPadding(dp(6), dp(4), dp(6), dp(4));
        int[] mediaIcons = {IC_REWIND, IC_PLAY, IC_PAUSE, IC_STOP, IC_FF};
        String[] mediaCmds = {"REWIND", "PLAY", "PAUSE", "STOP", "FASTFORWARD"};
        for (int i = 0; i < mediaIcons.length; i++) {
            final String cmd = mediaCmds[i];
            ImageView b = makeIconKey(mediaIcons[i], TEXT, v -> tv.sendButton(cmd));
            mediaRow.addView(b, new LinearLayout.LayoutParams(0, dp(40), 1f));
        }
        remote.addView(mediaRow, lpMatchWrap(0, 10));

        // 6. Quick Apps Row (Jellyfin featured + other apps, no Netflix/Prime)
        HorizontalScrollView appsScroll = new HorizontalScrollView(this);
        appsScroll.setHorizontalScrollBarEnabled(false);
        appsScroll.setFillViewport(true);
        appsRow = new LinearLayout(this);
        appsRow.setOrientation(LinearLayout.HORIZONTAL);
        appsScroll.addView(appsRow);
        remote.addView(appsScroll, lpMatchWrap(0, 10));

        // 7. Quick Inputs Row (HDMI 1 / 2 / 3)
        HorizontalScrollView inputsScroll = new HorizontalScrollView(this);
        inputsScroll.setHorizontalScrollBarEnabled(false);
        inputsScroll.setFillViewport(true);
        inputsRow = new LinearLayout(this);
        inputsRow.setOrientation(LinearLayout.HORIZONTAL);
        inputsScroll.addView(inputsRow);
        remote.addView(inputsScroll, lpMatchWrap(0, 0));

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
        card.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 18));
        card.setPadding(dp(10), dp(8), dp(12), dp(8));
        card.setOnClickListener(v -> { haptic(v); tv.onChannelCardClicked(); });

        // Frosted white/pearl logo badge so real broadcast logos pop crisply
        FrameLayout logoBox = new FrameLayout(this);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(0xFFF8FAFC);
        logoBg.setCornerRadius(dp(11));
        logoBg.setStroke(dp(1), isLight ? 0xFFCBD5E1 : 0xFF334155);
        logoBox.setBackground(logoBg);
        logoBox.setPadding(dp(5), dp(4), dp(5), dp(4));

        chLogoFallback = new TextView(this);
        chLogoFallback.setTextColor(Color.WHITE);
        chLogoFallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        chLogoFallback.setTypeface(Typeface.DEFAULT_BOLD);
        chLogoFallback.setGravity(Gravity.CENTER);
        logoBox.addView(chLogoFallback, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        chLogoImg = new ImageView(this);
        chLogoImg.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        logoBox.addView(chLogoImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(dp(58), dp(40));
        lLp.rightMargin = dp(11);
        card.addView(logoBox, lLp);

        // Channel Name + Channel Number + Running TV Show
        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);

        LinearLayout topLine = new LinearLayout(this);
        topLine.setOrientation(LinearLayout.HORIZONTAL);
        topLine.setGravity(Gravity.CENTER_VERTICAL);

        chNameView = new TextView(this);
        chNameView.setTextColor(TEXT);
        chNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        chNameView.setTypeface(Typeface.DEFAULT_BOLD);
        chNameView.setSingleLine(true);
        chNameView.setEllipsize(TextUtils.TruncateAt.END);
        topLine.addView(chNameView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        chNumView = new TextView(this);
        chNumView.setTextColor(CYAN);
        chNumView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        chNumView.setTypeface(Typeface.DEFAULT_BOLD);
        chNumView.setPadding(dp(8), 0, 0, 0);
        topLine.addView(chNumView);

        infoCol.addView(topLine);

        chShowView = new TextView(this);
        chShowView.setTextColor(TEXT_DIM);
        chShowView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        chShowView.setSingleLine(true);
        chShowView.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        chShowView.setMarqueeRepeatLimit(-1);
        chShowView.setHorizontallyScrolling(true);
        chShowView.setSelected(true);
        infoCol.addView(chShowView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(infoCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        chBadgeView = new TextView(this);
        chBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        chBadgeView.setTypeface(Typeface.DEFAULT_BOLD);
        chBadgeView.setPadding(dp(8), dp(3), dp(8), dp(3));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.leftMargin = dp(8);
        card.addView(chBadgeView, bLp);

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
        card.setBackground(cardBg(26));
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.addView(new MagicWheelView(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        return card;
    }

    /** Glossy Magic Remote wheel + D-pad ring adapted to LG Remote's dark/light palette. */
    private final class MagicWheelView extends View {
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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
            wellPaint.setColor(isLight ? 0xFFCBD5E1 : 0xFF070A10);
            ridgePaint.setColor(0x99700B28);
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
            float r = Math.min(w, h) / 2f;
            int[] sweep = isLight
                    ? new int[]{0xFFE2E8F0, 0xFFFFFFFF, 0xFFD5DEE9, 0xFFE8EEF5, 0xFFFFFFFF, 0xFFE2E8F0}
                    : new int[]{0xFF111623, 0xFF2E3B59, 0xFF151C2B, 0xFF0E131E, 0xFF26324B, 0xFF111623};
            SweepGradient sg = new SweepGradient(cx, cy, sweep,
                    new float[]{0f, 0.14f, 0.35f, 0.55f, 0.78f, 1f});
            Matrix m = new Matrix();
            m.postRotate(-35f, cx, cy);
            sg.setLocalMatrix(m);
            ringPaint.setShader(sg);

            wheelPaint.setShader(new LinearGradient(cx, cy - r * 0.36f, cx, cy + r * 0.36f,
                    new int[]{0xFF880E2F, 0xFFE11D48, 0xFFFF4D79, 0xFFE11D48, 0xFF880E2F},
                    new float[]{0f, 0.28f, 0.5f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - dp(2);
            if (r <= 0) return;

            c.drawCircle(cx, cy, r, ringPaint);
            bevelPaint.setStrokeWidth(dp(1));
            c.drawCircle(cx, cy, r, bevelPaint);

            if (activeZone >= 0 && activeZone <= 3) {
                RectF arcRect = new RectF(cx - r, cy - r, cx + r, cy + r);
                float start = activeZone == 0 ? 225f : activeZone == 1 ? 315f : activeZone == 2 ? 45f : 135f;
                c.drawArc(arcRect, start, 90f, true, activePaint);
            }

            // Center wheel recess
            c.drawCircle(cx, cy, r * 0.43f, wellPaint);

            // Directional chevrons on ring
            float d = r * 0.71f;
            float a = Math.max(dp(5), r * 0.065f);
            drawChevron(c, cx, cy - d, a, 0);
            drawChevron(c, cx + d, cy, a, 1);
            drawChevron(c, cx, cy + d, a, 2);
            drawChevron(c, cx - d, cy, a, 3);

            // Crimson cylindrical ribbed scroll-wheel pill (no text)
            float ww = r * 0.25f;
            float wh = r * 0.36f;
            RectF pill = new RectF(cx - ww, cy - wh, cx + ww, cy + wh);
            c.drawRoundRect(pill, ww, ww, wheelPaint);
            wheelRimPaint.setStrokeWidth(dp(1));
            c.drawRoundRect(pill, ww, ww, wheelRimPaint);

            float grooveW = Math.max(2f, dp(1));
            ridgePaint.setStrokeWidth(grooveW);
            ridgeHiPaint.setStrokeWidth(Math.max(1.5f, grooveW * 0.7f));
            float step = wh * 0.175f;
            for (int k = -3; k <= 3; k++) {
                float ry = cy + k * step;
                float halfW = ww * (Math.abs(k) == 3 ? 0.55f : 0.72f);
                c.drawLine(cx - halfW, ry, cx + halfW, ry, ridgePaint);
                c.drawLine(cx - halfW, ry + grooveW, cx + halfW, ry + grooveW, ridgeHiPaint);
            }

            if (activeZone == 4) {
                c.drawRoundRect(pill, ww, ww, activePaint);
            }
        }

        private void drawChevron(Canvas c, float x, float y, float s, int dir) {
            Path p = new Path();
            if (dir == 0) {
                p.moveTo(x, y - s); p.lineTo(x + s, y + s * 0.65f); p.lineTo(x - s, y + s * 0.65f);
            } else if (dir == 2) {
                p.moveTo(x, y + s); p.lineTo(x + s, y - s * 0.65f); p.lineTo(x - s, y - s * 0.65f);
            } else if (dir == 1) {
                p.moveTo(x + s, y); p.lineTo(x - s * 0.65f, y - s); p.lineTo(x - s * 0.65f, y + s);
            } else {
                p.moveTo(x - s, y); p.lineTo(x + s * 0.65f, y - s); p.lineTo(x + s * 0.65f, y + s);
            }
            p.close();
            c.drawPath(p, arrowPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = Math.min(cx, cy);
            float dx = e.getX() - cx, dy = e.getY() - cy;
            float dist = (float) Math.hypot(dx, dy);

            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                downY = lastY = e.getY();
                scrolled = false;
                if (dist < r * 0.43f) {
                    activeZone = 4;
                } else if (dist <= r) {
                    if (Math.abs(dx) > Math.abs(dy)) activeZone = dx > 0 ? 1 : 3;
                    else activeZone = dy > 0 ? 2 : 0;
                } else {
                    activeZone = -1;
                }
                invalidate();
                return activeZone != -1;
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                if (activeZone == 4 && Math.abs(e.getY() - downY) > dp(10)) {
                    scrolled = true;
                    float step = e.getY() - lastY;
                    if (Math.abs(step) > dp(10)) {
                        tv.scrollPointer(step > 0 ? 1 : -1);
                        lastY = e.getY();
                    }
                }
                return true;
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                if (!scrolled && activeZone != -1) {
                    haptic(this);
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
        pad.setBackground(cardBg(26));

        TextView hint = new TextView(this);
        hint.setText("Touchpad\nDrag to move cursor • Tap to click • 2-finger scroll");
        hint.setTextColor(HINT_COLOR);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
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
                } else if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_POINTER_UP) {
                    lastX = e.getX();
                    lastY = e.getY();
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
        dpadView.setVisibility(pad ? View.GONE : View.VISIBLE);
        touchpadView.setVisibility(pad ? View.VISIBLE : View.GONE);
        styleModeTab(modeDpadBtn, !pad);
        styleModeTab(modePadBtn, pad);
    }

    private void toggleKeyboard() {
        boolean show = keyboardBar.getVisibility() != View.VISIBLE;
        keyboardBar.setVisibility(show ? View.VISIBLE : View.GONE);
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (show) {
            keyboardInput.requestFocus();
            if (imm != null) imm.showSoftInput(keyboardInput, InputMethodManager.SHOW_IMPLICIT);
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

        dlgRef[0] = new AlertDialog.Builder(this)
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
            powerBtn.setImageDrawable(makeVectorIcon(IC_POWER, powerColor));
        }
        if (state != WebOsClient.State.CONNECTED) {
            muteBtn.setText("MUTE");
            muteBtn.setTextColor(TEXT_DIM);
            renderChannel(tv.getLastChannel(), false);
        }
        if (epgController != null) {
            epgController.onConnectionStateChanged(state);
        }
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
            epgBtn.setImageDrawable(makeVectorIcon(IC_GUIDE, open ? CYAN : TEXT));
            GradientDrawable shape = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{open ? MODE_ACT_TOP : SURF_TOP, open ? MODE_ACT_BOT : SURF_BOT});
            shape.setShape(GradientDrawable.OVAL);
            shape.setStroke(dp(1), open ? CYAN : STROKE);
            epgBtn.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE_COLOR), shape, shape));
        }
        if (!open) {
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) {
                imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
            }
        }
    }

    @Override
    public void onChannelChanged(WebOsClient.ChannelInfo info) {
        renderChannel(info, tv.getState() == WebOsClient.State.CONNECTED);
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
            chShowView.setText(connected ? "Waiting for TV channel..." : "Turn on TV to sync channel");
            chBadgeView.setText("TV");
            chBadgeView.setTextColor(TEXT_DIM);
            chBadgeView.setBackground(pillSolid(SURF_ALT, 8));
            chLogoImg.setImageDrawable(null);
            chLogoFallback.setVisibility(View.VISIBLE);
            chLogoFallback.setText("TV");
            chLogoFallback.setBackground(pillSolid(0xFF475569, 8));
            return;
        }

        chNameView.setText(info.name.isEmpty() ? ("Channel " + info.number) : info.name);
        chNumView.setText(info.number.isEmpty() ? "" : ("CH " + info.number));

        if (!connected) {
            setShowText(info.show.isEmpty() ? "Last channel • TV off" : ("Last: " + info.show), false);
            chBadgeView.setText("LAST");
            chBadgeView.setTextColor(TEXT_DIM);
            chBadgeView.setBackground(pillOutlined(SURF_ALT, STROKE, 8));
        } else if (info.isLive) {
            setShowText(info.show.isEmpty() ? "Live TV" : info.show, true);
            chBadgeView.setText("LIVE");
            chBadgeView.setTextColor(Color.WHITE);
            chBadgeView.setBackground(pillSolid(GREEN, 8));
        } else {
            setShowText(info.show.isEmpty() ? "Last TV channel" : info.show, false);
            chBadgeView.setText("SWITCH");
            chBadgeView.setTextColor(CYAN);
            chBadgeView.setBackground(pillOutlined(SURF_ALT, CYAN, 8));
        }

        String key = ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(info.name));
        activeChannelKey = key;
        Bitmap cached = logoLoader.loadCachedExact(info.name);
        if (cached == null && !connected) cached = logoLoader.loadCached(info.name);
        if (cached != null) {
            chLogoImg.setImageBitmap(cached);
            chLogoImg.setVisibility(View.VISIBLE);
            chLogoFallback.setVisibility(View.GONE);
        } else {
            chLogoImg.setImageDrawable(null);
            chLogoImg.setVisibility(View.GONE);
            chLogoFallback.setVisibility(View.VISIBLE);
            chLogoFallback.setText(makeInitials(info.name, info.number));
            chLogoFallback.setBackground(pillSolid(pickChannelColor(info.name), 8));
            logoLoader.loadAsync(info.name, info.imgUrl, (loadedKey, bmp) -> {
                if (loadedKey.equals(activeChannelKey) && bmp != null) {
                    chLogoImg.setImageBitmap(bmp);
                    chLogoImg.setVisibility(View.VISIBLE);
                    chLogoFallback.setVisibility(View.GONE);
                }
            });
        }
    }

    private void setShowText(String next, boolean scroll) {
        boolean textChanged = !next.equals(chShowView.getText().toString());
        if (textChanged) chShowView.setText(next);
        if (scroll) {
            chShowView.setEllipsize(TextUtils.TruncateAt.MARQUEE);
            chShowView.setHorizontallyScrolling(true);
            if (textChanged || !chShowView.isSelected()) {
                chShowView.setSelected(false);
                chShowView.setSelected(true);
            }
        } else {
            chShowView.setSelected(false);
            chShowView.setHorizontallyScrolling(false);
            chShowView.setEllipsize(TextUtils.TruncateAt.END);
        }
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
        if (muted) {
            muteBtn.setText("MUTED");
            muteBtn.setTextColor(ACCENT);
        } else {
            muteBtn.setText(volume >= 0 ? ("VOL " + volume) : "MUTE");
            muteBtn.setTextColor(TEXT_DIM);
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

        populateLauncherRow(appsRow, apps, false);
        populateLauncherRow(inputsRow, inputs, true);
    }

    private void populateLauncherRow(LinearLayout row, List<WebOsClient.AppItem> items, boolean isInputRow) {
        row.removeAllViews();
        int count = Math.min(items.size(), isInputRow ? 6 : 8);
        boolean fillEqual = count <= 4;
        for (int i = 0; i < count; i++) {
            final WebOsClient.AppItem item = items.get(i);
            String lid = item.id.toLowerCase();
            String ltitle = item.label.toLowerCase();

            TextView btn = new TextView(this);
            btn.setText(!isInputRow ? "▶  " + item.label : item.label);
            btn.setTextColor(!isInputRow ? Color.WHITE : CYAN);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, (!isInputRow && count >= 4) ? 12 : (!isInputRow ? 14 : 14));
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setGravity(Gravity.CENTER);
            btn.setSingleLine(true);
            int hPad = (!isInputRow && count >= 4) ? dp(4) : dp(12);
            btn.setPadding(hPad, 0, hPad, 0);

            if (!isInputRow) {
                int[] colors = appGradient(lid, ltitle);
                GradientDrawable jg = new GradientDrawable(
                        GradientDrawable.Orientation.LEFT_RIGHT, colors);
                jg.setCornerRadius(dp(18));
                GradientDrawable mask = new GradientDrawable();
                mask.setColor(Color.WHITE);
                mask.setCornerRadius(dp(18));
                btn.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), jg, mask));
            } else {
                btn.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 18));
            }
            btn.setOnClickListener(v -> { haptic(v); tv.launch(item); });

            LinearLayout.LayoutParams lp;
            if (fillEqual) {
                lp = new LinearLayout.LayoutParams(0, dp(isInputRow ? 44 : 48), 1f);
            } else {
                lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(isInputRow ? 44 : 48));
            }
            if (i > 0) lp.leftMargin = dp(count >= 4 && !isInputRow ? 6 : 8);
            row.addView(btn, lp);
        }
    }

    private static int[] appGradient(String id, String title) {
        if (id.contains("jellyfin") || title.contains("jellyfin")) {
            return new int[]{JELLY_PURPLE, JELLY_BLUE};
        }
        if (id.contains("litefin") || title.contains("litefin")) {
            return new int[]{0xFF6366F1, 0xFF06B6D4};
        }
        if (id.contains("hbo") || id.contains("wbd") || title.contains("hbo") || title.equals("max")) {
            return new int[]{0xFF0A196E, 0xFF004CE0};
        }
        if (id.contains("youtube") || title.contains("youtube")) {
            return new int[]{0xFFFF2E4C, 0xFFB91C1C};
        }
        if (id.contains("livetv") || title.contains("live tv")) {
            return new int[]{0xFF10B981, 0xFF047857};
        }
        if (id.contains("browser") || title.contains("browser")) {
            return new int[]{0xFF0284C7, 0xFF0F766E};
        }
        return new int[]{0xFF3B82F6, 0xFF1D4ED8};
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

    private LinearLayout makeRocker(String topLbl, String midLbl, String botLbl,
                                    View.OnClickListener onTop, View.OnClickListener onMid, View.OnClickListener onBot) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(cardBg(22));
        col.setPadding(dp(5), dp(5), dp(5), dp(5));

        TextView t = makeKey(topLbl, TEXT, 14, onTop);
        t.setBackground(rippleBg(Color.TRANSPARENT, 16));
        col.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.15f));

        TextView m = makeKey(midLbl, TEXT_DIM, 12, onMid);
        m.setBackground(gradRippleBg(SURF_ALT, SURF_BOT, 12));
        col.addView(m, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.85f));

        TextView b = makeKey(botLbl, TEXT, 14, onBot);
        b.setBackground(rippleBg(Color.TRANSPARENT, 16));
        col.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.15f));
        return col;
    }

    private TextView makeKey(String label, int color, int sp, View.OnClickListener click) {
        TextView tvBtn = new TextView(this);
        tvBtn.setText(label);
        tvBtn.setTextColor(color);
        tvBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tvBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tvBtn.setGravity(Gravity.CENTER);
        tvBtn.setBackground(gradRippleBg(SURF_TOP, SURF_BOT, 18));
        tvBtn.setOnClickListener(v -> { haptic(v); click.onClick(v); });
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
        b.setOnClickListener(v -> { haptic(v); click.onClick(v); });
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
        iv.setOnClickListener(v -> { haptic(v); click.onClick(v); });
        return iv;
    }

    private ImageView makeIconKey(int iconType, int fg, View.OnClickListener click) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(dp(10), dp(10), dp(10), dp(10));
        iv.setImageDrawable(makeVectorIcon(iconType, fg));
        iv.setBackground(rippleBg(Color.TRANSPARENT, 14));
        iv.setOnClickListener(v -> { haptic(v); click.onClick(v); });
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
                } else if (type == IC_PLAY) {
                    drawTri(c, cx - r * 0.45f, cy, r * 1.05f, true);
                } else if (type == IC_PAUSE) {
                    float w = r * 0.34f;
                    c.drawRoundRect(cx - r * 0.55f, cy - r * 0.75f, cx - r * 0.55f + w, cy + r * 0.75f, 3f, 3f, fill);
                    c.drawRoundRect(cx + r * 0.55f - w, cy - r * 0.75f, cx + r * 0.55f, cy + r * 0.75f, 3f, 3f, fill);
                } else if (type == IC_STOP) {
                    c.drawRoundRect(cx - r * 0.68f, cy - r * 0.68f, cx + r * 0.68f, cy + r * 0.68f, s * 0.1f, s * 0.1f, fill);
                } else if (type == IC_FF) {
                    drawTri(c, cx - r * 0.8f, cy, r * 0.8f, true);
                    drawTri(c, cx + r * 0.05f, cy, r * 0.8f, true);
                } else if (type == IC_REWIND) {
                    drawTri(c, cx + r * 0.8f, cy, r * 0.8f, false);
                    drawTri(c, cx - r * 0.05f, cy, r * 0.8f, false);
                } else if (type == IC_GUIDE) {
                    float left = cx - r * 1.05f;
                    float right = cx + r * 1.05f;
                    float[] ys = {cy - r * 0.62f, cy, cy + r * 0.62f};
                    for (float y : ys) {
                        c.drawCircle(left + s * 0.04f, y, s * 0.07f, fill);
                        c.drawLine(left + s * 0.22f, y, right, y, stroke);
                    }
                }
            }

            private void drawTri(Canvas c, float xBase, float cy, float size, boolean right) {
                Path p = new Path();
                float dir = right ? 1f : -1f;
                p.moveTo(xBase, cy - size * 0.78f);
                p.lineTo(xBase + dir * size * 1.05f, cy);
                p.lineTo(xBase, cy + size * 0.78f);
                p.close();
                c.drawPath(p, fill);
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
        t.setOnClickListener(v -> { haptic(v); click.onClick(v); });
        styleModeTab(t, active);
        return t;
    }

    private void styleModeTab(TextView t, boolean active) {
        t.setTextColor(active ? TEXT : TEXT_DIM);
        if (active) {
            GradientDrawable d = new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM, new int[]{MODE_ACT_TOP, MODE_ACT_BOT});
            d.setCornerRadius(dp(16));
            d.setStroke(dp(1), MODE_ACT_STROKE);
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
        GradientDrawable content = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topColor, botColor});
        content.setCornerRadius(dp(radiusDp));
        content.setStroke(dp(1), STROKE);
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

    private void haptic(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
