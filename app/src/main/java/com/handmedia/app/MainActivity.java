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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends AppCompatActivity {

    private static final String ITUNES_ARTIST_URL = "https://itunes.apple.com/search?media=music&entity=song&attribute=artistTerm&limit=50&term=";
    private static final String ITUNES_GENERAL_URL = "https://itunes.apple.com/search?media=music&entity=song&limit=50&term=";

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
            statusText.setText("فشل تشغيل الرابط داخل VideoView.");
            Toast.makeText(this, "تعذّر تشغيل المقطع", Toast.LENGTH_SHORT).show();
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
    }

    private String cleanArtistQuery(String raw) {
        String q = raw == null ? "" : raw.trim();
        q = q.replaceAll("^(أغاني|اغاني|أغنية|اغنية|البوم|ألبوم)\\s+", "");
        q = q.replace('ى', 'ي');
        return q.trim();
    }

    private void runSearch(String query) {
        String raw = query == null ? "" : query.trim();
        if (raw.isEmpty()) {
            filteredItems.clear();
            filteredItems.addAll(allItems);
            adapter.notifyDataSetChanged();
            statusText.setText("عرض كل النتائج المتاحة (" + filteredItems.size() + ").");
            return;
        }

        String cleaned = cleanArtistQuery(raw);
        statusText.setText("جاري البحث عن \"" + cleaned + "\"...");
        fetchRemoteSearch(raw, cleaned);
    }

    private void fetchRemoteSearch(String rawQuery, String cleanedQuery) {
        executor.execute(() -> {
            Map<String, MediaItem> uniqueItems = new LinkedHashMap<>();
            try {
                String encodedCleaned = URLEncoder.encode(cleanedQuery, "UTF-8");
                String encodedRaw = URLEncoder.encode(rawQuery, "UTF-8");

                fetchFromEndpoint(ITUNES_ARTIST_URL + encodedCleaned, uniqueItems);
                if (uniqueItems.size() < 10) {
                    fetchFromEndpoint(ITUNES_GENERAL_URL + encodedCleaned, uniqueItems);
                }
                if (!rawQuery.equals(cleanedQuery) && uniqueItems.size() < 10) {
                    fetchFromEndpoint(ITUNES_GENERAL_URL + encodedRaw, uniqueItems);
                }

                List<MediaItem> remoteResults = new ArrayList<>(uniqueItems.values());
                runOnUiThread(() -> {
                    filteredItems.clear();
                    filteredItems.addAll(remoteResults);
                    adapter.notifyDataSetChanged();
                    statusText.setText("نتائج البحث عن \"" + cleanedQuery + "\": " + filteredItems.size());
                });
            } catch (Exception e) {
                runOnUiThread(() -> fallbackLocal(cleanedQuery));
            }
        });
    }

    private void fetchFromEndpoint(String endpointUrl, Map<String, MediaItem> outMap) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpointUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);

            if (conn.getResponseCode() == HttpURLConnection.HTTP_OK) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line);
                }
                reader.close();

                JSONObject root = new JSONObject(sb.toString());
                JSONArray results = root.optJSONArray("results");
                if (results != null) {
                    for (int i = 0; i < results.length(); i++) {
                        JSONObject obj = results.getJSONObject(i);
                        String previewUrl = obj.optString("previewUrl", "");
                        if (previewUrl.isEmpty()) continue;

                        String trackName = obj.optString("trackName", "مقطع صوتي");
                        String artistName = obj.optString("artistName", "");
                        String title = artistName.isEmpty() ? trackName : (artistName + " - " + trackName);
                        String key = (artistName + "|" + trackName).toLowerCase();

                        if (!outMap.containsKey(key)) {
                            outMap.put(key, new MediaItem(title, "معاينة صوتية", previewUrl, previewUrl));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private void fallbackLocal(String q) {
        String lower = q.toLowerCase();
        filteredItems.clear();
        for (MediaItem item : allItems) {
            if (item.title.toLowerCase().contains(lower)) {
                filteredItems.add(item);
            }
        }
        adapter.notifyDataSetChanged();
        statusText.setText("تعذّر الاتصال — نتائج محلية عن \"" + q + "\": " + filteredItems.size());
    }

    private void playInApp(MediaItem item) {
        currentPlayingItem = item;
        playerPlaceholder.setVisibility(View.VISIBLE);
        playerPlaceholder.setText("جاري تجهيز التشغيل...");
        playerDownloadBtn.setVisibility(View.VISIBLE);
        statusText.setText("جاري التشغيل: " + item.title);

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
