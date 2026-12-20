package com.family.pguard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 工厂/调试入口探测器。
 * 这台机器把无障碍、自启动、电池优化、悬浮窗、设备管理器授权页全裁掉了，
 * 但出厂测试工具（com.newlink.tvtestingtools 等）通常还在，里面常带
 * 「ADB 开关 / 网络调试 / 老化测试」，打开 ADB 后其余权限就能一条命令解决。
 */
public class DebugFinderActivity extends Activity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.parseColor("#FF101418"));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(40, 30, 40, 40);
        sv.addView(list);
        setContentView(sv);

        TextView t = new TextView(this);
        t.setText("工厂/调试入口探测器\n下面这些是系统里的出厂测试、工程模式页面。用遥控器逐个点开，"
                + "重点找带「ADB」「调试」「USB」「网络调试」「自启动」字样的开关。"
                + "找到 ADB 开关并打开后，剩下的权限都能用电脑一条命令解决。");
        t.setTextColor(Color.parseColor("#FFB0BEC5"));
        t.setTextSize(15);
        t.setPadding(0, 0, 0, 24);
        list.addView(t);

        List<String> hits = scan();
        if (hits.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("没扫到相关页面。");
            e.setTextColor(Color.parseColor("#FFFFB74D"));
            e.setTextSize(16);
            list.addView(e);
        }
        for (String full : hits) {
            int i = full.indexOf('/');
            final String pkg = full.substring(0, i);
            final String cls = full.substring(i + 1);
            TextView row = new TextView(this);
            row.setText(pkg + "\n" + cls);
            row.setTextColor(Color.parseColor("#FFEAF4F8"));
            row.setTextSize(14);
            row.setPadding(28, 22, 28, 22);
            row.setBackgroundResource(R.drawable.tile_bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = 14;
            row.setLayoutParams(lp);
            row.setFocusable(true);
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    try {
                        Intent i = new Intent();
                        i.setComponent(new ComponentName(pkg, cls));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        AppLog.log(DebugFinderActivity.this, "打开工程页: " + cls);
                    } catch (Exception e) {
                        Toast.makeText(DebugFinderActivity.this, "打不开: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                    }
                }
            });
            list.addView(row);
        }

        TextView back = new TextView(this);
        back.setText("返回");
        back.setTextColor(Color.parseColor("#FFEAF4F8"));
        back.setTextSize(17);
        back.setPadding(28, 22, 28, 22);
        back.setBackgroundResource(R.drawable.tile_bg_accent);
        back.setFocusable(true);
        back.setClickable(true);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        list.addView(back);
    }

    private List<String> scan() {
        List<String> out = new ArrayList<>();
        PackageManager pm = getPackageManager();
        for (PackageInfo pi : pm.getInstalledPackages(PackageManager.GET_ACTIVITIES)) {
            if (pi.activities == null) continue;
            String pn = pi.packageName.toLowerCase();
            boolean interesting = pn.contains("tvtesting") || pn.contains("provision")
                    || pn.contains("factory") || pn.contains("engineer") || pn.contains("aging")
                    || pn.contains("settings") || pn.contains("zhiying") || pn.contains("newlink");
            if (!interesting) continue;
            for (ActivityInfo ai : pi.activities) {
                String n = ai.name.toLowerCase();
                if (n.contains("adb") || n.contains("debug") || n.contains("factory")
                        || n.contains("engineer") || n.contains("test") || n.contains("aging")
                        || n.contains("develop") || n.contains("usb") || n.contains("autostart")
                        || n.contains("boot") || n.contains("main")) {
                    out.add(ai.packageName + "/" + ai.name);
                }
            }
        }
        return out;
    }
}
