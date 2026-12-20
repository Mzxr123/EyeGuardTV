package com.family.pguard;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 宵禁锁定页：全屏黑场，返回键无效。
 * 离开后由「守护服务心跳看门狗 + 无障碍前台监听」双重拉回，
 * 即使本页被系统回收也能靠会话状态重建，唯一出口是关机或长按维护退出。
 */
public class CurfewActivity extends Activity {

    private TextView timeView;
    private TextView hintView;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean allowLeave = false;
    private boolean testMode = false;
    private static final float DIM_LEVEL = 0.0f;   // 平时：全黑最暗
    private static final float LIT_LEVEL = 0.45f;  // 按键后临时点亮
    private static final long PREVIEW_MS = 60 * 1000;

    /** 只负责刷新文字与判断会话是否结束，不报心跳 */
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (!LockSession.active()) {
                finish();
                return;
            }
            if (!LockSession.preview && !GuardService.isBlockedNow()) {
                LockSession.endIf(LockSession.CURFEW);   // 已到解锁时间（早上或下午禁用结束）
                finish();
                return;
            }
            updateClock();
            if (testMode) {
                long left = Math.max(0, LockSession.previewDeadline - SystemClock.elapsedRealtime());
                hintView.setText("预览模式 · " + (left / 1000 + 1) + " 秒后自动退出　|　按任意键点亮画面");
            }
            h.postDelayed(this, 500);
        }
    };

    /** 只有真正在前台时才报心跳，被顶到后台立刻停 */
    private final Runnable beater = new Runnable() {
        @Override
        public void run() {
            LockSession.beat();
            h.postDelayed(this, 400);
        }
    };

    private final Runnable relaunch = new Runnable() {
        @Override
        public void run() {
            if (allowLeave) return;
            LockSession.pull(CurfewActivity.this, "页面被顶到后台");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = DIM_LEVEL;
        getWindow().setAttributes(lp);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        setContentView(R.layout.activity_curfew);
        timeView = findViewById(R.id.clock);
        hintView = findViewById(R.id.hint);

        testMode = getIntent().getBooleanExtra("test", false);
        Config.load(this);
        // 会话已经在跑（被拉回重建）就沿用，不要重新计时
        if (LockSession.kind != LockSession.CURFEW || !LockSession.active()) {
            LockSession.beginCurfew(testMode, PREVIEW_MS);
        }
        testMode = LockSession.preview;

        TextView range = findViewById(R.id.range);
        TextView titleView = findViewById(R.id.title);
        boolean afternoon = GuardService.isAfternoonBlockNow() && !GuardService.isCurfewNow();
        if (afternoon) {
            titleView.setText("快去睡午觉");
            range.setText("禁用时段 " + clock(Config.afternoonStart) + " – " + clock(Config.afternoonEnd)
                    + "\n到点自动解锁，现在不能观看");
        } else {
            titleView.setText("已锁定");
            java.util.Calendar c = java.util.Calendar.getInstance();
            int dow = c.get(java.util.Calendar.DAY_OF_WEEK);
            int start = (dow == java.util.Calendar.FRIDAY || dow == java.util.Calendar.SATURDAY)
                    ? Config.weekendStart : Config.weekdayStart;
            range.setText("锁定时段 " + clock(start) + " – 次日 " + clock(Config.morningEnd)
                    + "\n该睡觉了，本时段不能观看");
        }

        hintView.setText(testMode ? "预览模式 · 60 秒后自动退出" : "按任意键可临时看清按钮");

        final TextView power = findViewById(R.id.btn_power);

        // 点「立即关机」直奔系统关机页（厂商电源浮层），不再二次确认
        power.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 先撤掉幕布和拉回，否则会挡住电源浮层
                GuardService.suppressUntil = SystemClock.elapsedRealtime() + 180 * 1000;
                allowLeave = true;
                LockSession.end();
                AppLog.log(CurfewActivity.this, "锁定页点击立即关机，打开关机页");
                if (!PowerMenu.open(CurfewActivity.this)) {
                    ShutdownHelper.goToSleep(CurfewActivity.this);
                }
            }
        });

        TextView exit = findViewById(R.id.exit);
        exit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Toast.makeText(CurfewActivity.this, "请按住 OK 键 3 秒不放", Toast.LENGTH_SHORT).show();
            }
        });
        exit.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                GuardService.suppressUntil = SystemClock.elapsedRealtime() + 10 * 60 * 1000;
                allowLeave = true;
                LockSession.end();
                AppLog.log(CurfewActivity.this, "维护模式：守护暂停10分钟");
                finish();
                return true;
            }
        });

        try {
            startLockTask();
        } catch (Exception ignored) {
        }
        power.requestFocus();
        h.post(ticker);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // 拉回复用同一个实例：保留原来的预览/真实状态，不要被新 Intent 冲掉
        LockSession.beat();
    }

    private void updateClock() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.CHINA);
        timeView.setText(f.format(new java.util.Date()));
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(beater);
        if (allowLeave) return;
        h.removeCallbacks(relaunch);
        h.postDelayed(relaunch, 120);
    }

    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!allowLeave && LockSession.active()) {
            h.removeCallbacks(relaunch);
            h.postDelayed(relaunch, 80);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        h.removeCallbacks(relaunch);
        h.removeCallbacks(beater);
        LockSession.beat();
        h.post(beater);
        applyBrightness(DIM_LEVEL);
        allowLeave = false;
        updateClock();
    }

    private String clock(int v) {
        if (v >= 24 * 60) return "24:00";
        return String.format(java.util.Locale.CHINA, "%02d:%02d", v / 60, v % 60);
    }

    private void applyBrightness(float v) {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.screenBrightness = v;
            getWindow().setAttributes(lp);
        } catch (Exception ignored) {
        }
    }

    /** 按任意键把画面临时点亮，方便看清按钮 */
    private void flashLit() {
        applyBrightness(LIT_LEVEL);
        h.removeCallbacks(dimBack);
        h.postDelayed(dimBack, 8000);
    }

    private final Runnable dimBack = new Runnable() {
        @Override
        public void run() {
            applyBrightness(DIM_LEVEL);
        }
    };

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true;
        flashLit();
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true;
        return super.onKeyUp(keyCode, event);
    }

    @Override
    public void onBackPressed() {
        // 故意不响应返回键
    }

    @Override
    public void finish() {
        try {
            stopLockTask();
        } catch (Exception ignored) {
        }
        super.finish();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}