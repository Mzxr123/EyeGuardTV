package com.family.pguard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView title;
    private TextView subtitle;
    private TextView stState;
    private TextView stRule;
    private TextView stOff;
    private TextView stBoot;
    private TextView stWatch;
    private TextView stNext;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            h.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        title = findViewById(R.id.title);
        subtitle = findViewById(R.id.subtitle);
        stState = findViewById(R.id.st_state);
        stRule = findViewById(R.id.st_rule);
        stOff = findViewById(R.id.st_off);
        stBoot = findViewById(R.id.st_boot);
        stWatch = findViewById(R.id.st_watch);
        stNext = findViewById(R.id.st_next);

        String vn = "?";
        try {
            vn = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        title.setText("护眼TV");
        subtitle.setText("v" + vn);

        enableBootReceiver();

        findViewById(R.id.btn_settings).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        });
        findViewById(R.id.btn_test_lock).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, CurfewActivity.class);
                i.putExtra("test", true);
                startActivity(i);
            }
        });
        findViewById(R.id.btn_test_break).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, BreakActivity.class);
                i.putExtra("seconds", 15);
                startActivity(i);
            }
        });
        findViewById(R.id.btn_pause).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                GuardService.suppressUntil = SystemClock.elapsedRealtime() + 10 * 60 * 1000;
                LockSession.end();
                AppLog.log(MainActivity.this, "维护模式：守护暂停10分钟");
                refresh();
                Toast.makeText(MainActivity.this, "已暂停守护 10 分钟", Toast.LENGTH_SHORT).show();
            }
        });
        findViewById(R.id.btn_overlay).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleOverlay();
            }
        });
        findViewById(R.id.btn_clock).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleClock();
            }
        });
        findViewById(R.id.btn_home_relay).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean on = getSharedPreferences("pguard_cfg", MODE_PRIVATE)
                        .getBoolean("home_relay", false);
                HomeActivity.setHomeEnabled(MainActivity.this, !on);
                refresh();
                Toast.makeText(MainActivity.this,
                        !on ? "已开启：以后开机必定自启。按一下Home键试试，应回到原桌面"
                                : "已关闭桌面中继", Toast.LENGTH_LONG).show();
            }
        });
        findViewById(R.id.btn_tools).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ToolsActivity.class));
            }
        });
        findViewById(R.id.btn_settings).requestFocus();
    }

    /** 显式把开机广播接收器置为启用，防止被系统或优化软件停用。 */
    private void enableBootReceiver() {
        try {
            PackageManager pm = getPackageManager();
            pm.setComponentEnabledSetting(
                    new ComponentName(this, BootReceiver.class),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
            pm.setComponentEnabledSetting(
                    new ComponentName(this, WatchdogReceiver.class),
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP);
        } catch (Exception e) {
            AppLog.log(this, "启用自启组件失败: " + e);
        }
        WatchdogReceiver.schedule(this);
        KeepAliveJob.schedule(this);
    }


    /** 主页开关：右上角白色当前时间（24 小时制）是否显示。 */
    private void toggleClock() {
        Config.load(this);
        Config.showClock = !Config.showClock;
        Config.save(this);
        AppLog.log(this, Config.showClock ? "当前时间显示已开启" : "当前时间显示已关闭");
        refresh();
        Toast.makeText(this, Config.showClock ? "已显示当前时间" : "已关闭当前时间", Toast.LENGTH_SHORT).show();
    }

    /** 悬浮倒计时开关：优先用正规悬浮窗，没权限时自动退回免权限模式。 */
    private void toggleOverlay() {
        boolean on = getSharedPreferences("pguard_cfg", MODE_PRIVATE).getBoolean("ov", false);
        if (on) {
            getSharedPreferences("pguard_cfg", MODE_PRIVATE).edit().putBoolean("ov", false).apply();
            OverlayService.stop(this);
            AppLog.log(this, "悬浮倒计时已关闭");
            refresh();
            Toast.makeText(this, "悬浮倒计时已关闭", Toast.LENGTH_SHORT).show();
            return;
        }
        getSharedPreferences("pguard_cfg", MODE_PRIVATE).edit().putBoolean("ov", true).apply();
        OverlayService.start(this);
        AppLog.log(this, "悬浮倒计时已开启");
        refresh();
        boolean allowed = android.provider.Settings.canDrawOverlays(this);
        Toast.makeText(this, allowed ? "悬浮倒计时已开启" : "已开启（免权限模式），若没出现请看日志",
                Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Intent i = new Intent(this, GuardService.class);
        startForegroundService(i);
        refresh();
        h.removeCallbacks(ticker);
        h.postDelayed(ticker, 2000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(ticker);
    }

    private String bootInfo() {
        android.content.SharedPreferences sp = getSharedPreferences("pguard_cfg", MODE_PRIVATE);
        long t = sp.getLong("last_boot", 0);
        int n = sp.getInt("boot_count", 0);
        if (t <= 0) return "已注册，重启一次即可验证";
        String when = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(t));
        String act = sp.getString("last_boot_action", "");
        String shortAct = act.contains("BOOT") ? "开机" : (act.contains("REPLACED") ? "覆盖安装" : "系统事件");
        return "已生效 · " + shortAct + " " + when + "（累计 " + n + " 次）";
    }

    private void refresh() {
        Config.load(this);
        int w = GuardService.instance != null ? GuardService.instance.getWatchSec() : 0;
        boolean paused = SystemClock.elapsedRealtime() < GuardService.suppressUntil;

        stState.setText(paused ? "● 维护暂停中" : "● 守护运行中");
        stState.setTextColor(paused ? 0xFFFFB74D : 0xFF6BE39B);
        stRule.setText("休息：" + Config.summary());
        stOff.setText("关机：工作日 " + Config.fmt(Config.weekdayStart)
                + "　休息日 " + Config.fmt(Config.weekendStart)
                + "\n下午禁用：" + (Config.afternoonOn ? (Config.fmt(Config.afternoonStart)
                + " – " + Config.fmt(Config.afternoonEnd)) : "关")
                + "　解除锁定：" + Config.fmt(Config.morningEnd) + " 之后");
        stBoot.setText("开机自启：" + bootInfo()
                + (getSharedPreferences("pguard_cfg", MODE_PRIVATE).getBoolean("home_relay", false)
                ? "　·　桌面中继已开" : ""));
        long nextMini = Config.miniOn ? Math.max(0, Config.miniEvery * 60L - w) : Long.MAX_VALUE;
        long nextLong = Config.longOn
                ? Math.max(0, Config.longEvery * 60L - (GuardService.instance != null
                ? GuardService.instance.getLongSec() : 0)) : Long.MAX_VALUE;
        long nb = Math.min(nextMini, nextLong);
        if (nb == Long.MAX_VALUE) {
            stNext.setText("休息提醒已关闭");
        } else {
            stNext.setText(String.format(Locale.CHINA, "下次休息 %02d:%02d", nb / 60, nb % 60));
        }
        boolean ovOn = getSharedPreferences("pguard_cfg", MODE_PRIVATE).getBoolean("ov", false);
        stWatch.setText("本轮已观看 " + (w / 60) + " 分　·　悬浮倒计时 "
                + (ovOn ? (Config.ovLead == 0 ? "开（常显）" : ("开（最后 " + Config.ovLead + " 分）")) : "关"));
        android.widget.TextView ov = findViewById(R.id.btn_overlay);
        ov.setText(ovOn ? "悬浮倒计时：开" : "悬浮倒计时：关");
        android.widget.TextView ck = findViewById(R.id.btn_clock);
        ck.setText(Config.showClock ? "显示当前时间：开" : "显示当前时间：关");
        boolean relay = getSharedPreferences("pguard_cfg", MODE_PRIVATE).getBoolean("home_relay", false);
        android.widget.TextView hr = findViewById(R.id.btn_home_relay);
        hr.setText(relay ? "开机必自启（桌面中继）：开" : "开机必自启（桌面中继）：关");
    }
}