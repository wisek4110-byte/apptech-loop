package com.apptech.loop;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 미션 하나 = "어떤 앱을, 언제 열어야 하는가".
 * 일정 계산은 안드로이드 API 없이 순수 자바로만 해서 PC에서도 테스트할 수 있다.
 */
public class Mission {
    public static final int EVERY = 0;   // 매 N분 (시계 기준, 예: 60분 + 0분 = 매시 정각)
    public static final int TIMES = 1;   // 정해진 시각들 (예: 08:00, 12:00, 19:00)
    public static final int AFTER = 2;   // 마지막으로 연 뒤 N분 후 (예: 영끌 냉장고 1시간)

    public String id;
    public String pkg = "";
    public String appLabel = "";
    public String title = "";
    public int type = EVERY;
    public int every = 60;
    public int offset = 0;
    public String times = "";
    public int after = 60;
    public int start = 7 * 60;      // 활동 시간 시작 (하루 중 분)
    public int end = 23 * 60 + 59;  // 활동 시간 끝 (포함)
    public String link = "";
    public boolean main = false;
    public boolean enabled = true;
    public long lastDone = 0;
    /** 체크리스트: 한 줄에 하나 (하나머니처럼 할 게 여러 개인 미션용). 회차마다 초기화. */
    public String steps = "";
    public String stepsDone = "";   // 체크한 줄 번호들 "0,2,3"
    public long stepsKey = 0;       // 체크한 회차
    public int nag = 0;             // 안 했으면 N분마다 다시 알림 (0 = 끔)
    public long lastOpen = 0;       // 마지막으로 이 앱을 연 시각
    public boolean tpl = false;     // 추천 미션에서 온 것

    /** 체크리스트 회차: 정각/시각 미션은 그 회차 시각, 쿨타임 미션은 마지막으로 다 한 시각. */
    public long stepCycle(long now) {
        if (type == AFTER) return lastDone;
        return prevAtOrBefore(now);
    }

    public List<String> stepList() {
        List<String> out = new ArrayList<>();
        if (steps == null) return out;
        for (String l : steps.split("\\r?\\n")) if (!l.trim().isEmpty()) out.add(l.trim());
        return out;
    }

    private List<Integer> doneIdx(long now) {
        List<Integer> out = new ArrayList<>();
        if (stepsKey != stepCycle(now) || stepsDone == null) return out;
        for (String x : stepsDone.split(",")) {
            try { out.add(Integer.parseInt(x.trim())); } catch (Exception ignored) { }
        }
        return out;
    }

    public boolean stepDone(int i, long now) { return doneIdx(now).contains(i); }

    /** 체크를 바꾼다. 다 체크하면 이번 회차 완료(lastDone)로 기록한다. */
    public void setStep(int i, boolean on, long now) {
        List<Integer> d = doneIdx(now);
        d.remove(Integer.valueOf(i));
        if (on) d.add(i);
        StringBuilder b = new StringBuilder();
        for (int x : d) b.append(b.length() == 0 ? "" : ",").append(x);
        stepsDone = b.toString();
        stepsKey = stepCycle(now);
        if (on && stepsLeft(now) == 0) lastDone = now;
    }

