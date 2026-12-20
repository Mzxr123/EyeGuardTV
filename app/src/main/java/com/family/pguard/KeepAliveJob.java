package com.family.pguard;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;

/**
 * 第二条自启/保活通道：JobScheduler 的持久化任务。
 * 持久化任务在设备重启后会被系统自动恢复，即使 BOOT_COMPLETED 广播被厂商拦掉，
 * 它也能把守护服务重新拉起来；周期 15 分钟做一次心跳自检。
 */
public class KeepAliveJob extends JobService {

    private static final int JOB_ID = 2001;
    private static final int JOB_ID2 = 2002;

    @Override
    public boolean onStartJob(JobParameters params) {
        AppLog.log(this, "持久化任务心跳：检查守护状态");
        if (GuardService.instance == null) {
            BootReceiver.startGuard(this);
        }
        WatchdogReceiver.schedule(this);
        jobFinished(params, false);
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    /** 第二条持久化任务：错峰 15 分钟，重启后系统会一并恢复 */
    public static void schedule2(Context context) {
        try {
            JobScheduler js = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            ComponentName cn = new ComponentName(context, KeepAliveJob.class);
            JobInfo.Builder b = new JobInfo.Builder(JOB_ID2, cn)
                    .setPeriodic(15 * 60 * 1000L, 10 * 60 * 1000L)
                    .setPersisted(true)
                    .setRequiresCharging(false)
                    .setRequiresDeviceIdle(false);
            js.schedule(b.build());
        } catch (Exception e) {
            AppLog.log(context, "第二条持久化任务注册失败: " + e);
        }
    }

    /** 注册（可重复调用，系统会自动覆盖同 ID 任务）。 */
    public static void schedule(Context context) {
        try {
            JobScheduler js = (JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            ComponentName cn = new ComponentName(context, KeepAliveJob.class);
            JobInfo.Builder b = new JobInfo.Builder(JOB_ID, cn)
                    .setPeriodic(15 * 60 * 1000L)
                    .setPersisted(true);
            if (Build.VERSION.SDK_INT >= 24) {
                b.setPeriodic(15 * 60 * 1000L, 5 * 60 * 1000L);
            }
            js.schedule(b.build());
        } catch (Exception e) {
            AppLog.log(context, "持久化任务注册失败: " + e);
        }
    }
}
