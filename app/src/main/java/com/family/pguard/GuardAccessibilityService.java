package com.family.pguard;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;

public class GuardAccessibilityService extends AccessibilityService {

    public static volatile GuardAccessibilityService instance;
    /** 最近一次到前台的包名，供守护服务判断用户是否离开了锁定页 */
    public static volatile String topPkg = null;

    private final Handler h = new Handler(Looper.getMainLooper());
    private boolean searching = false;
    private int stage = 0; // 0=找关机项 1=找确认项
    private long deadline = 0;
    private long lastScan = 0;

    private static final String[] OFF_TEXTS = {"关机", "关闭电源", "Power off", "Shut down", "Shutdown"};
    private static final String[] OK_TEXTS = {"确定", "确认", "是", "好", "OK", "Yes", "Confirm"};

    @Override
    protected void onServiceConnected() {
        instance = this;
        AppLog.log(this, "无障碍服务已连接，顺手检查并拉起守护服务");
        // 系统重新绑定无障碍（例如被清理后恢复、开机绑定）时，把整套守护一起拉起来
        try { Revive.ensureAll(this); } catch (Exception e) { AppLog.log(this, "无障碍联动启动失败: " + e); }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (searching) h.post(scanTask);

        // 锁定期间：一旦有别的 App 抢到前台（按 Home 回桌面、切到别的应用），
        // 立刻把锁定页拉回来。事件驱动比定时器快，肉眼几乎看不到桌面。
        if (event != null && event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            CharSequence cs = event.getPackageName();
            String pkg = cs == null ? null : cs.toString();
            if (pkg != null) {
                // 音量条、Toast、系统弹窗等瞬时窗口（com.android.systemui / android）不是真正的"当前应用"，
                // 不覆盖 topPkg，否则全屏播放视频时来一条提示就会把当前应用误判成系统界面、时钟被误隐藏
                boolean transientPkg = pkg.equals("android") || pkg.startsWith("com.android.systemui")
                        || pkg.equals("com.android");
                if (!transientPkg) topPkg = pkg;
                if (LockSession.active()
                        && !pkg.equals(getPackageName())
                        && !pkg.startsWith("android")
                        && !pkg.startsWith("com.android.systemui")) {
                    h.removeCallbacks(pullTask);
                    h.postDelayed(pullTask, 60);
                }
            }
        }
    }

    private final Runnable pullTask = new Runnable() {
        @Override
        public void run() {
            LockSession.pull(GuardAccessibilityService.this, "无障碍发现切走");
        }
    };

    @Override
    public void onInterrupt() {
    }

    @Override
    public boolean onUnbind(Intent intent) {
        instance = null;
        searching = false;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        instance = null;
        searching = false;
        super.onDestroy();
    }

    public void beginShutdownSequence() {
        boolean ok = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG);
        AppLog.log(this, "弹出电源菜单: " + (ok ? "成功" : "失败"));
        stage = 0;
        searching = true;
        deadline = SystemClock.elapsedRealtime() + 12000;
        h.removeCallbacks(scanTask);
        h.postDelayed(scanTask, 700);
    }

    private final Runnable scanTask = new Runnable() {
        @Override
        public void run() {
            if (!searching) return;
            long now = SystemClock.elapsedRealtime();
            if (now > deadline) {
                searching = false;
                AppLog.log(GuardAccessibilityService.this, "关机菜单扫描超时(未找到关机项)");
                return;
            }
            if (now - lastScan < 400) {
                h.postDelayed(this, 400);
                return;
            }
            lastScan = now;
            try {
                scanOnce();
            } catch (Exception e) {
                AppLog.log(GuardAccessibilityService.this, "扫描异常: " + e);
            }
            if (searching) h.postDelayed(this, 500);
        }
    };

    private void scanOnce() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        if (stage == 0) {
            AccessibilityNodeInfo off = findExact(root, OFF_TEXTS);
            if (off != null) {
                boolean clicked = click(off);
                AppLog.log(this, "点击关机项: " + (clicked ? "成功" : "失败"));
                if (clicked) {
                    stage = 1;
                    deadline = SystemClock.elapsedRealtime() + 8000;
                }
            }
        } else {
            AccessibilityNodeInfo ok = findExact(root, OK_TEXTS);
            if (ok != null) {
                boolean clicked = click(ok);
                AppLog.log(this, "点击确认项: " + (clicked ? "成功" : "失败"));
                if (clicked) searching = false;
            } else {
                AccessibilityNodeInfo off = findExact(root, OFF_TEXTS);
                if (off == null) {
                    searching = false;
                    AppLog.log(this, "电源菜单已消失(可能已执行关机)");
                }
            }
        }
    }

    private AccessibilityNodeInfo findExact(AccessibilityNodeInfo root, String[] texts) {
        for (String t : texts) {
            List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(t);
            if (list == null) continue;
            for (AccessibilityNodeInfo n : list) {
                CharSequence cs = n.getText();
                if (cs == null) continue;
                String s = cs.toString().trim();
                if (s.equalsIgnoreCase(t)) return n;
            }
        }
        return null;
    }

    private boolean click(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo n = node;
        int depth = 0;
        while (n != null && depth < 6) {
            if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
            n = n.getParent();
            depth++;
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}