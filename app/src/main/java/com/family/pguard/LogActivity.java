package com.family.pguard;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

public class LogActivity extends Activity {

    private TextView logText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_log);
        logText = findViewById(R.id.log_text);
        findViewById(R.id.btn_refresh_log).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load();
            }
        });
        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        load();
    }

    private void load() {
        String s = AppLog.read(this);
        logText.setText(s == null || s.trim().isEmpty() ? "(暂无日志)" : s);
    }
}