    /** 이번 회차를 통째로 완료 처리 (건너뛰기 / 다 했어요). */
    public void finishCycle(long now) {
        if (type != AFTER) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < stepList().size(); i++) b.append(i == 0 ? "" : ",").append(i);
            stepsDone = b.toString();
            stepsKey = stepCycle(now);
        }
        lastDone = now;
    }

    public int stepsLeft(long now) {
        int n = stepList().size(), left = 0;
        for (int i = 0; i < n; i++) if (!stepDone(i, now)) left++;
        return left;
    }

    // ---------- 시각 문자열 ----------
    public static int parseHm(String s, int def) {
        if (s == null) return def;
        s = s.trim().replace('시', ':').replace("분", "");
        String[] p = s.split("[:.]");
        try {
            int h = Integer.parseInt(p[0].trim());
            int m = p.length > 1 && !p[1].trim().isEmpty() ? Integer.parseInt(p[1].trim()) : 0;
            if (h == 24 && m == 0) return 23 * 60 + 59;
            if (h < 0 || h > 23 || m < 0 || m > 59) return def;
            return h * 60 + m;
        } catch (Exception e) {
            return def;
        }
    }

    public static String hm(int min) {
        return String.format(Locale.US, "%02d:%02d", min / 60, min % 60);
    }

    public List<Integer> timeList() {
        List<Integer> out = new ArrayList<>();
        if (times == null) return out;
        for (String t : times.split("[,\\s/]+")) {
            if (t.trim().isEmpty()) continue;
            int v = parseHm(t, -1);
            if (v >= 0 && !out.contains(v)) out.add(v);
        }
        Collections.sort(out);
        return out;
    }

    public boolean inWindow(int m) {
        if (start <= end) return m >= start && m <= end;
        return m >= start || m <= end; // 자정을 넘기는 활동 시간
    }

    /** EVERY / TIMES 방식에서 하루 중 알림이 울리는 분 목록. */
    List<Integer> slotsOfDay() {
        List<Integer> out = new ArrayList<>();
        if (type == TIMES) {
            for (int t : timeList()) if (inWindow(t)) out.add(t);
        } else if (type == EVERY) {
            int n = Math.max(5, every);
            int off = ((offset % n) + n) % n;
            for (int m = off; m < 1440; m += n) if (inWindow(m)) out.add(m);
        }
        return out;
    }

    private static long at(long base, int dayOffset, int minuteOfDay) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(base);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        c.add(Calendar.DAY_OF_MONTH, dayOffset);
        c.add(Calendar.MINUTE, minuteOfDay);
        return c.getTimeInMillis();
    }

    static int minuteOfDay(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /** t 이후(초과) 첫 알림 시각. 없으면 -1. */
    public long nextAfter(long t) {
        if (!enabled) return -1;
        if (type == AFTER) {
            long due = lastDone == 0 ? t : lastDone + Math.max(1, after) * 60_000L;
            if (due <= t) due = t + 1000;
            return pushIntoWindow(due);
        }
        List<Integer> slots = slotsOfDay();
        if (slots.isEmpty()) return -1;
        for (int d = 0; d <= 1; d++) {
            for (int m : slots) {
                long x = at(t, d, m);
                if (x > t) return x;
            }
        }
        return -1;
    }

    /** t 이전(이하)의 가장 최근 알림 시각. 없으면 -1. */
    public long prevAtOrBefore(long t) {
        List<Integer> slots = slotsOfDay();
        if (slots.isEmpty()) return -1;
        for (int d = 0; d >= -1; d--) {
            for (int i = slots.size() - 1; i >= 0; i--) {
                long x = at(t, d, slots.get(i));
                if (x <= t) return x;
            }
        }
        return -1;
    }

    /** 활동 시간 밖이면 다음 활동 시작 시각으로 민다. */
    long pushIntoWindow(long due) {
        if (inWindow(minuteOfDay(due))) return due;
        long s = at(due, 0, start);
        if (s <= due) s = at(due, 1, start);
        return s;
    }

    /** 지금 해야 하는(놓친 것 포함) 상태인가. */
    public boolean isDue(long now) {
        if (!enabled || pkg == null || pkg.isEmpty()) return false;
        if (type == AFTER) {
            if (!inWindow(minuteOfDay(now))) return false;
            return lastDone == 0 || now >= lastDone + Math.max(1, after) * 60_000L;
        }
        long prev = prevAtOrBefore(now);
        return prev > 0 && prev > lastDone;
    }

    /** 대기열 정렬용: 언제부터 밀려 있었나. */
    public long dueSince(long now) {
        if (type == AFTER) return lastDone == 0 ? 0 : lastDone + Math.max(1, after) * 60_000L;
        return prevAtOrBefore(now);
    }

    public String scheduleText() {
        String w = (start == 0 && end >= 23 * 60 + 59) ? "" : " · " + hm(start) + "~" + hm(end);
        switch (type) {
            case TIMES: {
                StringBuilder b = new StringBuilder();
                for (int t : timeList()) b.append(b.length() == 0 ? "" : ", ").append(hm(t));
                return (b.length() == 0 ? "시각 없음" : b.toString()) + w;
            }
            case AFTER:
                return "연 뒤 " + after + "분마다" + w;
            default:
                if (every == 60) return "매시 " + String.format(Locale.US, "%02d", ((offset % 60) + 60) % 60) + "분" + w;
                return every + "분마다" + (offset % every != 0 ? " (+" + offset % every + "분)" : "") + w;
        }
    }

    public String name() {
        return (appLabel == null || appLabel.isEmpty() ? pkg : appLabel) + (title == null || title.isEmpty() ? "" : " · " + title);
    }
}
