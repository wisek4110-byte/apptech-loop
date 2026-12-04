package com.apptech.loop;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * 앱이 갑자기 꺼지면 오류 내용을 파일로 남긴다.
 * 다음에 앱을 열면 첫 화면에 보여 주고, 복사해서 보낼 수 있다.
 */
public class CrashLog {
    private static final String FILE = "crash.txt";
    private static boolean installed = false;
    private static final ArrayDeque<String> trail = new ArrayDeque<>(); // 꺼지기 직전에 한 일

    /** 최근에 한 일을 기록 (꺼졌을 때 무엇을 하다 꺼졌는지 알 수 있게). */
    public static synchronized void note(String what) {
        String t = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        trail.addLast(t + " " + what);
        while (trail.size() > 25) trail.removeFirst();
    }

    public static synchronized void install(Context c) {
        if (installed) return;
        installed = true;
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
            try {
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                pw.println("앱테크 루프 오류 " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
                pw.println("기기: " + Build.MANUFACTURER + " " + Build.MODEL + " / 안드로이드 " + Build.VERSION.RELEASE
                        + " (API " + Build.VERSION.SDK_INT + ")");
                try {
                    pw.println("앱 버전: " + app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName);
                } catch (Exception ignored) {
                }
                pw.println("스레드: " + th.getName());
                pw.println("-- 직전에 한 일 --");
                synchronized (CrashLog.class) {
                    for (String s : trail) pw.println(s);
                }
                pw.println("-- 오류 --");
                ex.printStackTrace(pw);
                pw.flush();
                try (FileOutputStream out = new FileOutputStream(new File(app.getFilesDir(), FILE))) {
                    out.write(sw.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
            if (prev != null) prev.uncaughtException(th, ex);
        });
    }

    /** 지난번에 꺼졌을 때의 기록. 없으면 null. */
    public static String read(Context c) {
        File f = new File(c.getFilesDir(), FILE);
        if (!f.exists()) return null;
        try {
            byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
            return new String(b, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    public static void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        new File(c.getFilesDir(), FILE).delete();
    }
}
