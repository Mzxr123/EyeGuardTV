package com.family.pguard;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

/**
 * 第二进程的"哨兵"：跑在 :bg 进程里，跟主进程的 GuardService 互相绑定。
 * 任何一个进程被杀，另一个会立刻用 startService + 闹钟把它拉回来，
 * 这是不 root、不申请特殊权限情况下能做到的最强保活手段。
 */
public class GuardService2 extends Service {

    private static final String CH = "guard2";
    private static final int ALARM_ID = 3001;
    private boolean bound = false;
    private boolean binding = false;
    private final Handler h = new Handler(Looper.getMainLooper());

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            bound = true;
            binding = false;
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            bound = false;
            binding = false;
            AppLog.log(GuardService2.this, "哨兵：主进程断了，立刻拉回");
            revive();
        }
    };

    public static void start(Context ctx) {
        try {
            ctx.startService(new Intent(ctx, GuardService2.class));
        } catch (Exception e) {
            AppLog.log(ctx, "哨兵启动失败: " + e);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(CH, "护眼守护（常驻）", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("护眼守护常驻中")
                .setContentText("防止被系统清理")
                .setOngoing(true)
                .build();
        startForeground(3, n);

        doBind();
        AppLog.log(this, "哨兵进程已启动");
        h.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!bound) revive();
                h.postDelayed(this, 60000);
            }
        }, 60000);
        scheduleRevive(this, 0);
    }

    private void doBind() {
        if (bound || binding) return;
        binding = true;
        try {
            Intent i = new Intent(this, GuardService.class);
            bindService(i, conn, Context.BIND_AUTO_CREATE);
        } catch (Exception e) {
            binding = false;
            AppLog.log(this, "哨兵绑定主进程失败: " + e);
        }
    }

    private void revive() {
        BootReceiver.startGuard(this);
        doBind();
        scheduleRevive(this, 5000);
        scheduleRevive(this, 20000);
    }

    /** 用一个闹钟把自己也拉回来（防止哨兵自己被清掉后没人管） */
    public static void scheduleRevive(Context ctx, long delayMs) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(ctx, GuardService2.class);
            PendingIntent pi = PendingIntent.getService(ctx, ALARM_ID + (int) delayMs, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + Math.max(1000, delayMs), pi);
        } catch (Exception e) {
            AppLog.log(ctx, "哨兵闹钟安排失败: " + e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        try {
            if (bound || binding) unbindService(conn);
        } catch (Exception ignored) {
        }
        bound = false;
        binding = false;
        scheduleRevive(this, 3000);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
