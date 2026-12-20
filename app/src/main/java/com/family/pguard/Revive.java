package com.family.pguard;

import android.content.Context;
import android.provider.Settings;

/**
 * 统一的"把所有守护组件拉起来"入口。
 * 开机广播、无障碍服务被系统重新连接、看门狗、外部 shell 唤醒都走这里。
 */
public class Revive {

    public static void ensureAll(Context ctx) {
        if (ctx == null) return;
        Context c = ctx.getApplicationContext();
        try { BootReceiver.startGuard(c); } catch (Exception ignored) {}
        try { GuardService2.start(c); } catch (Exception ignored) {}
        try { WatchdogReceiver.schedule(c); } catch (Exception ignored) {}
        try { KeepAliveJob.schedule(c); KeepAliveJob.schedule2(c); } catch (Exception ignored) {}
        try {
            if (c.getSharedPreferences("pguard_cfg", Context.MODE_PRIVATE).getBoolean("ov", false)
                    && Settings.canDrawOverlays(c) && !OverlayService.running) {
                OverlayService.start(c);
            }
        } catch (Exception ignored) {}
    }
}
