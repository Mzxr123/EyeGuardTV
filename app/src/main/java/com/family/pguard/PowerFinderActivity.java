package com.family.pguard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 电源入口探测器：扫描系统里所有名字像「电源/关机/重启/定时」的页面并逐个列出，
 * 逐个点击试，哪个能弹出联想的关机菜单，就把它告诉开发者写死进「去关机」。
 */
public class PowerFinderActivity extends Activity {

    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.parseColor("#FF101418"));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(40, 30, 40, 40);
        sv.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);

        TextView t = new TextView(this);
        t.setText("电源入口探测器\n下面每一行都是一个系统页面，用遥控器逐个点，看哪个能弹出「蓝牙音箱/休眠/关机/重启/定时关机」那个菜单。找到后把那一行的名字记下来发给开发者。");
        t.setTextColor(Color.parseColor("#FFB0BEC5"));
        t.setTextSize(15);
        t.setPadding(0, 0, 0, 24);
        list.addView(t);

        addButton("① 标准：设置-关于本机", new Runnable() {
            @Override
            public void run() {
                launch(new Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS), "标准关于本机");
            }
        });
        addButton("② 标准：电源菜单 Intent", new Runnable() {
            @Override
            public void run() {
                try {
                    Class<?> c = Class.forName("android.content.Intent");
                    java.lang.reflect.Field f = c.getField("ACTION_REQUEST_SHUTDOWN");
                    Intent i = new Intent((String) f.get(null));
                    i.putExtra("android.intent.extra.KEY_CONFIRM", false);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                    toast("已发送关机请求，看是否弹窗");
                } catch (Exception e) {
                    toast("系统不让第三方发关机请求");
                }
            }
        });

        scan();
    }

    private void scan() {
        final List<String[]> found = new ArrayList<>();
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            List<PackageInfo> pkgs = pm.getInstalledPackages(android.content.pm.PackageManager.GET_ACTIVITIES);
            for (PackageInfo pi : pkgs) {
                if (pi.activities == null) continue;
                for (ActivityInfo ai : pi.activities) {
                    String full = ai.name == null ? "" : ai.name.toLowerCase(Locale.ROOT);
                    String pkg = ai.packageName == null ? "" : ai.packageName.toLowerCase(Locale.ROOT);
                    int score = 0;
                    if (full.contains("power")) score += 5;
                    if (full.contains("shutdown") || full.contains("shut_down")) score += 5;
                    if (full.contains("reboot") || full.contains("restart")) score += 4;
                    if (full.contains("sleep") || full.contains("standby")) score += 4;
                    if (full.contains("timer")) score += 3;
                    if (full.contains("powermenu") || full.contains("power_menu")) score += 8;
                    if (pkg.contains("lenovo")) score += 2;
                    if (pkg.contains("systemui")) score += 1;
                    if (score >= 3) {
                        found.add(new String[]{String.valueOf(score), ai.packageName, ai.name});
                    }
                }
            }
        } catch (Exception e) {
            toast("扫描失败: " + e);
        }
        Collections.sort(found, new Comparator<String[]>() {
            @Override
            public int compare(String[] a, String[] b) {
                return Integer.parseInt(b[0]) - Integer.parseInt(a[0]);
            }
        });

        TextView head = new TextView(this);
        head.setText("共找到 " + found.size() + " 个候选入口（按可疑度排序）：");
        head.setTextColor(Color.parseColor("#FF4CAF50"));
        head.setTextSize(16);
        head.setPadding(0, 30, 0, 12);
        list.addView(head);

        int shown = 0;
        for (final String[] row : found) {
            if (shown++ >= 40) break;
            String shortName = row[2];
            if (shortName.lastIndexOf('.') > 0) shortName = shortName.substring(shortName.lastIndexOf('.') + 1);
            addButton(row[1] + "\n" + shortName, new Runnable() {
                @Override
                public void run() {
                    ComponentName cn = new ComponentName(row[1], row[2]);
                    Intent i = new Intent();
                    i.setComponent(cn);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    launch(i, row[1] + "/" + row[2]);
                }
            });
        }
        if (found.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("没有扫描到候选入口。说明关机菜单是由遥控器电源键直接触发的系统浮层，应用无法调用。");
            none.setTextColor(Color.parseColor("#FFE57373"));
            none.setTextSize(15);
            list.addView(none);
        }
    }

    private void launch(Intent i, String label) {
        try {
            startActivity(i);
            AppLog.log(this, "打开电源入口: " + label);
            toast("已打开，看有没有关机菜单");
        } catch (Exception e) {
            AppLog.log(this, "打不开: " + label + " / " + e);
            toast("打不开：" + label);
        }
    }

    private void addButton(String text, final Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = 6;
        list.addView(b, lp);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}