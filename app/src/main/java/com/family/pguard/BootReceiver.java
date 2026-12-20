package com.family.pguard;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 开机自启：开机 / 快速开机 / 覆盖安装 / 时间被修改 后，自动把守护服务拉起来。
 * 同时注册 JobScheduler 持久化任务作为第二条通道。
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? "unknown" : intent.getAction();
        boolean realBoot = action == null || action.contains("BOOT")
                || action.equals(Intent.ACTION_REBOOT);

        AppLog.log(context, "收到自启广播: " + action);

        android.content.SharedPreferences sp =
                context.getSharedPreferences("pguard_cfg", Context.MODE_PRIVATE);
        if (realBoot) {
            // 关键：必须在拉起服务之前把「计时清零」标记写好。
            // 服务可能已在运行，光改落盘的数值没用，它内存里的计数会再写回来。
            sp.edit()
                    .putBoolean("reset_watch", true)
                    .putInt("since_mini", 0)
                    .putInt("since_long", 0)
                    .putLong("since_stamp", System.currentTimeMillis())
                    .putLong("last_boot", System.currentTimeMillis())
                    .putString("last_boot_action", action == null ? "" : action)
                    .putInt("boot_count", sp.getInt("boot_count", 0) + 1)
                    .apply();
        } else {
            // 时间校正、U盘挂载等只算"被唤醒"，不要覆盖开机记录
            sp.edit().putLong("last_wake", System.currentTimeMillis()).apply();
        }

        Config.load(context);
        Revive.ensureAll(context);

        // 开机能看见的凭据：右下角闪一句提示，证明是"自己起来的"，不是用户点开的
        if (realBoot) {
            final String t = new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date());
            final Context c = context.getApplicationContext();
            new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        Toast.makeText(c, "护眼TV 已自动启动 " + t, Toast.LENGTH_LONG).show();
                    } catch (Exception ignored) {
                    }
                }
            }, 4000);
        }
    }

    public static void startGuard(Context context) {
        Intent i = new Intent(context, GuardService.class);
        try {
            context.startForegroundService(i);
        } catch (Exception e) {
            try {
                context.startService(i);
            } catch (Exception e2) {
                AppLog.log(context, "自启失败: " + e2);
            }
        }
    }
}
