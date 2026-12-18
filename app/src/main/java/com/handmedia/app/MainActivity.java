package com.handmedia.app;

import android.app.DownloadManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ProgressBar;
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

    private static final String DEFAULT_SEARCH_ENGINE = "https://www.google.com/search?q=";

    private EditText searchInput;
    private TextView statusText;
    private TextView playerPlaceholder;
    private VideoView videoPlayer;
    private ProgressBar pageProgress;
    private WebView browserView;
    private FloatingActionButton playerDownloadBtn;

    private String currentPageUrl = "";
    private String currentPageTitle = "وسائط HandMedia";
    private final Set<String> detectedMediaUrls = new LinkedHashSet<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        searchInput = findViewById(R.id.searchInput);
        Button searchBtn = findViewById(R.id.searchBtn);
        statusText = findViewById(R.id.statusText);
        playerPlaceholder = findViewById(R.id.playerPlaceholder);
        videoPlayer = findViewById(R.id.videoPlayer);
        playerDownloadBtn = findViewById(R.id.playerDownloadBtn);

        View recyclerOrAnchor = findViewById(R.id.resultsRecycler);
        LinearLayout parentLayout = (recyclerOrAnchor != null && recyclerOrAnchor.getParent() instanceof LinearLayout)
                ? (LinearLayout) recyclerOrAnchor.getParent()
                : null;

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
            parentLayout.addView(pageProgress, index);
            parentLayout.addView(browserView, index + 1);
        }

        setupPlayer();
        setupBrowser();

        playerDownloadBtn.setVisibility(View.VISIBLE);
        playerDownloadBtn.setOnClickListener(v -> showMediaOptionsSheet());

        searchBtn.setOnClickListener(v -> openSearchOrUrl(searchInput.getText().toString()));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                openSearchOrUrl(searchInput.getText().toString());
                return true;
            }
            return false;
        });

        browserView.loadUrl("https://m.youtube.com");
    }

    private void setupPlayer() {
        MediaController controller = new MediaController(this);
        controller.setAnchorView(videoPlayer);
        videoPlayer.setMediaController(controller);

        videoPlayer.setOnPreparedListener(mp -> {
            playerPlaceholder.setVisibility(View.GONE);
            statusText.setText("يعمل الآن داخل التطبيق: " + currentPageTitle);
            mp.start();
        });

        videoPlayer.setOnErrorListener((mp, what, extra) -> {
            playerPlaceholder.setVisibility(View.VISIBLE);
            playerPlaceholder.setText("تعذّر تشغيل الرابط المباشر (" + what + "/" + extra + ")");
            statusText.setText("استخدم المتصفح بالأسفل للتشغيل أو اختر جودة من زر التحميل.");
            return true;
        });
    }

    private void setupBrowser() {
        WebSettings settings = browserView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        CookieManager.getInstance().setAcceptCookie(true);

        browserView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress < 100) {
                    pageProgress.setVisibility(View.VISIBLE);
                    pageProgress.setProgress(newProgress);
                } else {
                    pageProgress.setVisibility(View.GONE);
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
                inspectMediaUrl(url);
                statusText.setText("جاري فتح: " + url);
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

    private void inspectMediaUrl(String url) {
        if (url == null) return;
        String lower = url.toLowerCase();
        if (lower.contains(".mp4") || lower.contains(".m4a") || lower.contains(".mp3")
                || lower.contains(".webm") || lower.contains(".m3u8")) {
            detectedMediaUrls.add(url);
        }
    }

    private void openSearchOrUrl(String rawInput) {
        String input = rawInput == null ? "" : rawInput.trim();
        if (input.isEmpty()) return;

        String targetUrl;
        if (input.startsWith("http://") || input.startsWith("https://")) {
            targetUrl = input;
        } else if (input.contains(".") && !input.contains(" ")) {
            targetUrl = "https://" + input;
        } else {
            try {
                targetUrl = DEFAULT_SEARCH_ENGINE + URLEncoder.encode(input, "UTF-8");
            } catch (Exception e) {
                targetUrl = DEFAULT_SEARCH_ENGINE + Uri.encode(input);
            }
        }
        browserView.loadUrl(targetUrl);
    }

    private void showMediaOptionsSheet() {
        BottomSheetDialog dialog = new BottomSheetDialog(this);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 48, 48, 64);

        TextView header = new TextView(this);
        header.setText("خيارات التشغيل والتحميل — " + currentPageTitle);
        header.setTextSize(16f);
        header.setPadding(0, 0, 0, 24);
        container.addView(header);

        String directMedia = detectedMediaUrls.isEmpty() ? null : detectedMediaUrls.iterator().next();

        Button playBtn = new Button(this);
        playBtn.setText(directMedia != null ? "تشغيل الوسائط المكتشفة داخلياً" : "تشغيل الصفحة الحالية في المشغّل");
        playBtn.setOnClickListener(v -> {
            String target = directMedia != null ? directMedia : currentPageUrl;
            if (!target.isEmpty()) {
                playerPlaceholder.setVisibility(View.VISIBLE);
                playerPlaceholder.setText("جاري تجهيز التشغيل...");
                videoPlayer.stopPlayback();
                videoPlayer.setVideoURI(Uri.parse(target));
                videoPlayer.requestFocus();
            }
            dialog.dismiss();
        });
        container.addView(playBtn);

        Button highQualityBtn = new Button(this);
        highQualityBtn.setText("تحميل فيديو (جودة عالية MP4)");
        highQualityBtn.setOnClickListener(v -> {
            String target = directMedia != null ? directMedia : currentPageUrl;
            enqueueDownload(target, sanitizeFileName(currentPageTitle) + "_HD.mp4", "فيديو HD");
            dialog.dismiss();
        });
        container.addView(highQualityBtn);

        Button mediumQualityBtn = new Button(this);
        mediumQualityBtn.setText("تحميل فيديو (جودة متوسطة MP4)");
        mediumQualityBtn.setOnClickListener(v -> {
            String target = directMedia != null ? directMedia : currentPageUrl;
            enqueueDownload(target, sanitizeFileName(currentPageTitle) + "_SD.mp4", "فيديو SD");
            dialog.dismiss();
        });
        container.addView(mediumQualityBtn);

        Button audioBtn = new Button(this);
        audioBtn.setText("تحميل صوت فقط (Audio M4A)");
        audioBtn.setOnClickListener(v -> {
            String target = directMedia != null ? directMedia : currentPageUrl;
            enqueueDownload(target, sanitizeFileName(currentPageTitle) + ".m4a", "صوت");
            dialog.dismiss();
        });
        container.addView(audioBtn);

        dialog.setContentView(container);
        dialog.show();
    }

    private void enqueueDownload(String url, String fileName, String typeLabel) {
        if (url == null || url.isEmpty()) {
            Toast.makeText(this, "لا يوجد رابط متاح للتحميل حالياً", Toast.LENGTH_SHORT).show();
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
            statusText.setText("تعذّر بدء التحميل المباشر لهذا الرابط.");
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
