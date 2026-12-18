package com.handmedia.app;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.MediaController;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private EditText searchInput;
    private TextView statusText;
    private TextView playerPlaceholder;
    private VideoView videoPlayer;
    private FloatingActionButton playerDownloadBtn;

    private final List<MediaItem> allItems = new ArrayList<>();
    private final List<MediaItem> filteredItems = new ArrayList<>();
    private MediaAdapter adapter;
    private MediaItem currentPlayingItem;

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

        MediaController controller = new MediaController(this);
        controller.setAnchorView(videoPlayer);
        videoPlayer.setMediaController(controller);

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

    private void seedSampleMedia() {
        // استبدل هذه الروابط بروابط MP4 / صوت مباشرة من مصدرك أو API الخاص بك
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
        String q = query == null ? "" : query.trim().toLowerCase();
        filteredItems.clear();

        if (q.isEmpty()) {
            filteredItems.addAll(allItems);
            statusText.setText("عرض كل النتائج المتاحة داخل التطبيق (" + filteredItems.size() + ").");
        } else {
            for (MediaItem item : allItems) {
                if (item.title.toLowerCase().contains(q) || item.duration.toLowerCase().contains(q)) {
                    filteredItems.add(item);
                }
            }
            statusText.setText("نتائج البحث عن \"" + query.trim() + "\": " + filteredItems.size());
        }
        adapter.notifyDataSetChanged();
    }

    private void playInApp(MediaItem item) {
        currentPlayingItem = item;
        playerPlaceholder.setVisibility(View.GONE);
        playerDownloadBtn.setVisibility(View.VISIBLE);
        statusText.setText("جاري التشغيل داخل التطبيق: " + item.title);

        videoPlayer.setVideoURI(Uri.parse(item.videoUrl));
        videoPlayer.start();
    }

    private void showDownloadSheet(MediaItem item) {
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        View sheetView = getLayoutInflater().inflate(R.layout.dialog_download_options_placeholder, null);
        dialog.setContentView(sheetView);

        // إنشاء أزرار الاختيار برمجياً لتجنب ملف XML إضافي إن لم يكن موجوداً
        android.widget.LinearLayout container = new android.widget.LinearLayout(this);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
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
}
