package com.family.pguard;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.PowerManager;
import android.os.SystemClock;

/**
 * 关机/熄灯能力，按实测可用性排优先级：
 *   1. PowerManager.goToSleep() —— 本机（联想小新100S / ZUI 智投版）实测生效，
 *      屏幕熄灭、投影灯关闭、进入待机，效果等同关机。
 *   2. 设备管理器 lockNow() —— 需要授权（本机授权页被裁剪，通常不可用）。
 *   3. 厂商电源浮层 PowerActivity —— 兜底，需要人工选「关机」并长按 OK。
 */
public class ShutdownHelper {

    public static boolean isAdminActive(Context ctx) {
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) ctx.getSystemService(Context.DEVICE_POLICY_SERVICE);
            ComponentName cn = new ComponentName(ctx, GuardAdminReceiver.class);
            return dpm != null && dpm.isAdminActive(cn);
        } catch (Exception e) {
            return false;
        }
    }

    /** 当前实际能力，用于界面显示。 */
    public static String abilityText(Context ctx) {
        return "一步熄灯待机（goToSleep，本机实测可用）";
    }

    /**
     * 一步熄灭投影：屏幕灭、投影灯关、进入待机。
     * 返回是否至少有一个通道执行成功。
     */
    public static boolean requestShutdown(Context ctx, String reason) {
        AppLog.log(ctx, "触发关机(" + reason + ")");
        if (goToSleep(ctx)) {
            AppLog.log(ctx, "已执行 goToSleep：屏幕熄灭，投影进入待机");
            return true;
        }
        if (lockNow(ctx)) {
            AppLog.log(ctx, "已执行锁屏熄灯");
            return true;
        }
        if (PowerMenu.open(ctx)) {
            AppLog.log(ctx, "系统拒绝直接熄灯，已弹出厂商电源菜单");
            return true;
        }
        AppLog.log(ctx, "没有可用的关机通道");
        return false;
    }

    /** 核心通道：直接让屏幕进入睡眠（本机实测会关掉投影灯）。 */
    public static boolean goToSleep(Context ctx) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return false;
            java.lang.reflect.Method m = PowerManager.class.getMethod("goToSleep", long.class);
            m.invoke(pm, SystemClock.uptimeMillis());
            return true;
        } catch (Throwable e) {
            AppLog.log(ctx, "goToSleep 不可用: " + e);
            return false;
        }
    }

    public static boolean lockNow(Context ctx) {
        try {
            DevicePolicyManager dpm = (DevicePolicyManager) ctx.getSystemService(Context.DEVICE_POLICY_SERVICE);
            ComponentName cn = new ComponentName(ctx, GuardAdminReceiver.class);
            if (dpm != null && dpm.isAdminActive(cn)) {
                dpm.lockNow();
                return true;
            }
        } catch (Exception e) {
            AppLog.log(ctx, "锁屏失败: " + e);
        }
        return false;
    }

    /** 兼容旧调用名。 */
    public static boolean sleepNow(Context ctx) {
        return goToSleep(ctx) || lockNow(ctx);
    }
}
