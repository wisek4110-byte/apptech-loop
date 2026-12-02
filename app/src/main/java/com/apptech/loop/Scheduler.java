package com.apptech.loop;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 알람 예약, 알림 표시, 앱 실행을 맡는다. */
public class Scheduler {
    static final String CH = "due";
    static final int NOTI_ID = 7;
    public static final String EXTRA_ID = "mission_id";
    public static final String ACT_NEXT = "com.apptech.loop.NEXT";
    public static final String ACT_MAIN = "com.apptech.loop.MAIN";
    public static final String ACT_ONE = "com.apptech.loop.ONE";
    public static final String ACT_SKIP = "com.apptech.loop.SKIP";
    public static final String ACT_ALARM = "com.apptech.loop.ALARM";

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "미션 시간 알림", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("미션 시각이 되면 울리고, 누르면 그 앱을 바로 엽니다.");
            nm.createNotificationChannel(ch);
        }
    }

    /** 다음 알람 하나를 예약한다. */
    public static long reschedule(Context c) {
        List<Mission> list = Store.load(c);
        long now = System.currentTimeMillis();
        long best = -1;
        for (Mission m : list) {
            if (!m.enabled || m.pkg.isEmpty()) continue;
            boolean due = m.isDue(now);
            long r = nagAt(m, now);
            if (due && r > 0 && (best < 0 || r < best)) best = r;
            if (m.type == Mission.AFTER && due) continue; // 이미 대기 중, 열 때까지 다시 울릴 필요 없음
            long n = m.nextAfter(now);
            if (n > 0 && (best < 0 || n < best)) best = n;
        }
        AlarmManager am = c.getSystemService(AlarmManager.class);
        PendingIntent pi = PendingIntent.getBroadcast(c, 1,
                new Intent(c, AlarmReceiver.class).setAction(ACT_ALARM),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        am.cancel(pi);
        if (best > 0) {
            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi);
        }
        Store.prefs(c).edit().putLong("nextAlarm", best).apply();
        return best;
    }

    /** 안 한 미션을 다시 알릴 다음 시각 (활동 시간 안에서만). 없으면 -1. */
    static long nagAt(Mission m, long now) {
        if (m.nag <= 0) return -1;
        long ds = m.dueSince(now);
        if (ds <= 0) return -1;
        long step = m.nag * 60_000L;
        long t = ds + ((now - ds) / step + 1) * step;
        return m.inWindow(Mission.minuteOfDay(t)) ? t : -1;
    }

    static String alertKey(Mission m, long now) {
        long ds = m.dueSince(now);
        String k = m.id + "@" + ds;
        if (m.nag > 0 && ds > 0) k += "#" + Math.max(0, (now - ds) / (m.nag * 60_000L));
        return k;
    }

    /** 대기열을 다시 계산해 알림을 갱신한다. alert=true면 새로 생긴 미션이 있을 때 소리/진동. */
    public static void refresh(Context c, boolean alert) {
        List<Mission> list = Store.load(c);
        long now = System.currentTimeMillis();
        List<Mission> q = Store.queue(c, list, now);

        Set<String> keys = new HashSet<>();
        for (Mission m : q) keys.add(alertKey(m, now));
        Set<String> old = new HashSet<>(Store.prefs(c).getStringSet("alerted", new HashSet<>()));
        boolean fresh = false;
        for (String k : keys) if (!old.contains(k)) fresh = true;
        Store.prefs(c).edit().putStringSet("alerted", keys).apply();

        show(c, q, Store.mainMission(list), alert && fresh);

        if (alert && fresh && Store.getFlag(c, "autoOpen", false) && Settings.canDrawOverlays(c)) {
            PowerManager pm = c.getSystemService(PowerManager.class);
            if (pm != null && pm.isInteractive()) {
                try {
                    c.startActivity(new Intent(c, LaunchActivity.class).setAction(ACT_NEXT)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
                } catch (Exception ignored) {
                }
            }
        }
        reschedule(c);
    }

    static PendingIntent launchPi(Context c, String action, String id, int req) {
        Intent i = new Intent(c, LaunchActivity.class).setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if (id != null) i.putExtra(EXTRA_ID, id);
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void show(Context c, List<Mission> q, Mission main, boolean alert) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (q.isEmpty()) {
            nm.cancel(NOTI_ID);
            return;
        }
        ensureChannel(c);
        Mission first = q.get(0);
        StringBuilder all = new StringBuilder();
        long now = System.currentTimeMillis();
        for (int i = 0; i < q.size(); i++) {
            Mission m = q.get(i);
            all.append(i == 0 ? "▶ " : "· ").append(m.name());
            List<String> rest = m.remaining(now);
            if (!rest.isEmpty()) all.append(" — 남은 것: ").append(String.join(", ", rest));
            all.append('\n');
        }

        Notification.Builder b = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("지금 할 일 " + q.size() + "개 — 누르면 이번에 할 것 보기")
                .setContentText("다음: " + first.name() + (first.remaining(now).isEmpty() ? "" : " — " + String.join(", ", first.remaining(now))))
                .setStyle(new Notification.BigTextStyle().bigText(all.toString().trim()))
                .setContentIntent(launchPi(c, ACT_NEXT, null, 10))
                .setOnlyAlertOnce(!alert)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setShowWhen(true);
        Intent skip = new Intent(c, AlarmReceiver.class).setAction(ACT_SKIP).putExtra(EXTRA_ID, first.id);
        b.addAction(new Notification.Action.Builder(null, first.stepList().isEmpty() ? "건너뛰기" : "다 했어요",
                PendingIntent.getBroadcast(c, 11, skip, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        if (main != null && !main.id.equals(first.id)) {
            b.addAction(new Notification.Action.Builder(null, "메인: " + main.appLabel,
                    launchPi(c, ACT_MAIN, null, 12)).build());
        }
        nm.notify(NOTI_ID, b.build());
    }

    /** 미션 앱을 연다(링크가 있으면 링크로). 성공하면 완료로 기록한다. */
    public static boolean open(Context c, Mission m, boolean markDone) {
        boolean ok = false;
        if (m.link != null && !m.link.trim().isEmpty()) {
            try {
                String l = m.link.trim();
                Intent i = l.startsWith("intent:") ? Intent.parseUri(l, Intent.URI_INTENT_SCHEME)
                        : new Intent(Intent.ACTION_VIEW, Uri.parse(l));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
                ok = true;
            } catch (Exception ignored) {
            }
        }
        if (!ok) {
            Intent i = c.getPackageManager().getLaunchIntentForPackage(m.pkg);
            if (i != null) {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    c.startActivity(i);
                    ok = true;
                } catch (Exception ignored) {
                }
            }
        }
        if (ok) {
            // 연 시각을 기록. 체크리스트가 있는 미션은 체크를 다 해야 완료, 없는 미션은 열면 완료.
            List<Mission> l = Store.load(c);
            Mission x = Store.find(l, m.id);
            if (x != null) {
                x.lastOpen = System.currentTimeMillis();
                if (markDone && x.stepList().isEmpty()) x.lastDone = x.lastOpen;
                Store.save(c, l);
            }
            refresh(c, false);
        }
        return ok;
    }

    public static void markDone(Context c, String id) {
        List<Mission> list = Store.load(c);
        Mission m = Store.find(list, id);
        if (m == null) return;
        m.finishCycle(System.currentTimeMillis());
        Store.save(c, list);
        refresh(c, false);
    }
}
