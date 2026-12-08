package com.apptech.loop;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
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
    static final String CH_QUIET = "quiet";
    static final String CH_URGENT = "urgent";
    public static final String ACT_MUTE = "com.apptech.loop.MUTE";
    static final int NOTI_ID = 7;
    public static final String EXTRA_ID = "mission_id";
    public static final String ACT_NEXT = "com.apptech.loop.NEXT";
    public static final String ACT_MAIN = "com.apptech.loop.MAIN";
    public static final String ACT_ONE = "com.apptech.loop.ONE";
    public static final String ACT_SKIP = "com.apptech.loop.SKIP";
    public static final String ACT_ALARM = "com.apptech.loop.ALARM";
    public static final String ACT_LATER = "com.apptech.loop.LATER";
    static final int TEST_ID = 8;

    static void ensureChannel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CH) == null) {
            NotificationChannel ch = new NotificationChannel(CH, "미션 시간 알림", NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("미션 시각이 되면 울리고, 누르면 그 앱을 바로 엽니다.");
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(CH_URGENT) == null) {
            NotificationChannel u = new NotificationChannel(CH_URGENT, "긴급 미션 알림 (놓치면 못 하는 것)", NotificationManager.IMPORTANCE_HIGH);
            u.setDescription("마감이 있는 긴급 미션이 뜰 때와 마감이 다가올 때 울립니다. 알람처럼 울려서 무음일 때도 들릴 수 있어요.");
            // 알람 용도 소리 + 긴 진동. 소리·진동은 휴대폰 설정 > 앱 > 알림 > '긴급 미션 알림'에서 바꿀 수 있다.
            u.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            u.enableVibration(true);
            u.setVibrationPattern(new long[]{0, 500, 250, 500, 250, 800});
            u.enableLights(true);
            u.setLightColor(Color.RED);
            nm.createNotificationChannel(u);
        }
        if (nm.getNotificationChannel(CH_QUIET) == null) {
            NotificationChannel q = new NotificationChannel(CH_QUIET, "할 일 목록 (소리 없음)", NotificationManager.IMPORTANCE_LOW);
            q.setDescription("할 일 목록을 소리 없이 갱신하거나, 알림을 끈 동안 보여 줍니다.");
            nm.createNotificationChannel(q);
        }
    }

    // ---------- 알림 잠시 끄기 ----------
    public static long muteUntil(Context c) {
        long u = Store.prefs(c).getLong("muteUntil", 0);
        return u > System.currentTimeMillis() ? u : 0;
    }

    public static void setMute(Context c, long until) {
        Store.prefs(c).edit().putLong("muteUntil", until).apply();
        refresh(c, false);
    }

    /** 내일(또는 오늘) 아침 활동 시작 시각. */
    public static long nextMorning(Context c, int minuteOfDay) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        long now = cal.getTimeInMillis();
        cal.set(java.util.Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        cal.set(java.util.Calendar.MINUTE, minuteOfDay % 60);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= now) cal.add(java.util.Calendar.DAY_OF_MONTH, 1);
        return cal.getTimeInMillis();
    }

    /** 다음 알람 하나를 예약한다. */
    public static long reschedule(Context c) {
        List<Mission> list = Store.load(c);
        long now = System.currentTimeMillis();
        long best = -1;
        for (Mission m : list) {
            if (!m.enabled || m.pkg.isEmpty()) continue;
            boolean due = m.isDue(now);
            long r = m.nagAt(now); // 다시 알림 ('나중에'를 눌렀으면 그때부터 셈)
            if (due && r > 0 && (best < 0 || r < best)) best = r;
            if (due) {
                // 마감 임박 알림 시각, 그리고 마감 시각(놓친 것으로 치고 목록·알림에서 치움)
                long w = m.warnAt(now);
                if (w > now && (best < 0 || w < best)) best = w;
                long ex = m.expiresAt(now);
                if (ex > now && (best < 0 || ex < best)) best = ex;
            }
            if (m.type == Mission.AFTER && due) continue; // 이미 대기 중, 열 때까지 다시 울릴 필요 없음
            long n = m.nextAfter(now);
            if (n > 0 && (best < 0 || n < best)) best = n;
        }
        long mu = muteUntil(c);
        if (mu > 0 && (best < 0 || mu < best)) best = mu; // 끈 시간이 끝나면 밀린 것 다시 알림
        // 밀린 미션이 있으면 자정에 한 번 깨워서, 지난 회차를 목록·알림에서 정리한다
        boolean anyDue = false;
        for (Mission m : list) if (m.isDue(now)) { anyDue = true; break; }
        if (anyDue) {
            long midnight = Mission.dayStart(Mission.day(now)) + 86_400_000L + 30_000L;
            if (best < 0 || midnight < best) best = midnight;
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

    static String alertKey(Mission m, long now) {
        long ds = m.dueSince(now);
        String k = m.id + "@" + ds;
        long n = m.nagCount(now); // 다시 알림 차례가 바뀌면 새 키 → 다시 울림
        if (n > 0) k += "#" + m.nagBase(now) + ":" + n;
        long w = m.warnAt(now);
        if (w > 0 && now >= w) k += "!w"; // 마감 임박 구간에 들어서면 한 번 더 알림
        return k;
    }

    /** 대기열을 다시 계산해 알림을 갱신한다. alert=true면 새로 생긴 미션이 있을 때 소리/진동. */
    public static void refresh(Context c, boolean alert) {
        List<Mission> list = Store.load(c);
        long now = System.currentTimeMillis();
        List<Mission> q = Store.queue(c, list, now);
        boolean muted = muteUntil(c) > 0;

        Set<String> keys = new HashSet<>();
        Set<String> old = new HashSet<>(Store.prefs(c).getStringSet("alerted", new HashSet<>()));
        boolean fresh = false, freshUrgent = false;
        for (Mission m : q) {
            String k = alertKey(m, now);
            keys.add(k);
            if (!old.contains(k)) {
                fresh = true;
                if (m.isUrgent()) freshUrgent = true;
            }
        }
        // 끈 동안은 '알렸음'으로 기록하지 않아서, 끈 시간이 끝나면 그 사이 생긴 것을 다시 알린다
        if (!muted) Store.prefs(c).edit().putStringSet("alerted", keys).apply();
        if (muted) alert = false;

        show(c, q, Store.mainMission(list), alert && fresh, alert && freshUrgent);

        if (alert && fresh && Store.getFlag(c, "autoOpen", false) && Settings.canDrawOverlays(c)) {
            PowerManager pm = c.getSystemService(PowerManager.class);
            if (pm != null && pm.isInteractive()) {
                try {
                    c.startActivity(new Intent(c, LaunchActivity.class).setAction(ACT_NEXT).putExtra("auto", true)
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

    static void show(Context c, List<Mission> q, Mission main, boolean alert, boolean urgentAlert) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (q.isEmpty()) {
            nm.cancel(NOTI_ID);
            return;
        }
        ensureChannel(c);
        Mission first = q.get(0);
        StringBuilder all = new StringBuilder();
        long now = System.currentTimeMillis();
        int urgentN = 0;
        for (Mission m : q) if (m.isUrgent()) urgentN++;
        for (int i = 0; i < q.size(); i++) {
            Mission m = q.get(i);
            all.append(i == 0 ? "▶ " : "· ").append(m.isUrgent() ? "⏰ " : "").append(m.name());
            long mex = m.isUrgent() ? m.expiresAt(now) : -1;
            if (mex > 0) all.append(" (").append(MainActivity.clockEnd(mex)).append(" 마감)");
            String ml = Cards.laterText(m, now); // 나중에로 미룬 것: 언제 다시 울리는지
            if (!ml.isEmpty()) all.append(" · ").append(ml);
            List<String> rest = m.remaining(now);
            if (!rest.isEmpty()) all.append(" — 남은 것: ").append(String.join(", ", rest));
            all.append('\n');
        }

        // 긴급 미션이 있으면 맨 앞에 서 있으니(Mission.queueOrder) 첫 미션이 긴급인지만 보면 된다
        boolean urgentFirst = first.isUrgent();
        long fex = urgentFirst ? first.expiresAt(now) : -1;
        long mu = muteUntil(c);
        String title = urgentFirst
                ? "⏰ 긴급 " + urgentN + "개" + (q.size() > urgentN ? " · 그 외 " + (q.size() - urgentN) + "개" : "")
                : "지금 할 일 " + q.size() + "개";
        title += mu > 0 ? " · 알림 꺼짐 ~" + MainActivity.clock(mu)
                : (urgentFirst ? " — 놓치면 다시 못 해요" : " — 누르면 이번에 할 것 보기");
        String lat = Cards.laterText(first, now);
        String text = "다음: " + first.name() + (fex > 0 ? " · " + MainActivity.clockEnd(fex) + " 마감" : "")
                + (lat.isEmpty() ? "" : " · " + lat)
                + (first.remaining(now).isEmpty() ? "" : " — " + String.join(", ", first.remaining(now)));
        Notification.Builder b = new Notification.Builder(c, alert ? (urgentAlert ? CH_URGENT : CH) : CH_QUIET)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(all.toString().trim()))
                .setContentIntent(launchPi(c, ACT_NEXT, first.id, 10)) // 누르면 완료인 미션: 알림에 보인 그 미션을 완료
                .setOnlyAlertOnce(!alert)
                // 긴급은 알람 카테고리: 방해금지에서 '알람 허용'이면 그대로 울린다
                .setCategory(urgentFirst ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setShowWhen(true);
        if (urgentFirst) {
            b.setColor(Ui.URGENT);
            // 마감까지 남은 시간이 알림에서 줄어드는 게 보이게 (하루 안쪽일 때)
            if (fex > now && fex - now <= 24 * 3_600_000L) {
                b.setWhen(fex).setUsesChronometer(true).setChronometerCountDown(true);
            }
        }
        Intent skip = new Intent(c, AlarmReceiver.class).setAction(ACT_SKIP).putExtra(EXTRA_ID, first.id);
        b.addAction(new Notification.Action.Builder(null, first.stepList().isEmpty() ? "했어요 ✓" : "다 했어요 ✓",
                PendingIntent.getBroadcast(c, 11, skip, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        // 나중에: 이 미션은 뒤로 보내고 다시 알림 (알림을 열지 않고 바로)
        Intent later = new Intent(c, AlarmReceiver.class).setAction(ACT_LATER).putExtra(EXTRA_ID, first.id);
        b.addAction(new Notification.Action.Builder(null, "나중에",
                PendingIntent.getBroadcast(c, 14, later, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
        // 버튼은 세 개까지: 메인 앱이 따로 있으면 '메인', 없으면 '1시간 끄기'
        if (main != null && !main.id.equals(first.id)) {
            b.addAction(new Notification.Action.Builder(null, "메인: " + main.appLabel,
                    launchPi(c, ACT_MAIN, null, 12)).build());
        } else if (mu == 0) {
            Intent mute = new Intent(c, AlarmReceiver.class).setAction(ACT_MUTE).putExtra("min", 60);
            b.addAction(new Notification.Action.Builder(null, "1시간 끄기",
                    PendingIntent.getBroadcast(c, 13, mute, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT)).build());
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
                long now = System.currentTimeMillis();
                // 완료 기준이 '직접 체크'가 아니면 연 순간 완료 (알림 누르면 완료인 미션도 앱을 열면 완료)
                if (markDone && x.doneModeEff() != Mission.DONE_MANUAL && x.isDue(now)) {
                    Store.keepUndo(c, x);
                    x.finishCycle(now);
                }
                x.lastOpen = now;
                Store.save(c, l);
            }
            refresh(c, false);
        }
        return ok;
    }

    /**
     * '나중에': 이번 회차를 뒤로 보낸다 (완료는 아님). 다시 알림 간격 뒤에(꺼 뒀으면 30분 뒤) 다시 울린다.
     * 다시 울릴 시각을 돌려준다 (활동 시간 밖이라 없으면 -1).
     */
    public static long later(Context c, String id) {
        List<Mission> list = Store.load(c);
        Mission m = Store.find(list, id);
        if (m == null) return -1;
        long now = System.currentTimeMillis();
        m.laterAt = now;
        Store.save(c, list);
        CrashLog.note("나중에: " + m.name());
        refresh(c, false);
        return m.nextAlertAt(now);
    }

    /** '나중에'를 누른 뒤 보여 줄 짧은 안내. */
    public static void laterToast(Context c, Mission m, long at) {
        long now = System.currentTimeMillis();
        long ex = m.expiresAt(now);
        String msg = at > 0 ? MainActivity.clock(at) + "에 다시 알려요 (" + Mission.leftText(at - now) + " 뒤)"
                : ex > 0 && m.isDue(now) ? MainActivity.clockEnd(ex) + " 마감 전에는 다시 안 울려요 · 할 일 목록에는 남아요"
                : "오늘은 다시 안 울려요 (활동 시간 끝) · 할 일 목록에는 남아요";
        android.widget.Toast.makeText(c, m.name() + " · " + msg, android.widget.Toast.LENGTH_SHORT).show();
    }

    /** 다음 회차를 미리 완료 (되돌리기 가능). */
    public static void preDone(Context c, String id) {
        List<Mission> list = Store.load(c);
        Mission m = Store.find(list, id);
        if (m == null) return;
        Store.keepUndo(c, m);
        m.preDone(System.currentTimeMillis());
        Store.save(c, list);
        CrashLog.note("미리 완료: " + m.name());
        refresh(c, false);
    }

    public static void markDone(Context c, String id) {
        List<Mission> list = Store.load(c);
        Mission m = Store.find(list, id);
        if (m == null) return;
        long now = System.currentTimeMillis();
        // 오래된 알림·화면에서 누른 경우: 이미 끝냈거나 아직 차례가 아니면 다시 세지 않는다
        // (쿨타임이 처음부터 다시 돌거나 하루 횟수가 두 번 세지지 않게)
        if (m.isDue(now)) {
            Store.keepUndo(c, m);
            m.finishCycle(now);
            Store.save(c, list);
        }
        refresh(c, false);
    }

    /** 알림이 어떻게 울리는지 시험 (urgent=긴급 알림 채널). */
    public static void test(Context c, boolean urgent) {
        ensureChannel(c);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        Notification.Builder b = new Notification.Builder(c, urgent ? CH_URGENT : CH)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(urgent ? "⏰ 긴급 알림 시험" : "알림 시험")
                .setContentText(urgent ? "마감이 있는 긴급 미션은 이렇게 울려요." : "미션 시각이 되면 이렇게 울려요.")
                .setStyle(new Notification.BigTextStyle().bigText((urgent ? "마감이 있는 긴급 미션은 이렇게 울려요."
                        : "미션 시각이 되면 이렇게 울려요.") + "\n소리·진동은 설정 탭의 '소리·진동 바꾸기'에서 고를 수 있어요."))
                .setCategory(urgent ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setTimeoutAfter(60_000L)
                .setShowWhen(true);
        if (urgent) b.setColor(Ui.URGENT);
        nm.notify(TEST_ID, b.build());
    }
}
