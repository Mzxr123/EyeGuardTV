package com.family.pguard;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.widget.Toast;

import java.util.List;

/**
 * 「桌面中继」——最强的开机自启手段。
 * 系统在开机时一定会启动默认桌面（HOME），这条路径不受厂商的自启动名单限制。
 * 本页面注册成 HOME 候选：开机 / 按 Home 键时系统会先启动它，
 * 它拉起守护服务后立刻把画面转交给投影仪原本的桌面，用户看不出区别。
 * 默认不启用，需要用户在首页手动打开；一旦转发失败会自动把自己关掉，避免卡死。
 */
public class HomeActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLog.log(this, "桌面中继被系统启动（开机或按了Home）");
        BootReceiver.startGuard(this);
        GuardService2.start(this);
        WatchdogReceiver.schedule(this);
        KeepAliveJob.schedule(this);

        // 锁定期间按 Home：绝不把画面交回桌面，直接把锁定页顶回来
        if (LockSession.active()) {
            LockSession.pull(this, "锁定时按了Home");
            finish();
            return;
        }

        // 已经过了关机时间（含刚开机、待机唤醒后按 Home）：
        // 直接顶到锁定页，绝不把桌面交出去。这是"超时开机还能用"的兜底。
        Config.load(this);
        if (GuardService.isBlockedNow()) {
            AppLog.log(this, "桌面中继发现处于禁看时段，直接锁定");
            LockSession.beginCurfew(false, 0);
            try {
                Intent lock = new Intent(this, CurfewActivity.class);
                lock.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                startActivity(lock);
            } catch (Exception e) {
                AppLog.log(this, "锁定页无法弹出: " + e);
            }
            finish();
            return;
        }

        getSharedPreferences("pguard_cfg", MODE_PRIVATE).edit()
                .putLong("last_boot", System.currentTimeMillis())
                .putString("last_boot_action", "HOME 中继")
                .putInt("boot_count", getSharedPreferences("pguard_cfg", MODE_PRIVATE)
                        .getInt("boot_count", 0) + 1)
                .apply();

        if (!forwardToRealHome()) {
            // 找不到别的桌面就把自己撤掉，绝不把用户困在空白页
            setHomeEnabled(this, false);
            Toast.makeText(this, "找不到原桌面，已自动关闭桌面中继", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        finish();
    }

    private boolean forwardToRealHome() {
        PackageManager pm = getPackageManager();
        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> all = pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY);
        String target = getSharedPreferences("pguard_cfg", MODE_PRIVATE).getString("real_home", null);

        // 优先用上次记住的原桌面
        if (target != null) {
            try {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_HOME);
                i.setComponent(ComponentName.unflattenFromString(target));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return true;
            } catch (Exception ignored) {
            }
        }
        for (ResolveInfo ri : all) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            if (pkg.equals("android")) continue;   // 系统的 ResolverActivity，跳过
            try {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_HOME);
                i.setComponent(new ComponentName(pkg, ri.activityInfo.name));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                getSharedPreferences("pguard_cfg", MODE_PRIVATE).edit()
                        .putString("real_home", pkg + "/" + ri.activityInfo.name).apply();
                AppLog.log(this, "已把桌面转交给 " + pkg);
                return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /** 开关桌面中继组件 */
    public static void setHomeEnabled(Activity a, boolean on) {
        try {
            a.getPackageManager().setComponentEnabledSetting(
                    new ComponentName(a, HomeActivity.class),
                    on ? PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                            : PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP);
            a.getSharedPreferences("pguard_cfg", MODE_PRIVATE).edit().putBoolean("home_relay", on).apply();
            AppLog.log(a, on ? "桌面中继已开启（开机必定自启）" : "桌面中继已关闭");
        } catch (Exception e) {
            AppLog.log(a, "桌面中继开关失败: " + e);
        }
    }
}
