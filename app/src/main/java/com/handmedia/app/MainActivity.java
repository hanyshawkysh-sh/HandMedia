package com.handmedia.app;

import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "handmedia_v4_prefs";
    private static final String KEY_ENGINE = "search_engine";
    private static final String KEY_QUALITY = "default_quality";
    private static final String KEY_HOME_URL = "home_url";
    private static final String KEY_HISTORY = "search_history";

    private static final int COLOR_BG_NAVY = Color.parseColor("#0B1528");
    private static final int COLOR_CARD_NAVY = Color.parseColor("#13233F");
    private static final int COLOR_BAR_NAVY = Color.parseColor("#0F1D36");
    private static final int COLOR_ACCENT = Color.parseColor("#1E5AA8");
    private static final int COLOR_TEXT = Color.parseColor("#E6EEF8");
    private static final int COLOR_MUTED = Color.parseColor("#9DB0C9");

    private FrameLayout rootOverlay;
    private LinearLayout mainColumn;
    private LinearLayout topBrandBar;
    private LinearLayout searchContainer;
    private EditText searchInput;
    private Button clearSearchBtn;
    private Button searchBtn;
    private LinearLayout suggestionsBox;

    private LinearLayout homeCenterContainer;
    private LinearLayout workspaceContainer;
    private LinearLayout videoStageCard;
    private TextView videoStageTitle;
    private Button stageDownloadBtn;
    private Button inlineAfterPlayDownloadBtn;
    private boolean isPlayingMedia = false;

    private TextView statusText;
    private ProgressBar pageProgress;
    private WebView browserView;
    private FloatingActionButton playerDownloadBtn;

    private LinearLayout floatingPipWindow;
    private TextView pipTitleView;
    private boolean isPipActive = false;
    private float pipTouchOffsetX;
    private float pipTouchOffsetY;

    private String currentPageUrl = "";
    private String currentPageTitle = "HandMedia V4";
    private boolean searchDockedTop = false;
    private final Set<String> detectedMediaUrls = new LinkedHashSet<>();
    private final List<String> searchHistory = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        loadHistory();

        searchInput = findViewById(R.id.searchInput);
        searchBtn = findViewById(R.id.searchBtn);
        statusText = findViewById(R.id.statusText);
        playerDownloadBtn = findViewById(R.id.playerDownloadBtn);

        // إخفاء أي حاوية فيديو سوداء قديمة بالكامل
        View playerPlaceholder = findViewById(R.id.playerPlaceholder);
        VideoView videoPlayer = findViewById(R.id.videoPlayer);
        if (playerPlaceholder != null) {
            playerPlaceholder.setVisibility(View.GONE);
            if (playerPlaceholder.getParent() instanceof ViewGroup) {
                ((ViewGroup) playerPlaceholder.getParent()).setVisibility(View.GONE);
            }
        }
        if (videoPlayer != null) {
            videoPlayer.setVisibility(View.GONE);
            if (videoPlayer.getParent() instanceof ViewGroup) {
                ((ViewGroup) videoPlayer.getParent()).setVisibility(View.GONE);
            }
        }

        View resultsAnchor = findViewById(R.id.resultsRecycler);
        LinearLayout originalLinear = (resultsAnchor != null && resultsAnchor.getParent() instanceof LinearLayout)
                ? (LinearLayout) resultsAnchor.getParent()
                : new LinearLayout(this);

        View searchBarRow = (searchInput != null && searchInput.getParent() instanceof ViewGroup)
                ? (ViewGroup) searchInput.getParent()
                : null;
        if (searchBarRow != null && searchBarRow.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchBarRow.getParent()).removeView(searchBarRow);
        }
        if (statusText != null && statusText.getParent() instanceof ViewGroup) {
            ((ViewGroup) statusText.getParent()).removeView(statusText);
        }
        if (playerDownloadBtn != null && playerDownloadBtn.getParent() instanceof ViewGroup) {
            ((ViewGroup) playerDownloadBtn.getParent()).removeView(playerDownloadBtn);
        }

        originalLinear.removeAllViews();
        originalLinear.setOrientation(LinearLayout.VERTICAL);
        originalLinear.setBackgroundColor(COLOR_BG_NAVY);

        rootOverlay = new FrameLayout(this);
        rootOverlay.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        rootOverlay.setBackgroundColor(COLOR_BG_NAVY);

        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);
        mainColumn.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        buildTopBrandBar();
        buildSearchContainer(searchBarRow);
        buildHomeAndWorkspace();
        setupBrowser();
        buildFloatingPipWindow();

        mainColumn.addView(topBrandBar);
        mainColumn.addView(homeCenterContainer);
        mainColumn.addView(workspaceContainer);

        rootOverlay.addView(mainColumn);
        rootOverlay.addView(floatingPipWindow);

        if (playerDownloadBtn != null) {
            FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            fabLp.gravity = Gravity.BOTTOM | Gravity.START;
            fabLp.setMargins(36, 36, 36, 180);
            playerDownloadBtn.setLayoutParams(fabLp);
            playerDownloadBtn.setVisibility(View.GONE);
            playerDownloadBtn.setOnClickListener(v -> showDownloadSheet(currentPageUrl, currentPageTitle));
            rootOverlay.addView(playerDownloadBtn);
        }

        originalLinear.addView(rootOverlay);

        bindSearchEvents();
        renderSuggestions("");
        handleIncomingShare(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingShare(intent);
    }

    private void buildTopBrandBar() {
        topBrandBar = new LinearLayout(this);
        topBrandBar.setOrientation(LinearLayout.HORIZONTAL);
        topBrandBar.setGravity(Gravity.CENTER_VERTICAL);
        topBrandBar.setBackgroundColor(COLOR_BAR_NAVY);
        topBrandBar.setPadding(20, 18, 20, 18);

        Button backBtn = new Button(this);
        backBtn.setText("← رجوع");
        backBtn.setAllCaps(false);
        backBtn.setTextColor(COLOR_TEXT);
        backBtn.setBackground(makePillDrawable(COLOR_CARD_NAVY, 24));
        backBtn.setPadding(24, 8, 24, 8);
        backBtn.setOnClickListener(v -> handleTopBackAction());
        topBrandBar.addView(backBtn);

        TextView appTitle = new TextView(this);
        appTitle.setText("HandMedia V4");
        appTitle.setTextColor(COLOR_TEXT);
        appTitle.setTextSize(18f);
        appTitle.setTypeface(null, Typeface.BOLD);
        appTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        appTitle.setLayoutParams(titleLp);
        topBrandBar.addView(appTitle);

        Button settingsBtn = new Button(this);
        settingsBtn.setText("الإعدادات");
        settingsBtn.setAllCaps(false);
        settingsBtn.setTextColor(COLOR_TEXT);
        settingsBtn.setBackground(makePillDrawable(COLOR_CARD_NAVY, 24));
        settingsBtn.setPadding(24, 8, 24, 8);
        settingsBtn.setOnClickListener(v -> showSettingsSheet());
        topBrandBar.addView(settingsBtn);
    }

    private void buildSearchContainer(View originalSearchBar) {
        searchContainer = new LinearLayout(this);
        searchContainer.setOrientation(LinearLayout.VERTICAL);
        searchContainer.setBackgroundColor(COLOR_CARD_NAVY);
        searchContainer.setPadding(20, 16, 20, 16);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        if (searchInput != null) {
            if (searchInput.getParent() instanceof ViewGroup) {
                ((ViewGroup) searchInput.getParent()).removeView(searchInput);
            }
            searchInput.setHint("ابحث عن أغنية أو الصق رابط...");
            searchInput.setTextColor(COLOR_TEXT);
            searchInput.setHintTextColor(COLOR_MUTED);
            searchInput.setBackgroundColor(Color.TRANSPARENT);
            LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            searchInput.setLayoutParams(inputLp);
            row.addView(searchInput);
        }

        clearSearchBtn = new Button(this);
        clearSearchBtn.setText("×");
        clearSearchBtn.setTextSize(18f);
        clearSearchBtn.setTextColor(COLOR_TEXT);
        clearSearchBtn.setBackgroundColor(Color.TRANSPARENT);
        clearSearchBtn.setMinimumWidth(0);
        clearSearchBtn.setMinWidth(0);
        clearSearchBtn.setPadding(16, 4, 16, 4);
        clearSearchBtn.setVisibility(View.GONE);
        clearSearchBtn.setOnClickListener(v -> {
            if (searchInput != null) {
                searchInput.setText("");
            }
            renderSuggestions("");
        });
        row.addView(clearSearchBtn);

        if (searchBtn != null) {
            if (searchBtn.getParent() instanceof ViewGroup) {
                ((ViewGroup) searchBtn.getParent()).removeView(searchBtn);
            }
            searchBtn.setTextColor(COLOR_TEXT);
            searchBtn.setBackground(makePillDrawable(COLOR_ACCENT, 28));
            searchBtn.setPadding(28, 10, 28, 10);
            row.addView(searchBtn);
        }

        searchContainer.addView(row);

        suggestionsBox = new LinearLayout(this);
        suggestionsBox.setOrientation(LinearLayout.VERTICAL);
        suggestionsBox.setPadding(0, 12, 0, 0);
        searchContainer.addView(suggestionsBox);
    }

    private void buildHomeAndWorkspace() {
        homeCenterContainer = new LinearLayout(this);
        homeCenterContainer.setOrientation(LinearLayout.VERTICAL);
        homeCenterContainer.setGravity(Gravity.CENTER);
        homeCenterContainer.setPadding(28, 32, 28, 32);
        homeCenterContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        TextView hint = new TextView(this);
        hint.setText("ابحث في المنصات أو الصق رابطاً");
        hint.setTextColor(COLOR_MUTED);
        hint.setTextSize(15f);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, 20);
        homeCenterContainer.addView(hint);

        homeCenterContainer.addView(searchContainer);

        HorizontalScrollView chips = buildPlatformsBar();
        chips.setPadding(0, 20, 0, 0);
        homeCenterContainer.addView(chips);

        workspaceContainer = new LinearLayout(this);
        workspaceContainer.setOrientation(LinearLayout.VERTICAL);
        workspaceContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        workspaceContainer.setVisibility(View.GONE);

        buildVideoStageCard();

        pageProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pageProgress.setMax(100);
        pageProgress.setVisibility(View.GONE);

        if (statusText != null) {
            statusText.setTextColor(COLOR_MUTED);
            statusText.setPadding(20, 8, 20, 8);
        }

        browserView = new WebView(this);
        browserView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        workspaceContainer.addView(pageProgress);
        if (statusText != null) {
            workspaceContainer.addView(statusText);
        }
        workspaceContainer.addView(videoStageCard);
        workspaceContainer.addView(browserView);
    }

    private void buildVideoStageCard() {
        videoStageCard = new LinearLayout(this);
        videoStageCard.setOrientation(LinearLayout.VERTICAL);
        videoStageCard.setBackground(makePillDrawable(COLOR_CARD_NAVY, 18));
        videoStageCard.setPadding(16, 14, 16, 14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(16, 6, 16, 10);
        videoStageCard.setLayoutParams(lp);
        videoStageCard.setVisibility(View.GONE);

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        // زر التحميل يسار الشاشة قبل التشغيل
        stageDownloadBtn = new Button(this);
        stageDownloadBtn.setText("↓ تحميل");
        stageDownloadBtn.setAllCaps(false);
        stageDownloadBtn.setTextColor(COLOR_TEXT);
        stageDownloadBtn.setBackground(makePillDrawable(COLOR_ACCENT, 20));
        stageDownloadBtn.setPadding(20, 6, 20, 6);
        stageDownloadBtn.setOnClickListener(v -> showDownloadSheet(currentPageUrl, currentPageTitle));
        topRow.addView(stageDownloadBtn);

        videoStageTitle = new TextView(this);
        videoStageTitle.setText("معاينة الفيديو");
        videoStageTitle.setTextColor(COLOR_TEXT);
        videoStageTitle.setTextSize(14f);
        videoStageTitle.setPadding(16, 0, 8, 0);
        videoStageTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topRow.addView(videoStageTitle);

        videoStageCard.addView(topRow);

        // زر التحميل أسفل نافذة التشغيل بعد بدء التشغيل
        inlineAfterPlayDownloadBtn = new Button(this);
        inlineAfterPlayDownloadBtn.setText("تحميل الفيديو / الصوت (جودة وسعة)");
        inlineAfterPlayDownloadBtn.setAllCaps(false);
        inlineAfterPlayDownloadBtn.setTextColor(COLOR_TEXT);
        inlineAfterPlayDownloadBtn.setBackground(makePillDrawable(COLOR_ACCENT, 20));
        LinearLayout.LayoutParams afterLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        afterLp.setMargins(0, 12, 0, 0);
        inlineAfterPlayDownloadBtn.setLayoutParams(afterLp);
        inlineAfterPlayDownloadBtn.setVisibility(View.GONE);
        inlineAfterPlayDownloadBtn.setOnClickListener(v -> showDownloadSheet(currentPageUrl, currentPageTitle));
        videoStageCard.addView(inlineAfterPlayDownloadBtn);
    }

    private HorizontalScrollView buildPlatformsBar() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        row.addView(makeChip("يوتيوب", () -> openUrlInWorkspace("https://m.youtube.com")));
        row.addView(makeChip("فيسبوك", () -> openUrlInWorkspace("https://m.facebook.com")));
        row.addView(makeChip("تيك توك", () -> openUrlInWorkspace("https://www.tiktok.com")));

        scroll.addView(row);
        return scroll;
    }

    private Button makeChip(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(COLOR_TEXT);
        b.setBackground(makePillDrawable(COLOR_CARD_NAVY, 24));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 12, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void buildFloatingPipWindow() {
        floatingPipWindow = new LinearLayout(this);
        floatingPipWindow.setOrientation(LinearLayout.VERTICAL);
        floatingPipWindow.setBackground(makePillDrawable(COLOR_BAR_NAVY, 22));
        floatingPipWindow.setPadding(16, 12, 16, 14);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(520, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.setMargins(24, 24, 24, 60);
        floatingPipWindow.setLayoutParams(lp);
        floatingPipWindow.setVisibility(View.GONE);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        pipTitleView = new TextView(this);
        pipTitleView.setText("تشغيل مستمر");
        pipTitleView.setTextColor(COLOR_TEXT);
        pipTitleView.setTextSize(12f);
        pipTitleView.setMaxLines(1);
        pipTitleView.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(pipTitleView);

        Button expandBtn = new Button(this);
        expandBtn.setText("⤢");
        expandBtn.setTextColor(COLOR_TEXT);
        expandBtn.setBackgroundColor(Color.TRANSPARENT);
        expandBtn.setMinWidth(0);
        expandBtn.setPadding(12, 0, 12, 0);
        expandBtn.setOnClickListener(v -> restoreFromPip());
        bar.addView(expandBtn);

        Button closeBtn = new Button(this);
        closeBtn.setText("×");
        closeBtn.setTextColor(COLOR_TEXT);
        closeBtn.setBackgroundColor(Color.TRANSPARENT);
        closeBtn.setMinWidth(0);
        closeBtn.setPadding(12, 0, 6, 0);
        closeBtn.setOnClickListener(v -> dismissPip());
        bar.addView(closeBtn);

        floatingPipWindow.addView(bar);

        floatingPipWindow.setOnTouchListener((v, event) -> {
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                pipTouchOffsetX = event.getRawX() - p.leftMargin;
                pipTouchOffsetY = event.getRawY() - p.topMargin;
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                p.gravity = Gravity.TOP | Gravity.START;
                p.leftMargin = Math.max(0, (int) (event.getRawX() - pipTouchOffsetX));
                p.topMargin = Math.max(0, (int) (event.getRawY() - pipTouchOffsetY));
                v.setLayoutParams(p);
                return true;
            }
            return false;
        });
    }

    private void moveBrowserToPip() {
        if (browserView == null || isPipActive) return;
        isPipActive = true;
        if (browserView.getParent() instanceof ViewGroup) {
            ((ViewGroup) browserView.getParent()).removeView(browserView);
        }
        browserView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                260
        ));
        pipTitleView.setText(currentPageTitle);
        floatingPipWindow.addView(browserView);
        floatingPipWindow.setVisibility(View.VISIBLE);
    }

    private void restoreFromPip() {
        if (!isPipActive) return;
        isPipActive = false;
        floatingPipWindow.setVisibility(View.GONE);
        if (browserView.getParent() instanceof ViewGroup) {
            ((ViewGroup) browserView.getParent()).removeView(browserView);
        }
        browserView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        dockSearchToTop();
        browserView.addView(new View(this)); // لا شيء
        workspaceContainer.removeView(browserView);
        workspaceContainer.addView(browserView);
    }

    private void dismissPip() {
        isPipActive = false;
        floatingPipWindow.setVisibility(View.GONE);
        if (browserView.getParent() instanceof ViewGroup) {
            ((ViewGroup) browserView.getParent()).removeView(browserView);
        }
        browserView.loadUrl("about:blank");
        isPlayingMedia = false;
        videoStageCard.setVisibility(View.GONE);
    }

    private void bindSearchEvents() {
        if (searchInput == null) return;

        searchInput.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                dockSearchToTop();
                suggestionsBox.setVisibility(View.VISIBLE);
                renderSuggestions(searchInput.getText().toString());
            }
        });

        searchInput.setOnClickListener(v -> {
            dockSearchToTop();
            suggestionsBox.setVisibility(View.VISIBLE);
            renderSuggestions(searchInput.getText().toString());
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String txt = s == null ? "" : s.toString();
                clearSearchBtn.setVisibility(txt.isEmpty() ? View.GONE : View.VISIBLE);
                if (searchDockedTop) {
                    suggestionsBox.setVisibility(View.VISIBLE);
                    renderSuggestions(txt);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        if (searchBtn != null) {
            searchBtn.setOnClickListener(v -> submitSearch(searchInput.getText().toString()));
        }

        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                submitSearch(searchInput.getText().toString());
                return true;
            }
            return false;
        });
    }

    private void dockSearchToTop() {
        if (searchDockedTop) return;
        searchDockedTop = true;

        if (searchContainer.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchContainer.getParent()).removeView(searchContainer);
        }
        homeCenterContainer.setVisibility(View.GONE);
        workspaceContainer.setVisibility(View.VISIBLE);

        mainColumn.removeView(workspaceContainer);
        mainColumn.addView(searchContainer, 1);
        mainColumn.addView(workspaceContainer, 2);
    }

    private void returnToHomeCenter() {
        searchDockedTop = false;
        suggestionsBox.setVisibility(View.VISIBLE);
        renderSuggestions(searchInput != null ? searchInput.getText().toString() : "");

        if (searchContainer.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchContainer.getParent()).removeView(searchContainer);
        }
        workspaceContainer.setVisibility(View.GONE);
        homeCenterContainer.setVisibility(View.VISIBLE);

        int insertAt = homeCenterContainer.getChildCount() > 1 ? 1 : 0;
        homeCenterContainer.addView(searchContainer, insertAt);
    }

    private void renderSuggestions(String query) {
        suggestionsBox.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase();

        List<String> matches = new ArrayList<>();
        for (String h : searchHistory) {
            if (q.isEmpty() || h.toLowerCase().contains(q)) {
                matches.add(h);
            }
        }

        if (matches.isEmpty()) return;

        TextView head = new TextView(this);
        head.setText(q.isEmpty() ? "آخر عمليات البحث:" : "تطابق في البحث:");
        head.setTextColor(COLOR_MUTED);
        head.setTextSize(12f);
        head.setPadding(4, 0, 4, 6);
        suggestionsBox.addView(head);

        HorizontalScrollView rowScroll = new HorizontalScrollView(this);
        rowScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        int limit = Math.min(matches.size(), 8);
        for (int i = 0; i < limit; i++) {
            String item = matches.get(i);
            Button chip = new Button(this);
            chip.setText(item);
            chip.setAllCaps(false);
            chip.setTextColor(COLOR_TEXT);
            chip.setBackground(makePillDrawable(COLOR_BAR_NAVY, 18));
            chip.setPadding(20, 6, 20, 6);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, 10, 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                if (searchInput != null) searchInput.setText(item);
                submitSearch(item);
            });
            row.addView(chip);
        }
        rowScroll.addView(row);
        suggestionsBox.addView(rowScroll);
    }

    private void openUrlInWorkspace(String url) {
        dockSearchToTop();
        suggestionsBox.setVisibility(View.GONE);
        if (isPipActive) restoreFromPip();
        browserView.loadUrl(url);
    }

    private void submitSearch(String raw) {
        String input = raw == null ? "" : raw.trim();
        if (input.isEmpty()) return;

        saveHistory(input);
        dockSearchToTop();
        suggestionsBox.setVisibility(View.GONE);
        if (isPipActive) restoreFromPip();

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String engine = prefs.getString(KEY_ENGINE, "https://m.youtube.com/results?search_query=");

        String target;
        if (input.startsWith("http://") || input.startsWith("https://")) {
            target = input;
        } else if (input.contains(".") && !input.contains(" ")) {
            target = "https://" + input;
        } else {
            try {
                target = engine + URLEncoder.encode(input, "UTF-8");
            } catch (Exception e) {
                target = engine + Uri.encode(input);
            }
        }
        browserView.loadUrl(target);
    }

    private void handleIncomingShare(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
        String url = extractFirstUrl(sharedText);
        if (url != null) {
            currentPageUrl = url;
            currentPageTitle = "مشاركة خارجية";
            dockSearchToTop();
            if (searchInput != null) searchInput.setText(url);
            showDownloadSheet(url, currentPageTitle);
        }
    }

    private String extractFirstUrl(String text) {
        if (text == null) return null;
        Matcher m = Pattern.compile("(https?://\\S+)").matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private void setupBrowser() {
        WebSettings s = browserView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);

        CookieManager.getInstance().setAcceptCookie(true);
        browserView.addJavascriptInterface(new MediaBridge(), "HandMediaBridge");

        browserView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress < 100) {
                    pageProgress.setVisibility(View.VISIBLE);
                    pageProgress.setProgress(newProgress);
                } else {
                    pageProgress.setVisibility(View.GONE);
                    injectPlayWatcher();
                }
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (title != null && !title.trim().isEmpty()) {
                    currentPageTitle = title.trim();
                    videoStageTitle.setText(currentPageTitle);
                }
            }
        });

        browserView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                currentPageUrl = url;
                isPlayingMedia = false;
                inlineAfterPlayDownloadBtn.setVisibility(View.GONE);
                if (playerDownloadBtn != null) playerDownloadBtn.setVisibility(View.GONE);
                if (statusText != null) statusText.setText("جاري التحميل...");
                inspectUrl(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentPageUrl = url;
                injectPlayWatcher();
                if (statusText != null) statusText.setText(currentPageTitle);
                if (url.contains("watch") || url.contains("reel") || url.contains("video") || url.contains("tiktok.com")) {
                    videoStageCard.setVisibility(View.VISIBLE);
                    if (playerDownloadBtn != null) playerDownloadBtn.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onLoadResource(WebView view, String url) {
                inspectUrl(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                inspectUrl(request.getUrl().toString());
                return false;
            }
        });

        browserView.setDownloadListener((url, ua, cd, mime, len) ->
                enqueueMediaDownload(url, sanitize(currentPageTitle) + guessExt(url, mime), "ملف مباشر"));
    }

    private void injectPlayWatcher() {
        String js = "(function(){"
                + "if(window.__hmPlayHook)return; window.__hmPlayHook=true;"
                + "document.addEventListener('play',function(e){"
                + "  var src=(e.target&&(e.target.currentSrc||e.target.src))||'';"
                + "  if(window.HandMediaBridge){HandMediaBridge.onPlay(src);}"
                + "},true);"
                + "})();";
        browserView.evaluateJavascript(js, null);
    }

    private class MediaBridge {
        @JavascriptInterface
        public void onPlay(String src) {
            if (src != null && !src.isEmpty() && !src.startsWith("blob:")) {
                detectedMediaUrls.add(src);
            }
            runOnUiThread(() -> {
                isPlayingMedia = true;
                videoStageCard.setVisibility(View.VISIBLE);
                inlineAfterPlayDownloadBtn.setVisibility(View.VISIBLE);
                if (playerDownloadBtn != null) playerDownloadBtn.setVisibility(View.VISIBLE);
            });
        }
    }

    private void inspectUrl(String url) {
        if (url == null) return;
        String l = url.toLowerCase();
        if (l.contains(".mp4") || l.contains(".m4a") || l.contains(".mp3") || l.contains(".webm")) {
            detectedMediaUrls.add(url);
            videoStageCard.setVisibility(View.VISIBLE);
            if (playerDownloadBtn != null) playerDownloadBtn.setVisibility(View.VISIBLE);
        }
    }

    private void showDownloadSheet(String targetUrl, String title) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String prefQuality = prefs.getString(KEY_QUALITY, "HD 1080p");

        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(COLOR_BAR_NAVY);
        box.setPadding(40, 36, 40, 56);

        TextView head = new TextView(this);
        head.setText("خيارات التحميل والجودة — " + title);
        head.setTextColor(COLOR_TEXT);
        head.setTextSize(16f);
        head.setTypeface(null, Typeface.BOLD);
        head.setPadding(0, 0, 0, 10);
        box.addView(head);

        TextView sub = new TextView(this);
        sub.setText("المفضلة: " + prefQuality + " • ملاحظة: فيسبوك قد يحمي الروابط المباشرة");
        sub.setTextColor(COLOR_MUTED);
        sub.setPadding(0, 0, 0, 20);
        box.addView(sub);

        String direct = detectedMediaUrls.isEmpty() ? null : detectedMediaUrls.iterator().next();

        box.addView(makeSheetBtn("فيديو 1080p HD (سعة تقديرية ~80MB)", () -> {
            enqueueMediaDownload(direct != null ? direct : targetUrl, sanitize(title) + "_1080p.mp4", "فيديو HD");
            dialog.dismiss();
        }));
        box.addView(makeSheetBtn("فيديو 720p HD (سعة تقديرية ~45MB)", () -> {
            enqueueMediaDownload(direct != null ? direct : targetUrl, sanitize(title) + "_720p.mp4", "فيديو 720p");
            dialog.dismiss();
        }));
        box.addView(makeSheetBtn("فيديو 480p SD (سعة تقديرية ~20MB)", () -> {
            enqueueMediaDownload(direct != null ? direct : targetUrl, sanitize(title) + "_480p.mp4", "فيديو SD");
            dialog.dismiss();
        }));
        box.addView(makeSheetBtn("صوت فقط M4A (سعة تقديرية ~5MB)", () -> {
            enqueueMediaDownload(direct != null ? direct : targetUrl, sanitize(title) + ".m4a", "صوت M4A");
            dialog.dismiss();
        }));
        box.addView(makeSheetBtn("نسخ الرابط / مشاركة مع أداة تحميل", () -> {
            copyUrl(targetUrl);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, targetUrl);
            startActivity(Intent.createChooser(share, "مشاركة الرابط"));
            dialog.dismiss();
        }));

        scroll.addView(box);
        dialog.setContentView(scroll);
        dialog.show();
    }

    private Button makeSheetBtn(String text, Runnable onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(COLOR_TEXT);
        b.setBackground(makePillDrawable(COLOR_CARD_NAVY, 20));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 0, 14);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private void showSettingsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(COLOR_BAR_NAVY);
        box.setPadding(40, 36, 40, 56);

        TextView head = new TextView(this);
        head.setText("إعدادات HandMedia V4");
        head.setTextColor(COLOR_TEXT);
        head.setTextSize(18f);
        head.setTypeface(null, Typeface.BOLD);
        head.setPadding(0, 0, 0, 20);
        box.addView(head);

        box.addView(makeSheetBtn("محرك البحث: يوتيوب", () -> {
            prefs.edit().putString(KEY_ENGINE, "https://m.youtube.com/results?search_query=").apply();
            Toast.makeText(this, "تم حفظ يوتيوب", Toast.LENGTH_SHORT).show();
        }));
        box.addView(makeSheetBtn("محرك البحث: جوجل", () -> {
            prefs.edit().putString(KEY_ENGINE, "https://www.google.com/search?q=").apply();
            Toast.makeText(this, "تم حفظ جوجل", Toast.LENGTH_SHORT).show();
        }));
        box.addView(makeSheetBtn("الجودة الافتراضية: HD 1080p", () -> {
            prefs.edit().putString(KEY_QUALITY, "HD 1080p").apply();
            Toast.makeText(this, "تم حفظ 1080p", Toast.LENGTH_SHORT).show();
        }));
        box.addView(makeSheetBtn("الجودة الافتراضية: SD 480p", () -> {
            prefs.edit().putString(KEY_QUALITY, "SD 480p").apply();
            Toast.makeText(this, "تم حفظ 480p", Toast.LENGTH_SHORT).show();
        }));

        Switch fbPref = new Switch(this);
        fbPref.setText("تفضيل فيسبوك كصفحة رئيسية");
        fbPref.setTextColor(COLOR_TEXT);
        fbPref.setChecked("https://m.facebook.com".equals(prefs.getString(KEY_HOME_URL, "")));
        fbPref.setOnCheckedChangeListener((btn, checked) ->
                prefs.edit().putString(KEY_HOME_URL, checked ? "https://m.facebook.com" : "https://m.youtube.com").apply());
        box.addView(fbPref);

        dialog.setContentView(box);
        dialog.show();
    }

    private void enqueueMediaDownload(String url, String fileName, String label) {
        if (url == null || url.isEmpty() || url.startsWith("blob:")) {
            copyUrl(currentPageUrl);
            Toast.makeText(this, "رابط فيسبوك محمي — تم نسخ الرابط للمشاركة", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            String ext = guessExt(url, null).replace(".", "");
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime == null) mime = ext.equals("m4a") ? "audio/mp4" : "video/mp4";

            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle(fileName);
            req.setDescription("HandMedia V4 • " + label);
            req.setMimeType(mime);
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(req);
                if (statusText != null) statusText.setText("بدأ التحميل: " + fileName);
                Toast.makeText(this, "بدأ التحميل (" + label + ")", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (Exception ignored) {
        }
        copyUrl(url);
        Toast.makeText(this, "تعذّر التنزيل المباشر — تم نسخ الرابط", Toast.LENGTH_LONG).show();
    }

    private void copyUrl(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && text != null) {
            cm.setPrimaryClip(ClipData.newPlainText("HandMedia", text));
        }
    }

    private void loadHistory() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String raw = prefs.getString(KEY_HISTORY, "");
        searchHistory.clear();
        if (!raw.isEmpty()) {
            searchHistory.addAll(Arrays.asList(raw.split("\\|\\|")));
        }
    }

    private void saveHistory(String query) {
        searchHistory.remove(query);
        searchHistory.add(0, query);
        while (searchHistory.size() > 15) {
            searchHistory.remove(searchHistory.size() - 1);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < searchHistory.size(); i++) {
            if (i > 0) sb.append("||");
            sb.append(searchHistory.get(i).replace("||", " "));
        }
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putString(KEY_HISTORY, sb.toString()).apply();
    }

    private GradientDrawable makePillDrawable(int fillColor, int radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusDp * getResources().getDisplayMetrics().density);
        return gd;
    }

    private String guessExt(String url, String mime) {
        String l = url == null ? "" : url.toLowerCase();
        if (l.contains(".m4a") || (mime != null && mime.contains("audio"))) return ".m4a";
        if (l.contains(".mp3")) return ".mp3";
        if (l.contains(".webm")) return ".webm";
        return ".mp4";
    }

    private String sanitize(String title) {
        return title.replaceAll("[^a-zA-Z0-9\\u0600-\\u06FF_-]", "_");
    }

    private void handleTopBackAction() {
        if (isPipActive) {
            restoreFromPip();
            return;
        }
        if (isPlayingMedia && searchDockedTop) {
            moveBrowserToPip();
            returnToHomeCenter();
            return;
        }
        if (searchDockedTop && browserView != null && browserView.canGoBack()) {
            browserView.goBack();
        } else if (searchDockedTop) {
            returnToHomeCenter();
        }
    }

    @Override
    public void onBackPressed() {
        if (isPipActive) {
            super.onBackPressed();
            return;
        }
        if (isPlayingMedia && searchDockedTop) {
            moveBrowserToPip();
            returnToHomeCenter();
            return;
        }
        if (searchDockedTop && browserView != null && browserView.canGoBack()) {
            browserView.goBack();
        } else if (searchDockedTop) {
            returnToHomeCenter();
        } else {
            super.onBackPressed();
        }
    }
}
