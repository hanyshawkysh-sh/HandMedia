package com.handmedia.app;

import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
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
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import java.net.URLEncoder;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "handmedia_v4_prefs";
    private static final String KEY_ENGINE = "search_engine";
    private static final String KEY_QUALITY = "default_quality";
    private static final String KEY_HOME_URL = "home_url";

    private LinearLayout rootLayout;
    private LinearLayout searchBarRow;
    private LinearLayout homeCenterContainer;
    private LinearLayout workspaceContainer;
    private EditText searchInput;
    private Button searchBtn;
    private TextView statusText;
    private ProgressBar pageProgress;
    private WebView browserView;
    private FloatingActionButton playerDownloadBtn;

    private String currentPageUrl = "";
    private String currentPageTitle = "HandMedia V4";
    private boolean searchStarted = false;
    private final Set<String> detectedMediaUrls = new LinkedHashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        searchInput = findViewById(R.id.searchInput);
        searchBtn = findViewById(R.id.searchBtn);
        statusText = findViewById(R.id.statusText);
        playerDownloadBtn = findViewById(R.id.playerDownloadBtn);

        // إزالة/إخفاء أي حاوية فيديو سوداء سابقة بالكامل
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
        if (resultsAnchor != null && resultsAnchor.getParent() instanceof LinearLayout) {
            rootLayout = (LinearLayout) resultsAnchor.getParent();
        } else {
            rootLayout = new LinearLayout(this);
            rootLayout.setOrientation(LinearLayout.VERTICAL);
            setContentView(rootLayout);
        }

        searchBarRow = (LinearLayout) searchInput.getParent();
        if (searchBarRow != null && searchBarRow.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchBarRow.getParent()).removeView(searchBarRow);
        }
        if (statusText != null && statusText.getParent() instanceof ViewGroup) {
            ((ViewGroup) statusText.getParent()).removeView(statusText);
        }
        if (resultsAnchor != null && resultsAnchor.getParent() instanceof ViewGroup) {
            ((ViewGroup) resultsAnchor.getParent()).removeView(resultsAnchor);
        }

        rootLayout.removeAllViews();
        rootLayout.setOrientation(LinearLayout.VERTICAL);

        buildHomeAndWorkspace();
        setupBrowser();

        if (playerDownloadBtn != null) {
            playerDownloadBtn.setVisibility(View.GONE);
            playerDownloadBtn.setOnClickListener(v -> showDownloadSheet(currentPageUrl, currentPageTitle));
        }

        searchInput.setHint("ابحث عن أغنية أو الصق رابط...");
        searchBtn.setOnClickListener(v -> submitSearch(searchInput.getText().toString()));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                submitSearch(searchInput.getText().toString());
                return true;
            }
            return false;
        });

        handleIncomingShare(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingShare(intent);
    }

    private void buildHomeAndWorkspace() {
        homeCenterContainer = new LinearLayout(this);
        homeCenterContainer.setOrientation(LinearLayout.VERTICAL);
        homeCenterContainer.setGravity(Gravity.CENTER);
        homeCenterContainer.setPadding(32, 64, 32, 64);
        homeCenterContainer.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        TextView welcome = new TextView(this);
        welcome.setText("HandMedia V4");
        welcome.setTextSize(24f);
        welcome.setGravity(Gravity.CENTER);
        welcome.setPadding(0, 0, 0, 24);
        homeCenterContainer.addView(welcome);

        if (searchBarRow != null) {
            homeCenterContainer.addView(searchBarRow);
        }

        HorizontalScrollView homeChips = buildQuickBar(true);
        homeChips.setPadding(0, 24, 0, 0);
        homeCenterContainer.addView(homeChips);

        workspaceContainer = new LinearLayout(this);
        workspaceContainer.setOrientation(LinearLayout.VERTICAL);
        workspaceContainer.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));
        workspaceContainer.setVisibility(View.GONE);

        pageProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pageProgress.setMax(100);
        pageProgress.setVisibility(View.GONE);

        browserView = new WebView(this);
        browserView.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        ));

        workspaceContainer.addView(buildQuickBar(false));
        workspaceContainer.addView(pageProgress);
        if (statusText != null) {
            workspaceContainer.addView(statusText);
        }
        workspaceContainer.addView(browserView);

        rootLayout.addView(homeCenterContainer);
        rootLayout.addView(workspaceContainer);
    }

    private HorizontalScrollView buildQuickBar(boolean isHome) {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setPadding(12, 8, 12, 8);

        if (!isHome) {
            row.addView(makeChip("الرئيسية", this::returnToHomeSearch));
        }
        row.addView(makeChip("يوتيوب", () -> openInWorkspace("https://m.youtube.com")));
        row.addView(makeChip("فيسبوك", () -> openInWorkspace("https://m.facebook.com")));
        row.addView(makeChip("تيك توك", () -> openInWorkspace("https://www.tiktok.com")));
        row.addView(makeChip("الإعدادات", this::showSettingsSheet));

        scroll.addView(row);
        return scroll;
    }

    private Button makeChip(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 12, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void moveSearchBarToTop() {
        if (searchStarted) return;
        searchStarted = true;

        if (searchBarRow != null && searchBarRow.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchBarRow.getParent()).removeView(searchBarRow);
        }
        homeCenterContainer.setVisibility(View.GONE);
        workspaceContainer.setVisibility(View.VISIBLE);

        if (searchBarRow != null) {
            workspaceContainer.addView(searchBarRow, 0);
        }
    }

    private void returnToHomeSearch() {
        searchStarted = false;
        if (searchBarRow != null && searchBarRow.getParent() instanceof ViewGroup) {
            ((ViewGroup) searchBarRow.getParent()).removeView(searchBarRow);
        }
        workspaceContainer.setVisibility(View.GONE);
        homeCenterContainer.setVisibility(View.VISIBLE);

        if (searchBarRow != null) {
            int insertIndex = homeCenterContainer.getChildCount() > 1 ? 1 : 0;
            homeCenterContainer.addView(searchBarRow, insertIndex);
        }
        if (playerDownloadBtn != null) {
            playerDownloadBtn.setVisibility(View.GONE);
        }
    }

    private void openInWorkspace(String url) {
        moveSearchBarToTop();
        browserView.loadUrl(url);
    }

    private void submitSearch(String raw) {
        String input = raw == null ? "" : raw.trim();
        if (input.isEmpty()) return;

        moveSearchBarToTop();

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
                }
            }
        });

        browserView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                currentPageUrl = url;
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
                    showDownloadFab();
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
                enqueueDirectDownload(url, sanitize(currentPageTitle) + guessExt(url, mime), "ملف مباشر"));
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

    private void showDownloadFab() {
        runOnUiThread(() -> {
            if (playerDownloadBtn != null) playerDownloadBtn.setVisibility(View.VISIBLE);
        });
    }

    private class MediaBridge {
        @JavascriptInterface
        public void onPlay(String src) {
            if (src != null && !src.isEmpty() && !src.startsWith("blob:")) {
                detectedMediaUrls.add(src);
            }
            showDownloadFab();
        }
    }

    private void inspectUrl(String url) {
        if (url == null) return;
        String l = url.toLowerCase();
        if (l.contains(".mp4") || l.contains(".m4a") || l.contains(".mp3") || l.contains(".webm")) {
            detectedMediaUrls.add(url);
            showDownloadFab();
        }
    }

    private void showDownloadSheet(String targetUrl, String title) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String defaultQuality = prefs.getString(KEY_QUALITY, "HD (1080p/720p)");

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 48, 48, 64);

        TextView head = new TextView(this);
        head.setText("خيارات التحميل — " + title);
        head.setTextSize(16f);
        head.setPadding(0, 0, 0, 12);
        box.addView(head);

        TextView sub = new TextView(this);
        sub.setText("الجودة المفضلة: " + defaultQuality);
        sub.setPadding(0, 0, 0, 24);
        box.addView(sub);

        String direct = detectedMediaUrls.isEmpty() ? null : detectedMediaUrls.iterator().next();

        Button hdBtn = new Button(this);
        hdBtn.setText("تحميل فيديو (HD / MP4)");
        hdBtn.setOnClickListener(v -> {
            enqueueDirectDownload(direct != null ? direct : targetUrl, sanitize(title) + "_HD.mp4", "فيديو HD");
            dialog.dismiss();
        });
        box.addView(hdBtn);

        Button sdBtn = new Button(this);
        sdBtn.setText("تحميل فيديو (SD / MP4)");
        sdBtn.setOnClickListener(v -> {
            enqueueDirectDownload(direct != null ? direct : targetUrl, sanitize(title) + "_SD.mp4", "فيديو SD");
            dialog.dismiss();
        });
        box.addView(sdBtn);

        Button audioBtn = new Button(this);
        audioBtn.setText("تحميل صوت فقط (M4A)");
        audioBtn.setOnClickListener(v -> {
            enqueueDirectDownload(direct != null ? direct : targetUrl, sanitize(title) + ".m4a", "صوت");
            dialog.dismiss();
        });
        box.addView(audioBtn);

        Button copyShareBtn = new Button(this);
        copyShareBtn.setText("نسخ الرابط / إرسال لأداة تحميل (فيسبوك - تيك توك)");
        copyShareBtn.setOnClickListener(v -> {
            copyUrl(targetUrl);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, targetUrl);
            startActivity(Intent.createChooser(share, "مشاركة الرابط"));
            dialog.dismiss();
        });
        box.addView(copyShareBtn);

        dialog.setContentView(box);
        dialog.show();
    }

    private void showSettingsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(48, 48, 48, 64);

        TextView head = new TextView(this);
        head.setText("إعدادات HandMedia V4");
        head.setTextSize(18f);
        head.setPadding(0, 0, 0, 24);
        box.addView(head);

        Button ytEngine = new Button(this);
        ytEngine.setText("محرك البحث: يوتيوب");
        ytEngine.setOnClickListener(v -> {
            prefs.edit().putString(KEY_ENGINE, "https://m.youtube.com/results?search_query=").apply();
            Toast.makeText(this, "تم حفظ يوتيوب", Toast.LENGTH_SHORT).show();
        });
        box.addView(ytEngine);

        Button googleEngine = new Button(this);
        googleEngine.setText("محرك البحث: جوجل");
        googleEngine.setOnClickListener(v -> {
            prefs.edit().putString(KEY_ENGINE, "https://www.google.com/search?q=").apply();
            Toast.makeText(this, "تم حفظ جوجل", Toast.LENGTH_SHORT).show();
        });
        box.addView(googleEngine);

        Button hdPref = new Button(this);
        hdPref.setText("الجودة الافتراضية: HD");
        hdPref.setOnClickListener(v -> {
            prefs.edit().putString(KEY_QUALITY, "HD (1080p/720p)").apply();
            Toast.makeText(this, "تم حفظ HD", Toast.LENGTH_SHORT).show();
        });
        box.addView(hdPref);

        Button sdPref = new Button(this);
        sdPref.setText("الجودة الافتراضية: SD");
        sdPref.setOnClickListener(v -> {
            prefs.edit().putString(KEY_QUALITY, "SD (480p/360p)").apply();
            Toast.makeText(this, "تم حفظ SD", Toast.LENGTH_SHORT).show();
        });
        box.addView(sdPref);

        Switch fbHome = new Switch(this);
        fbHome.setText("تفضيل فيسبوك كمنصة سريعة");
        fbHome.setChecked("https://m.facebook.com".equals(prefs.getString(KEY_HOME_URL, "")));
        fbHome.setOnCheckedChangeListener((btn, checked) ->
                prefs.edit().putString(KEY_HOME_URL, checked ? "https://m.facebook.com" : "https://m.youtube.com").apply());
        box.addView(fbHome);

        dialog.setContentView(box);
        dialog.show();
    }

    private void enqueueDirectDownload(String url, String fileName, String label) {
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, "لا يوجد رابط متاح", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle(fileName);
            req.setDescription("HandMedia V4 • " + label);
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
        Toast.makeText(this, "الرابط محمي — تم نسخه للمشاركة", Toast.LENGTH_LONG).show();
    }

    private void copyUrl(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && text != null) {
            cm.setPrimaryClip(ClipData.newPlainText("HandMedia", text));
        }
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

    @Override
    public void onBackPressed() {
        if (searchStarted && browserView != null && browserView.canGoBack()) {
            browserView.goBack();
        } else if (searchStarted) {
            returnToHomeSearch();
        } else {
            super.onBackPressed();
        }
    }
}
