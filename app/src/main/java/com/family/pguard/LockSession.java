package com.family.pguard;

import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import android.os.SystemClock;

/**
 * 「锁定会话」——把锁定状态从页面里搬到守护进程里。
 *
 * 以前拉回逻辑写在 Activity 内部：页面一旦被系统回收、或被重建时丢了 test 标记，
 * 拉回就彻底失效，用户按 Home 走了就再也回不来。
 * 现在状态由本类统一持有：页面只负责每 0.5 秒报一次心跳，
 * 守护服务 + 无障碍服务发现「心跳断了」或「前台变成别家应用」就立刻把页面拉回来。
 */
public class LockSession {

    public static final int NONE = 0;
    public static final int CURFEW = 1;
    public static final int BREAK = 2;

    public static volatile int kind = NONE;
    /** 预览模式：只是看看效果，到点自动放行，不会把人一直困住 */
    public static volatile boolean preview = false;
    public static volatile long previewDeadline = 0;
    /** 页面在前台时不断刷新；停止刷新说明已经被顶到后台或被杀 */
    public static volatile long heartbeat = 0;

    public static volatile int breakSeconds = 0;
    public static volatile String breakTitle = "小憩";
    public static volatile boolean breakStrict = false;

    private static volatile long lastPull = 0;
    private static volatile long lastLog = 0;

    public static void beginCurfew(boolean isPreview, long previewMs) {
        kind = CURFEW;
        preview = isPreview;
        previewDeadline = isPreview ? SystemClock.elapsedRealtime() + previewMs : 0;
        heartbeat = SystemClock.elapsedRealtime();
        lastPull = 0;
    }

    public static void beginBreak(int seconds, String title, boolean strict) {
        kind = BREAK;
        preview = seconds <= 20;      // 首页「测试绿屏」是 15 秒，算预览
        previewDeadline = 0;
        breakSeconds = seconds;
        breakTitle = title == null ? "小憩" : title;
        breakStrict = strict;
        heartbeat = SystemClock.elapsedRealtime();
        lastPull = 0;
        GuardService.breakActive = true;
    }

    public static void end() {
        kind = NONE;
        preview = false;
        previewDeadline = 0;
        heartbeat = 0;
        GuardService.breakActive = false;
        Curtain.hide();
    }

    public static void endIf(int k) {
        if (kind == k) end();
    }

    /** 会话是否仍然有效（预览到期自动失效） */
    public static boolean active() {
        if (kind == NONE) return false;
        if (preview && previewDeadline > 0 && SystemClock.elapsedRealtime() > previewDeadline) {
            end();
            return false;
        }
        return true;
    }

    public static void beat() {
        heartbeat = SystemClock.elapsedRealtime();
    }

    /** 心跳断了多久算「页面已经不在前台」 */
    public static boolean heartbeatStale(long gapMs) {
        long hb = heartbeat;
        if (hb <= 0) return false;
        return SystemClock.elapsedRealtime() - hb > gapMs;
    }

    public static Intent relaunchIntent(Context c) {
        Intent i;
        if (kind == BREAK) {
            i = new Intent(c, BreakActivity.class);
            i.putExtra("seconds", breakSeconds);
            i.putExtra("title", breakTitle);
            i.putExtra("strict", breakStrict);
            i.putExtra("resume", true);
        } else {
            i = new Intent(c, CurfewActivity.class);
            i.putExtra("test", preview);
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP
                | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        return i;
    }

    /**
     * 把锁定页拉回前台。任何一处发现用户离开都可以调用，内部自带节流，
     * 已经在前台时是 SINGLE_TOP 复用，不会重绘、不会闪。
     */
    public static void pull(Context c, String why) {
        if (!active()) return;
        long now = SystemClock.elapsedRealtime();
        if (now < GuardService.suppressUntil) return;
        if (now - lastPull < 200) return;
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) return;   // 已经熄灯就别再唤醒
        } catch (Exception ignored) {
        }
        lastPull = now;
        try {
            c.startActivity(relaunchIntent(c));
            if (now - lastLog > 5000) {
                lastLog = now;
                AppLog.log(c, "锁定中检测到离开（" + why + "），已拉回");
            }
        } catch (Exception e) {
            AppLog.log(c, "拉回失败: " + e);
        }
    }
}