package com.family.pguard;

import android.content.Context;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * 全屏幕布。
 *
 * 这台投影仪的桌面键是系统级按键，第三方应用拦不住，锁定页被顶走的那一瞬间
 * 桌面会漏出来。幕布是一个铺满全屏的悬浮窗：只要锁定页不在最前面，
 * 就用它把整个画面盖成锁定画面——用户看到的永远是「已锁定」，
 * 桌面既看不见也点不到。锁定页回到前台后幕布立刻撤掉，不影响按钮操作。
 */
public class Curtain {

    private static View root;
    private static WindowManager wm;
    private static TextView big;
    private static TextView small;
    private static boolean attached = false;
    private static int curKind = LockSession.NONE;
    private static String lastText = "";

    private static int dp(Context c, float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                c.getResources().getDisplayMetrics());
    }

    public static synchronized void show(Context c, int kind) {
        curKind = kind;
        if (attached && root != null) {
            paint(c, kind);
            return;
        }
        try {
            WindowManager w = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
            if (w == null) return;
            int type;
            if (Build.VERSION.SDK_INT >= 26 && Settings.canDrawOverlays(c)) {
                type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
            } else {
                type = 2005; // 兜底：免权限 TOAST 窗口
            }
            LinearLayout box = new LinearLayout(c);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            box.setPadding(dp(c, 40), dp(c, 40), dp(c, 40), dp(c, 40));

            big = new TextView(c);
            big.setTextSize(46);
            big.setTypeface(Typeface.DEFAULT_BOLD);
            big.setGravity(Gravity.CENTER);

            small = new TextView(c);
            small.setTextSize(20);
            small.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            sp.topMargin = dp(c, 18);

            box.addView(big);
            box.addView(small, sp);
            paint(c, kind);

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    type,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                            | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
                    PixelFormat.OPAQUE);
            w.addView(box, lp);
            root = box;
            wm = w;
            attached = true;
        } catch (Exception e) {
            AppLog.log(c, "幕布挂载失败: " + e);
        }
    }

    private static void paint(Context c, int kind) {
        if (big == null || small == null) return;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(kind == LockSession.BREAK ? 0xFF1B7A41 : 0xFF05070A);
        if (root != null) root.setBackground(bg);
        if (kind == LockSession.BREAK) {
            big.setTextColor(0xFFFFFFFF);
            small.setTextColor(0xD9FFFFFF);
            big.setText("休息中");
            small.setText("看看远处，眨眨眼睛");
        } else {
            big.setTextColor(0xFFFF6B6B);
            small.setTextColor(0xFFA7B8C2);
            big.setText("已锁定");
            small.setText("该睡觉了，本时段不能观看");
        }
    }

    /** 每 200 毫秒被守护服务叫一次，只在文字变化时才刷新 */
    public static synchronized void tick(Context c) {
        if (!attached) return;
        if (curKind == LockSession.NONE) {
            curKind = LockSession.kind;
            paint(c, curKind);
        }
        if (curKind == LockSession.BREAK) {
            int left = Math.max(0, LockSession.breakSeconds);
            String t = String.format(Locale.CHINA, "%02d:%02d", left / 60, left % 60);
            if (!t.equals(lastText)) {
                lastText = t;
                small.setText("看看远处，眨眨眼睛　" + t);
            }
        }
    }

    public static synchronized void hide() {
        if (!attached) return;
        attached = false;
        curKind = LockSession.NONE;
        lastText = "";
        try {
            if (wm != null && root != null) wm.removeViewImmediate(root);
        } catch (Exception ignored) {
        }
        root = null;
        wm = null;
        big = null;
        small = null;
    }
}