package com.family.pguard;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.Calendar;

public class GuardService extends Service {

    public static volatile boolean breakActive = false;
    public static volatile GuardService instance;
    public static volatile long suppressUntil = 0;

    private Handler h;
    private int sinceMini = 0;
    private int sinceLong = 0;
    private boolean curfewShown = false;
    private long lastShutdown = 0;
    private long screenOffAt = 0;
    private long lastOverlayCheck = 0;
    private NotificationManager nm;
    private String lastNotifyText = "";
    private BroadcastReceiver screenRx;

    public static boolean isCurfewNow() {
        Calendar c = Calendar.getInstance();
        int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        int dow = c.get(Calendar.DAY_OF_WEEK);

        int start = (dow == Calendar.FRIDAY || dow == Calendar.SATURDAY)
                ? Config.weekendStart : Config.weekdayStart;

        if (now >= start) return true;
        if (now < Config.morningEnd) return true;
        return false;
    }

    /** 下午禁用时段（每天生效，不跨天；结束时间不晚于开始时间视为未启用） */
    public static boolean isAfternoonBlockNow() {
        if (!Config.afternoonOn) return false;
        int s = Config.afternoonStart, e = Config.afternoonEnd;
        if (e <= s) return false;
        Calendar c = Calendar.getInstance();
        int now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        return now >= s && now < e;
    }

    /** 是否处于任一禁看时段（晚上宵禁 或 下午禁用） */
    public static boolean isBlockedNow() {
        return isCurfewNow() || isAfternoonBlockNow();
    }

    public int getWatchSec() {
        return sinceMini;
    }

