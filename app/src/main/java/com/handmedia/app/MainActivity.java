package com.handmedia.app;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private EditText inputLink;
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        inputLink = findViewById(R.id.inputLink);
        statusText = findViewById(R.id.statusText);
        Button actionBtn = findViewById(R.id.actionBtn);

        actionBtn.setOnClickListener(v -> {
            String content = inputLink.getText().toString().trim();
            hideKeyboard();

            if (content.isEmpty()) {
                statusText.setText("الصق رابطاً أو اكتب كلمة بحث أولاً.");
                Toast.makeText(this, "الخانة فارغة", Toast.LENGTH_SHORT).show();
                return;
            }

            if (content.startsWith("http://") || content.startsWith("https://")) {
                startDownload(content);
            } else {
                String queryUrl = "https://www.google.com/search?q=" + Uri.encode(content);
                statusText.setText("جاري البحث عن: " + content);
                Toast.makeText(this, "جاري فتح البحث", Toast.LENGTH_SHORT).show();
                Intent searchIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(queryUrl));
                startActivity(searchIntent);
            }
        });

        handleIncomingIntent(getIntent());
    }

    private void startDownload(String url) {
        try {
            Uri uri = Uri.parse(url);
            String fileName = "HandMedia_" + System.currentTimeMillis() + ".mp4";

            DownloadManager.Request request = new DownloadManager.Request(uri);
            request.setTitle("HandMedia Download");
            request.setDescription(url);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            DownloadManager dm = (DownloadManager) getSystemService(Context.CONTEXT_SERVICES_SERVICE);
            if (dm == null) {
                dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            }

            if (dm != null) {
                dm.enqueue(request);
                statusText.setText("تم إرسال طلب التحميل إلى مدير التنزيلات:\n" + fileName);
                Toast.makeText(this, "بدأ التحميل", Toast.LENGTH_SHORT).show();
            } else {
                statusText.setText("تعذّر الوصول إلى مدير التنزيلات.");
            }
        } catch (Exception e) {
            statusText.setText("تعذّر بدء التحميل لهذا الرابط مباشرة.");
            Toast.makeText(this, "الرابط ليس ملفاً مباشراً للتحميل", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent != null && Intent.ACTION_SEND.equals(intent.getAction())) {
            String type = intent.getType();
            if (type != null && "text/plain".equals(type)) {
                String sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
                if (sharedText != null && !sharedText.trim().isEmpty()) {
                    String cleaned = extractFirstUrlOrText(sharedText.trim());
                    inputLink.setText(cleaned);
                    statusText.setText("تم استقبال المشاركة بنجاح من التطبيق الخارجي.");
                }
            }
        }
    }

    private String extractFirstUrlOrText(String text) {
        for (String part : text.split("\\s+")) {
            if (part.startsWith("http://") || part.startsWith("https://")) {
                return part;
            }
        }
        return text;
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && getCurrentFocus() != null) {
            imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        }
    }
}
