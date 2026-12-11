package com.apptech.loop;

import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 언제 소리를 낼지 정하는 규칙. 안드로이드 API 없이 순수 자바로만 해서 PC에서도 테스트할 수 있다.
 * <ul>
 *   <li>새 알림 키(회차·다시 알림·마감 임박)가 생기면 울린다.</li>
 *   <li>조용히 미션(출석·만보기 등)은 소리 없이 목록에만. 마감 임박 알림만 예외.</li>
 *   <li>조용한 시간에는 마감 임박만 울리고, 나머지는 쌓였다가 조용한 시간이 끝날 때 한 번에.</li>
 *   <li>알림을 잠시 끈 동안은 모두 쌓였다가 끝날 때 한 번에.</li>
 * </ul>
 */
public class Alerts {

    /** 조용한 시간 (매일 반복). days: 0 = 매일, 1 = 평일(월~금), 2 = 주말. */
    public static final class Quiet {
        public static final int EVERY_DAY = 0, WEEKDAYS = 1, WEEKENDS = 2;
        public final boolean on;
        public final int start, end, days; // start·end: 하루 중 분. end 가 start 보다 작으면 자정을 넘김

        public Quiet(boolean on, int start, int end, int days) {
            this.on = on;
            this.start = start;
            this.end = end;
            this.days = days;
        }

        private boolean dayOk(long t) {
            if (days == EVERY_DAY) return true;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(t);
            int dw = c.get(Calendar.DAY_OF_WEEK);
            boolean weekend = dw == Calendar.SATURDAY || dw == Calendar.SUNDAY;
            return days == WEEKENDS ? weekend : !weekend;
        }

        /** t 가 조용한 시간인가. */
        public boolean active(long t) {
            if (!on || start == end) return false;
            int m = Mission.minuteOfDay(t);
            if (start < end) return m >= start && m < end && dayOk(t);
            // 자정을 넘김 (예: 23:00~07:00): 시작한 날의 요일로 판단
            if (m >= start) return dayOk(t);
            if (m < end) return dayOk(t - 86_400_000L);
            return false;
        }

        /** 지금 조용한 시간이면 끝나는 시각, 아니면 -1. */
        public long endAt(long t) {
            if (!active(t)) return -1;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(t);
            c.set(Calendar.HOUR_OF_DAY, end / 60);
            c.set(Calendar.MINUTE, end % 60);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= t) c.add(Calendar.DAY_OF_MONTH, 1);
            return c.getTimeInMillis();
        }

        /** "평일 09:00~18:00". */
        public String text() {
            String d = days == WEEKDAYS ? "평일 " : days == WEEKENDS ? "주말 " : "매일 ";
            return d + Mission.hm(start) + "~" + Mission.hm(end);
        }
    }

    public static final Quiet OFF = new Quiet(false, 9 * 60, 18 * 60, Quiet.WEEKDAYS);

    /** 한 번 계산한 결과: 울릴지, 알렸다고 기록할 키들, 마감 임박 알림이 섞였는지. */
    public static final class Result {
        public final boolean sound;
        public final boolean imminent;
        public final Set<String> record;

        Result(boolean sound, boolean imminent, Set<String> record) {
            this.sound = sound;
            this.imminent = imminent;
            this.record = record;
        }
    }

    /**
     * 지금 할 일 q 를 보고 소리를 낼지 정한다. old: 이미 알린 키들.
     * 쌓아 둘 것(끈 동안·조용한 시간)은 기록하지 않아서, 끝날 때 새 알림으로 울린다.
     */
    public static Result decide(List<Mission> q, Set<String> old, long now, boolean muted, Quiet quiet) {
        boolean quietNow = quiet != null && quiet.active(now);
        Set<String> record = new HashSet<>();
        boolean sound = false, imm = false;
        for (Mission m : q) {
            String k = m.alertKey(now);
            if (old.contains(k)) {
                record.add(k);
                continue;
            }
            boolean im = m.imminent(now);
            if (muted) continue;              // 끈 동안: 쌓았다가 끝나면 알림
            if (quietNow && !im) continue;    // 조용한 시간: 마감 임박만 울리고 나머지는 끝날 때
            record.add(k);
            if (m.quiet && !im) continue;     // 조용히 미션: 소리 없이 목록에만
            sound = true;
            if (im) imm = true;
        }
        return new Result(sound, imm, record);
    }

    /**
     * 이 미션이 t 에 다시 울린다고 할 때 실제로 소리가 나는 시각.
     * 알림을 끈 동안이면 끈 시간이 끝날 때, 조용한 시간이면(마감 임박이 아니면) 조용한 시간이 끝날 때.
     */
    public static long soundAt(Mission m, long now, long t, long muteUntil, Quiet quiet) {
        if (t <= 0) return t;
        if (muteUntil > 0 && t < muteUntil) t = muteUntil;
        if (quiet != null && quiet.active(t) && !m.imminent(t)) {
            long e = quiet.endAt(t);
            long ia = m.imminentAt(now); // 그 사이 마감 임박이 되면 조용한 시간에도 그때 울린다
            t = ia > t && ia < e ? ia : e;
        }
        long ex = m.expiresAt(now);
        return ex > 0 && t >= ex ? -1 : t; // 그 전에 마감이 지나면 울리지 않음
    }
}
