package com.family.pguard;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AppLog {
    private static final String TAG = "PGuard";
    private static final Object LOCK = new Object();
    public static volatile String lastStatus = "";

    public static void log(Context ctx, String msg) {
        Log.i(TAG, msg);
        lastStatus = msg;
        try {
            synchronized (LOCK) {
                File f = new File(ctx.getFilesDir(), "guard_log.txt");
                String line = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date()) + " " + msg + "\n";
                RandomAccessFile raf = new RandomAccessFile(f, "rw");
                raf.seek(raf.length());
                raf.write(line.getBytes(StandardCharsets.UTF_8));
                raf.close();
                if (f.length() > 60000) {
                    String s = new String(readAll(f), StandardCharsets.UTF_8);
                    s = s.substring(s.length() / 2);
                    int nl = s.indexOf('\n');
                    if (nl >= 0) s = s.substring(nl + 1);
                    FileOutputStream fos = new FileOutputStream(f);
                    fos.write(s.getBytes(StandardCharsets.UTF_8));
                    fos.close();
                }
            }
        } catch (Exception ignored) {
        }
    }

    public static String read(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), "guard_log.txt");
            if (!f.exists()) return "(暂无日志)";
            String s = new String(readAll(f), StandardCharsets.UTF_8);
            String[] lines = s.split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = Math.max(0, lines.length - 120); i < lines.length; i++) {
                sb.append(lines[i]).append('\n');
            }
            return sb.toString();
        } catch (Exception e) {
            return "(日志读取失败)";
        }
    }

    private static byte[] readAll(File f) throws Exception {
        byte[] buf = new byte[(int) f.length()];
        RandomAccessFile raf = new RandomAccessFile(f, "r");
        raf.readFully(buf);
        raf.close();
        return buf;
    }
}