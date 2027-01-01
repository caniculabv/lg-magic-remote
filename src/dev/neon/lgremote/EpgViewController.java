package dev.neon.lgremote;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Full-page Electronic Program Guide (EPG) UI with search, logos, live progress, and instant tune. */
public final class EpgViewController {

    public static final class Palette {
        public final boolean isLight;
        public final int bg;
        public final int surfTop;
        public final int surfBot;
        public final int surfAlt;
        public final int stroke;
        public final int text;
        public final int textDim;
        public final int cyan;
        public final int green;
        public final int amber;
        public final int accent;
        public final int modeActTop;
        public final int modeActBot;
        public final int modeActStroke;
        public final int rippleColor;
        public final int hintColor;

        public Palette(boolean isLight, int bg, int surfTop, int surfBot, int surfAlt,
                       int stroke, int text, int textDim, int cyan, int green, int amber, int accent,
                       int modeActTop, int modeActBot, int modeActStroke, int rippleColor, int hintColor) {
            this.isLight = isLight;
            this.bg = bg;
            this.surfTop = surfTop;
            this.surfBot = surfBot;
            this.surfAlt = surfAlt;
            this.stroke = stroke;
            this.text = text;
            this.textDim = textDim;
            this.cyan = cyan;
            this.green = green;
            this.amber = amber;
            this.accent = accent;
            this.modeActTop = modeActTop;
            this.modeActBot = modeActBot;
            this.modeActStroke = modeActStroke;
            this.rippleColor = rippleColor;
            this.hintColor = hintColor;
        }
    }

    private final Context ctx;
    private final WebOsClient tv;
    private final ChannelLogoLoader logoLoader;
    private final XmltvGuideLoader xmltvLoader;
    private final Palette p;
    private final Runnable onBackToRemote;
    private Runnable onOpenRegionSettings;
    private Runnable onRequestNotificationPermission;

    private final LinearLayout root;
    private EditText searchEdit;
    private TextView clearSearchBtn;
    private TextView syncBtn;
    private TextView nowBtn;
    private static final String PREFS = "lg_remote_prefs";
    private static final String PREF_HIDE_SD_DUPES = "epg_hide_sd_dupes";
    private static final String PREF_EXACT_ALARM_PROMPTED = "epg_exact_alarm_prompted";

    private TextView chipAll;
    private TextView chipHd;
    private TextView chipHideSd;
    private LinearLayout chipScheduled;
    private TextView chipScheduledCount;
    private TextView countLabel;
    private final List<EpgScheduleManager.ScheduledWatch> activeSchedules = new ArrayList<>();
    private final Map<String, EpgScheduleManager.ScheduledWatch> scheduledWatchMap = new HashMap<>();
    private final Set<String> scheduledChannelIds = new HashSet<>();
    private final Set<String> scheduledChannelNames = new HashSet<>();
    private ListView listView;
    private LinearLayout emptyBox;
    private TextView emptyTitle;
    private TextView emptyDesc;
    private TextView emptyActionBtn;

    private LinearLayout detailCard;
    private TextView detailTitle;
    private TextView detailSub;
    private TextView detailWatchBtn;
    private LinearLayout detailProgramsBox;
    private ScrollView detailScroll;

    private final List<WebOsClient.EpgChannel> allChannels = new ArrayList<>();
    private final List<WebOsClient.EpgChannel> filteredChannels = new ArrayList<>();
    private final ChannelAdapter adapter = new ChannelAdapter();
    private final Handler prefetchHandler = new Handler(Looper.getMainLooper());
    private final Object prefetchToken = new Object();
    private final Set<String> prefetchedIds = new HashSet<>();

    private boolean filterHdOnly = false;
    private boolean filterHideSdDupes = true;
    private boolean usingFallbackChannels = false;
    private String searchQuery = "";
    private String activeChId = "";
    private String activeChNum = "";
    private String activeChName = "";
    private WebOsClient.EpgChannel selectedChannel = null;
    private boolean loadingPrograms = false;
    private final Runnable tickerTask = new Runnable() {
        @Override
        public void run() {
            if (root.getVisibility() != View.VISIBLE) return;
            if (xmltvLoader != null && xmltvLoader.isCacheStale() && !xmltvLoader.isLoading()) {
                xmltvLoader.loadAsync(false, count -> onXmltvUpdated());
            }
            adapter.notifyDataSetChanged();
            if (selectedChannel != null && detailCard.getVisibility() == View.VISIBLE) {
                renderProgramSchedule(selectedChannel, getProgramsForChannel(selectedChannel));
            }
            prefetchHandler.postDelayed(this, 60_000L);
        }
    };

    public EpgViewController(Context ctx, WebOsClient tv, ChannelLogoLoader logoLoader,
                             XmltvGuideLoader xmltvLoader, Palette palette, Runnable onBackToRemote) {
        this.ctx = ctx;
        this.tv = tv;
        this.logoLoader = logoLoader;
        this.xmltvLoader = xmltvLoader;
        this.p = palette;
        this.onBackToRemote = onBackToRemote;
        this.filterHideSdDupes = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(PREF_HIDE_SD_DUPES, true);
        this.root = buildView();

        List<WebOsClient.EpgChannel> cached = tv.getCachedChannelList();
        if (!cached.isEmpty()) {
            allChannels.addAll(cached);
        } else if (xmltvLoader != null && xmltvLoader.hasGuideData()) {
            allChannels.addAll(xmltvLoader.getFallbackChannels());
            usingFallbackChannels = !allChannels.isEmpty();
        }
        activeChId = tv.getCurChannelId();
        activeChNum = tv.getCurChannelNumber();
        activeChName = tv.getCurChannelName();
        applyFilters();
    }

    public void setOnOpenRegionSettings(Runnable r) {
        this.onOpenRegionSettings = r;
    }

    public void setOnRequestNotificationPermission(Runnable r) {
        this.onRequestNotificationPermission = r;
    }

