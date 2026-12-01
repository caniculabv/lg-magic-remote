package dev.neon.lgremote;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Handler;
import android.os.Looper;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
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

    private final LinearLayout root;
    private EditText searchEdit;
    private TextView clearSearchBtn;
    private TextView syncBtn;
    private TextView nowBtn;
    private TextView chipAll;
    private TextView chipHd;
    private TextView countLabel;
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
    private final Set<String> prefetchedIds = new HashSet<>();

    private boolean filterHdOnly = false;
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
            adapter.notifyDataSetChanged();
            if (selectedChannel != null && detailCard.getVisibility() == View.VISIBLE) {
                renderProgramSchedule(selectedChannel, getProgramsForChannel(selectedChannel));
            }
            startTicker();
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
        clearSearchBtn.setOnClickListener(v -> searchEdit.setText(""));
        attachPressHaptic(clearSearchBtn);
        searchBar.addView(clearSearchBtn);

        nowBtn = makeSmallPill("NOW", p.text, p.surfAlt, v -> jumpToActiveChannel());
        LinearLayout.LayoutParams nowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30));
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
        LinearLayout.LayoutParams syncLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(30));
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
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(28)));

        chipHd = makeSmallPill("HD", p.textDim, p.surfAlt, v -> {
            filterHdOnly = !filterHdOnly;
            styleFilterChips();
            applyFilters();
        });
        LinearLayout.LayoutParams hdLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(28));
        hdLp.leftMargin = dp(6);
        filterRow.addView(chipHd, hdLp);

        View spacer = new View(ctx);
        filterRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        countLabel = new TextView(ctx);
        countLabel.setTextColor(p.textDim);
        countLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        countLabel.setTypeface(Typeface.DEFAULT_BOLD);
        filterRow.addView(countLabel);

        TextView remoteBackBtn = makeSmallPill("REMOTE", p.text, p.surfAlt, v -> {
            if (onBackToRemote != null) onBackToRemote.run();
        });
        LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(28));
        rbLp.leftMargin = dp(8);
        filterRow.addView(remoteBackBtn, rbLp);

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
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(30), dp(30));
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
        prefetchHandler.removeCallbacksAndMessages(null);
        prefetchHandler.postDelayed(() -> {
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
                prefetchHandler.postDelayed(() -> {
                    if (tv.getState() == WebOsClient.State.CONNECTED && root.getVisibility() == View.VISIBLE) {
                        tv.loadChannelPrograms(ch.channelId);
                    }
                }, d);
            }
        }, delayMs);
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
        detailWatchBtn.setText(tv.getState() == WebOsClient.State.CONNECTED ? "WATCH" : "WAKE & WATCH");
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

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(pillOutlined(pgm.isLive ? p.modeActTop : p.surfBot,
                    pgm.isLive ? p.green : p.stroke, 12));
            row.setPadding(dp(10), dp(7), dp(10), dp(7));

            LinearLayout top = new LinearLayout(ctx);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            if (pgm.isLive) {
                TextView livePill = new TextView(ctx);
                livePill.setText("NOW");
                livePill.setTextColor(Color.WHITE);
                livePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                livePill.setTypeface(Typeface.DEFAULT_BOLD);
                livePill.setPadding(dp(6), dp(2), dp(6), dp(2));
                livePill.setBackground(pillSolid(p.green, 6));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.rightMargin = dp(6);
                top.addView(livePill, lp);
            }

            if (!pgm.startTime.isEmpty()) {
                TextView timeTv = new TextView(ctx);
                timeTv.setText(pgm.endTime.isEmpty() ? pgm.startTime : (pgm.startTime + "–" + pgm.endTime));
                timeTv.setTextColor(pgm.isLive ? p.green : p.cyan);
                timeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                timeTv.setTypeface(Typeface.DEFAULT_BOLD);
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

    private void applyFilters() {
        filteredChannels.clear();
        String q = searchQuery.toLowerCase(Locale.ROOT);
        for (WebOsClient.EpgChannel ch : allChannels) {
            if (filterHdOnly && !ch.isHd) continue;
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
            if (hasAny) {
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
        String updated = xmltvLoader != null ? xmltvLoader.getUpdatedLabel() : "";
        countLabel.setText(updated.isEmpty()
                ? (filteredChannels.size() + " CH")
                : (filteredChannels.size() + " CH • " + updated));
    }

    private void updateSyncState() {
        boolean xmlLoading = xmltvLoader != null && xmltvLoader.isLoading();
        if (xmlLoading) {
            syncBtn.setText("...");
            syncBtn.setTextColor(p.amber);
        } else {
            syncBtn.setText("SYNC");
            syncBtn.setTextColor(p.cyan);
        }
        if (allChannels.isEmpty() && emptyActionBtn != null) {
            WebOsClient.State s = tv.getState();
            emptyActionBtn.setText(s == WebOsClient.State.CONNECTED ? "Sync TV Channels" : "Sync 12h TV Guide");
        }
    }

    private void styleFilterChips() {
        chipAll.setTextColor(!filterHdOnly ? p.text : p.textDim);
        chipAll.setBackground(!filterHdOnly ? pillOutlined(p.modeActTop, p.modeActStroke, 14) : pillSolid(p.surfAlt, 14));
        chipHd.setTextColor(filterHdOnly ? p.cyan : p.textDim);
        chipHd.setBackground(filterHdOnly ? pillOutlined(p.modeActTop, p.cyan, 14) : pillSolid(p.surfAlt, 14));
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
                logoBox.addView(fallback, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

                ImageView logoImg = new ImageView(ctx);
                logoImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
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
                liveTag.setTextColor(Color.WHITE);
                liveTag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                liveTag.setTypeface(Typeface.DEFAULT_BOLD);
                liveTag.setPadding(dp(6), dp(1), dp(6), dp(1));
                liveTag.setBackground(pillSolid(p.green, 5));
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

                TextView numTv = new TextView(ctx);
                numTv.setTextColor(p.cyan);
                numTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                numTv.setTypeface(Typeface.DEFAULT_BOLD);
                numTv.setPadding(dp(8), dp(4), dp(8), dp(4));
                numTv.setBackground(pillSolid(p.surfAlt, 9));
                LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                numLp.leftMargin = dp(8);
                row.addView(numTv, numLp);

                TextView tuneBtn = new TextView(ctx);
                tuneBtn.setText("▶");
                tuneBtn.setTextColor(Color.WHITE);
                tuneBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                tuneBtn.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(dp(32), dp(32));
                tLp.leftMargin = dp(7);
                row.addView(tuneBtn, tLp);

                wrap.addView(row);
                h = new ViewHolder(row, logoBox, logoBg, logoImg, fallback, nameTv, hdTag, liveTag, subTv, nextTv, numTv, tuneBtn);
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

            h.numTv.setOnClickListener(v -> {
                haptic(v);
                tv.openChannel(ch);
            });

            int btnTop = isLiveCh ? (p.isLight ? 0x2016A34A : 0x2422C55E) : (p.isLight ? 0x140284C7 : 0x1A38BDF8);
            int btnBot = isLiveCh ? (p.isLight ? 0x1016A34A : 0x1422C55E) : (p.isLight ? 0x0A0284C7 : 0x0E38BDF8);
            int btnStroke = isLiveCh ? (p.isLight ? 0x7016A34A : 0x8022C55E) : (p.isLight ? 0x450284C7 : 0x4D38BDF8);
            h.tuneBtn.setTextColor(isLiveCh ? p.green : p.cyan);
            h.tuneBtn.setBackground(gradRippleOutlined(btnTop, btnBot, btnStroke, 16));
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
        final TextView numTv;
        final TextView tuneBtn;

        ViewHolder(LinearLayout row, FrameLayout logoBox, GradientDrawable logoBg, ImageView logoImg, TextView fallback, TextView nameTv,
                   TextView hdTag, TextView liveTag, TextView subTv, TextView nextTv, TextView numTv, TextView tuneBtn) {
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
            this.numTv = numTv;
            this.tuneBtn = tuneBtn;
        }
    }

    private static final class ToastHelper {
        static void show(Context ctx, String msg) {
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show();
        }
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
