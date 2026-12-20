package com.family.pguard;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * 设备管理器接收器。只要用户手动授权一次，本应用就获得「锁定屏幕」的能力：
 * 到点调用 lockNow() 关掉屏幕，投影灯随之熄灭并进入待机。
 */
public class GuardAdminReceiver extends DeviceAdminReceiver {
    @Override
    public void onEnabled(Context context, Intent intent) {
        AppLog.log(context, "设备管理器已启用，熄灯待机可用");
    }

    @Override
    public void onDisabled(Context context, Intent intent) {
        AppLog.log(context, "设备管理器已停用，熄灯待机失效");
    }
}