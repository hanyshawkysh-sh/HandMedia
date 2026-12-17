package com.handmedia.app;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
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
            if (content.isEmpty()) {
                statusText.setText("الصق رابطاً أو اكتب كلمة بحث أولاً.");
            } else {
                statusText.setText("تم استلام العنصر: " + content);
            }
        });

        handleIncomingIntent(getIntent());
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
                    inputLink.setText(sharedText.trim());
                    statusText.setText("تم استقبال المشاركة بنجاح من التطبيق الخارجي.");
                }
            }
        }
    }
}
