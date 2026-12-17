package com.handmedia.app;

import android.content.Intent;
import android.os.Bundle;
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
            } else {
                statusText.setText("تم استلام العنصر: " + content);
                Toast.makeText(this, "تم تأكيد العنصر بنجاح", Toast.LENGTH_SHORT).show();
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

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null && getCurrentFocus() != null) {
            imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
        }
    }
}