    public void refreshSchedules() {
        List<EpgScheduleManager.ScheduledWatch> list = EpgScheduleManager.getActiveSchedules(ctx);
        activeSchedules.clear();
        activeSchedules.addAll(list);
        scheduledWatchMap.clear();
        scheduledChannelIds.clear();
        scheduledChannelNames.clear();
        for (EpgScheduleManager.ScheduledWatch w : list) {
            scheduledWatchMap.put(w.id, w);
            if (!w.channelId.isEmpty()) scheduledChannelIds.add(w.channelId);
            if (!w.channelName.isEmpty()) {
                scheduledChannelNames.add(ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(w.channelName)));
            }
        }
        updateScheduledPill();
        adapter.notifyDataSetChanged();
        if (selectedChannel != null && detailCard.getVisibility() == View.VISIBLE) {
            renderProgramSchedule(selectedChannel, getProgramsForChannel(selectedChannel));
        }
    }

    public View getView() {
        return root;
    }

    public void onOpen() {
        activeChId = tv.getCurChannelId();
        activeChNum = tv.getCurChannelNumber();
        activeChName = tv.getCurChannelName();
        if (allChannels.isEmpty()) {
            List<WebOsClient.EpgChannel> cached = tv.getCachedChannelList();
            if (!cached.isEmpty()) {
                allChannels.addAll(cached);
                usingFallbackChannels = false;
            } else if (xmltvLoader != null && xmltvLoader.hasGuideData()) {
                allChannels.addAll(xmltvLoader.getFallbackChannels());
                usingFallbackChannels = !allChannels.isEmpty();
            }
        }
        if ((allChannels.isEmpty() || usingFallbackChannels) && tv.getState() == WebOsClient.State.CONNECTED) {
            tv.refreshChannelList();
        }
        if (xmltvLoader != null && xmltvLoader.isCacheStale() && !xmltvLoader.isLoading()) {
            xmltvLoader.loadAsync(false, count -> onXmltvUpdated());
            updateSyncState();
        }
        applyFilters();
        refreshSchedules();
        updateSyncState();
        scheduleVisiblePrefetch(200);
        startTicker();
    }

    public void onClose() {
        stopTicker();
    }

    public void onResume() {
        if (root.getVisibility() == View.VISIBLE) {
            if (xmltvLoader != null && xmltvLoader.isCacheStale() && !xmltvLoader.isLoading()) {
                xmltvLoader.loadAsync(false, count -> onXmltvUpdated());
            }
            refreshSchedules();
            startTicker();
        } else {
            refreshSchedules();
        }
    }

    public void onPause() {
        stopTicker();
    }

    private void startTicker() {
        prefetchHandler.removeCallbacks(tickerTask);
        prefetchHandler.postDelayed(tickerTask, 60_000L);
    }

    private void stopTicker() {
        prefetchHandler.removeCallbacks(tickerTask);
    }

    public void onConnectionStateChanged(WebOsClient.State state) {
        updateSyncState();
        if (state == WebOsClient.State.CONNECTED && root.getVisibility() == View.VISIBLE) {
            scheduleVisiblePrefetch(350);
        }
        if (selectedChannel != null) {
            updateWatchButtonLabel();
        }
        adapter.notifyDataSetChanged();
    }

    public void onChannelListLoaded(List<WebOsClient.EpgChannel> channels) {
        if (channels != null && !channels.isEmpty()) {
            usingFallbackChannels = false;
            allChannels.clear();
            allChannels.addAll(channels);
        }
        prefetchedIds.clear();
        applyFilters();
        updateSyncState();
        if (root.getVisibility() == View.VISIBLE) {
            scheduleVisiblePrefetch(200);
        }
    }

    public void onActiveChannelUpdated(String chId, String chNum, String chName) {
        this.activeChId = chId != null ? chId : "";
        this.activeChNum = chNum != null ? chNum : "";
        this.activeChName = chName != null ? chName : "";
        adapter.notifyDataSetChanged();
    }

    public void onChannelProgramsLoaded(String channelId, List<WebOsClient.EpgProgram> programs) {
        adapter.notifyDataSetChanged();
        if (selectedChannel != null && selectedChannel.channelId.equals(channelId)) {
            loadingPrograms = false;
            renderProgramSchedule(selectedChannel, getProgramsForChannel(selectedChannel));
        }
    }

    public void onXmltvUpdated() {
        if ((allChannels.isEmpty() || usingFallbackChannels) && xmltvLoader != null && xmltvLoader.hasGuideData()) {
            List<WebOsClient.EpgChannel> cached = tv.getCachedChannelList();
            if (cached.isEmpty()) {
                allChannels.clear();
                allChannels.addAll(xmltvLoader.getFallbackChannels());
                usingFallbackChannels = !allChannels.isEmpty();
                applyFilters();
            }
        }
        updateSyncState();
        updateCountText();
        adapter.notifyDataSetChanged();
        if (selectedChannel != null) {
            loadingPrograms = false;
            renderProgramSchedule(selectedChannel, getProgramsForChannel(selectedChannel));
        }
    }

    private LinearLayout buildView() {
        LinearLayout container = new LinearLayout(ctx);
        container.setOrientation(LinearLayout.VERTICAL);

        // 1. Search + Quick Actions Bar
        LinearLayout searchBar = new LinearLayout(ctx);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackground(cardBg(18));
        searchBar.setPadding(dp(12), dp(6), dp(8), dp(6));

        searchEdit = new EditText(ctx);
        searchEdit.setHint("Search channel or number...");
        searchEdit.setHintTextColor(p.hintColor);
        searchEdit.setContentDescription("Search channel or number");
        searchEdit.setTextColor(p.text);
        searchEdit.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        searchEdit.setBackground(null);
        searchEdit.setSingleLine(true);
        searchEdit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchEdit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        searchEdit.setPadding(dp(2), dp(4), dp(4), dp(4));
        searchEdit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim() : "";
                clearSearchBtn.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                applyFilters();
            }
        });
        searchBar.addView(searchEdit, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        clearSearchBtn = new TextView(ctx);
        clearSearchBtn.setText("×");
        clearSearchBtn.setTextColor(p.textDim);
        clearSearchBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        clearSearchBtn.setTypeface(Typeface.DEFAULT_BOLD);
        clearSearchBtn.setGravity(Gravity.CENTER);
        clearSearchBtn.setPadding(dp(8), dp(2), dp(8), dp(2));
        clearSearchBtn.setVisibility(View.GONE);
        clearSearchBtn.setContentDescription("Clear search");
        clearSearchBtn.setOnClickListener(v -> searchEdit.setText(""));
        attachPressHaptic(clearSearchBtn);
        searchBar.addView(clearSearchBtn);

        nowBtn = makeSmallPill("NOW", p.text, p.surfAlt, v -> jumpToActiveChannel());
        nowBtn.setContentDescription("Jump to active channel");
        LinearLayout.LayoutParams nowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        nowLp.leftMargin = dp(4);
        searchBar.addView(nowBtn, nowLp);

        syncBtn = makeSmallPill("SYNC", p.cyan, p.surfAlt, v -> {
            if (xmltvLoader != null) {
                xmltvLoader.loadAsync(true, count -> onXmltvUpdated());
            }
            if (tv.getState() == WebOsClient.State.CONNECTED) {
                tv.refreshChannelList();
                ToastHelper.show(ctx, "Updating 12h EPG & TV channels...");
            } else {
                ToastHelper.show(ctx, "Updating 12h EPG guide...");
            }
            updateSyncState();
        });
        syncBtn.setContentDescription("Sync TV guide");
        LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        syncLp.leftMargin = dp(6);
        searchBar.addView(syncBtn, syncLp);

        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbLp.bottomMargin = dp(8);
        container.addView(searchBar, sbLp);

        // 2. Filter Chips + Count Strip
        LinearLayout filterRow = new LinearLayout(ctx);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER_VERTICAL);

        chipAll = makeSmallPill("ALL CHANNELS", p.text, p.modeActTop, v -> {
            filterHdOnly = false;
            styleFilterChips();
            applyFilters();
        });
        filterRow.addView(chipAll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32)));

        chipHd = makeSmallPill("HD", p.textDim, p.surfAlt, v -> {
            filterHdOnly = !filterHdOnly;
            styleFilterChips();
            applyFilters();
        });
        LinearLayout.LayoutParams hdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        hdLp.leftMargin = dp(6);
        filterRow.addView(chipHd, hdLp);

        chipHideSd = makeSmallPill("HIDE SD", p.textDim, p.surfAlt, v -> {
            filterHideSdDupes = !filterHideSdDupes;
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(PREF_HIDE_SD_DUPES, filterHideSdDupes).apply();
            if (filterHdOnly) {
                filterHdOnly = false;
            }
            styleFilterChips();
            applyFilters();
        });
        LinearLayout.LayoutParams hsdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        hsdLp.leftMargin = dp(6);
        filterRow.addView(chipHideSd, hsdLp);

        chipScheduled = new LinearLayout(ctx);
        chipScheduled.setOrientation(LinearLayout.HORIZONTAL);
        chipScheduled.setGravity(Gravity.CENTER);
        chipScheduled.setPadding(dp(9), 0, dp(9), 0);
        chipScheduled.setBackground(gradRippleOutlined(p.modeActTop, p.modeActBot, p.cyan, 14));
        chipScheduled.setVisibility(View.GONE);
        chipScheduled.setOnClickListener(v -> {
            haptic(v);
            showScheduledWatchesDialog();
        });
        attachPressHaptic(chipScheduled);

        ImageView schedPillBell = new ImageView(ctx);
        schedPillBell.setImageDrawable(makeBellIcon(p.cyan, true));
        schedPillBell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams spbLp = new LinearLayout.LayoutParams(dp(12), dp(12));
        spbLp.rightMargin = dp(4);
        chipScheduled.addView(schedPillBell, spbLp);

        chipScheduledCount = new TextView(ctx);
        chipScheduledCount.setTextColor(p.cyan);
        chipScheduledCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        chipScheduledCount.setTypeface(Typeface.DEFAULT_BOLD);
        chipScheduledCount.setFontFeatureSettings("tnum");
        chipScheduled.addView(chipScheduledCount);

        LinearLayout.LayoutParams schLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(32));
        schLp.leftMargin = dp(6);
        filterRow.addView(chipScheduled, schLp);

        View spacer = new View(ctx);
        filterRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        countLabel = new TextView(ctx);
        countLabel.setTextColor(p.textDim);
        countLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        countLabel.setFontFeatureSettings("tnum");
        countLabel.setTypeface(Typeface.DEFAULT_BOLD);
        countLabel.setSingleLine(true);
        countLabel.setEllipsize(TextUtils.TruncateAt.END);
        countLabel.setPadding(dp(6), dp(4), dp(4), dp(4));
        countLabel.setOnClickListener(v -> {
            if (onOpenRegionSettings != null) {
                haptic(v);
                onOpenRegionSettings.run();
            }
        });
        filterRow.addView(countLabel);

        LinearLayout.LayoutParams frLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        frLp.bottomMargin = dp(8);
        container.addView(filterRow, frLp);

        // 3. Main Guide Frame (ListView + Empty State)
        FrameLayout listFrame = new FrameLayout(ctx);
        listView = new ListView(ctx);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setVerticalScrollBarEnabled(false);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, pos, id) -> {
            if (pos >= 0 && pos < filteredChannels.size()) {
                haptic(view);
                selectChannel(filteredChannels.get(pos));
            }
        });
        listView.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(AbsListView view, int scrollState) {
                if (scrollState == SCROLL_STATE_IDLE) {
                    scheduleVisiblePrefetch(150);
                }
            }
            @Override
            public void onScroll(AbsListView view, int first, int visible, int total) {}
        });
        listFrame.addView(listView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        emptyBox = buildEmptyState();
        listFrame.addView(emptyBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams lfLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        container.addView(listFrame, lfLp);

        // 4. Program Schedule Drawer (shown when user selects a channel)
        detailCard = buildDetailCard();
        detailCard.setVisibility(View.GONE);
        LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dcLp.topMargin = dp(8);
        container.addView(detailCard, dcLp);

        styleFilterChips();
        return container;
    }

    private LinearLayout buildEmptyState() {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(cardBg(22));
        card.setPadding(dp(22), dp(24), dp(22), dp(24));

        TextView badge = new TextView(ctx);
        badge.setText("TV GUIDE");
        badge.setTextColor(p.cyan);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setFontFeatureSettings("tnum");
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(dp(12), dp(5), dp(12), dp(5));
        badge.setBackground(pillOutlined(p.surfAlt, p.stroke, 12));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bLp.bottomMargin = dp(12);
        card.addView(badge, bLp);

        emptyTitle = new TextView(ctx);
        emptyTitle.setText("No Channels Synced Yet");
        emptyTitle.setTextColor(p.text);
        emptyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        emptyTitle.setTypeface(Typeface.DEFAULT_BOLD);
        emptyTitle.setGravity(Gravity.CENTER);
        card.addView(emptyTitle);

        emptyDesc = new TextView(ctx);
        emptyDesc.setText("Connect to your LG TV once to load your channel lineup and live program schedule.");
        emptyDesc.setTextColor(p.textDim);
        emptyDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        emptyDesc.setGravity(Gravity.CENTER);
        emptyDesc.setPadding(0, dp(8), 0, dp(16));
        card.addView(emptyDesc);

        emptyActionBtn = new TextView(ctx);
        emptyActionBtn.setText("Connect & Sync TV");
        emptyActionBtn.setTextColor(Color.WHITE);
        emptyActionBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        emptyActionBtn.setTypeface(Typeface.DEFAULT_BOLD);
        emptyActionBtn.setGravity(Gravity.CENTER);
        emptyActionBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        emptyActionBtn.setBackground(gradRipple(p.cyan, 0xFF0369A1, 16));
        emptyActionBtn.setOnClickListener(v -> {
            haptic(v);
            if (tv.getState() == WebOsClient.State.CONNECTED) {
                tv.refreshChannelList();
            } else {
                tv.connect();
            }
        });
        card.addView(emptyActionBtn);

        box.addView(card, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private LinearLayout buildDetailCard() {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(pillOutlined(p.surfTop, p.cyan, 18));
        card.setPadding(dp(12), dp(10), dp(12), dp(10));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titleCol = new LinearLayout(ctx);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        detailTitle = new TextView(ctx);
        detailTitle.setTextColor(p.text);
        detailTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        detailTitle.setTypeface(Typeface.DEFAULT_BOLD);
        detailTitle.setSingleLine(true);
        detailTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(detailTitle);

        detailSub = new TextView(ctx);
        detailSub.setTextColor(p.cyan);
        detailSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        detailSub.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(detailSub);

        hdr.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        detailWatchBtn = new TextView(ctx);
        detailWatchBtn.setText("WATCH");
        detailWatchBtn.setTextColor(Color.WHITE);
        detailWatchBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        detailWatchBtn.setTypeface(Typeface.DEFAULT_BOLD);
        detailWatchBtn.setGravity(Gravity.CENTER);
        detailWatchBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
        detailWatchBtn.setBackground(gradRipple(p.green, 0xFF15803D, 14));
        detailWatchBtn.setOnClickListener(v -> {
            if (selectedChannel != null) {
                tv.openChannel(selectedChannel);
            }
        });
        attachPressHaptic(detailWatchBtn);
        hdr.addView(detailWatchBtn);

        TextView closeBtn = makeSmallPill("×", p.textDim, p.surfAlt, v -> {
            selectedChannel = null;
            detailCard.setVisibility(View.GONE);
            adapter.notifyDataSetChanged();
        });
        closeBtn.setContentDescription("Close schedule");
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(40), dp(40));
        clp.leftMargin = dp(6);
        hdr.addView(closeBtn, clp);

        card.addView(hdr);

        View divider = new View(ctx);
        divider.setBackgroundColor(p.stroke);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dlp.topMargin = dp(8);
        dlp.bottomMargin = dp(8);
        card.addView(divider, dlp);

        detailScroll = new ScrollView(ctx);
        detailScroll.setVerticalScrollBarEnabled(false);
        detailProgramsBox = new LinearLayout(ctx);
        detailProgramsBox.setOrientation(LinearLayout.VERTICAL);
        detailScroll.addView(detailProgramsBox);
        card.addView(detailScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        return card;
    }

    private void scheduleVisiblePrefetch(long delayMs) {
        prefetchHandler.removeCallbacksAndMessages(prefetchToken);
        prefetchHandler.postAtTime(() -> {
            if (root.getVisibility() != View.VISIBLE || tv.getState() != WebOsClient.State.CONNECTED
                    || filteredChannels.isEmpty()) {
                return;
            }
            int first = Math.max(0, listView.getFirstVisiblePosition());
            int last = Math.max(first, listView.getLastVisiblePosition());
            if (last <= first) last = Math.min(filteredChannels.size() - 1, first + 10);
            int maxEnd = Math.min(filteredChannels.size() - 1, Math.min(last + 2, first + 11));
            int step = 0;
            for (int i = first; i <= maxEnd; i++) {
                final WebOsClient.EpgChannel ch = filteredChannels.get(i);
                if (getProgramsForChannel(ch) != null || !prefetchedIds.add(ch.channelId)) {
                    continue;
                }
                final int d = step * 80;
                step++;
                prefetchHandler.postAtTime(() -> {
                    if (tv.getState() == WebOsClient.State.CONNECTED && root.getVisibility() == View.VISIBLE) {
                        tv.loadChannelPrograms(ch.channelId);
                    }
                }, prefetchToken, android.os.SystemClock.uptimeMillis() + d);
            }
        }, prefetchToken, android.os.SystemClock.uptimeMillis() + delayMs);
    }

    private List<WebOsClient.EpgProgram> getProgramsForChannel(WebOsClient.EpgChannel ch) {
        if (ch == null) return null;
        if (xmltvLoader != null) {
            List<WebOsClient.EpgProgram> x = xmltvLoader.getNext12Hours(ch.name);
            if (x != null && !x.isEmpty()) return x;
        }
        return tv.getCachedPrograms(ch.channelId);
    }

    private void selectChannel(WebOsClient.EpgChannel ch) {
        InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchEdit.getWindowToken(), 0);
        searchEdit.clearFocus();
        selectedChannel = ch;
        detailCard.setVisibility(View.VISIBLE);
        detailTitle.setText(ch.name.isEmpty() ? ("Channel " + ch.number) : ch.name);
        updateWatchButtonLabel();
        adapter.notifyDataSetChanged();

        List<WebOsClient.EpgProgram> merged = getProgramsForChannel(ch);
        if (merged != null && !merged.isEmpty()) {
            loadingPrograms = false;
            renderProgramSchedule(ch, merged);
        } else if (tv.getState() == WebOsClient.State.CONNECTED) {
            loadingPrograms = true;
            renderProgramSchedule(ch, null);
            tv.loadChannelPrograms(ch.channelId);
        } else {
            loadingPrograms = false;
            renderProgramSchedule(ch, null);
        }
    }

    private void updateWatchButtonLabel() {
        boolean connected = tv.getState() == WebOsClient.State.CONNECTED;
        String chLabel = selectedChannel != null
                ? (selectedChannel.name.isEmpty() ? ("channel " + selectedChannel.number) : selectedChannel.name)
                : "channel";
        if (connected) {
            detailWatchBtn.setText("WATCH");
            detailWatchBtn.setTextColor(p.isLight ? Color.WHITE : 0xFF052E16);
            detailWatchBtn.setBackground(gradRipple(p.isLight ? 0xFF15803D : p.green, p.isLight ? 0xFF166534 : 0xFF16A34A, 14));
            detailWatchBtn.setContentDescription("Watch " + chLabel);
        } else {
            detailWatchBtn.setText("WAKE & WATCH");
            detailWatchBtn.setTextColor(p.isLight ? 0xFF92400E : 0xFFFCD34D);
            detailWatchBtn.setBackground(gradRippleOutlined(
                    p.isLight ? 0x20D97706 : 0x24F59E0B,
                    p.isLight ? 0x10D97706 : 0x14F59E0B,
                    p.isLight ? 0x80D97706 : 0x80F59E0B, 14));
            detailWatchBtn.setContentDescription("Wake TV and watch " + chLabel);
        }
    }

    private void setDetailScrollHeight(boolean compact) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) detailScroll.getLayoutParams();
        int target = compact ? ViewGroup.LayoutParams.WRAP_CONTENT : dp(224);
        if (lp.height != target) {
            lp.height = target;
            detailScroll.setLayoutParams(lp);
        }
    }

    private void renderProgramSchedule(WebOsClient.EpgChannel ch, List<WebOsClient.EpgProgram> programs) {
        String baseMeta = ch.number.isEmpty() ? "" : ("CH " + ch.number);
        if (ch.isHd) baseMeta = baseMeta.isEmpty() ? "HD" : (baseMeta + " • HD");
        if (programs != null && programs.size() > 1) {
            baseMeta += " • Next 12h (" + programs.size() + " shows)";
        } else if (!ch.mode.isEmpty()) {
            baseMeta = baseMeta.isEmpty() ? ch.mode : (baseMeta + " • " + ch.mode);
        }
        detailSub.setText(baseMeta);

        detailProgramsBox.removeAllViews();
        if (loadingPrograms) {
            setDetailScrollHeight(true);
            detailProgramsBox.addView(makeScheduleNote("Loading program guide..."));
            return;
        }
        if (programs == null || programs.isEmpty()) {
            setDetailScrollHeight(true);
            String note = tv.getState() == WebOsClient.State.CONNECTED
                    ? ("No program schedule available for " + ch.name + ".")
                    : "TV is offline. Connect TV or tap Sync to refresh 12h EPG guide.";
            detailProgramsBox.addView(makeScheduleNote(note));
            return;
        }
        setDetailScrollHeight(programs.size() <= 2);

        long now = System.currentTimeMillis();
        int shown = 0;
        for (WebOsClient.EpgProgram pgm : programs) {
            if (shown >= 48) break;
            shown++;

            final boolean isLiveNow = (pgm.isLive || (pgm.startMs > 0L && pgm.startMs <= now)) && pgm.endMs > now;
            final boolean isFuture = !isLiveNow && !pgm.isLive && pgm.startMs > now;
            final boolean canSchedule = isFuture || isLiveNow;
            final String watchId = EpgScheduleManager.makeId(ch.channelId, ch.name, pgm.startMs);
            final EpgScheduleManager.ScheduledWatch existingWatch = canSchedule ? scheduledWatchMap.get(watchId) : null;
            final boolean isArmed = existingWatch != null;

            int rowStroke = pgm.isLive ? (isArmed ? p.cyan : p.green) : (isArmed ? p.cyan : p.stroke);
            int rowBg = (pgm.isLive || isArmed) ? p.modeActTop : p.surfBot;

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(canSchedule
                    ? rippleOutlined(rowBg, rowStroke, 12)
                    : pillOutlined(rowBg, rowStroke, 12));
            row.setPadding(dp(10), dp(7), canSchedule ? dp(6) : dp(10), dp(7));

            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            if (pgm.isLive) {
                TextView livePill = new TextView(ctx);
                livePill.setText("NOW");
                livePill.setTextColor(p.isLight ? Color.WHITE : 0xFF052E16);
                livePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                livePill.setTypeface(Typeface.DEFAULT_BOLD);
                livePill.setPadding(dp(6), dp(2), dp(6), dp(2));
                livePill.setBackground(pillSolid(p.isLight ? 0xFF15803D : p.green, 6));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = dp(6);
                top.addView(livePill, lp);
            } else if (isArmed) {
                TextView armedPill = new TextView(ctx);
                armedPill.setText("ARMED");
                armedPill.setTextColor(p.isLight ? Color.WHITE : 0xFF082F49);
                armedPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8.5f);
                armedPill.setTypeface(Typeface.DEFAULT_BOLD);
                armedPill.setPadding(dp(5), dp(2), dp(5), dp(2));
                armedPill.setBackground(pillSolid(p.cyan, 6));
                LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ap.rightMargin = dp(6);
                top.addView(armedPill, ap);
            }

            if (!pgm.startTime.isEmpty()) {
                TextView timeTv = new TextView(ctx);
                String timeText = pgm.endTime.isEmpty() ? pgm.startTime : (pgm.startTime + "–" + pgm.endTime);
                if (isArmed && existingWatch.hasEndAction()) {
                    timeText += EpgScheduleManager.END_POWER_OFF.equals(existingWatch.endAction)
                            ? " · Off" : " · Dim";
                }
                timeTv.setText(timeText);
                timeTv.setTextColor(pgm.isLive ? p.green : p.cyan);
                timeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                timeTv.setTypeface(Typeface.DEFAULT_BOLD);
                timeTv.setFontFeatureSettings("tnum");
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tp.rightMargin = dp(8);
                top.addView(timeTv, tp);
            }

            TextView titleTv = new TextView(ctx);
            titleTv.setText(pgm.title);
            titleTv.setTextColor(p.text);
            titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            titleTv.setTypeface(Typeface.DEFAULT_BOLD);
            titleTv.setSingleLine(true);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            top.addView(titleTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (canSchedule) {
                ImageView bellBtn = new ImageView(ctx);
                int mutedColor = (p.textDim & 0x00FFFFFF) | 0x73000000;
                bellBtn.setImageDrawable(makeBellIcon(isArmed ? p.cyan : mutedColor, isArmed));
                bellBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                bellBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
                bellBtn.setBackground(rippleSolid(Color.TRANSPARENT, 16));
                if (isLiveNow) {
                    bellBtn.setContentDescription(isArmed
                            ? ("Edit auto-off timer for " + pgm.title)
                            : ("Set auto-off timer for " + pgm.title));
                } else {
                    bellBtn.setContentDescription(isArmed
                            ? ("Edit auto-wake schedule for " + pgm.title)
                            : ("Schedule auto-wake for " + pgm.title));
                }
                View.OnClickListener openSchedDialog = v -> {
                    haptic(v);
                    if (isLiveNow) {
                        showLiveAutoOffDialog(ch, pgm, existingWatch, null);
                    } else {
                        showScheduleWatchDialog(ch, pgm, existingWatch, null);
                    }
                };
                bellBtn.setOnClickListener(openSchedDialog);
                row.setOnClickListener(openSchedDialog);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(32), dp(32));
                blp.leftMargin = dp(4);
                top.addView(bellBtn, blp);
            }

            row.addView(top);

            if (pgm.isLive && pgm.startMs > 0 && pgm.endMs > pgm.startMs) {
                float frac = Math.max(0.03f, Math.min(1f, (float) (now - pgm.startMs) / (pgm.endMs - pgm.startMs)));
                LinearLayout track = new LinearLayout(ctx);
                track.setOrientation(LinearLayout.HORIZONTAL);
                track.setBackground(pillSolid(p.surfAlt, 3));
                View fill = new View(ctx);
                fill.setBackground(pillSolid(p.green, 3));
                track.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, frac));
                View rem = new View(ctx);
                track.addView(rem, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, Math.max(0.001f, 1f - frac)));
                LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(4));
                trLp.topMargin = dp(5);
                row.addView(track, trLp);
            }

            if (!pgm.description.isEmpty()) {
                TextView descTv = new TextView(ctx);
                descTv.setText(pgm.description);
                descTv.setTextColor(p.textDim);
                descTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                descTv.setMaxLines(2);
                descTv.setEllipsize(TextUtils.TruncateAt.END);
                descTv.setPadding(0, dp(3), 0, 0);
                row.addView(descTv);
            }

            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.bottomMargin = dp(6);
            detailProgramsBox.addView(row, rLp);
        }
        detailScroll.scrollTo(0, 0);
    }

    private TextView makeScheduleNote(String msg) {
        TextView tvNote = new TextView(ctx);
        tvNote.setText(msg);
        tvNote.setTextColor(p.textDim);
        tvNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvNote.setGravity(Gravity.CENTER);
        tvNote.setPadding(dp(12), dp(22), dp(12), dp(22));
        return tvNote;
    }

    public void focusActiveChannel() {
        for (int i = 0; i < filteredChannels.size(); i++) {
            WebOsClient.EpgChannel ch = filteredChannels.get(i);
            if (isCurrentChannel(ch)) {
                final int pos = i;
                listView.post(() -> listView.setSelectionFromTop(pos, dp(24)));
                selectChannel(ch);
                return;
            }
        }
    }

    private void jumpToActiveChannel() {
        for (int i = 0; i < filteredChannels.size(); i++) {
            WebOsClient.EpgChannel ch = filteredChannels.get(i);
            if (isCurrentChannel(ch)) {
                listView.smoothScrollToPositionFromTop(i, dp(24));
                selectChannel(ch);
                return;
            }
        }
        ToastHelper.show(ctx, allChannels.isEmpty() ? "No channels loaded yet" : "Active channel not in current filter");
    }

    private boolean isCurrentChannel(WebOsClient.EpgChannel ch) {
        if (!activeChId.isEmpty() && activeChId.equals(ch.channelId)) return true;
        if (!activeChNum.isEmpty() && activeChNum.equals(ch.number)) {
            return activeChName.isEmpty() || activeChName.equalsIgnoreCase(ch.name);
        }
        return !activeChName.isEmpty() && activeChName.equalsIgnoreCase(ch.name);
    }

    private static String normalizeDedupBase(String name) {
        if (name == null) return "";
        String s = name.trim().toLowerCase(Locale.ROOT);
        s = s.replaceAll("(\\s*[-•|/_]?\\s*\\b(fhd|uhd|hd|4k)\\b\\s*)+$", "");
        s = s.replaceAll("[^a-z0-9]+", "");
        return s;
    }

    private void applyFilters() {
        filteredChannels.clear();
        String q = searchQuery.toLowerCase(Locale.ROOT);
        Set<String> hdBaseNames = null;
        if (!filterHdOnly && filterHideSdDupes) {
            hdBaseNames = new HashSet<>();
            for (WebOsClient.EpgChannel ch : allChannels) {
                if (ch.isHd) {
                    String base = normalizeDedupBase(ch.name);
                    if (!base.isEmpty()) hdBaseNames.add(base);
                }
            }
        }
        for (WebOsClient.EpgChannel ch : allChannels) {
            if (filterHdOnly && !ch.isHd) continue;
            if (hdBaseNames != null && !ch.isHd) {
                String base = normalizeDedupBase(ch.name);
                if (!base.isEmpty() && hdBaseNames.contains(base)) continue;
            }
            if (!q.isEmpty()) {
                boolean matchName = ch.name.toLowerCase(Locale.ROOT).contains(q);
                boolean matchNum = ch.number.toLowerCase(Locale.ROOT).contains(q);
                if (!matchName && !matchNum) continue;
            }
            filteredChannels.add(ch);
        }
        adapter.notifyDataSetChanged();

        boolean hasAny = !allChannels.isEmpty();
        listView.setVisibility(filteredChannels.isEmpty() ? View.GONE : View.VISIBLE);
        emptyBox.setVisibility(filteredChannels.isEmpty() ? View.VISIBLE : View.GONE);
        if (filteredChannels.isEmpty()) {
            if (xmltvLoader != null && !xmltvLoader.isEnabled() && tv.getCachedChannelList().isEmpty()) {
                emptyTitle.setText("EPG Disabled");
                emptyDesc.setText("Enable the TV guide in Region settings to see 12h schedules and logos.");
                emptyActionBtn.setText("Region Settings");
                emptyActionBtn.setOnClickListener(v -> {
                    haptic(v);
                    if (onOpenRegionSettings != null) onOpenRegionSettings.run();
                });
            } else if (hasAny) {
                emptyTitle.setText("No Matching Channels");
                emptyDesc.setText("Try clearing your search filter or switching back to All Channels.");
                emptyActionBtn.setText("Reset Filter");
                emptyActionBtn.setOnClickListener(v -> {
                    haptic(v);
                    filterHdOnly = false;
                    searchEdit.setText("");
                    styleFilterChips();
                    applyFilters();
                });
            } else {
                emptyTitle.setText("Loading TV Guide...");
                emptyDesc.setText("Fetching channel lineup and 12h EPG schedules. You can also connect your LG TV anytime.");
                emptyActionBtn.setText(tv.getState() == WebOsClient.State.CONNECTED ? "Sync TV Channels" : "Sync 12h TV Guide");
                emptyActionBtn.setOnClickListener(v -> {
                    haptic(v);
                    if (xmltvLoader != null) xmltvLoader.loadAsync(true, count -> onXmltvUpdated());
                    if (tv.getState() == WebOsClient.State.CONNECTED) tv.refreshChannelList();
                });
            }
        }
        updateCountText();
        if (root != null && root.getVisibility() == View.VISIBLE) {
            scheduleVisiblePrefetch(220);
        }
    }

    private void updateCountText() {
        String badge = xmltvLoader != null ? xmltvLoader.getRegionBadge() : "";
        String updated = xmltvLoader != null ? xmltvLoader.getUpdatedLabel() : "";
        if (xmltvLoader != null && !xmltvLoader.isEnabled()) {
            countLabel.setText(filteredChannels.size() + " CH • OFF");
        } else if (!badge.isEmpty() && !updated.isEmpty()) {
            countLabel.setText(filteredChannels.size() + " CH · " + badge + " • " + updated);
        } else if (!badge.isEmpty()) {
            countLabel.setText(filteredChannels.size() + " CH · " + badge);
        } else if (!updated.isEmpty()) {
            countLabel.setText(filteredChannels.size() + " CH • " + updated);
        } else {
            countLabel.setText(filteredChannels.size() + " CH");
        }
        countLabel.setContentDescription(filteredChannels.size() + " channels shown. Tap for EPG region settings");
    }

    private void updateSyncState() {
        boolean xmlLoading = xmltvLoader != null && xmltvLoader.isLoading();
        if (xmlLoading) {
            syncBtn.setText("...");
            syncBtn.setTextColor(p.amber);
            syncBtn.setContentDescription("Syncing TV guide");
        } else {
            syncBtn.setText("SYNC");
            syncBtn.setTextColor(p.cyan);
            syncBtn.setContentDescription("Sync TV guide");
        }
        if (allChannels.isEmpty() && emptyActionBtn != null) {
            WebOsClient.State s = tv.getState();
            emptyActionBtn.setText(s == WebOsClient.State.CONNECTED ? "Sync TV Channels" : "Sync 12h TV Guide");
        }
    }

    private void styleFilterChips() {
        chipAll.setTextColor(!filterHdOnly ? p.text : p.textDim);
        chipAll.setBackground(!filterHdOnly ? pillOutlined(p.modeActTop, p.modeActStroke, 14) : pillSolid(p.surfAlt, 14));
        chipAll.setContentDescription(!filterHdOnly ? "All channels, selected" : "Show all channels");
        chipHd.setTextColor(filterHdOnly ? p.cyan : p.textDim);
        chipHd.setBackground(filterHdOnly ? pillOutlined(p.modeActTop, p.cyan, 14) : pillSolid(p.surfAlt, 14));
        chipHd.setContentDescription(filterHdOnly ? "HD channels only, selected" : "Filter HD channels only");
        if (chipHideSd != null) {
            boolean active = !filterHdOnly && filterHideSdDupes;
            chipHideSd.setTextColor(active ? p.cyan : p.textDim);
            chipHideSd.setAlpha(filterHdOnly ? 0.55f : 1f);
            chipHideSd.setBackground(active ? pillOutlined(p.modeActTop, p.cyan, 14) : pillSolid(p.surfAlt, 14));
            chipHideSd.setContentDescription(filterHideSdDupes
                    ? "Hide SD duplicates, enabled" : "Hide SD duplicates, disabled");
        }
    }

    private TextView makeSmallPill(String text, int fg, int bg, View.OnClickListener click) {
        TextView tvBtn = new TextView(ctx);
        tvBtn.setText(text);
        tvBtn.setTextColor(fg);
        tvBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        tvBtn.setTypeface(Typeface.DEFAULT_BOLD);
        tvBtn.setGravity(Gravity.CENTER);
        tvBtn.setPadding(dp(11), dp(4), dp(11), dp(4));
        tvBtn.setBackground(rippleSolid(bg, 14));
        tvBtn.setOnClickListener(click);
        attachPressHaptic(tvBtn);
        return tvBtn;
    }

    private final class ChannelAdapter extends BaseAdapter {
        @Override public int getCount() { return filteredChannels.size(); }
        @Override public Object getItem(int position) { return filteredChannels.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder h;
            if (convertView == null) {
                LinearLayout wrap = new LinearLayout(ctx);
                wrap.setOrientation(LinearLayout.VERTICAL);
                wrap.setPadding(0, 0, 0, dp(7));

                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(8), dp(10), dp(8));

                // Full-bleed adaptive logo pill matching main channelCard
                FrameLayout logoBox = new FrameLayout(ctx);
                GradientDrawable logoBg = new GradientDrawable();
                logoBg.setColor(p.surfAlt);
                logoBg.setCornerRadius(dp(10));
                logoBox.setBackground(logoBg);
                logoBox.setClipToOutline(true);

                TextView fallback = new TextView(ctx);
                fallback.setTextColor(Color.WHITE);
                fallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                fallback.setTypeface(Typeface.DEFAULT_BOLD);
                fallback.setGravity(Gravity.CENTER);
                fallback.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                logoBox.addView(fallback, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                ImageView logoImg = new ImageView(ctx);
                logoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
                logoImg.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                logoBox.addView(logoImg, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(dp(52), dp(36));
                lbLp.rightMargin = dp(10);
                row.addView(logoBox, lbLp);

                LinearLayout infoCol = new LinearLayout(ctx);
                infoCol.setOrientation(LinearLayout.VERTICAL);

                LinearLayout topLine = new LinearLayout(ctx);
                topLine.setOrientation(LinearLayout.HORIZONTAL);
                topLine.setGravity(Gravity.CENTER_VERTICAL);

                TextView nameTv = new TextView(ctx);
                nameTv.setTextColor(p.text);
                nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                nameTv.setTypeface(Typeface.DEFAULT_BOLD);
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                topLine.addView(nameTv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView hdTag = new TextView(ctx);
                hdTag.setText("HD");
                hdTag.setTextColor(p.cyan);
                hdTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                hdTag.setTypeface(Typeface.DEFAULT_BOLD);
                hdTag.setPadding(dp(5), dp(1), dp(5), dp(1));
                hdTag.setBackground(pillOutlined(p.surfAlt, p.stroke, 5));
                LinearLayout.LayoutParams hdLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hdLp.leftMargin = dp(5);
                topLine.addView(hdTag, hdLp);

                TextView liveTag = new TextView(ctx);
                liveTag.setText("ON");
                liveTag.setTextColor(p.isLight ? Color.WHITE : 0xFF052E16);
                liveTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                liveTag.setTypeface(Typeface.DEFAULT_BOLD);
                liveTag.setPadding(dp(6), dp(1), dp(6), dp(1));
                liveTag.setBackground(pillSolid(p.isLight ? 0xFF15803D : p.green, 5));
                LinearLayout.LayoutParams lvLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lvLp.leftMargin = dp(5);
                topLine.addView(liveTag, lvLp);

                infoCol.addView(topLine);

                TextView subTv = new TextView(ctx);
                subTv.setTextColor(p.textDim);
                subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                subTv.setSingleLine(true);
                subTv.setEllipsize(TextUtils.TruncateAt.END);
                infoCol.addView(subTv);

                TextView nextTv = new TextView(ctx);
                nextTv.setTextColor(p.textDim);
                nextTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                nextTv.setSingleLine(true);
                nextTv.setEllipsize(TextUtils.TruncateAt.END);
                nextTv.setVisibility(View.GONE);
                infoCol.addView(nextTv);

                row.addView(infoCol, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                ImageView schedBell = new ImageView(ctx);
                schedBell.setImageDrawable(makeBellIcon(p.cyan, true));
                schedBell.setVisibility(View.GONE);
                schedBell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(dp(11), dp(11));
                sbLp.leftMargin = dp(6);
                row.addView(schedBell, sbLp);

                TextView numTv = new TextView(ctx);
                numTv.setTextColor(p.cyan);
                numTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                numTv.setTypeface(Typeface.DEFAULT_BOLD);
                numTv.setPadding(dp(8), dp(4), dp(8), dp(4));
                numTv.setBackground(pillSolid(p.surfAlt, 9));
                LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                numLp.leftMargin = dp(4);
                row.addView(numTv, numLp);

                ImageView tuneBtn = new ImageView(ctx);
                tuneBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                tuneBtn.setPadding(dp(11), dp(11), dp(11), dp(11));
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(40), dp(40));
                tLp.leftMargin = dp(6);
                row.addView(tuneBtn, tLp);

                wrap.addView(row);
                h = new ViewHolder(row, logoBox, logoBg, logoImg, fallback, nameTv, hdTag, liveTag, subTv, nextTv, schedBell, numTv, tuneBtn);
                wrap.setTag(h);
                convertView = wrap;
            } else {
                h = (ViewHolder) convertView.getTag();
            }

            final WebOsClient.EpgChannel ch = filteredChannels.get(position);
            boolean isLiveCh = isCurrentChannel(ch);
            boolean isSelected = selectedChannel != null && selectedChannel.channelId.equals(ch.channelId);

            int strokeCol = isSelected ? p.cyan : (isLiveCh ? p.green : p.stroke);
            h.row.setBackground(gradRippleOutlined(p.surfTop, p.surfBot, strokeCol, 16));

            h.nameTv.setText(ch.name.isEmpty() ? ("Channel " + ch.number) : ch.name);
            h.hdTag.setVisibility(ch.isHd ? View.VISIBLE : View.GONE);
            h.liveTag.setVisibility(isLiveCh ? View.VISIBLE : View.GONE);
            boolean hasSched = isChannelScheduled(ch);
            h.schedBell.setVisibility(hasSched ? View.VISIBLE : View.GONE);
            LinearLayout.LayoutParams nLp = (LinearLayout.LayoutParams) h.numTv.getLayoutParams();
            nLp.leftMargin = hasSched ? dp(4) : dp(8);
            h.numTv.setLayoutParams(nLp);
            h.numTv.setText(ch.number.isEmpty() ? "—" : ("CH " + ch.number));

            List<WebOsClient.EpgProgram> progs = getProgramsForChannel(ch);
            if (progs != null && !progs.isEmpty()) {
                int curIdx = 0;
                for (int i = 0; i < progs.size(); i++) {
                    if (progs.get(i).isLive) { curIdx = i; break; }
                }
                WebOsClient.EpgProgram cur = progs.get(curIdx);
                String span = (!cur.startTime.isEmpty() && !cur.endTime.isEmpty())
                        ? (cur.startTime + "–" + cur.endTime) : cur.startTime;
                String showLine = span.isEmpty() ? cur.title : (span + " • " + cur.title);
                h.subTv.setText(showLine);
                h.subTv.setTextColor(cur.isLive ? p.text : p.textDim);

                if (curIdx + 1 < progs.size()) {
                    WebOsClient.EpgProgram nxt = progs.get(curIdx + 1);
                    String nSpan = nxt.startTime.isEmpty() ? "Next" : ("Next " + nxt.startTime);
                    String more = progs.size() > curIdx + 2 ? (" (+" + (progs.size() - curIdx - 1) + " / 12h)") : "";
                    h.nextTv.setText(nSpan + " • " + nxt.title + more);
                    h.nextTv.setVisibility(View.VISIBLE);
                } else {
                    h.nextTv.setVisibility(View.GONE);
                }
            } else {
                h.subTv.setText(ch.mode.isEmpty() ? "Tap for TV schedule" : (ch.mode + " • Tap for schedule"));
                h.subTv.setTextColor(p.textDim);
                h.nextTv.setVisibility(View.GONE);
            }

            boolean isConnected = tv.getState() == WebOsClient.State.CONNECTED;
            String chLabel = ch.name.isEmpty() ? ("channel " + ch.number) : ch.name;

            h.numTv.setContentDescription(isConnected
                    ? ("Tune to " + (ch.number.isEmpty() ? chLabel : ("channel " + ch.number + " " + chLabel)))
                    : ("Wake TV and tune to " + (ch.number.isEmpty() ? chLabel : ("channel " + ch.number + " " + chLabel))));
            h.numTv.setOnClickListener(v -> {
                haptic(v);
                tv.openChannel(ch);
            });

            if (isConnected) {
                int btnTop = isLiveCh ? (p.isLight ? 0x2016A34A : 0x2422C55E) : (p.isLight ? 0x140284C7 : 0x1A38BDF8);
                int btnBot = isLiveCh ? (p.isLight ? 0x1016A34A : 0x1422C55E) : (p.isLight ? 0x0A0284C7 : 0x0E38BDF8);
                int btnStroke = isLiveCh ? (p.isLight ? 0x7016A34A : 0x8022C55E) : (p.isLight ? 0x450284C7 : 0x4D38BDF8);
                h.tuneBtn.setImageDrawable(makeActionIcon(isLiveCh ? p.green : p.cyan));
                h.tuneBtn.setBackground(gradRippleOutlined(btnTop, btnBot, btnStroke, 16));
                h.tuneBtn.setContentDescription("Watch " + chLabel);
            } else {
                int btnTop = p.isLight ? 0x0C64748B : 0x14334155;
                int btnBot = p.isLight ? 0x0664748B : 0x0C1E293B;
                int btnStroke = p.isLight ? 0x3D64748B : 0x4D94A3B8;
                int iconColor = (p.isLight ? 0xFF475569 : 0xFF94A3B8) & 0x00FFFFFF | 0xA6000000;
                h.tuneBtn.setImageDrawable(makeActionIcon(iconColor));
                h.tuneBtn.setBackground(gradRippleOutlined(btnTop, btnBot, btnStroke, 16));
                h.tuneBtn.setContentDescription("Wake TV and watch " + chLabel);
            }
            h.tuneBtn.setOnClickListener(v -> {
                haptic(v);
                tv.openChannel(ch);
            });

            // Channel logo binding with tag guard for smooth scrolling
            final String key = ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(ch.name));
            h.logoImg.setTag(key);
            Bitmap cached = logoLoader.loadCachedExact(ch.name);
            if (cached != null) {
                ChannelLogoLoader.bindLogo(h.logoBox, h.logoBg, h.logoImg, h.fallback, cached, 10, p.isLight);
            } else {
                ChannelLogoLoader.showLogoFallback(h.logoBox, h.logoBg, h.logoImg, h.fallback,
                        makeInitials(ch.name, ch.number), pickChannelColor(ch.name), 10);
                if (!key.isEmpty() && !logoLoader.isKnownMissing(ch.name)) {
                    logoLoader.loadAsync(ch.name, ch.imgUrl, (loadedKey, bmp) -> {
                        if (loadedKey.equals(h.logoImg.getTag()) && bmp != null) {
                            ChannelLogoLoader.bindLogo(h.logoBox, h.logoBg, h.logoImg, h.fallback, bmp, 10, p.isLight);
                        }
                    });
                }
            }
            return convertView;
        }
    }

    private static final class ViewHolder {
        final LinearLayout row;
        final FrameLayout logoBox;
        final GradientDrawable logoBg;
        final ImageView logoImg;
        final TextView fallback;
        final TextView nameTv;
        final TextView hdTag;
        final TextView liveTag;
        final TextView subTv;
        final TextView nextTv;
        final ImageView schedBell;
        final TextView numTv;
        final ImageView tuneBtn;

        ViewHolder(LinearLayout row, FrameLayout logoBox, GradientDrawable logoBg, ImageView logoImg, TextView fallback, TextView nameTv,
                   TextView hdTag, TextView liveTag, TextView subTv, TextView nextTv, ImageView schedBell, TextView numTv, ImageView tuneBtn) {
            this.row = row;
            this.logoBox = logoBox;
            this.logoBg = logoBg;
            this.logoImg = logoImg;
            this.fallback = fallback;
            this.nameTv = nameTv;
            this.hdTag = hdTag;
            this.liveTag = liveTag;
            this.subTv = subTv;
            this.nextTv = nextTv;
            this.schedBell = schedBell;
            this.numTv = numTv;
            this.tuneBtn = tuneBtn;
        }
    }

    private static final class ToastHelper {
        static void show(Context ctx, String msg) {
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isChannelScheduled(WebOsClient.EpgChannel ch) {
        if (ch == null || activeSchedules.isEmpty()) return false;
        if (!ch.channelId.isEmpty() && scheduledChannelIds.contains(ch.channelId)) return true;
        String norm = ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(ch.name));
        return !norm.isEmpty() && scheduledChannelNames.contains(norm);
    }

    private void updateScheduledPill() {
        if (chipScheduled == null || chipScheduledCount == null) return;
        int count = activeSchedules.size();
        if (count <= 0) {
            chipScheduled.setVisibility(View.GONE);
        } else {
            chipScheduledCount.setText(String.valueOf(count));
            chipScheduled.setContentDescription(count + " scheduled TV " + (count == 1 ? "watch" : "watches") + ". Tap to manage");
            chipScheduled.setVisibility(View.VISIBLE);
        }
    }

    private void showLiveAutoOffDialog(final WebOsClient.EpgChannel ch,
                                       final WebOsClient.EpgProgram pgm,
                                       final EpgScheduleManager.ScheduledWatch existing,
                                       final Runnable onChanged) {
        final String chId = ch != null ? ch.channelId : (existing != null ? existing.channelId : "");
        final String chNum = ch != null ? ch.number : (existing != null ? existing.channelNumber : "");
        final String chName = ch != null
                ? (ch.name.isEmpty() ? ("CH " + ch.number) : ch.name)
                : (existing != null ? (existing.channelName.isEmpty() ? ("CH " + existing.channelNumber) : existing.channelName) : "LG TV");
        final String chImgUrl = ch != null ? ch.imgUrl : "";
        final String pgmTitle = pgm != null ? pgm.title : (existing != null ? existing.programmeTitle : "");
        final long startMs = pgm != null ? pgm.startMs : (existing != null ? existing.startMs : 0L);
        final long endMs = pgm != null ? pgm.endMs : (existing != null ? existing.endMs : 0L);
        final boolean editing = existing != null;
        final String endHhMm = formatHhMm(endMs);
        final long minsLeft = Math.max(1L, Math.round((endMs - System.currentTimeMillis()) / 60_000.0));

        final Dialog dlg = new Dialog(ctx);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(14));
        sheet.setBackground(pillOutlined(p.surfTop, p.stroke, 22));

        // Header: logo + channel name + programme title + Live · Ends at <endHH:mm> (<N>m left)
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout logoBox = new FrameLayout(ctx);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(p.surfAlt);
        logoBg.setCornerRadius(dp(9));
        logoBox.setBackground(logoBg);
        logoBox.setClipToOutline(true);

        TextView fallback = new TextView(ctx);
        fallback.setTextColor(Color.WHITE);
        fallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        fallback.setTypeface(Typeface.DEFAULT_BOLD);
        fallback.setGravity(Gravity.CENTER);
        logoBox.addView(fallback, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView logoImg = new ImageView(ctx);
        logoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logoBox.addView(logoImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bindChannelLogoSmall(logoBox, logoBg, logoImg, fallback, chName, chNum, chImgUrl, 9);
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(dp(46), dp(32));
        lbLp.rightMargin = dp(10);
        hdr.addView(logoBox, lbLp);

        LinearLayout hdrInfo = new LinearLayout(ctx);
        hdrInfo.setOrientation(LinearLayout.VERTICAL);

        TextView chTv = new TextView(ctx);
        chTv.setText(chName);
        chTv.setTextColor(p.cyan);
        chTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        chTv.setTypeface(Typeface.DEFAULT_BOLD);
        chTv.setSingleLine(true);
        chTv.setEllipsize(TextUtils.TruncateAt.END);
        hdrInfo.addView(chTv);

        TextView titleTv = new TextView(ctx);
        titleTv.setText(pgmTitle.isEmpty() ? "Auto-Off Timer" : pgmTitle);
        titleTv.setTextColor(p.text);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        hdrInfo.addView(titleTv);

        TextView metaTv = new TextView(ctx);
        metaTv.setText("Live · Ends at " + endHhMm + " (" + minsLeft + "m left)");
        metaTv.setTextColor(p.green);
        metaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        metaTv.setTypeface(Typeface.DEFAULT_BOLD);
        metaTv.setFontFeatureSettings("tnum");
        hdrInfo.addView(metaTv);

        hdr.addView(hdrInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(hdr);

        View divider = new View(ctx);
        divider.setBackgroundColor(p.stroke);
        LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dvLp.topMargin = dp(12);
        dvLp.bottomMargin = dp(12);
        sheet.addView(divider, dvLp);

        // Label
        TextView segLabel = new TextView(ctx);
        segLabel.setText("When this programme ends:");
        segLabel.setTextColor(p.textDim);
        segLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        segLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slLp.bottomMargin = dp(8);
        sheet.addView(segLabel, slLp);

        // 2-way segmented selector: Screen Off | Power Off (default Power Off)
        final String[] selectedEnd = new String[]{
                (editing && existing.hasEndAction()) ? existing.endAction : EpgScheduleManager.END_POWER_OFF
        };

        LinearLayout segTrack = new LinearLayout(ctx);
        segTrack.setOrientation(LinearLayout.HORIZONTAL);
        segTrack.setBackground(pillSolid(p.surfAlt, 12));
        segTrack.setPadding(dp(3), dp(3), dp(3), dp(3));

        final TextView segScreen = makeSegOption("Screen Off");
        final TextView segPower = makeSegOption("Power Off");

        LinearLayout.LayoutParams segLp1 = new LinearLayout.LayoutParams(0, dp(34), 1f);
        LinearLayout.LayoutParams segLp2 = new LinearLayout.LayoutParams(0, dp(34), 1f);
        segLp2.leftMargin = dp(2);
        segTrack.addView(segScreen, segLp1);
        segTrack.addView(segPower, segLp2);
        sheet.addView(segTrack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable updateSegUi = () -> {
            int powerAccent = p.isLight ? 0xFFDC2626 : 0xFFF87171;
            styleSegOption(segScreen, EpgScheduleManager.END_SCREEN_OFF.equals(selectedEnd[0]), p.amber, true);
            styleSegOption(segPower, EpgScheduleManager.END_POWER_OFF.equals(selectedEnd[0]), powerAccent, true);
        };

        segScreen.setOnClickListener(v -> {
            haptic(v);
            selectedEnd[0] = EpgScheduleManager.END_SCREEN_OFF;
            updateSegUi.run();
        });
        segPower.setOnClickListener(v -> {
            haptic(v);
            selectedEnd[0] = EpgScheduleManager.END_POWER_OFF;
            updateSegUi.run();
        });
        updateSegUi.run();

        TextView footnoteTv = new TextView(ctx);
        footnoteTv.setText("Runs at " + endHhMm + " even if you switch channels, with a 15s Keep Watching alert.");
        footnoteTv.setTextColor(p.textDim);
        footnoteTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        footnoteTv.setPadding(dp(2), dp(8), dp(2), 0);
        sheet.addView(footnoteTv);

        // Footer buttons
        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(16);

        TextView leftBtn = new TextView(ctx);
        leftBtn.setText(editing ? "Remove" : "Cancel");
        int removeColor = p.isLight ? 0xFFDC2626 : 0xFFF87171;
        leftBtn.setTextColor(editing ? removeColor : p.textDim);
        leftBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        leftBtn.setTypeface(Typeface.DEFAULT_BOLD);
        leftBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
        leftBtn.setBackground(rippleSolid(p.surfAlt, 12));
        leftBtn.setOnClickListener(v -> {
            haptic(v);
            if (editing) {
                EpgScheduleManager.cancel(ctx, existing.id);
                refreshSchedules();
                if (onChanged != null) onChanged.run();
                ToastHelper.show(ctx, "Timer removed");
            }
            dlg.dismiss();
        });
        actions.addView(leftBtn);

        TextView primaryBtn = new TextView(ctx);
        primaryBtn.setText(editing ? "Update" : "Set Auto-Off");
        primaryBtn.setTextColor(Color.WHITE);
        primaryBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        primaryBtn.setTypeface(Typeface.DEFAULT_BOLD);
        primaryBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        primaryBtn.setBackground(gradRipple(p.cyan, 0xFF0369A1, 12));
        primaryBtn.setOnClickListener(v -> {
            haptic(v);
            dlg.dismiss();
            final String chosenEnd = selectedEnd[0];
            final Runnable doCommit = () -> {
                EpgScheduleManager.ScheduledWatch target;
                if (editing) {
                    target = existing.withEndAction(chosenEnd);
                } else {
                    target = new EpgScheduleManager.ScheduledWatch(
                            EpgScheduleManager.makeId(chId, chName, startMs),
                            chId, chNum, chName, pgmTitle, startMs, endMs,
                            0L, chosenEnd, endMs, true);
                }
                EpgScheduleManager.schedule(ctx, target);
                refreshSchedules();
                if (onChanged != null) onChanged.run();
                String msg = EpgScheduleManager.END_POWER_OFF.equals(chosenEnd)
                        ? ("Auto Power Off set for " + endHhMm)
                        : ("Auto Screen Off set for " + endHhMm);
                ToastHelper.show(ctx, msg);
            };
            requestSchedulePermissionsIfNeeded(doCommit);
        });
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.leftMargin = dp(8);
        actions.addView(primaryBtn, prLp);
        sheet.addView(actions, actLp);

        dlg.setContentView(sheet);
        applyDialogWindowStyle(dlg, 0.90f);
        dlg.show();
    }

    private void showScheduleWatchDialog(final WebOsClient.EpgChannel ch,
                                         final WebOsClient.EpgProgram pgm,
                                         final EpgScheduleManager.ScheduledWatch existing,
                                         final Runnable onChanged) {
        final String chId = ch != null ? ch.channelId : (existing != null ? existing.channelId : "");
        final String chNum = ch != null ? ch.number : (existing != null ? existing.channelNumber : "");
        final String chName = ch != null
                ? (ch.name.isEmpty() ? ("CH " + ch.number) : ch.name)
                : (existing != null ? (existing.channelName.isEmpty() ? ("CH " + existing.channelNumber) : existing.channelName) : "LG TV");
        final String chImgUrl = ch != null ? ch.imgUrl : "";
        final String pgmTitle = pgm != null ? pgm.title : (existing != null ? existing.programmeTitle : "");
        final long startMs = pgm != null ? pgm.startMs : (existing != null ? existing.startMs : 0L);
        final long endMs = pgm != null ? pgm.endMs : (existing != null ? existing.endMs : 0L);
        final boolean hasValidEnd = endMs > startMs && endMs > System.currentTimeMillis();
        final boolean editing = existing != null;

        final Dialog dlg = new Dialog(ctx);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(14));
        sheet.setBackground(pillOutlined(p.surfTop, p.stroke, 22));

        // Header: logo + channel name + time span + programme title
        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout logoBox = new FrameLayout(ctx);
        GradientDrawable logoBg = new GradientDrawable();
        logoBg.setColor(p.surfAlt);
        logoBg.setCornerRadius(dp(9));
        logoBox.setBackground(logoBg);
        logoBox.setClipToOutline(true);

        TextView fallback = new TextView(ctx);
        fallback.setTextColor(Color.WHITE);
        fallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        fallback.setTypeface(Typeface.DEFAULT_BOLD);
        fallback.setGravity(Gravity.CENTER);
        logoBox.addView(fallback, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ImageView logoImg = new ImageView(ctx);
        logoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logoBox.addView(logoImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bindChannelLogoSmall(logoBox, logoBg, logoImg, fallback, chName, chNum, chImgUrl, 9);
        LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(dp(46), dp(32));
        lbLp.rightMargin = dp(10);
        hdr.addView(logoBox, lbLp);

        LinearLayout hdrInfo = new LinearLayout(ctx);
        hdrInfo.setOrientation(LinearLayout.VERTICAL);

        String timeSpan = formatRangeLabel(startMs, endMs);
        TextView chTv = new TextView(ctx);
        chTv.setText(chName + (timeSpan.isEmpty() ? "" : ("  ·  " + timeSpan)));
        chTv.setTextColor(p.cyan);
        chTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        chTv.setTypeface(Typeface.DEFAULT_BOLD);
        chTv.setFontFeatureSettings("tnum");
        chTv.setSingleLine(true);
        chTv.setEllipsize(TextUtils.TruncateAt.END);
        hdrInfo.addView(chTv);

        TextView titleTv = new TextView(ctx);
        titleTv.setText(pgmTitle.isEmpty() ? "Schedule Auto-Wake" : pgmTitle);
        titleTv.setTextColor(p.text);
        titleTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        hdrInfo.addView(titleTv);

        hdr.addView(hdrInfo, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(hdr);

        View divider = new View(ctx);
        divider.setBackgroundColor(p.stroke);
        LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dvLp.topMargin = dp(12);
        dvLp.bottomMargin = dp(12);
        sheet.addView(divider, dvLp);

        // Label
        TextView segLabel = new TextView(ctx);
        segLabel.setText("After programme ends:");
        segLabel.setTextColor(p.textDim);
        segLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        segLabel.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams slLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slLp.bottomMargin = dp(8);
        sheet.addView(segLabel, slLp);

        // 3-way segmented selector: Stay On | Screen Off | Power Off
        final String[] selectedEnd = new String[]{
                (editing && hasValidEnd) ? existing.endAction : EpgScheduleManager.END_NONE
        };

        LinearLayout segTrack = new LinearLayout(ctx);
        segTrack.setOrientation(LinearLayout.HORIZONTAL);
        segTrack.setBackground(pillSolid(p.surfAlt, 12));
        segTrack.setPadding(dp(3), dp(3), dp(3), dp(3));

        final TextView segStay = makeSegOption("Stay On");
        final TextView segScreen = makeSegOption("Screen Off");
        final TextView segPower = makeSegOption("Power Off");

        LinearLayout.LayoutParams segLp1 = new LinearLayout.LayoutParams(0, dp(34), 1f);
        LinearLayout.LayoutParams segLp2 = new LinearLayout.LayoutParams(0, dp(34), 1f);
        segLp2.leftMargin = dp(2);
        LinearLayout.LayoutParams segLp3 = new LinearLayout.LayoutParams(0, dp(34), 1f);
        segLp3.leftMargin = dp(2);
        segTrack.addView(segStay, segLp1);
        segTrack.addView(segScreen, segLp2);
        segTrack.addView(segPower, segLp3);
        sheet.addView(segTrack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final TextView footnoteTv = new TextView(ctx);
        footnoteTv.setTextColor(p.textDim);
        footnoteTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        footnoteTv.setPadding(dp(2), dp(8), dp(2), 0);
        sheet.addView(footnoteTv);

        final Runnable updateSegUi = () -> {
            int powerAccent = p.isLight ? 0xFFDC2626 : 0xFFF87171;
            styleSegOption(segStay, EpgScheduleManager.END_NONE.equals(selectedEnd[0]), p.cyan, true);
            styleSegOption(segScreen, EpgScheduleManager.END_SCREEN_OFF.equals(selectedEnd[0]), p.amber, hasValidEnd);
            styleSegOption(segPower, EpgScheduleManager.END_POWER_OFF.equals(selectedEnd[0]), powerAccent, hasValidEnd);

            if (!hasValidEnd) {
                footnoteTv.setText("End time unavailable for this programme.");
                footnoteTv.setVisibility(View.VISIBLE);
            } else if (EpgScheduleManager.END_SCREEN_OFF.equals(selectedEnd[0])
                    || EpgScheduleManager.END_POWER_OFF.equals(selectedEnd[0])) {
                footnoteTv.setText("Triggers at " + formatHhMm(endMs) + " with a 15s Keep Watching grace alert.");
                footnoteTv.setVisibility(View.VISIBLE);
            } else {
                footnoteTv.setVisibility(View.GONE);
            }
        };

        segStay.setOnClickListener(v -> {
            haptic(v);
            selectedEnd[0] = EpgScheduleManager.END_NONE;
            updateSegUi.run();
        });
        segScreen.setOnClickListener(v -> {
            if (!hasValidEnd) return;
            haptic(v);
            selectedEnd[0] = EpgScheduleManager.END_SCREEN_OFF;
            updateSegUi.run();
        });
        segPower.setOnClickListener(v -> {
            if (!hasValidEnd) return;
            haptic(v);
            selectedEnd[0] = EpgScheduleManager.END_POWER_OFF;
            updateSegUi.run();
        });
        updateSegUi.run();

        if (tv.getSavedMac().isEmpty()) {
            TextView macNote = new TextView(ctx);
            macNote.setText("Connect to TV once to save MAC for Wake-on-LAN");
            macNote.setTextColor(p.amber);
            macNote.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            macNote.setPadding(dp(2), dp(8), dp(2), 0);
            sheet.addView(macNote);
        }

        // Footer buttons
        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = dp(16);

        TextView leftBtn = new TextView(ctx);
        leftBtn.setText(editing ? "Remove" : "Cancel");
        int removeColor = p.isLight ? 0xFFDC2626 : 0xFFF87171;
        leftBtn.setTextColor(editing ? removeColor : p.textDim);
        leftBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        leftBtn.setTypeface(Typeface.DEFAULT_BOLD);
        leftBtn.setPadding(dp(14), dp(10), dp(14), dp(10));
        leftBtn.setBackground(rippleSolid(p.surfAlt, 12));
        leftBtn.setOnClickListener(v -> {
            haptic(v);
            if (editing) {
                EpgScheduleManager.cancel(ctx, existing.id);
                refreshSchedules();
                if (onChanged != null) onChanged.run();
                ToastHelper.show(ctx, "Schedule removed");
            }
            dlg.dismiss();
        });
        actions.addView(leftBtn);

        TextView primaryBtn = new TextView(ctx);
        primaryBtn.setText(editing ? "Update" : "Schedule");
        primaryBtn.setTextColor(Color.WHITE);
        primaryBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        primaryBtn.setTypeface(Typeface.DEFAULT_BOLD);
        primaryBtn.setPadding(dp(18), dp(10), dp(18), dp(10));
        primaryBtn.setBackground(gradRipple(p.cyan, 0xFF0369A1, 12));
        primaryBtn.setOnClickListener(v -> {
            haptic(v);
            dlg.dismiss();
            final String chosenEnd = hasValidEnd ? selectedEnd[0] : EpgScheduleManager.END_NONE;
            final Runnable doCommit = () -> {
                EpgScheduleManager.ScheduledWatch target;
                if (editing) {
                    target = existing.withEndAction(chosenEnd);
                } else {
                    target = EpgScheduleManager.ScheduledWatch.create(
                            chId, chNum, chName, pgmTitle, startMs, endMs, chosenEnd);
                }
                commitSchedule(target, editing, onChanged);
            };
            requestSchedulePermissionsIfNeeded(doCommit);
        });
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prLp.leftMargin = dp(8);
        actions.addView(primaryBtn, prLp);
        sheet.addView(actions, actLp);

        dlg.setContentView(sheet);
        applyDialogWindowStyle(dlg, 0.90f);
        dlg.show();
    }

    private TextView makeSegOption(String label) {
        TextView tvOpt = new TextView(ctx);
        tvOpt.setText(label);
        tvOpt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        tvOpt.setTypeface(Typeface.DEFAULT_BOLD);
        tvOpt.setGravity(Gravity.CENTER);
        tvOpt.setSingleLine(true);
        return tvOpt;
    }

    private void styleSegOption(TextView tvOpt, boolean active, int accentColor, boolean enabled) {
        tvOpt.setEnabled(enabled);
        tvOpt.setAlpha(enabled ? 1f : 0.4f);
        if (active && enabled) {
            tvOpt.setTextColor(accentColor);
            tvOpt.setBackground(pillOutlined(p.modeActTop, accentColor, 9));
        } else {
            tvOpt.setTextColor(p.textDim);
            tvOpt.setBackground(rippleSolid(Color.TRANSPARENT, 9));
        }
    }

    private void requestSchedulePermissionsIfNeeded(Runnable onProceed) {
        if (Build.VERSION.SDK_INT >= 33 && onRequestNotificationPermission != null) {
            if (ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                onRequestNotificationPermission.run();
            }
        }
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (Build.VERSION.SDK_INT >= 31
                && !EpgScheduleManager.canScheduleExactAlarms(ctx)
                && !prefs.getBoolean(PREF_EXACT_ALARM_PROMPTED, false)) {
            prefs.edit().putBoolean(PREF_EXACT_ALARM_PROMPTED, true).apply();
            showExactAlarmPromptDialog(onProceed);
            return;
        }
        onProceed.run();
    }

    private void commitSchedule(EpgScheduleManager.ScheduledWatch watch, boolean isUpdate, Runnable onChanged) {
        EpgScheduleManager.schedule(ctx, watch);
        refreshSchedules();
        if (onChanged != null) onChanged.run();
        String chLabel = watch.channelName.isEmpty() ? ("CH " + watch.channelNumber) : watch.channelName;
        String timeStr = watch.startExecuted ? formatHhMm(watch.endTriggerAtMs) : formatHhMm(watch.startMs);
        String msg;
        if (isUpdate) {
            if (watch.hasEndAction()) {
                msg = EpgScheduleManager.END_POWER_OFF.equals(watch.endAction)
                        ? ("Updated: " + chLabel + " · Power Off at " + formatHhMm(watch.endMs))
                        : ("Updated: " + chLabel + " · Screen Off at " + formatHhMm(watch.endMs));
            } else {
                msg = "Updated: " + chLabel + " · Stay On";
            }
        } else if (watch.hasEndAction()) {
            msg = EpgScheduleManager.END_POWER_OFF.equals(watch.endAction)
                    ? ("Scheduled: " + chLabel + " at " + timeStr + " · Off " + formatHhMm(watch.endMs))
                    : ("Scheduled: " + chLabel + " at " + timeStr + " · Dim " + formatHhMm(watch.endMs));
        } else {
            msg = "Scheduled: " + chLabel + " at " + timeStr;
        }
        ToastHelper.show(ctx, msg);
    }

    private void showExactAlarmPromptDialog(Runnable onScheduleAnyway) {
        final Dialog dlg = new Dialog(ctx);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(20), dp(18), dp(20), dp(16));
        sheet.setBackground(pillOutlined(p.surfTop, p.stroke, 22));

        TextView title = new TextView(ctx);
        title.setText("Allow Exact Alarms");
        title.setTextColor(p.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        sheet.addView(title);

        TextView body = new TextView(ctx);
        body.setText("Allow exact alarms so LG Magic can wake your TV right on time.");
        body.setTextColor(p.textDim);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        body.setPadding(0, dp(8), 0, dp(16));
        sheet.addView(body);

        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        TextView anywayBtn = new TextView(ctx);
        anywayBtn.setText("Schedule anyway");
        anywayBtn.setTextColor(p.textDim);
        anywayBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        anywayBtn.setTypeface(Typeface.DEFAULT_BOLD);
        anywayBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
        anywayBtn.setBackground(rippleSolid(p.surfAlt, 12));
        anywayBtn.setOnClickListener(v -> {
            haptic(v);
            dlg.dismiss();
            if (onScheduleAnyway != null) onScheduleAnyway.run();
        });
        actions.addView(anywayBtn);

        TextView openBtn = new TextView(ctx);
        openBtn.setText("Open Settings");
        openBtn.setTextColor(Color.WHITE);
        openBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        openBtn.setTypeface(Typeface.DEFAULT_BOLD);
        openBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        openBtn.setBackground(gradRipple(p.cyan, 0xFF0369A1, 12));
        openBtn.setOnClickListener(v -> {
            haptic(v);
            dlg.dismiss();
            if (Build.VERSION.SDK_INT >= 31) {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:" + ctx.getPackageName()));
                    ctx.startActivity(i);
                } catch (Exception ignored) {
                    if (onScheduleAnyway != null) onScheduleAnyway.run();
                }
            }
        });
        LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        oLp.leftMargin = dp(8);
        actions.addView(openBtn, oLp);
        sheet.addView(actions);

        dlg.setContentView(sheet);
        applyDialogWindowStyle(dlg, 0.90f);
        dlg.show();
    }

    private void showScheduledWatchesDialog() {
        refreshSchedules();
        if (activeSchedules.isEmpty()) return;

        final Dialog dlg = new Dialog(ctx);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(ctx);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(18), dp(16), dp(18), dp(14));
        sheet.setBackground(pillOutlined(p.surfTop, p.stroke, 22));

        LinearLayout hdr = new LinearLayout(ctx);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(ctx);
        title.setText("Scheduled Watches");
        title.setTextColor(p.text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16.5f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        hdr.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final TextView clearAllBtn = new TextView(ctx);
        clearAllBtn.setText("Clear all");
        clearAllBtn.setTextColor(p.cyan);
        clearAllBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        clearAllBtn.setTypeface(Typeface.DEFAULT_BOLD);
        clearAllBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        clearAllBtn.setBackground(rippleSolid(p.surfAlt, 10));
        hdr.addView(clearAllBtn);

        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hLp.bottomMargin = dp(12);
        sheet.addView(hdr, hLp);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        final LinearLayout listBox = new LinearLayout(ctx);
        listBox.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listBox);

        int maxListH = Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.48f);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            listBox.removeAllViews();
            List<EpgScheduleManager.ScheduledWatch> items = new ArrayList<>(activeSchedules);
            if (items.isEmpty()) {
                dlg.dismiss();
                return;
            }
            clearAllBtn.setVisibility(items.size() > 1 ? View.VISIBLE : View.GONE);
            for (final EpgScheduleManager.ScheduledWatch w : items) {
                LinearLayout row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(10), dp(9), dp(8), dp(9));
                row.setBackground(rippleOutlined(p.surfBot, w.startExecuted ? p.amber : p.stroke, 14));
                final Runnable refreshDlg = renderRef[0];
                row.setOnClickListener(v -> {
                    haptic(v);
                    if (w.startExecuted && w.hasEndAction()) {
                        showLiveAutoOffDialog(null, null, w, refreshDlg);
                    } else {
                        showScheduleWatchDialog(null, null, w, refreshDlg);
                    }
                });

                FrameLayout logoBox = new FrameLayout(ctx);
                GradientDrawable logoBg = new GradientDrawable();
                logoBg.setColor(p.surfAlt);
                logoBg.setCornerRadius(dp(9));
                logoBox.setBackground(logoBg);
                logoBox.setClipToOutline(true);

                TextView fallback = new TextView(ctx);
                fallback.setTextColor(Color.WHITE);
                fallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                fallback.setTypeface(Typeface.DEFAULT_BOLD);
                fallback.setGravity(Gravity.CENTER);
                logoBox.addView(fallback, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                ImageView logoImg = new ImageView(ctx);
                logoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
                logoBox.addView(logoImg, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                bindChannelLogoSmall(logoBox, logoBg, logoImg, fallback, w.channelName, w.channelNumber, "", 9);
                LinearLayout.LayoutParams lbLp = new LinearLayout.LayoutParams(dp(44), dp(30));
                lbLp.rightMargin = dp(10);
                row.addView(logoBox, lbLp);

                LinearLayout info = new LinearLayout(ctx);
                info.setOrientation(LinearLayout.VERTICAL);

                LinearLayout metaRow = new LinearLayout(ctx);
                metaRow.setOrientation(LinearLayout.HORIZONTAL);
                metaRow.setGravity(Gravity.CENTER_VERTICAL);

                TextView chTv = new TextView(ctx);
                String timeLabel = formatScheduleRangeLabel(w.startMs, w.endMs);
                chTv.setText((w.channelName.isEmpty() ? ("CH " + w.channelNumber) : w.channelName) + "  ·  " + timeLabel);
                chTv.setTextColor(p.cyan);
                chTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                chTv.setTypeface(Typeface.DEFAULT_BOLD);
                chTv.setFontFeatureSettings("tnum");
                chTv.setSingleLine(true);
                chTv.setEllipsize(TextUtils.TruncateAt.END);
                metaRow.addView(chTv, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                info.addView(metaRow);

                TextView pgmTv = new TextView(ctx);
                pgmTv.setText(w.programmeTitle.isEmpty() ? "Auto-wake & tune" : w.programmeTitle);
                pgmTv.setTextColor(p.text);
                pgmTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                pgmTv.setTypeface(Typeface.DEFAULT_BOLD);
                pgmTv.setSingleLine(true);
                pgmTv.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(pgmTv);

                if (w.hasEndAction()) {
                    boolean powerOff = EpgScheduleManager.END_POWER_OFF.equals(w.endAction);
                    int badgeColor = powerOff ? (p.isLight ? 0xFFDC2626 : 0xFFF87171) : p.amber;
                    TextView endBadge = new TextView(ctx);
                    if (w.startExecuted) {
                        endBadge.setText((powerOff ? "Auto Power Off at " : "Auto Screen Off at ")
                                + formatHhMm(w.endTriggerAtMs));
                    } else {
                        endBadge.setText(powerOff ? "Power Off" : "Screen Off");
                    }
                    endBadge.setTextColor(badgeColor);
                    endBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                    endBadge.setTypeface(Typeface.DEFAULT_BOLD);
                    endBadge.setFontFeatureSettings("tnum");
                    endBadge.setPadding(dp(6), dp(2), dp(6), dp(2));
                    endBadge.setBackground(pillOutlined(p.surfAlt, (badgeColor & 0x00FFFFFF) | 0x66000000, 6));
                    LinearLayout.LayoutParams ebLp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    ebLp.topMargin = dp(4);
                    info.addView(endBadge, ebLp);
                }

                row.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView removeBtn = new TextView(ctx);
                removeBtn.setText("✕");
                removeBtn.setTextColor(p.textDim);
                removeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                removeBtn.setTypeface(Typeface.DEFAULT_BOLD);
                removeBtn.setGravity(Gravity.CENTER);
                removeBtn.setBackground(rippleSolid(p.surfAlt, 14));
                removeBtn.setContentDescription("Cancel " + w.programmeTitle);
                removeBtn.setOnClickListener(v -> {
                    haptic(v);
                    EpgScheduleManager.cancel(ctx, w.id);
                    refreshSchedules();
                    ToastHelper.show(ctx, "Schedule removed");
                    renderRef[0].run();
                });
                LinearLayout.LayoutParams rmLp = new LinearLayout.LayoutParams(dp(30), dp(30));
                rmLp.leftMargin = dp(8);
                row.addView(removeBtn, rmLp);

                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.bottomMargin = dp(7);
                listBox.addView(row, rLp);
            }
            scroll.post(() -> {
                ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                int target = items.size() > 5 ? maxListH : ViewGroup.LayoutParams.WRAP_CONTENT;
                if (lp.height != target) {
                    lp.height = target;
                    scroll.setLayoutParams(lp);
                }
            });
        };

        clearAllBtn.setOnClickListener(v -> {
            haptic(v);
            EpgScheduleManager.clearAll(ctx);
            refreshSchedules();
            ToastHelper.show(ctx, "All schedules cleared");
            dlg.dismiss();
        });

        renderRef[0].run();

        LinearLayout footer = new LinearLayout(ctx);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.END);
        footer.setPadding(0, dp(6), 0, 0);

        TextView doneBtn = new TextView(ctx);
        doneBtn.setText("Done");
        doneBtn.setTextColor(p.text);
        doneBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        doneBtn.setTypeface(Typeface.DEFAULT_BOLD);
        doneBtn.setPadding(dp(16), dp(9), dp(16), dp(9));
        doneBtn.setBackground(rippleSolid(p.surfAlt, 12));
        doneBtn.setOnClickListener(v -> {
            haptic(v);
            dlg.dismiss();
        });
        footer.addView(doneBtn);
        sheet.addView(footer);

        dlg.setContentView(sheet);
        applyDialogWindowStyle(dlg, 0.92f);
        dlg.show();
    }

    private void applyDialogWindowStyle(Dialog dlg, float widthFraction) {
        Window w = dlg.getWindow();
        if (w == null) return;
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.setLayout((int) (ctx.getResources().getDisplayMetrics().widthPixels * widthFraction),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        if (Build.VERSION.SDK_INT >= 31) {
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            w.getAttributes().setBlurBehindRadius(dp(18));
        }
    }

    private void bindChannelLogoSmall(FrameLayout logoBox, GradientDrawable logoBg,
                                      ImageView logoImg, TextView fallback,
                                      String chName, String chNum, String imgUrl, int radiusDp) {
        final String key = ChannelLogoLoader.normalize(ChannelLogoLoader.stripSuffix(chName));
        logoImg.setTag(key);
        Bitmap cached = logoLoader.loadCachedExact(chName);
        if (cached != null) {
            ChannelLogoLoader.bindLogo(logoBox, logoBg, logoImg, fallback, cached, radiusDp, p.isLight);
        } else {
            ChannelLogoLoader.showLogoFallback(logoBox, logoBg, logoImg, fallback,
                    makeInitials(chName, chNum), pickChannelColor(chName), radiusDp);
            if (!key.isEmpty() && !logoLoader.isKnownMissing(chName)) {
                logoLoader.loadAsync(chName, imgUrl, (loadedKey, bmp) -> {
                    if (loadedKey.equals(logoImg.getTag()) && bmp != null) {
                        ChannelLogoLoader.bindLogo(logoBox, logoBg, logoImg, fallback, bmp, radiusDp, p.isLight);
                    }
                });
            }
        }
    }

    private static String formatRangeLabel(long startMs, long endMs) {
        if (startMs <= 0L) return "";
        String start = formatHhMm(startMs);
        if (endMs > startMs) return start + "–" + formatHhMm(endMs);
        return start;
    }

    private static String formatScheduleRangeLabel(long startMs, long endMs) {
        String start = formatScheduleTimeLabel(startMs);
        if (endMs > startMs) return start + "–" + formatHhMm(endMs);
        return start;
    }

    private static String formatHhMm(long ms) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(ms);
        return String.format(Locale.US, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private static String formatScheduleTimeLabel(long startMs) {
        Calendar now = Calendar.getInstance();
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(startMs);
        String hm = String.format(Locale.US, "%02d:%02d",
                target.get(Calendar.HOUR_OF_DAY), target.get(Calendar.MINUTE));
        if (now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
                && now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)) {
            return hm;
        }
        Calendar tomorrow = (Calendar) now.clone();
        tomorrow.add(Calendar.DAY_OF_YEAR, 1);
        if (tomorrow.get(Calendar.YEAR) == target.get(Calendar.YEAR)
                && tomorrow.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)) {
            return "Tomorrow " + hm;
        }
        return (target.get(Calendar.MONTH) + 1) + "/" + target.get(Calendar.DAY_OF_MONTH) + " " + hm;
    }

    private Drawable makeBellIcon(final int color, final boolean filled) {
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            private final RectF oval = new RectF();
            {
                paint.setColor(color);
                paint.setStyle(filled ? Paint.Style.FILL : Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override
            public void draw(Canvas c) {
                android.graphics.Rect b = getBounds();
                float s = Math.min(b.width(), b.height());
                if (s <= 0f) return;
                float ox = b.left + (b.width() - s) * 0.5f;
                float oy = b.top + (b.height() - s) * 0.5f;
                float u = s / 24f;
                if (!filled) paint.setStrokeWidth(Math.max(1.2f, 1.9f * u));

                path.reset();
                path.moveTo(ox + 18f * u, oy + 14.5f * u);
                path.cubicTo(ox + 18f * u, oy + 10.5f * u, ox + 17.5f * u, oy + 5.8f * u, ox + 12f * u, oy + 5.2f * u);
                path.cubicTo(ox + 6.5f * u, oy + 5.8f * u, ox + 6f * u, oy + 10.5f * u, ox + 6f * u, oy + 14.5f * u);
                path.lineTo(ox + 3.8f * u, oy + 17.2f * u);
                path.lineTo(ox + 20.2f * u, oy + 17.2f * u);
                path.close();
                c.drawPath(path, paint);

                // Top finial
                if (filled) {
                    c.drawCircle(ox + 12f * u, oy + 3.6f * u, 1.35f * u, paint);
                } else {
                    c.drawCircle(ox + 12f * u, oy + 3.6f * u, 1.15f * u, paint);
                }

                // Bottom clapper
                oval.set(ox + 9.6f * u, oy + 18.2f * u, ox + 14.4f * u, oy + 21.8f * u);
                if (filled) {
                    c.drawArc(oval, 0f, 180f, true, paint);
                } else {
                    c.drawArc(oval, 10f, 160f, false, paint);
                }
            }

            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private RippleDrawable rippleOutlined(int fill, int strokeColor, int radiusDp) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(fill);
        content.setCornerRadius(dp(radiusDp));
        content.setStroke(dp(1), strokeColor);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(p.rippleColor), content, mask);
    }

    private Drawable makeActionIcon(final int color) {
        return new Drawable() {
            private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            {
                fill.setColor(color);
                fill.setStyle(Paint.Style.FILL);
            }

            @Override
            public void draw(Canvas c) {
                android.graphics.Rect b = getBounds();
                float s = Math.min(b.width(), b.height());
                if (s <= 0) return;
                float cx = b.exactCenterX(), cy = b.exactCenterY();
                float r = s * 0.38f;
                android.graphics.Path tri = new android.graphics.Path();
                tri.moveTo(cx - r * 0.55f, cy - r * 0.92f);
                tri.lineTo(cx + r * 0.95f, cy);
                tri.lineTo(cx - r * 0.55f, cy + r * 0.92f);
                tri.close();
                c.drawPath(tri, fill);
            }

            @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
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

    private GradientDrawable cardBg(int radiusDp) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{p.surfTop, p.surfBot});
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(1), p.stroke);
        return d;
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

    private RippleDrawable rippleSolid(int fill, int radiusDp) {
        GradientDrawable content = new GradientDrawable();
        content.setColor(fill);
        content.setCornerRadius(dp(radiusDp));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(p.rippleColor), content, mask);
    }

    private RippleDrawable gradRipple(int topColor, int botColor, int radiusDp) {
        GradientDrawable content = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topColor, botColor});
        content.setCornerRadius(dp(radiusDp));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), content, mask);
    }

    private RippleDrawable gradRippleOutlined(int topColor, int botColor, int strokeColor, int radiusDp) {
        GradientDrawable content = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{topColor, botColor});
        content.setCornerRadius(dp(radiusDp));
        content.setStroke(dp(1), strokeColor);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(p.rippleColor), content, mask);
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

    private int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }
}
