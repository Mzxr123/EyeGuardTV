package com.family.pguard;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/**
 * 联想小新投影仪（ZUI 智投版）的电源浮层入口。
 * 实测：com.zhiying.powerservice / PowerActivity 会弹出
 * 蓝牙音箱 / 休眠 / 关机(长按7秒) / 重启 / 定时关机 那一排按钮。
 */
public class PowerMenu {

    public static final String PKG = "com.zhiying.powerservice";
    public static final String CLS = "com.zhiying.powerservice.PowerActivity";

    /** 其它可能存在的备用入口，主入口失效时依次尝试 */
    private static final ComponentName[] FALLBACKS = {
            new ComponentName("com.zhiying.powerservice", "com.zhiying.powerservice.KJMPowerActivity"),
            new ComponentName("com.zhiying.powerservice", "com.zhiying.powerservice.ListenActivity")
    };

    /** 直接弹出关机菜单。返回是否至少有一个入口成功打开。 */
    public static boolean open(Context ctx) {
        if (tryOpen(ctx, new ComponentName(PKG, CLS))) return true;
        for (ComponentName cn : FALLBACKS) {
            if (tryOpen(ctx, cn)) return true;
        }
        // 最后退回系统「关于本机」
        try {
            Intent i = new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            AppLog.log(ctx, "电源菜单入口失效，已退回关于本机页");
            return true;
        } catch (Exception e) {
            AppLog.log(ctx, "所有关机入口都打不开: " + e);
            return false;
        }
    }

    private static boolean tryOpen(Context ctx, ComponentName cn) {
        try {
            Intent i = new Intent();
            i.setComponent(cn);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            AppLog.log(ctx, "已打开电源菜单: " + cn.getClassName());
            return true;
        } catch (Exception e) {
            AppLog.log(ctx, "电源菜单入口不可用: " + cn.getClassName() + " / " + e);
            return false;
        }
    }
}