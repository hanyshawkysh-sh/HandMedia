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

    private static final String PREFS_NAME = "handmedia_prefs";
    private static final String KEY_ENGINE = "search_engine";
    private static final String KEY_QUALITY = "default_quality";
    private static final String KEY_HOME_URL = "home_url";
    private static final String KEY_HISTORY = "search_history";

    private static final int COLOR_BG_NAVY = Color.parseColor("#081120");
    private static final int COLOR_CARD_NAVY = Color.parseColor("#11213A");
    private static final int COLOR_BAR_NAVY = Color.parseColor("#0D1A30");
    private static final int COLOR_ACCENT = Color.parseColor("#1B56A8");
    private static final int COLOR_TEXT = Color.parseColor("#EAF1FA");
    private static final int COLOR_MUTED = Color.parseColor("#9BB0CA");

    private FrameLayout rootOverlay;
    private LinearLayout mainColumn;
    private LinearLayout topBrandBar;
    private LinearLayout searchContainer;
    private EditText searchInput;
    private Button deleteCharBtn;
    private Button searchBtn;
    private LinearLayout suggestionsBox;

    private LinearLayout homeCenterContainer;
    private LinearLayout workspaceContainer;

    private FrameLayout pipCard;
    private FrameLayout browserHostFrame;
    private LinearLayout playerControlBar;
    private TextView playerBarTitle;
    private Button singleDownloadBtn;

    private TextView statusText;
    private ProgressBar pageProgress;
    private WebView browserView;

    private boolean isPlayingMedia = false;
    private boolean isPipMode = false;
    private boolean searchDockedTop = false;
    private float pipOffsetX;
    private float pipOffsetY;

    private String currentPageUrl = "";
    private String currentPageTitle = "HandMedia";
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

        FloatingActionButton legacyFab = findViewById(R.id.playerDownloadBtn);
        if (legacyFab != null) legacyFab.setVisibility(View.GONE);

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

        if (searchInput != null && searchInput.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchInput.getParent()).removeView(searchInput);
        }
        if (searchBtn != null && searchBtn.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchBtn.getParent()).removeView(searchBtn);
        }
        if (statusText != null && statusText.getParent() instanceof ViewGroup) {
            ((ViewGroup) statusText.getParent()).removeView(statusText);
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
        buildSearchContainer();
        buildBrowserHostAndBar();
        buildHomeAndWorkspace();
        buildPipCard();
        setupBrowser();

        mainColumn.addView(topBrandBar);
        mainColumn.addView(homeCenterContainer);
        mainColumn.addView(workspaceContainer);

        rootOverlay.addView(mainColumn);
        rootOverlay.addView(pipCard);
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
        topBrandBar.setPadding(18, 16, 18, 16);

        Button settingsBtn = new Button(this);
        settingsBtn.setText("الإعدادات");
        settingsBtn.setAllCaps(false);
        settingsBtn.setTextColor(COLOR_TEXT);
        settingsBtn.setBackground(makePillDrawable(COLOR_CARD_NAVY, 22));
        settingsBtn.setPadding(22, 8, 22, 8);
        settingsBtn.setOnClickListener(v -> showSettingsSheet());
        topBrandBar.addView(settingsBtn);

        TextView appTitle = new TextView(this);
        appTitle.setText("HandMedia");
        appTitle.setTextColor(COLOR_TEXT);
        appTitle.setTextSize(19f);
        appTitle.setTypeface(null, Typeface.BOLD);
        appTitle.setGravity(Gravity.CENTER);
        appTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        topBrandBar.addView(appTitle);

        Button backBtn = new Button(this);
        backBtn.setText("رجوع →");
        backBtn.setAllCaps(false);
        backBtn.setTextColor(COLOR_TEXT);
        backBtn.setBackground(makePillDrawable(COLOR_CARD_NAVY, 22));
        backBtn.setPadding(22, 8, 22, 8);
        backBtn.setOnClickListener(v -> handleBackNavigation());
        topBrandBar.addView(backBtn);
    }

    private void buildSearchContainer() {
        searchContainer = new LinearLayout(this);
        searchContainer.setOrientation(LinearLayout.VERTICAL);
        searchContainer.setBackgroundColor(COLOR_CARD_NAVY);
        searchContainer.setPadding(18, 14, 18, 14);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        if (searchInput != null) {
            searchInput.setHint("ابحث أو الصق رابط...");
            searchInput.setTextColor(COLOR_TEXT);
            searchInput.setHintTextColor(COLOR_MUTED);
            searchInput.setBackgroundColor(Color.TRANSPARENT);
            searchInput.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(searchInput);
        }

        deleteCharBtn = new Button(this);
        deleteCharBtn.setText("×");
        deleteCharBtn.setTextSize(18f);
        deleteCharBtn.setTextColor(COLOR_TEXT);
        deleteCharBtn.setBackgroundColor(Color.TRANSPARENT);
        deleteCharBtn.setMinimumWidth(0);
        deleteCharBtn.setMinWidth(0);
        deleteCharBtn.setPadding(14, 4, 14, 4);
        deleteCharBtn.setVisibility(View.GONE);
        deleteCharBtn.setOnClickListener(v -> deleteLastChar());
        deleteCharBtn.setOnLongClickListener(v -> {
            if (searchInput != null) searchInput.setText("");
            return true;
        });
        row.addView(deleteCharBtn);

        if (searchBtn != null) {
            searchBtn.setTextColor(COLOR_TEXT);
            searchBtn.setBackground(makePillDrawable(COLOR_ACCENT, 26));
            searchBtn.setPadding(26, 10, 26, 10);
            row.addView(searchBtn);
        }

        searchContainer.addView(row);

        suggestionsBox = new LinearLayout(this);
        suggestionsBox.setOrientation(LinearLayout.VERTICAL);
        suggestionsBox.setPadding(0, 10, 0, 0);
        searchContainer.addView(suggestionsBox);
    }

    private void buildBrowserHostAndBar() {
        browserView = new WebView(this);

        playerControlBar = new LinearLayout(this);
        playerControlBar.setOrientation(LinearLayout.HORIZONTAL);
        playerControlBar.setGravity(Gravity.CENTER_VERTICAL);
        playerControlBar.setBackgroundColor(COLOR_BAR_NAVY);
        playerControlBar.setPadding(14, 10, 14, 10);
        playerControlBar.setVisibility(View.GONE);

        singleDownloadBtn = new Button(this);
        singleDownloadBtn.setText("تحميل");
        singleDownloadBtn.setAllCaps(false);
        singleDownloadBtn.setTextColor(COLOR_TEXT);
        singleDownloadBtn.setBackground(makePillDrawable(COLOR_ACCENT, 20));
        singleDownloadBtn.setPadding(18, 6, 18, 6);
        singleDownloadBtn.setOnClickListener(v -> showDownloadSheet(currentPageUrl, currentPageTitle));
        playerControlBar.addView(singleDownloadBtn);

        playerBarTitle = new TextView(this);
        playerBarTitle.setText("HandMedia");
        playerBarTitle.setTextColor(COLOR_TEXT);
        playerBarTitle.setTextSize(13f);
        playerBarTitle.setMaxLines(1);
        playerBarTitle.setPadding(14, 0, 8, 0);
        playerBarTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        playerControlBar.addView(playerBarTitle);

        Button pipToggleBtn = new Button(this);
        pipToggleBtn.setText("⤢");
        pipToggleBtn.setTextColor(COLOR_TEXT);
        pipToggleBtn.setBackgroundColor(Color.TRANSPARENT);
        pipToggleBtn.setMinWidth(0);
        pipToggleBtn.setPadding(10, 0, 10, 0);
        pipToggleBtn.setOnClickListener(v -> {
            if (isPipMode) exitPipMode();
            else enterPipMode();
        });
        playerControlBar.addView(pipToggleBtn);

        browserHostFrame = new FrameLayout(this);
        browserHostFrame.setBackgroundColor(Color.BLACK);
        browserHostFrame.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        browserHostFrame.addView(browserView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
    }

    private void buildPipCard() {
        int w = (int) (getResources().getDisplayMetrics().widthPixels * 0.62f);
        int h = (int) (w * 0.56f);

        pipCard = new FrameLayout(this);
        pipCard.setBackground(makePillDrawable(COLOR_BAR_NAVY, 18));
        pipCard.setPadding(6, 6, 6, 6);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.setMargins(24, 24, 24, 48);
        pipCard.setLayoutParams(lp);
        pipCard.setVisibility(View.GONE);

        pipCard.setOnTouchListener((v, event) -> {
            if (!isPipMode) return false;
            FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) v.getLayoutParams();
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                pipOffsetX = event.getRawX() - p.leftMargin;
                pipOffsetY = event.getRawY() - p.topMargin;
                return true;
            } else if (event.getAction() == MotionEvent.ACTION_MOVE) {
                p.gravity = Gravity.TOP | Gravity.START;
                p.leftMargin = Math.max(16, (int) (event.getRawX() - pipOffsetX));
                p.topMargin = Math.max(140, (int) (event.getRawY() - pipOffsetY));
                v.setLayoutParams(p);
                return true;
            }
            return false;
        });
    }

    private void buildHomeAndWorkspace() {
        homeCenterContainer = new LinearLayout(this);
        homeCenterContainer.setOrientation(LinearLayout.VERTICAL);
        homeCenterContainer.setGravity(Gravity.CENTER);
        homeCenterContainer.setPadding(24, 24, 24, 24);
        homeCenterContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        homeCenterContainer.addView(searchContainer);

        HorizontalScrollView chips = buildPlatformsBar();
        chips.setPadding(0, 18, 0, 0);
        homeCenterContainer.addView(chips);

        workspaceContainer = new LinearLayout(this);
        workspaceContainer.setOrientation(LinearLayout.VERTICAL);
        workspaceContainer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        workspaceContainer.setVisibility(View.GONE);

        pageProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pageProgress.setMax(100);
        pageProgress.setVisibility(View.GONE);

        if (statusText != null) {
            statusText.setTextColor(COLOR_MUTED);
            statusText.setTextSize(12f);
            statusText.setMaxLines(1);
            statusText.setPadding(16, 4, 16, 4);
        }

        workspaceContainer.addView(pageProgress);
        workspaceContainer.addView(playerControlBar);
        workspaceContainer.addView(browserHostFrame);
        if (statusText != null) {
            workspaceContainer.addView(statusText);
        }
    }

    private HorizontalScrollView buildPlatformsBar() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);

        row.addView(makeChip("يوتيوب", () -> openUrl("https://m.youtube.com")));
        row.addView(makeChip("فيسبوك", () -> openUrl("https://m.facebook.com")));
        row.addView(makeChip("تيك توك", () -> openUrl("https://www.tiktok.com")));

        scroll.addView(row);
        return scroll;
    }

    private Button makeChip(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(COLOR_TEXT);
        b.setBackground(makePillDrawable(COLOR_CARD_NAVY, 22));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 12, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void deleteLastChar() {
        if (searchInput == null) return;
        Editable text = searchInput.getText();
        int len = text.length();
        if (len > 0) {
            text.delete(len - 1, len);
        }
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
                deleteCharBtn.setVisibility(txt.isEmpty() ? View.GONE : View.VISIBLE);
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

        homeCenterContainer.addView(searchContainer, 0);
    }

    private void enterPipMode() {
        if (isPipMode) return;
        isPipMode = true;

        if (browserHostFrame.getParent() instanceof ViewGroup) {
            ((ViewGroup) browserHostFrame.getParent()).removeView(browserHostFrame);
        }
        returnToHomeCenter();

        browserHostFrame.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        pipCard.removeAllViews();
        pipCard.addView(browserHostFrame);
        pipCard.setVisibility(View.VISIBLE);
        browserView.onResume();
        browserView.resumeTimers();
    }

    private void exitPipMode() {
        if (!isPipMode) return;
        isPipMode = false;

        pipCard.setVisibility(View.GONE);
        if (browserHostFrame.getParent() instanceof ViewGroup) {
            ((ViewGroup) browserHostFrame.getParent()).removeView(browserHostFrame);
        }
        dockSearchToTop();
        browserHostFrame.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        int insertIndex = workspaceContainer.indexOfChild(playerControlBar) + 1;
        workspaceContainer.addView(browserHostFrame, Math.min(insertIndex, workspaceContainer.getChildCount()));
        browserView.onResume();
        browserView.resumeTimers();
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
        head.setText(q.isEmpty() ? "آخر عمليات البحث:" : "نتائج مطابقة:");
        head.setTextColor(COLOR_MUTED);
        head.setTextSize(12f);
        suggestionsBox.addView(head);

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);

        for (int i = 0; i < Math.min(matches.size(), 10); i++) {
            String item = matches.get(i);
            Button chip = new Button(this);
            chip.setText(item);
            chip.setAllCaps(false);
            chip.setTextColor(COLOR_TEXT);
            chip.setBackground(makePillDrawable(COLOR_BAR_NAVY, 18));
            chip.setPadding(18, 6, 18, 6);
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
        scroll.addView(row);
        suggestionsBox.addView(scroll);
    }

    private void openUrl(String url) {
        if (isPipMode) exitPipMode();
        dockSearchToTop();
        suggestionsBox.setVisibility(View.GONE);
        browserView.loadUrl(url);
    }

    private void submitSearch(String raw) {
        String input = raw == null ? "" : raw.trim();
        if (input.isEmpty()) return;

        saveHistory(input);
        if (isPipMode) exitPipMode();
        dockSearchToTop();
        suggestionsBox.setVisibility(View.GONE);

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
        String url = extractFirstUrl(intent.getStringExtra(Intent.EXTRA_TEXT));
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
                    playerBarTitle.setText(currentPageTitle);
                }
            }
        });

        browserView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                currentPageUrl = url;
                isPlayingMedia = false;
                if (statusText != null) statusText.setText(url);
                inspectUrl(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentPageUrl = url;
                injectPlayWatcher();
                if (url.contains("watch") || url.contains("reel") || url.contains("video") || url.contains("tiktok.com")) {
                    playerControlBar.setVisibility(View.VISIBLE);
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
                enqueueDirectMedia(url, sanitize(currentPageTitle) + guessExt(url, mime), "ملف مباشر"));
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
                playerControlBar.setVisibility(View.VISIBLE);
                playerBarTitle.setText(currentPageTitle);
            });
        }
    }

    private void inspectUrl(String url) {
        if (url == null) return;
        String l = url.toLowerCase();
        if (l.contains(".mp4") || l.contains(".m4a") || l.contains(".mp3") || l.contains(".webm")) {
            detectedMediaUrls.add(url);
            playerControlBar.setVisibility(View.VISIBLE);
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
        box.setPadding(36, 32, 36, 48);

        TextView head = new TextView(this);
        head.setText("تحميل — " + title);
        head.setTextColor(COLOR_TEXT);
        head.setTextSize(16f);
        head.setTypeface(null, Typeface.BOLD);
        head.setPadding(0, 0, 0, 8);
        box.addView(head);

        TextView sub = new TextView(this);
        sub.setText("الجودة المفضلة: " + prefQuality + " • يُحفظ فقط إن وُجد ملف مباشر غير محمي");
        sub.setTextColor(COLOR_MUTED);
        sub.setPadding(0, 0, 0, 18);
        box.addView(sub);

        String direct = findBestDirectMediaUrl();

        box.addView(makeSheetBtn("فيديو 1080p (ملف مباشر إن توفر)", () -> {
            enqueueDirectMedia(direct, sanitize(title) + "_1080p.mp4", "فيديو HD");
            dialog.dismiss();
        }));
        box.addView(makeSheetBtn("صوت M4A (ملف مباشر إن توفر)", () -> {
            enqueueDirectMedia(direct, sanitize(title) + ".m4a", "صوت");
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

    private String findBestDirectMediaUrl() {
        for (String u : detectedMediaUrls) {
            if (u != null && !u.startsWith("blob:")
                    && !u.contains("youtube.com")
                    && !u.contains("googlevideo.com")
                    && !u.contains("facebook.com")
                    && !u.contains("tiktok.com")) {
                return u;
            }
        }
        return null;
    }

    private void enqueueDirectMedia(String url, String fileName, String label) {
        if (url == null || url.isEmpty() || url.startsWith("blob:")) {
            copyUrl(currentPageUrl);
            Toast.makeText(this, "هذا الفيديو محمي ولا يمكن حفظه كملف قابل للتشغيل مباشرة — تم نسخ الرابط", Toast.LENGTH_LONG).show();
            return;
        }
        try {
            String ext = guessExt(url, null).replace(".", "");
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime == null) mime = ext.equals("m4a") ? "audio/mp4" : "video/mp4";

            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle(fileName);
            req.setDescription("HandMedia • " + label);
            req.setMimeType(mime);
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(req);
                Toast.makeText(this, "بدأ التحميل (" + label + ")", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (Exception ignored) {
        }
        copyUrl(url);
        Toast.makeText(this, "تعذّر حفظ الملف — تم نسخ الرابط", Toast.LENGTH_LONG).show();
    }

    private void showSettingsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(COLOR_BAR_NAVY);
        box.setPadding(36, 32, 36, 48);

        TextView head = new TextView(this);
        head.setText("إعدادات HandMedia");
        head.setTextColor(COLOR_TEXT);
        head.setTextSize(18f);
        head.setTypeface(null, Typeface.BOLD);
        head.setPadding(0, 0, 0, 18);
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

    private Button makeSheetBtn(String text, Runnable onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(COLOR_TEXT);
        b.setBackground(makePillDrawable(COLOR_CARD_NAVY, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 0, 12);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> onClick.run());
        return b;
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

    private void handleBackNavigation() {
        if (isPipMode) {
            exitPipMode();
            return;
        }
        if (isPlayingMedia && searchDockedTop) {
            enterPipMode();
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
        if (isPipMode) {
            super.onBackPressed();
            return;
        }
        if (isPlayingMedia && searchDockedTop) {
            enterPipMode();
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