    public int getLongSec() {
        return sinceLong;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        Config.load(this);
        // 进程被杀重启后把观看计时读回来，否则倒计时会被清零、悬浮窗永远等不到时间
        android.content.SharedPreferences sp0 = getSharedPreferences("pguard_cfg", MODE_PRIVATE);
        long stamp = sp0.getLong("since_stamp", 0);
        // 这台固件不总把 BOOT_COMPLETED 发给第三方应用（实测只收到 TIME_SET），
        // 所以不能只等开机广播：刚开机时 elapsedRealtime 只有十几秒，据此判定"这是新开机"。
        boolean freshBoot = SystemClock.elapsedRealtime() < 120 * 1000L;
        boolean resetWatch = freshBoot
                || sp0.getBoolean("reset_watch", false)
                // 落盘时间太久远：说明中间真关过机或待过夜，计数必须重新开始
                || (stamp > 0 && System.currentTimeMillis() - stamp > 10 * 60 * 1000L);
        if (resetWatch) {
            sinceMini = 0;
            sinceLong = 0;
            sp0.edit().putBoolean("reset_watch", false)
                    .putInt("since_mini", 0)
                    .putInt("since_long", 0)
                    .putLong("since_stamp", System.currentTimeMillis())
                    .apply();
            AppLog.log(this, "观看计时已清零（" + (freshBoot ? "刚开机" : "长时间中断") + "）");
        } else {
            sinceMini = sp0.getInt("since_mini", 0);
            sinceLong = sp0.getInt("since_long", 0);
        }
        h = new Handler(Looper.getMainLooper());
        nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("guard", "护眼守护", NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(ch);
        startForeground(1, buildNotification());
        screenRx = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                    screenOffAt = SystemClock.elapsedRealtime();
                    return;
                }
                if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    // 熄灯待机超过半小时再点亮，等于"重新开机"：观看计时必须从零开始
                    long off = screenOffAt;
                    screenOffAt = 0;
                    if (off > 0 && SystemClock.elapsedRealtime() - off > 30 * 60 * 1000L) {
                        sinceMini = 0;
                        sinceLong = 0;
                        lastPersist = 0;
                        persistCounters();
                        AppLog.log(GuardService.this, "熄灯超过半小时后重新点亮，观看计时归零");
                    }
                }
                // 宵禁时段屏幕被点亮（含刚开机、待机唤醒）：直接锁上，别等人反应过来
                if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())) {
                    if (SystemClock.elapsedRealtime() < suppressUntil) return;
                    if (!isBlockedNow()) return;
                    AppLog.log(GuardService.this, "禁看时段检测到屏幕点亮，立刻锁定");
                    lockBlock(true, false);
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenRx, f);
        GuardService2.start(this);
        AppLog.log(this, "守护服务已启动：" + Config.summary()
                + "；工作日" + Config.fmt(Config.weekdayStart) + "关机，周末"
                + Config.fmt(Config.weekendStart) + "关机，早上"
                + Config.fmt(Config.morningEnd) + "后允许开机");
        WatchdogReceiver.schedule(this);
        KeepAliveJob.schedule(this);
        KeepAliveJob.schedule2(this);
        bindSentinel();
        if (getSharedPreferences("pguard_cfg", MODE_PRIVATE).getBoolean("ov", false)
                && android.provider.Settings.canDrawOverlays(this)
                && !OverlayService.running) {
            OverlayService.start(this);
        }
        h.post(tick);
        h.post(lockTick);
        // 开机 / 服务重启时如果已经过了关机时间，第一件事就是锁上
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (SystemClock.elapsedRealtime() < suppressUntil) return;
                if (!isBlockedNow()) return;
                boolean afternoon = isAfternoonBlockNow() && !isCurfewNow();
                AppLog.log(GuardService.this, afternoon ? "启动时已处于下午禁用时段，立即锁定"
                        : "启动时已处于宵禁时段，立即锁定");
                curfewShown = true;
                sinceMini = 0;
                sinceLong = 0;
                lockBlock(false, !afternoon);
            }
        }, 2000);
    }

    /**
     * 锁定期间的快速看门狗：每 250 毫秒看一次。
     * 页面在前台会不停报心跳；心跳一断（被 Home 顶走、被系统回收）立刻拉回。
     * 这条逻辑跑在常驻前台服务里，不依赖页面自身是否还活着。
     */
    private final Runnable lockTick = new Runnable() {
        @Override
        public void run() {
            try {
                if (LockSession.active()) {
                    String top = GuardAccessibilityService.topPkg;
                    boolean otherApp = top != null && !top.equals(getPackageName())
                            && !top.startsWith("android")
                            && !top.startsWith("com.android.systemui");
                    boolean pageAway = otherApp || LockSession.heartbeatStale(600);
                    if (pageAway) {
                        // 先盖幕布：哪怕拉回有一帧延迟，用户看到的也是锁定画面
                        Curtain.show(GuardService.this, LockSession.kind);
                        Curtain.tick(GuardService.this);
                        LockSession.pull(GuardService.this, otherApp ? ("前台是 " + top) : "心跳中断");
                    } else {
                        Curtain.hide();
                    }
                } else {
                    Curtain.hide();
                }
            } catch (Exception ignored) {
            }
            h.postDelayed(this, 200);
        }
    };

    private Notification buildNotification() {
        String text = Config.summary() + " · " + Config.fmt(Config.weekdayStart) + "关机";
        return new Notification.Builder(this, "guard")
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("护眼TV 运行中")
                .setContentText(text)
                .setOngoing(true)
                .build();
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                tickOnce();
            } catch (Exception e) {
                AppLog.log(GuardService.this, "运行异常: " + e);
            }
            h.postDelayed(this, 1000);
        }
    };

    private void tickOnce() {
        Config.load(this);
        // 服务已经在跑时又收到开机广播：直接把内存里的计数清掉，别再把旧值写回磁盘
        android.content.SharedPreferences spTick = getSharedPreferences("pguard_cfg", MODE_PRIVATE);
        if (spTick.getBoolean("reset_watch", false)) {
            spTick.edit().putBoolean("reset_watch", false).apply();
            sinceMini = 0;
            sinceLong = 0;
            lastPersist = 0;
            AppLog.log(this, "收到开机清零指令，观看计时归零");
        }
        String nt = Config.summary();
        if (!nt.equals(lastNotifyText)) {
            lastNotifyText = nt;
            try {
                nm.notify(1, buildNotification());
            } catch (Exception ignored) {
            }
        }

        // 每 30 秒兜底：悬浮倒计时开着但服务没了，就重新拉起来
        long now2 = SystemClock.elapsedRealtime();
        if (now2 - lastOverlayCheck > 10000) {
            lastOverlayCheck = now2;
            if (getSharedPreferences("pguard_cfg", MODE_PRIVATE).getBoolean("ov", false)
                    && !OverlayService.running) {
                AppLog.log(this, "悬浮倒计时服务不在，自动恢复");
                OverlayService.start(this);
            }
        }

        if (SystemClock.elapsedRealtime() < suppressUntil) {
            curfewShown = false;
            return;
        }
        if (isBlockedNow()) {
            boolean afternoon = isAfternoonBlockNow() && !isCurfewNow();
            if (!curfewShown) {
                curfewShown = true;
                sinceMini = 0;
                sinceLong = 0;
                AppLog.log(this, afternoon ? "进入下午禁用时段：立即锁定" : "进入宵禁时段：先锁定，再熄灯");
                lockBlock(false, !afternoon);
            } else if (!LockSession.active()) {
                // 中途被维护模式或重启打断过，这里持续兜住
                lockBlock(true, false);
            }
            return;
        }
        curfewShown = false;
        // 禁看时段结束（比如下午 18:00 到点）：自动解除锁定，不用手动操作
        if (LockSession.active() && !LockSession.preview && LockSession.kind == LockSession.CURFEW) {
            LockSession.end();
            AppLog.log(this, "已离开禁看时段，自动解锁");
        }
        if (breakActive) return;
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm.isInteractive()) {
            sinceMini++;
            sinceLong++;
            persistCounters();
            // 长休息优先（频率低、时间长）
            if (Config.longOn && sinceLong >= Config.longEvery * 60) {
                sinceLong = 0;
                sinceMini = 0;
                lastPersist = 0;
                persistCounters();
                startBreak("休息", Config.longDur, Config.longStrict);
                return;
            }
            if (Config.miniOn && sinceMini >= Config.miniEvery * 60) {
                sinceMini = 0;
                lastPersist = 0;
                persistCounters();
                startBreak("小憩", Config.miniDur, Config.miniStrict);
            }
        }
    }

    private long lastPersist = 0;

    /** 每 10 秒把计时写进本地，供重启后恢复、也供悬浮窗独立读取 */
    private void persistCounters() {
        long now = System.currentTimeMillis();
        if (now - lastPersist < 10000) return;
        lastPersist = now;
        getSharedPreferences("pguard_cfg", MODE_PRIVATE).edit()
                .putInt("since_mini", sinceMini)
                .putInt("since_long", sinceLong)
                .putLong("since_stamp", now)
                .apply();
    }

    /**
     * 禁看锁定：先把锁定会话打开并把锁定页顶到前台（这一步保证"开机也进不去"）。
     * 晚上宵禁时顺手熄灯待机；下午禁用只弹锁定页（快去睡午觉），不强制熄灯。
     */
    private void lockBlock(boolean silent, boolean sleep) {
        LockSession.beginCurfew(false, 0);
        Intent i = new Intent(this, CurfewActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        try {
            startActivity(i);
        } catch (Exception e) {
            AppLog.log(this, "锁定页无法弹出: " + e);
        }
        if (!silent && sleep) {
            ShutdownHelper.goToSleep(this);
        }
    }

    private void startBreak(String title, int minutes, boolean strict) {
        AppLog.log(this, "触发「" + title + "」：" + minutes + "分钟" + (strict ? "（严格模式，不可跳过）" : ""));
        LockSession.beginBreak(minutes * 60, title, strict);
        Intent i = new Intent(this, BreakActivity.class);
        i.putExtra("seconds", minutes * 60);
        i.putExtra("title", title);
        i.putExtra("strict", strict);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(i);
    }

    private ServiceConnection sentinel = null;

    private void bindSentinel() {
        try {
            sentinel = new ServiceConnection() {
                @Override
                public void onServiceConnected(android.content.ComponentName n, android.os.IBinder b) {
                }

                @Override
                public void onServiceDisconnected(android.content.ComponentName n) {
                    AppLog.log(GuardService.this, "主进程：哨兵断了，立刻拉回");
                    GuardService2.start(GuardService.this);
                }
            };
            bindService(new Intent(this, GuardService2.class), sentinel, BIND_AUTO_CREATE);
        } catch (Exception e) {
            AppLog.log(this, "绑定哨兵失败: " + e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        WatchdogReceiver.schedule(this);
        return START_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        AppLog.log(this, "界面被划掉，守护继续运行");
        WatchdogReceiver.schedule(this);
        BootReceiver.startGuard(this);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        instance = null;
        if (h != null) h.removeCallbacksAndMessages(null);
        try {
            if (screenRx != null) unregisterReceiver(screenRx);
        } catch (Exception ignored) {
        }
        // 被系统回收后，靠看门狗闹钟把自己拉回来
        WatchdogReceiver.schedule(this);
        super.onDestroy();
    }
}