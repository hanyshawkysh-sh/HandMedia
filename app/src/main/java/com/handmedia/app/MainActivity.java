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
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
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

public class MainActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "handmedia_v4_prefs";
    private static final String KEY_ENGINE = "search_engine";
    private static final String KEY_QUALITY = "default_quality";
    private static final String KEY_HOME_URL = "home_url";

    private EditText searchInput;
    private TextView statusText;
    private ProgressBar pageProgress;
    private WebView browserView;
    private FloatingActionButton playerDownloadBtn;

    private String currentPageUrl = "";
    private String currentPageTitle = "HandMedia V4";
    private boolean mediaPlaybackDetected = false;
    private final Set<String> detectedMediaUrls = new LinkedHashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        searchInput = findViewById(R.id.searchInput);
        Button searchBtn = findViewById(R.id.searchBtn);
        statusText = findViewById(R.id.statusText);

        // إخفاء الشاشة السوداء (VideoView والـ Placeholder) بالكامل
        View playerPlaceholder = findViewById(R.id.playerPlaceholder);
        VideoView videoPlayer = findViewById(R.id.videoPlayer);
        if (playerPlaceholder != null) playerPlaceholder.setVisibility(View.GONE);
        if (videoPlayer != null) videoPlayer.setVisibility(View.GONE);

        playerDownloadBtn = findViewById(R.id.playerDownloadBtn);
        if (playerDownloadBtn != null) {
            playerDownloadBtn.setVisibility(View.GONE);
            playerDownloadBtn.setOnClickListener(v -> showDownloadOptionsSheet());
        }

        View recyclerOrAnchor = findViewById(R.id.resultsRecycler);
        LinearLayout parentLayout = (recyclerOrAnchor != null && recyclerOrAnchor.getParent() instanceof LinearLayout)
                ? (LinearLayout) recyclerOrAnchor.getParent()
                : null;

        HorizontalScrollView quickBar = buildQuickPlatformsBar();

        pageProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pageProgress.setMax(100);
        pageProgress.setVisibility(View.GONE);

        browserView = new WebView(this);
        LinearLayout.LayoutParams webParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
        );
        browserView.setLayoutParams(webParams);

        if (parentLayout != null) {
            int index = parentLayout.indexOfChild(recyclerOrAnchor);
            parentLayout.removeViewAt(index);
            parentLayout.addView(quickBar, index);
            parentLayout.addView(pageProgress, index + 1);
            parentLayout.addView(browserView, index + 2);
        }

        setupBrowser();

        searchInput.setHint("ابحث عن أغنية أو الصق رابط يوتيوب / فيسبوك / تيك توك");
        searchBtn.setOnClickListener(v -> openSearchOrUrl(searchInput.getText().toString()));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                openSearchOrUrl(searchInput.getText().toString());
                return true;
            }
            return false;
        });

        // صفحة البداية: تعرض شريط البحث والمنصات وتفتح الصفحة الرئيسية المختارة
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String homeUrl = prefs.getString(KEY_HOME_URL, "https://m.youtube.com");
        statusText.setText("صفحة البداية جاهزة — اكتب اسم الأغنية أو اختر منصة.");
        browserView.loadUrl(homeUrl);
    }

    private HorizontalScrollView buildQuickPlatformsBar() {
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(16, 8, 16, 8);

        row.addView(makeChipButton("يوتيوب", () -> browserView.loadUrl("https://m.youtube.com")));
        row.addView(makeChipButton("فيسبوك", () -> browserView.loadUrl("https://m.facebook.com")));
        row.addView(makeChipButton("تيك توك", () -> browserView.loadUrl("https://www.tiktok.com")));
        row.addView(makeChipButton("الإعدادات", this::showSettingsSheet));

        scroll.addView(row);
        return scroll;
    }

    private Button makeChipButton(String label, Runnable action) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.setMargins(0, 0, 12, 0);
        btn.setLayoutParams(lp);
        btn.setOnClickListener(v -> action.run());
        return btn;
    }

    private void setupBrowser() {
        WebSettings settings = browserView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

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
                    injectMediaWatcher();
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
                mediaPlaybackDetected = false;
                if (playerDownloadBtn != null) {
                    playerDownloadBtn.setVisibility(View.GONE);
                }
                inspectMediaUrl(url);
                statusText.setText("جاري فتح: " + url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                currentPageUrl = url;
                injectMediaWatcher();
                if (url.contains("watch") || url.contains("video") || url.contains("reel") || url.contains("tiktok.com")) {
                    revealDownloadButton();
                }
            }

            @Override
            public void onLoadResource(WebView view, String url) {
                inspectMediaUrl(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                inspectMediaUrl(url);
                return false;
            }
        });

        browserView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            inspectMediaUrl(url);
            String ext = guessExtension(url, mimetype);
            enqueueDownload(url, sanitizeFileName(currentPageTitle) + ext, "ملف مباشر");
        });
    }

    private void injectMediaWatcher() {
        String js = "(function(){"
                + "if(window.__hmWatch)return; window.__hmWatch=true;"
                + "document.addEventListener('play',function(e){"
                + "  var src=(e.target&&(e.target.currentSrc||e.target.src))||'';"
                + "  if(window.HandMediaBridge){HandMediaBridge.onMediaPlaying(src);}"
                + "},true);"
                + "})();";
        browserView.evaluateJavascript(js, null);
    }

    private void revealDownloadButton() {
        mediaPlaybackDetected = true;
        runOnUiThread(() -> {
            if (playerDownloadBtn != null) {
                playerDownloadBtn.setVisibility(View.VISIBLE);
            }
        });
    }

    private class MediaBridge {
        @JavascriptInterface
        public void onMediaPlaying(String src) {
            if (src != null && !src.isEmpty() && !src.startsWith("blob:")) {
                detectedMediaUrls.add(src);
            }
            revealDownloadButton();
        }
    }

    private void inspectMediaUrl(String url) {
        if (url == null) return;
        String lower = url.toLowerCase();
        if (lower.contains(".mp4") || lower.contains(".m4a") || lower.contains(".mp3") || lower.contains(".webm")) {
            detectedMediaUrls.add(url);
            revealDownloadButton();
        }
    }

    private void openSearchOrUrl(String rawInput) {
        String input = rawInput == null ? "" : rawInput.trim();
        if (input.isEmpty()) return;

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String engine = prefs.getString(KEY_ENGINE, "https://m.youtube.com/results?search_query=");

        String targetUrl;
        if (input.startsWith("http://") || input.startsWith("https://")) {
            targetUrl = input;
        } else if (input.contains(".") && !input.contains(" ")) {
            targetUrl = "https://" + input;
        } else {
            try {
                targetUrl = engine + URLEncoder.encode(input, "UTF-8");
            } catch (Exception e) {
                targetUrl = engine + Uri.encode(input);
            }
        }
        browserView.loadUrl(targetUrl);
    }

    private void showDownloadOptionsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 48, 48, 64);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String defaultQuality = prefs.getString(KEY_QUALITY, "HD (1080p/720p)");

        TextView title = new TextView(this);
        title.setText("تحميل الوسائط — " + currentPageTitle);
        title.setTextSize(16f);
        title.setPadding(0, 0, 0, 12);
        container.addView(title);

        TextView sub = new TextView(this);
        sub.setText("الجودة الافتراضية: " + defaultQuality + (mediaPlaybackDetected ? " • تم رصد التشغيل" : ""));
        sub.setPadding(0, 0, 0, 24);
        container.addView(sub);

        String directMedia = detectedMediaUrls.isEmpty() ? null : detectedMediaUrls.iterator().next();

        Button directBtn = new Button(this);
        directBtn.setText(directMedia != null ? "تحميل مباشر (MP4 / صوت)" : "محاولة تحميل مباشر للملف");
        directBtn.setOnClickListener(v -> {
            String target = directMedia != null ? directMedia : currentPageUrl;
            enqueueDownload(target, sanitizeFileName(currentPageTitle) + ".mp4", "فيديو");
            dialog.dismiss();
        });
        container.addView(directBtn);

        Button audioBtn = new Button(this);
        audioBtn.setText("تحميل صوت فقط (M4A)");
        audioBtn.setOnClickListener(v -> {
            String target = directMedia != null ? directMedia : currentPageUrl;
            enqueueDownload(target, sanitizeFileName(currentPageTitle) + ".m4a", "صوت");
            dialog.dismiss();
        });
        container.addView(audioBtn);

        Button copyShareBtn = new Button(this);
        copyShareBtn.setText("نسخ الرابط ومشاركته مع أداة تحميل (فيسبوك/تيك توك)");
        copyShareBtn.setOnClickListener(v -> {
            copyToClipboard(currentPageUrl);
            Intent shareIntent = new Intent(Intent.ACTION_SEND);
            shareIntent.setType("text/plain");
            shareIntent.putExtra(Intent.EXTRA_TEXT, currentPageUrl);
            startActivity(Intent.createChooser(shareIntent, "إرسال الرابط إلى"));
            dialog.dismiss();
        });
        container.addView(copyShareBtn);

        dialog.setContentView(container);
        dialog.show();
    }

    private void showSettingsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 48, 48, 64);

        TextView heading = new TextView(this);
        heading.setText("إعدادات HandMedia V4");
        heading.setTextSize(18f);
        heading.setPadding(0, 0, 0, 24);
        container.addView(heading);

        Button engineYouTube = new Button(this);
        engineYouTube.setText("محرك البحث: يوتيوب (الافتراضي)");
        engineYouTube.setOnClickListener(v -> {
            prefs.edit().putString(KEY_ENGINE, "https://m.youtube.com/results?search_query=").apply();
            Toast.makeText(this, "تم اختيار يوتيوب للبحث", Toast.LENGTH_SHORT).show();
        });
        container.addView(engineYouTube);

        Button engineGoogle = new Button(this);
        engineGoogle.setText("محرك البحث: جوجل (شامل للمنصات)");
        engineGoogle.setOnClickListener(v -> {
            prefs.edit().putString(KEY_ENGINE, "https://www.google.com/search?q=").apply();
            Toast.makeText(this, "تم اختيار جوجل للبحث", Toast.LENGTH_SHORT).show();
        });
        container.addView(engineGoogle);

        Button qualityHd = new Button(this);
        qualityHd.setText("جودة التحميل المفضلة: HD");
        qualityHd.setOnClickListener(v -> {
            prefs.edit().putString(KEY_QUALITY, "HD (1080p/720p)").apply();
            Toast.makeText(this, "تم حفظ جودة HD", Toast.LENGTH_SHORT).show();
        });
        container.addView(qualityHd);

        Button qualitySd = new Button(this);
        qualitySd.setText("جودة التحميل المفضلة: SD (توفير بيانات)");
        qualitySd.setOnClickListener(v -> {
            prefs.edit().putString(KEY_QUALITY, "SD (480p/360p)").apply();
            Toast.makeText(this, "تم حفظ جودة SD", Toast.LENGTH_SHORT).show();
        });
        container.addView(qualitySd);

        Switch homeFacebookSwitch = new Switch(this);
        homeFacebookSwitch.setText("جعل فيسبوك صفحة البداية");
        homeFacebookSwitch.setChecked("https://m.facebook.com".equals(prefs.getString(KEY_HOME_URL, "")));
        homeFacebookSwitch.setOnCheckedChangeListener((btn, checked) -> {
            String url = checked ? "https://m.facebook.com" : "https://m.youtube.com";
            prefs.edit().putString(KEY_HOME_URL, url).apply();
        });
        container.addView(homeFacebookSwitch);

        dialog.setContentView(container);
        dialog.show();
    }

    private void copyToClipboard(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && text != null) {
            cm.setPrimaryClip(ClipData.newPlainText("HandMedia Link", text));
            Toast.makeText(this, "تم نسخ الرابط", Toast.LENGTH_SHORT).show();
        }
    }

    private void enqueueDownload(String url, String fileName, String typeLabel) {
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, "لا يوجد رابط مباشر للتحميل", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle(fileName);
            request.setDescription("HandMedia V4 • " + typeLabel);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                statusText.setText("بدأ التحميل (" + typeLabel + "): " + fileName);
                Toast.makeText(this, "جاري التحميل (" + typeLabel + ")", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            copyToClipboard(url);
            statusText.setText("تعذّر التحميل المباشر — تم نسخ الرابط للمشاركة.");
        }
    }

    private String guessExtension(String url, String mimetype) {
        String lower = url == null ? "" : url.toLowerCase();
        if (lower.contains(".m4a") || (mimetype != null && mimetype.contains("audio"))) return ".m4a";
        if (lower.contains(".mp3")) return ".mp3";
        if (lower.contains(".webm")) return ".webm";
        return ".mp4";
    }

    private String sanitizeFileName(String title) {
        return title.replaceAll("[^a-zA-Z0-9\\u0600-\\u06FF_-]", "_");
    }

    @Override
    public void onBackPressed() {
        if (browserView != null && browserView.canGoBack()) {
            browserView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
