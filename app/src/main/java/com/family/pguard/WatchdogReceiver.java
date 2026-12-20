package com.family.pguard;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

/**
 * 保活看门狗：每 3 分钟自检一次，发现守护服务被系统杀掉就立刻拉回来。
 * 用闹钟广播实现，不依赖无障碍权限，也不需要电池优化白名单即可尝试。
 */
public class WatchdogReceiver extends BroadcastReceiver {

    public static final String ACTION = "com.family.pguard.WATCHDOG";
    private static final long INTERVAL_MS = 60 * 1000L;

    public static volatile long lastCheck = 0;
    public static volatile int reviveCount = 0;

    @Override
    public void onReceive(Context context, Intent intent) {
        lastCheck = System.currentTimeMillis();
        if (GuardService.instance == null) {
            reviveCount++;
            AppLog.log(context, "看门狗发现守护已停止，正在自动恢复（第" + reviveCount + "次）");
            BootReceiver.startGuard(context);
        }
        if (context.getSharedPreferences("pguard_cfg", Context.MODE_PRIVATE).getBoolean("ov", false)
                && !OverlayService.running) {
            AppLog.log(context, "看门狗发现悬浮窗已停止，正在自动恢复");
            OverlayService.start(context);
        }
        schedule(context);
    }

    /** 安排下一次自检；重复调用只会覆盖同一个闹钟，不会叠加。 */
    public static void schedule(Context context) {
        try {
            AlarmManager am = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(context, WatchdogReceiver.class);
            i.setAction(ACTION);
            PendingIntent pi = PendingIntent.getBroadcast(
                    context, 1001, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long at = SystemClock.elapsedRealtime() + INTERVAL_MS;
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
            } else {
                am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi);
            }
        } catch (Exception e) {
            AppLog.log(context, "看门狗排程失败: " + e);
        }
    }
}