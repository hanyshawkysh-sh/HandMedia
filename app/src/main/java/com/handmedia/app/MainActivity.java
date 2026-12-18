package com.handmedia.app;

import android.app.DownloadManager;
import android.content.Context;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    // استبدل هذا الرابط برابط خادمك أو الـ API الذي يرجّع مصفوفة JSON
    private static final String SEARCH_API_BASE = "https://your-api-domain.example/search?q=";

    private EditText searchInput;
    private TextView statusText;
    private TextView playerPlaceholder;
    private VideoView videoPlayer;
    private FloatingActionButton playerDownloadBtn;

    private final List<MediaItem> allItems = new ArrayList<>();
    private final List<MediaItem> filteredItems = new ArrayList<>();
    private MediaAdapter adapter;
    private MediaItem currentPlayingItem;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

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
        RecyclerView resultsRecycler = findViewById(R.id.resultsRecycler);

        setupPlayerListeners();

        seedSampleMedia();
        filteredItems.addAll(allItems);

        adapter = new MediaAdapter(filteredItems, new MediaAdapter.OnItemActionListener() {
            @Override
            public void onPlayClick(MediaItem item) {
                playInApp(item);
            }

            @Override
            public void onDownloadClick(MediaItem item) {
                showDownloadSheet(item);
            }
        });

        resultsRecycler.setLayoutManager(new LinearLayoutManager(this));
        resultsRecycler.setAdapter(adapter);

        searchBtn.setOnClickListener(v -> runSearch(searchInput.getText().toString()));
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch(searchInput.getText().toString());
                return true;
            }
            return false;
        });

        playerDownloadBtn.setOnClickListener(v -> {
            if (currentPlayingItem != null) {
                showDownloadSheet(currentPlayingItem);
            }
        });
    }

    private void setupPlayerListeners() {
        MediaController controller = new MediaController(this);
        controller.setAnchorView(videoPlayer);
        videoPlayer.setMediaController(controller);

        videoPlayer.setOnPreparedListener(mp -> {
            playerPlaceholder.setVisibility(View.GONE);
            if (currentPlayingItem != null) {
                statusText.setText("يعمل الآن داخل التطبيق: " + currentPlayingItem.title);
            }
            mp.start();
        });

        videoPlayer.setOnInfoListener((mp, what, extra) -> {
            if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) {
                statusText.setText("جاري التحميل المؤقت (Buffering)...");
            } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END) {
                statusText.setText("تم التحميل — جاري التشغيل.");
            }
            return false;
        });

        videoPlayer.setOnErrorListener((mp, what, extra) -> {
            playerPlaceholder.setVisibility(View.VISIBLE);
            playerPlaceholder.setText("تعذّر تشغيل المقطع (كود: " + what + "/" + extra + ")");
            statusText.setText("فشل تشغيل الرابط inside VideoView. تأكد من الإنترنت وصيغة MP4.");
            Toast.makeText(this, "تعذّر تشغيل الفيديو", Toast.LENGTH_SHORT).show();
            return true;
        });
    }

    private void seedSampleMedia() {
        allItems.add(new MediaItem(
                "عرض تجريبي - Big Buck Bunny",
                "00:10 • MP4 مباشر",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        ));
        allItems.add(new MediaItem(
                "مقطع تجريبي - Elephant Dream",
                "00:15 • MP4 مباشر",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4"
        ));
        allItems.add(new MediaItem(
                "مقطع تجريبي - For Bigger Blazes",
                "00:15 • MP4 مباشر",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
        ));
    }

    private void runSearch(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            filteredItems.clear();
            filteredItems.addAll(allItems);
            adapter.notifyDataSetChanged();
            statusText.setText("عرض كل النتائج المتاحة داخل التطبيق (" + filteredItems.size() + ").");
            return;
        }

        // إذا لم يتم وضع رابط API حقيقي بعد، ابحث محلياً في القائمة الحالية
        if (SEARCH_API_BASE.contains("your-api-domain.example")) {
            filterLocal(q);
            return;
        }

        statusText.setText("جاري البحث عن \"" + q + "\"...");
        fetchRemoteSearch(q);
    }

    private void filterLocal(String q) {
        String lower = q.toLowerCase();
        filteredItems.clear();
        for (MediaItem item : allItems) {
            if (item.title.toLowerCase().contains(lower) || item.duration.toLowerCase().contains(lower)) {
                filteredItems.add(item);
            }
        }
        adapter.notifyDataSetChanged();
        statusText.setText("نتائج البحث المحلي عن \"" + q + "\": " + filteredItems.size());
    }

    private void fetchRemoteSearch(String query) {
        executor.execute(() -> {
            List<MediaItem> remoteResults = new ArrayList<>();
            HttpURLConnection conn = null;
            try {
                String encoded = URLEncoder.encode(query, "UTF-8");
                URL url = new URL(SEARCH_API_BASE + encoded);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);

                int code = conn.getResponseCode();
                if (code == HttpURLConnection.HTTP_OK) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                    reader.close();

                    JSONArray array = new JSONArray(sb.toString());
                    for (int i = 0; i < array.length(); i++) {
                        JSONObject obj = array.getJSONObject(i);
                        String title = obj.optString("title", "بدون عنوان");
                        String duration = obj.optString("duration", "غير معروف");
                        String videoUrl = obj.optString("videoUrl", "");
                        String audioUrl = obj.optString("audioUrl", videoUrl);
                        if (!videoUrl.isEmpty()) {
                            remoteResults.add(new MediaItem(title, duration, videoUrl, audioUrl));
                        }
                    }

                    runOnUiThread(() -> {
                        filteredItems.clear();
                        filteredItems.addAll(remoteResults);
                        adapter.notifyDataSetChanged();
                        statusText.setText("نتائج البحث عن \"" + query + "\": " + filteredItems.size());
                    });
                } else {
                    runOnUiThread(() -> {
                        statusText.setText("تعذّر الاتصال بمصدر البحث (HTTP " + code + ") — عرض البحث المحلي.");
                        filterLocal(query);
                    });
                }
            } catch (Exception e) {
                runOnUiThread(() -> {
                    statusText.setText("فشل جلب نتائج البحث — عرض البحث المحلي.");
                    filterLocal(query);
                });
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        });
    }

    private void playInApp(MediaItem item) {
        currentPlayingItem = item;
        playerPlaceholder.setVisibility(View.VISIBLE);
        playerPlaceholder.setText("جاري تجهيز الفيديو...");
        playerDownloadBtn.setVisibility(View.VISIBLE);
        statusText.setText("جاري الاتصال برابط الفيديو: " + item.title);

        videoPlayer.stopPlayback();
        videoPlayer.setVideoURI(Uri.parse(item.videoUrl));
        videoPlayer.requestFocus();
    }

    private void showDownloadSheet(MediaItem item) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(48, 48, 48, 64);

        TextView titleView = new TextView(this);
        titleView.setText("تحميل: " + item.title);
        titleView.setTextSize(16f);
        titleView.setPadding(0, 0, 0, 24);
        container.addView(titleView);

        Button audioBtn = new Button(this);
        audioBtn.setText("صوت (Audio)");
        audioBtn.setOnClickListener(v -> {
            enqueueDownload(item.audioUrl, sanitizeFileName(item.title) + ".m4a", "صوت");
            dialog.dismiss();
        });
        container.addView(audioBtn);

        Button videoBtn = new Button(this);
        videoBtn.setText("فيديو (Video)");
        videoBtn.setOnClickListener(v -> {
            enqueueDownload(item.videoUrl, sanitizeFileName(item.title) + ".mp4", "فيديو");
            dialog.dismiss();
        });
        container.addView(videoBtn);

        dialog.setContentView(container);
        dialog.show();
    }

    private void enqueueDownload(String url, String fileName, String typeLabel) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle(fileName);
            request.setDescription("HandMedia V4 • " + typeLabel);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                statusText.setText("بدأ تحميل (" + typeLabel + "): " + fileName);
                Toast.makeText(this, "جاري التحميل (" + typeLabel + ")", Toast.LENGTH_SHORT).show();
            } else {
                statusText.setText("تعذّر الوصول إلى مدير التنزيلات.");
            }
        } catch (Exception e) {
            statusText.setText("تعذّر بدء التحميل لهذا الرابط.");
        }
    }

    private String sanitizeFileName(String title) {
        return title.replaceAll("[^a-zA-Z0-9\\u0600-\\u06FF_-]", "_");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}
