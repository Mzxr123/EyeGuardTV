package com.family.pguard;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.Locale;

public class BreakActivity extends Activity {

    private int remaining;
    private boolean strict;
    private TextView countdown;
    private TextView titleView;
    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean leaving = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            remaining--;
            LockSession.breakSeconds = remaining;
            if (remaining <= 0) {
                finish();
                return;
            }
            update();
            h.postDelayed(this, 1000);
        }
    };

    /** 在前台才报心跳，被顶到后台立刻停，守护服务据此判断要不要拉回 */
    private final Runnable beater = new Runnable() {
        @Override
        public void run() {
            LockSession.beat();
            h.postDelayed(this, 400);
        }
    };

    private final Runnable pullBack = new Runnable() {
        @Override
        public void run() {
            if (leaving) return;
            LockSession.breakSeconds = remaining;
            LockSession.pull(BreakActivity.this, "休息页被顶到后台");
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent in = getIntent();
        boolean resume = in.getBooleanExtra("resume", false);
        boolean reuse = resume && LockSession.kind == LockSession.BREAK;
        remaining = reuse ? LockSession.breakSeconds : in.getIntExtra("seconds", Config.miniDur * 60);
        strict = reuse ? LockSession.breakStrict : in.getBooleanExtra("strict", false);
        if (remaining <= 0) remaining = 120;
        String title = reuse ? LockSession.breakTitle : in.getStringExtra("title");
        if (title == null) title = "小憩";

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        setContentView(R.layout.activity_break);

        titleView = findViewById(R.id.break_title);
        countdown = findViewById(R.id.countdown);
        TextView skip = findViewById(R.id.skip);

        titleView.setText(title + "时间");
        LockSession.beginBreak(remaining, title, strict);

        if (strict) {
            skip.setVisibility(View.GONE);
        } else {
            skip.setVisibility(View.VISIBLE);
            skip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    finish();
                }
            });
            skip.requestFocus();
        }
        try {
            startLockTask();
        } catch (Exception ignored) {
        }
        update();
        h.postDelayed(ticker, 1000);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        LockSession.beat();
    }

    private void update() {
        countdown.setText(String.format(Locale.CHINA, "%02d:%02d", remaining / 60, remaining % 60));
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) return true;
        if (strict) return true; // 严格模式：所有按键无效，只能等倒计时结束
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(beater);
        if (leaving) return;
        h.removeCallbacks(pullBack);
        h.postDelayed(pullBack, 120);
    }

    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (!leaving && LockSession.active()) {
            h.removeCallbacks(pullBack);
            h.postDelayed(pullBack, 80);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        h.removeCallbacks(pullBack);
        h.removeCallbacks(beater);
        LockSession.beat();
        h.post(beater);
    }

    @Override
    public void finish() {
        leaving = true;
        h.removeCallbacks(pullBack);
        LockSession.endIf(LockSession.BREAK);
        try {
            stopLockTask();
        } catch (Exception ignored) {
        }
        super.finish();
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        LockSession.endIf(LockSession.BREAK);
        super.onDestroy();
    }
}