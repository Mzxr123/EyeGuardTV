package com.family.pguard;

import android.content.Context;
import android.content.SharedPreferences;

public class Config {
    private static final String P = "pguard_cfg";

    // 关机时间
    public static final int DEF_WEEKDAY = 22 * 60 + 30;
    public static final int DEF_WEEKEND = 23 * 60 + 30;
    public static final int DEF_MORNING = 7 * 60;

    // 小憩（短休息）
    public static final boolean DEF_MINI_ON = true;
    public static final int DEF_MINI_DUR = 2;
    public static final int DEF_MINI_EVERY = 25;
    public static final boolean DEF_MINI_STRICT = false;

    // 休息（长休息）
    public static final boolean DEF_LONG_ON = false;
    public static final int DEF_LONG_DUR = 5;
    public static final int DEF_LONG_EVERY = 75;
    public static final boolean DEF_LONG_STRICT = false;

    public static int weekdayStart = DEF_WEEKDAY;
    public static int weekendStart = DEF_WEEKEND;
    public static int morningEnd = DEF_MORNING;

    public static boolean miniOn = DEF_MINI_ON;
    public static int miniDur = DEF_MINI_DUR;
    public static int miniEvery = DEF_MINI_EVERY;
    public static boolean miniStrict = DEF_MINI_STRICT;

    public static boolean longOn = DEF_LONG_ON;
    public static int longDur = DEF_LONG_DUR;
    public static int longEvery = DEF_LONG_EVERY;
    public static boolean longStrict = DEF_LONG_STRICT;

    // 悬浮窗提前多少分钟出现（1~10，默认 5）
    public static final int DEF_OV_LEAD = 5;
    public static int ovLead = DEF_OV_LEAD;

    // 下午禁用时段（每天生效，不跨天）：默认 13:00 – 18:00（1:00→6:00，30 分钟一档）
    public static final boolean DEF_AFTERNOON_ON = true;
    public static final int DEF_AFTERNOON_START = 13 * 60;
    public static final int DEF_AFTERNOON_END = 18 * 60;
    public static boolean afternoonOn = DEF_AFTERNOON_ON;
    public static int afternoonStart = DEF_AFTERNOON_START;
    public static int afternoonEnd = DEF_AFTERNOON_END;

    // 是否显示右上角当前时间（白色 24 小时制大数字）
    public static final boolean DEF_SHOW_CLOCK = true;
    public static boolean showClock = DEF_SHOW_CLOCK;

    // 配置版本：2 = 午休时段升级为 13:00–18:00（旧版本配置只自动迁移一次）
    public static final int CFG_VER = 2;

    public static void load(Context c) {
        SharedPreferences sp = c.getSharedPreferences(P, Context.MODE_PRIVATE);
        weekdayStart = sp.getInt("ws", DEF_WEEKDAY);
        weekendStart = sp.getInt("we", DEF_WEEKEND);
        morningEnd = sp.getInt("me", DEF_MORNING);
        miniOn = sp.getBoolean("mo", DEF_MINI_ON);
        miniDur = sp.getInt("md", DEF_MINI_DUR);
        miniEvery = sp.getInt("mv", DEF_MINI_EVERY);
        miniStrict = sp.getBoolean("ms", DEF_MINI_STRICT);
        longOn = sp.getBoolean("lo", DEF_LONG_ON);
        longDur = sp.getInt("ld", DEF_LONG_DUR);
        longEvery = sp.getInt("lv", DEF_LONG_EVERY);
        longStrict = sp.getBoolean("ls", DEF_LONG_STRICT);
        ovLead = sp.getInt("ov_lead", DEF_OV_LEAD);
        if (ovLead < 0) ovLead = 0;
        if (ovLead > 120) ovLead = 120;
        afternoonOn = sp.getBoolean("ao", DEF_AFTERNOON_ON);
        afternoonStart = sp.getInt("as", DEF_AFTERNOON_START);
        afternoonEnd = sp.getInt("ae", DEF_AFTERNOON_END);
        showClock = sp.getBoolean("show_clock", DEF_SHOW_CLOCK);

        // 一次性迁移：把旧的「午休」设置改成新模式（1:00–6:00，30 分钟一档）
        if (sp.getInt("cfg_ver", 0) < CFG_VER) {
            afternoonOn = DEF_AFTERNOON_ON;
            afternoonStart = DEF_AFTERNOON_START;
            afternoonEnd = DEF_AFTERNOON_END;
            sp.edit()
                    .putInt("cfg_ver", CFG_VER)
                    .putBoolean("ao", afternoonOn)
                    .putInt("as", afternoonStart)
                    .putInt("ae", afternoonEnd)
                    .apply();
        }
    }

    public static void save(Context c) {
        SharedPreferences.Editor e = c.getSharedPreferences(P, Context.MODE_PRIVATE).edit();
        e.putInt("ws", weekdayStart);
        e.putInt("we", weekendStart);
        e.putInt("me", morningEnd);
        e.putBoolean("mo", miniOn);
        e.putInt("md", miniDur);
        e.putInt("mv", miniEvery);
        e.putBoolean("ms", miniStrict);
        e.putBoolean("lo", longOn);
        e.putInt("ld", longDur);
        e.putInt("lv", longEvery);
        e.putBoolean("ls", longStrict);
        e.putInt("ov_lead", ovLead);
        e.putBoolean("ao", afternoonOn);
        e.putInt("as", afternoonStart);
        e.putInt("ae", afternoonEnd);
        e.putBoolean("show_clock", showClock);
        e.putInt("cfg_ver", CFG_VER);
        e.apply();
    }

    public static void reset() {
        weekdayStart = DEF_WEEKDAY;
        weekendStart = DEF_WEEKEND;
        morningEnd = DEF_MORNING;
        miniOn = DEF_MINI_ON;
        miniDur = DEF_MINI_DUR;
        miniEvery = DEF_MINI_EVERY;
        miniStrict = DEF_MINI_STRICT;
        longOn = DEF_LONG_ON;
        longDur = DEF_LONG_DUR;
        longEvery = DEF_LONG_EVERY;
        longStrict = DEF_LONG_STRICT;
        ovLead = DEF_OV_LEAD;
        afternoonOn = DEF_AFTERNOON_ON;
        afternoonStart = DEF_AFTERNOON_START;
        afternoonEnd = DEF_AFTERNOON_END;
        showClock = DEF_SHOW_CLOCK;
    }

    public static String fmt(int minutes) {
        if (minutes >= 1440) return "24:00";
        minutes = ((minutes % 1440) + 1440) % 1440;
        return String.format(java.util.Locale.CHINA, "%02d:%02d", minutes / 60, minutes % 60);
    }

    public static String summary() {
        StringBuilder sb = new StringBuilder();
        if (miniOn) sb.append("每").append(miniEvery).append("分钟小憩").append(miniDur).append("分钟");
        if (longOn) {
            if (sb.length() > 0) sb.append("　");
            sb.append("每").append(longEvery).append("分钟休息").append(longDur).append("分钟");
        }
        if (sb.length() == 0) sb.append("休息提醒已关闭");
        if (afternoonOn && afternoonEnd > afternoonStart) {
            sb.append("　下午").append(fmt(afternoonStart)).append("–").append(fmt(afternoonEnd)).append("禁用");
        }
        return sb.toString();
    }
}