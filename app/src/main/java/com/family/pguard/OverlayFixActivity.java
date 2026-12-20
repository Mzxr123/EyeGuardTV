package com.family.pguard;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * 悬浮窗权限自救页。
 * 这台机器把「显示在其他应用上层」的设置页裁掉了，也没法开网络 ADB，
 * 所以这里按"从强到弱"依次尝试：
 *   ① 反射调用 AppOpsManager.setMode 直接授权（部分国产固件不校验权限）
 *   ② 逐个尝试常见的悬浮窗/AppOps 设置页组件
 *   ③ 扫描全系统跟 overlay / appops / permission 有关的设置页面，列出来让人点
 */
public class OverlayFixActivity extends Activity {

    private TextView status;
    private LinearLayout list;
    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_main);
        root.setPadding(dp(40), dp(28), dp(40), dp(28));

        TextView t = new TextView(this);
        t.setText("悬浮窗权限 · 自救");
        t.setTextColor(0xFFF2F8FB);
        t.setTextSize(26);
        root.addView(t);

        status = new TextView(this);
        status.setTextColor(0xFF6BE39B);
        status.setTextSize(14);
        status.setPadding(0, dp(10), 0, dp(16));
        root.addView(status);

        root.addView(btn("① 尝试自动授权（隐藏接口）", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean ok = autoGrant();
                refresh();
                Toast.makeText(OverlayFixActivity.this,
                        ok ? "授权成功，回首页再点一次悬浮倒计时" : "系统拒绝了自动授权", Toast.LENGTH_LONG).show();
            }
        }));

        root.addView(btn("② 尝试打开常见悬浮窗设置页", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!openKnownPages()) {
                    Toast.makeText(OverlayFixActivity.this, "这类页面都被系统裁掉了，试试③", Toast.LENGTH_LONG).show();
                }
            }
        }));

        root.addView(btn("③ 扫描全系统的权限相关页面", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                scan();
            }
        }));

        root.addView(btn("返回首页", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }));

        TextView tip = new TextView(this);
        tip.setTextColor(0xFF7C919E);
        tip.setTextSize(12);
        tip.setPadding(0, dp(12), 0, dp(6));
        tip.setText("若上面都不行，说明这台固件彻底删掉了悬浮窗权限入口，"
                + "只能用 ADB 一条命令授权：\nadb shell cmd appops set com.family.pguard SYSTEM_ALERT_WINDOW allow");
        root.addView(tip);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
        refresh();
    }

    private TextView btn(String text, View.OnClickListener l) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextColor(0xFFEAF4F8);
        v.setTextSize(17);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(22), dp(16), dp(22), dp(16));
        v.setBackgroundResource(R.drawable.tile_bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        v.setLayoutParams(lp);
        v.setClickable(true);
        v.setFocusable(true);
        v.setOnClickListener(l);
        return v;
    }

    private void refresh() {
        boolean ok = Settings.canDrawOverlays(this);
        status.setText(ok ? "● 已获得悬浮窗权限，可以去首页开启了" : "● 当前没有悬浮窗权限（系统设置页已被裁剪）");
        status.setTextColor(ok ? 0xFF6BE39B : 0xFFFFB74D);
    }

    /** ① 反射调用隐藏接口直接改 AppOps */
    private boolean autoGrant() {
        if (Build.VERSION.SDK_INT >= 23 && Settings.canDrawOverlays(this)) return true;
        int uid = Process.myUid();
        String pkg = getPackageName();
        // OP_SYSTEM_ALERT_WINDOW 在 Android 8/9 上是 24
        int[] ops = {24, 24};
        try {
            AppOpsManager aom = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            java.lang.reflect.Method m = AppOpsManager.class.getMethod(
                    "setMode", int.class, int.class, String.class, int.class);
            m.setAccessible(true);
            for (int op : ops) {
                m.invoke(aom, op, uid, pkg, 0); // 0 = MODE_ALLOWED
            }
            AppLog.log(this, "尝试反射授权悬浮窗：已调用 setMode");
        } catch (Throwable e) {
            AppLog.log(this, "反射授权悬浮窗失败: " + e);
        }
        // 有的固件要等 AppOps 刷新
        try {
            Thread.sleep(300);
        } catch (InterruptedException ignored) {
        }
        return Settings.canDrawOverlays(this);
    }

    /** ② 常见组件名硬试 */
    private boolean openKnownPages() {
        String[][] cands = {
                {"com.android.settings", "com.android.settings.Settings$DrawOverlaysSettingsActivity"},
                {"com.android.settings", "com.android.settings.Settings$AppDrawOverlaySettingsActivity"},
                {"com.android.settings", "com.android.settings.Settings$OverlaySettingsActivity"},
                {"com.android.settings", "com.android.settings.Settings$AppOpsSummaryActivity"},
                {"com.android.settings", "com.android.settings.Settings$ManageApplicationsActivity"},
                {"com.android.settings", "com.android.settings.Settings$HighPowerApplicationsActivity"},
        };
        for (String[] c : cands) {
            try {
                Intent i = new Intent();
                i.setComponent(new ComponentName(c[0], c[1]));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                AppLog.log(this, "已打开设置页: " + c[1]);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /** ③ 扫描所有 settings 类包里名字像权限页的 activity */
    private void scan() {
        list.removeAllViews();
        PackageManager pm = getPackageManager();
        List<String> hits = new ArrayList<>();
        List<PackageInfo> pkgs = pm.getInstalledPackages(PackageManager.GET_ACTIVITIES);
        for (PackageInfo pi : pkgs) {
            if (pi.activities == null) continue;
            String pn = pi.packageName.toLowerCase();
            boolean settingsLike = pn.contains("settings") || pn.contains("zhiying") || pn.contains("lenovo");
            if (!settingsLike) continue;
            for (ActivityInfo ai : pi.activities) {
                String n = ai.name.toLowerCase();
                if (n.contains("overlay") || n.contains("appops") || n.contains("float")
                        || n.contains("permission") || n.contains("draw")) {
                    hits.add(ai.packageName + "/" + ai.name);
                }
            }
        }
        AppLog.log(this, "扫描到权限相关页面 " + hits.size() + " 个");
        if (hits.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("没扫到任何相关页面，说明系统真的删干净了。");
            e.setTextColor(0xFFFFB74D);
            e.setTextSize(15);
            list.addView(e);
            return;
        }
        for (final String full : hits) {
            int idx = full.indexOf('/');
            final String pkg = full.substring(0, idx);
            final String cls = full.substring(idx + 1);
            TextView v = btn(cls.replace(pkg + ".", ""), new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    try {
                        Intent i = new Intent();
                        i.setComponent(new ComponentName(pkg, cls));
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        AppLog.log(OverlayFixActivity.this, "打开页面: " + cls);
                    } catch (Exception e) {
                        Toast.makeText(OverlayFixActivity.this, "打不开: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }
            });
            v.setTextSize(14);
            list.addView(v);
        }
    }
}
