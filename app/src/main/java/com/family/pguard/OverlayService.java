package com.family.pguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Locale;

/**
 * 顶部悬浮（两个独立小窗）：
 *   1) 当前时间：屏幕右上角，白色 24 小时制大数字（与剩余时间同字号）。
 *      桌面（Aerial / 原桌面）不显示；系统级应用（系统设置、电源菜单等 FLAG_SYSTEM 包）也不显示；其余应用一直显示。
 *   2) 剩余时间：屏幕正上方居中，红色数字（只在休息快到时出现，或设置成一直显示）。
 * 判断"当前前台应用"：无障碍当前活动窗口为主，UsageStats 事件、最近窗口事件兜底；
 * 查不到前台时按桌面处理（隐藏时钟），宁可在极短暂时刻不显示，也不在桌面上露出时钟。
 */
public class OverlayService extends Service {

    public static volatile boolean running = false;
    private static final String CH_ID = "ov";

    /** Aerial 桌面、联想原桌面：这两个桌面页不显示当前时间 */
    private static final String PKG_AERIAL = "app.orchard.tv";
    private static final String PKG_STOCK = "com.lenovo.stv.ailauncher";

    private WindowManager wm;
    private WindowManager.LayoutParams wpClock;
    private WindowManager.LayoutParams wpLabel;
    private TextView clock;
    private TextView label;
    private int reattachCount = 0;
    private boolean allowedOverlay = false;
    private boolean clockNow = false;
    private boolean countNow = false;
    // 识别不到前台时宁可隐藏，也不在桌面上露出时钟（开机/被强停后刚拉起时常有一小段识别不到前台）
    private boolean lastHideClock = true;
    private String lastLoggedFg = "";
    private String lastGoodFg = null;
    private long lastReviveTry = 0;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            update();
            h.postDelayed(this, 1000);
        }
    };

    public static void start(Context ctx) {
        try {
            ctx.startService(new Intent(ctx, OverlayService.class));
        } catch (Exception e) {
            AppLog.log(ctx, "悬浮窗启动失败: " + e);
        }
    }

    public static void stop(Context ctx) {
        try {
            ctx.stopService(new Intent(ctx, OverlayService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        running = true;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH_ID, "悬浮倒计时", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CH_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("顶部时间与倒计时已开启")
                .setOngoing(true)
                .build();
        n.flags |= Notification.FLAG_NO_CLEAR;
        startForeground(2, n);

        if (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this)) {
            allowedOverlay = true;
        } else {
            autoGrant();
            allowedOverlay = Settings.canDrawOverlays(this);
        }
        AppLog.log(this, allowedOverlay ? "悬浮窗模式：正规权限" : "悬浮窗模式：免权限 TOAST");

        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        addWindows();
        h.post(ticker);
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    /** 当前时间：白色加粗大号，24 小时制，和剩余时间同字号 */
    private TextView buildClock() {
        TextView t = new TextView(this);
        t.setTextColor(0xFFFFFFFF);
        t.setTextSize(48);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        t.setShadowLayer(dp(5), 0, dp(1), 0xE6000000);
        t.setText(hhmm());
        return t;
    }

    /** 距下次休息的剩余时间：只显示数字，红色加粗大号 */
    private TextView buildCountdown() {
        TextView t = new TextView(this);
        t.setTextColor(0xFFE0192B);
        t.setTextSize(48);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setShadowLayer(dp(5), 0, dp(1), 0xE6000000);
        t.setText("--:--");
        return t;
    }

    private WindowManager.LayoutParams makeParams(int gravity, int widthPx, int xPx, int yPx) {
        int type;
        int flags;
        if (allowedOverlay) {
            type = Build.VERSION.SDK_INT >= 26
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        } else {
            type = 2005; // TYPE_TOAST
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        }
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                widthPx,
                WindowManager.LayoutParams.WRAP_CONTENT,
                type, flags, PixelFormat.TRANSLUCENT);
        p.gravity = gravity;
        p.x = xPx;
        p.y = yPx;
        return p;
    }

    private void addWindows() {
        clock = buildClock();
        label = buildCountdown();
        // 右上角：距右边缘 30dp、距顶部 12dp
        wpClock = makeParams(Gravity.TOP | Gravity.END, WindowManager.LayoutParams.WRAP_CONTENT, dp(30), dp(12));
        // 正上方居中：红色剩余时间
        wpLabel = makeParams(Gravity.TOP | Gravity.CENTER_HORIZONTAL, dp(420), 0, dp(12));
        try {
            wm.addView(label, wpLabel);
            wm.addView(clock, wpClock);
            AppLog.log(this, "顶部悬浮窗口已建立（时间在右上角，剩余时间在正上方居中）");
        } catch (Exception e) {
            AppLog.log(this, "悬浮窗添加失败: " + e);
            stopSelf();
            return;
        }
    }

    /** 窗口掉线就原地补挂（先撤再挂，肉眼只闪一帧） */
    private void reattach() {
        if (wm == null) return;
        boolean fixed = false;
        if (label != null && label.getWindowToken() == null) {
            try {
                wm.removeViewImmediate(label);
            } catch (Exception ignored) {
            }
            try {
                wm.addView(label, wpLabel);
                fixed = true;
            } catch (Exception e) {
                AppLog.log(this, "倒计时窗补挂失败: " + e);
            }
        }
        if (clock != null && clock.getWindowToken() == null) {
            try {
                wm.removeViewImmediate(clock);
            } catch (Exception ignored) {
            }
            try {
                wm.addView(clock, wpClock);
                fixed = true;
            } catch (Exception e) {
                AppLog.log(this, "时间窗补挂失败: " + e);
            }
        }
        if (fixed) {
            reattachCount++;
            if (reattachCount <= 3 || reattachCount % 30 == 0) {
                AppLog.log(this, "悬浮窗补挂成功（第 " + reattachCount + " 次）");
            }
        }
        applyVisibility();
    }

    private void applyVisibility() {
        if (clock != null) clock.setVisibility(clockNow ? View.VISIBLE : View.GONE);
        if (label != null) label.setVisibility(countNow ? View.VISIBLE : View.GONE);
    }

    private String hhmm() {
        Calendar c = Calendar.getInstance();
        return String.format(Locale.CHINA, "%02d:%02d",
                c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }

    private String hms(long sec) {
        if (sec < 0) sec = 0;
        long hh = sec / 3600, mm = (sec % 3600) / 60, ss = sec % 60;
        if (hh > 0) return String.format(Locale.CHINA, "%d:%02d:%02d", hh, mm, ss);
        return String.format(Locale.CHINA, "%02d:%02d", mm, ss);
    }

    /** 是否是桌面（Aerial 或联想原桌面）；本应用自己的包不算桌面 */
    private boolean isDesktopPkg(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        if (pkg.equals(getPackageName())) return false;
        if (pkg.equals(PKG_AERIAL) || pkg.equals(PKG_STOCK)) return true;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            PackageManager pm = getPackageManager();
            java.util.List<android.content.pm.ResolveInfo> list = pm.queryIntentActivities(i, 0);
            if (list != null) {
                for (android.content.pm.ResolveInfo r : list) {
                    if (r != null && r.activityInfo != null && pkg.equals(r.activityInfo.packageName)) return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    /** 是否是系统级应用（系统设置、电源菜单、系统界面等系统包） */
    private boolean isSystemPkg(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        if (pkg.equals(getPackageName())) return false;
        if (pkg.equals("android") || pkg.equals("com.android.systemui") || pkg.startsWith("com.android.systemui.")) return true;
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** 取当前前台包名：无障碍当前活动窗口为主，UsageStats 事件、最近窗口事件兜底；取不到返回 null */
    private String detectForegroundPkg() {
        try {
            GuardAccessibilityService as = GuardAccessibilityService.instance;
            if (as != null) {
                AccessibilityNodeInfo root = as.getRootInActiveWindow();
                if (root != null) {
                    CharSequence p = root.getPackageName();
                    if (p != null && p.length() > 0) {
                        String rootPkg = p.toString();
                        // 音量条/状态栏/系统 Toast（systemui、android）这类瞬时浮层：不算切换应用，继续用下层应用判断
                        boolean transientSysUi = rootPkg.equals("com.android.systemui")
                                || rootPkg.startsWith("com.android.systemui.")
                                || rootPkg.equals("android");
                        if (!transientSysUi) return rootPkg;
                    }
                }
                // 根节点偶尔拿不到时，改看无障碍窗口列表里当前激活的应用窗口
                java.util.List<AccessibilityWindowInfo> wins = as.getWindows();
                if (wins != null) {
                    for (AccessibilityWindowInfo w : wins) {
                        if (w == null || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || !w.isActive()) continue;
                        AccessibilityNodeInfo r = w.getRoot();
                        if (r == null) continue;
                        CharSequence p2 = r.getPackageName();
                        if (p2 != null && p2.length() > 0) {
                            String wp = p2.toString();
                            if (!wp.equals("com.android.systemui") && !wp.startsWith("com.android.systemui.")
                                    && !wp.equals("android")) return wp;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm != null) {
                long now = System.currentTimeMillis();
                // 回看 12 小时取最后一次「切到前台」事件：全屏看视频时不会有新的切换事件，
                // 窗口太短（之前 2 分钟）会在播放几分钟后查不到、导致时钟被当成「识别不到」而隐藏
                UsageEvents ev = usm.queryEvents(now - 12 * 60 * 60 * 1000L, now);
                if (ev != null) {
                    UsageEvents.Event e = new UsageEvents.Event();
                    String last = null;
                    while (ev.hasNextEvent()) {
                        ev.getNextEvent(e);
                        if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                            String p = e.getPackageName();
                            if (p != null && !p.isEmpty()
                                    && !p.equals("android") && !p.equals("com.android.systemui")) {
                                last = p;
                            }
                        }
                    }
                    if (last != null) return last;
                }
            }
        } catch (Throwable ignored) {
        }
        String tp = GuardAccessibilityService.topPkg;
        if (tp != null && !tp.isEmpty()
                && !tp.equals("android") && !tp.startsWith("com.android.systemui")) return tp;
        // 最后兜底：上一秒成功识别到的前台（播放视频等长时间无窗口事件的场景，避免时钟闪没）
        return lastGoodFg;
    }

    private void update() {
        if (clock == null || label == null) {
            addWindows();
            return;
        }
        Config.load(this);
        clock.setText(hhmm());

        if (GuardService.instance == null
                && System.currentTimeMillis() - lastReviveTry > 30000) {
            lastReviveTry = System.currentTimeMillis();
            BootReceiver.startGuard(this);
        }

        // 锁定页/休息页自己有醒目的大时钟，此时悬浮层让位隐藏，不互相遮挡
        boolean hideForLock = GuardService.isBlockedNow() || LockSession.active();

        boolean hideClock = hideForLock;
        boolean hideCount = hideForLock;
        if (!hideForLock) {
            String fg = detectForegroundPkg();
            if (fg != null) {
                lastGoodFg = fg;
                boolean desktop = isDesktopPkg(fg);
                boolean sys = !desktop && isSystemPkg(fg);
                lastHideClock = desktop || sys;
            } else {
                // 识别不到前台（开机瞬间、刚被系统强停又拉起等）：按桌面处理，先藏起来，宁可不显示也不在桌面露出
                lastHideClock = true;
            }
            // 桌面 / 系统级应用 / 无法识别：不显示右上角时间，倒计时也不去遮挡
            hideClock = lastHideClock;
            hideCount = lastHideClock;
            String tag = (fg == null ? "null" : fg) + (lastHideClock ? "→隐藏" : "→显示");
            if (!tag.equals(lastLoggedFg)) {
                lastLoggedFg = tag;
                AppLog.log(this, "前台识别: " + tag);
            }
        }

        clockNow = !hideClock && Config.showClock;
        countNow = false;

        if (!hideCount) {
            GuardService s = GuardService.instance;
            android.content.SharedPreferences sp = getSharedPreferences("pguard_cfg", MODE_PRIVATE);
            // 守护进程若被杀，用落盘的计时继续算，避免倒计时永远归零、再也不出现
            int watched = s != null ? s.getWatchSec() : sp.getInt("since_mini", 0);
            int longWatched = s != null ? s.getLongSec() : sp.getInt("since_long", 0);
            long nextMini = Config.miniOn ? Math.max(0, Config.miniEvery * 60L - watched) : Long.MAX_VALUE;
            long nextLong = Config.longOn ? Math.max(0, Config.longEvery * 60L - longWatched) : Long.MAX_VALUE;
            long nextBreak = Math.min(nextMini, nextLong);
            // ov_lead = 0 表示「一直显示」；否则按 5 分钟一档，提前多少分钟出现
            int leadMin = Math.max(0, Math.min(120, sp.getInt("ov_lead", 5)));
            long lead = leadMin * 60L;

            if (nextBreak == Long.MAX_VALUE) {
                countNow = false;
            } else if (leadMin == 0 || nextBreak <= lead) {
                countNow = true;
                label.setTextColor(nextBreak <= 60 ? 0xFFD50000 : 0xFFE0192B);
                label.setText(hms(nextBreak));
            }
        }

        // 窗口被固件回收就立刻补，补完再按当前状态显隐
        if (clock.getWindowToken() == null || label.getWindowToken() == null) {
            reattach();
        } else {
            applyVisibility();
        }
    }

    /** 反射调用隐藏接口直接改 AppOps，部分国产固件不校验权限即可成功 */
    private void autoGrant() {
        try {
            android.app.AppOpsManager aom = (android.app.AppOpsManager) getSystemService(APP_OPS_SERVICE);
            java.lang.reflect.Method m = android.app.AppOpsManager.class.getMethod(
                    "setMode", int.class, int.class, String.class, int.class);
            m.setAccessible(true);
            m.invoke(aom, 24, android.os.Process.myUid(), getPackageName(), 0);
            Thread.sleep(200);
        } catch (Throwable e) {
            AppLog.log(this, "反射授权失败: " + e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        running = false;
        h.removeCallbacksAndMessages(null);
        if (wm != null) {
            try {
                if (clock != null) wm.removeViewImmediate(clock);
            } catch (Exception ignored) {
            }
            try {
                if (label != null) wm.removeViewImmediate(label);
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }
}