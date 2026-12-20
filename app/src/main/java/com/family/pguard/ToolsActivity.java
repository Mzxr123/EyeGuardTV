package com.family.pguard;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

/** 把排查用的入口从首页收进来，首页只留日常要用的几项。 */
public class ToolsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tools);

        findViewById(R.id.t_log).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ToolsActivity.this, LogActivity.class));
            }
        });
        findViewById(R.id.t_debug).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ToolsActivity.this, DebugFinderActivity.class));
            }
        });
        findViewById(R.id.t_power).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(ToolsActivity.this, PowerFinderActivity.class));
            }
        });
        findViewById(R.id.t_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.t_log).requestFocus();
    }
}