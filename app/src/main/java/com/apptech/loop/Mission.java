package com.apptech.loop;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.List;
import java.util.Locale;

/**
 * 미션 하나 = "어떤 앱을, 언제 열어야 하는가".
 * 일정 계산은 안드로이드 API 없이 순수 자바로만 해서 PC에서도 테스트할 수 있다.
 */
public class Mission {
    public static final int EVERY = 0;   // 매 N분 (시계 기준, 예: 60분 + 0분 = 매시 정각)
    public static final int TIMES = 1;   // 정해진 시각들 (예: 08:00, 12:00, 19:00)
    public static final int AFTER = 2;   // 쿨타임: 끝낸 뒤 N분 후 (예: 영끌 냉장고 선물 1시간)
    public static final int DAILY = 3;   // 하루 한 번: 적은 시각부터 그날 안에만 하면 됨 (예: 만보기 21:00)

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
    public long laterAt = 0;        // '나중에'를 누른 시각 (이번 회차는 뒤로 보냄)
    public boolean tpl = false;     // 추천 미션에서 온 것

    // 완료 기준: 언제 '했다'로 칠까
    public static final int DONE_AUTO = -1;  // 기본: 체크 항목 없으면 앱 열면, 있으면 직접
    public static final int DONE_TAP = 0;    // 알림(팝업)을 누른 순간
    public static final int DONE_OPEN = 1;   // 앱을 연 순간
    public static final int DONE_MANUAL = 2; // 직접 체크하거나 '다 했어요'를 눌러야
    public int doneMode = DONE_AUTO;

    /** 기간 (yyyymmdd, 0 = 제한 없음). 기간 래플처럼 정해진 날짜에만 뜨는 미션용. */
    public int fromDay = 0;
    public int toDay = 0;

    public int doneModeEff() {
        if (doneMode >= 0) return doneMode;
        return stepList().isEmpty() ? DONE_OPEN : DONE_MANUAL;
    }

    public static String doneModeText(int mode) {
        switch (mode) {
            case DONE_TAP: return "알림 누르면 완료";
            case DONE_OPEN: return "앱 열면 완료";
            case DONE_MANUAL: return "직접 체크해야 완료";
            default: return "자동";
        }
    }

    public boolean inPeriod(long t) {
        int d = day(t);
        return (fromDay == 0 || d >= fromDay) && (toDay == 0 || d <= toDay);
    }

    /** 기간이 끝났나 (종료일이 지남). */
    public boolean ended(long now) { return toDay > 0 && day(now) > toDay; }

    /** yyyymmdd 날의 0시. */
    public static long dayStart(int yyyymmdd) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(yyyymmdd / 10000, (yyyymmdd / 100) % 100 - 1, yyyymmdd % 100, 0, 0, 0);
        return c.getTimeInMillis();
    }

    public static String dayText(int yyyymmdd) {
        return ((yyyymmdd / 100) % 100) + "/" + (yyyymmdd % 100);
    }

    /** "12/1~12/31 · D-28" 같은 기간 표시. 기간이 없으면 "". */
    public String periodText(long now) {
        if (fromDay == 0 && toDay == 0) return "";
        String r = (fromDay > 0 ? dayText(fromDay) : "") + "~" + (toDay > 0 ? dayText(toDay) : "");
        int today = day(now);
        if (fromDay > 0 && today < fromDay) {
            long dd = (dayStart(fromDay) - dayStart(today)) / 86_400_000L;
            return r + " · " + dd + "일 뒤 시작";
        }
        if (toDay > 0) {
            if (today > toDay) return r + " · 끝남";
            long dd = Math.round((dayStart(toDay) - dayStart(today)) / 86_400_000.0);
            return r + (dd == 0 ? " · 오늘 마지막" : " · D-" + dd);
        }
        return r;
    }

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

    // 항목 끝에 "×3", " x3", "3번", "3회"가 붙으면 3번 세는 항목.
    // 끝에 " [하루1번]"이 붙으면 회차가 바뀌어도 그날 한 번 하면 끝인 항목 (출석 등).
    private static final Pattern CNT = Pattern.compile("^(.*?)(?:\\s+[xX]|\\s*[×*])\\s*(\\d+)\\s*$|^(.*?)\\s*(\\d+)\\s*(?:번|회)\\s*$");
    public static final String DAILY_MARK = "[하루1번]";

    /** 한 줄을 {이름, 횟수, 하루1번}으로 나눈다. */
    public static Object[] splitStep(String line) {
        String l = line.trim();
        boolean daily = false;
        if (l.endsWith(DAILY_MARK)) {
            daily = true;
            l = l.substring(0, l.length() - DAILY_MARK.length()).trim();
        }
        Matcher m = CNT.matcher(l);
        if (m.matches()) {
            String label = m.group(1) != null ? m.group(1) : m.group(3);
            String n = m.group(2) != null ? m.group(2) : m.group(4);
            try {
                int t = Integer.parseInt(n);
                if (!label.trim().isEmpty() && t >= 1 && t <= 99) return new Object[]{label.trim(), t, daily};
            } catch (Exception ignored) { }
        }
        return new Object[]{l, 1, daily};
    }

    public static String joinStep(String label, int target, boolean daily) {
        String s = target > 1 ? label.trim() + " ×" + target : label.trim();
        return daily ? s + " " + DAILY_MARK : s;
    }

    public String stepLabel(int i) { return (String) splitStep(stepList().get(i))[0]; }

    public int stepTarget(int i) { return (Integer) splitStep(stepList().get(i))[1]; }

    public boolean stepDaily(int i) { return (Boolean) splitStep(stepList().get(i))[2]; }

    public String dailyDone = "";   // 하루1번 항목의 횟수 "i:n"
    public int dailyKey = 0;        // 그 날짜 yyyymmdd

    public static int day(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
    }

    private static void parseInto(Map<Integer, Integer> out, String src, List<String> st, boolean wantDaily) {
        if (src == null || src.isEmpty()) return;
        for (String x : src.split(",")) {
            try {
                String[] p = x.trim().split(":");
                int i = Integer.parseInt(p[0]);
                if (i < 0 || i >= st.size()) continue;
                Object[] sp = splitStep(st.get(i));
                if ((Boolean) sp[2] != wantDaily) continue;
                int t = (Integer) sp[1];
                out.put(i, p.length > 1 ? Math.min(t, Integer.parseInt(p[1])) : t);
            } catch (Exception ignored) { }
        }
    }

    /** 이번 회차(하루1번 항목은 오늘)의 항목별 횟수. */
    private Map<Integer, Integer> counts(long now) {
        Map<Integer, Integer> out = new HashMap<>();
        List<String> st = stepList();
        if (stepsKey == stepCycle(now)) parseInto(out, stepsDone, st, false);
        if (dailyKey == day(now)) parseInto(out, dailyDone, st, true);
        return out;
    }

    private void putCounts(Map<Integer, Integer> m, long now) {
        StringBuilder cyc = new StringBuilder(), dly = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : m.entrySet()) {
            if (e.getValue() <= 0 || e.getKey() >= stepList().size()) continue;
            StringBuilder b = stepDaily(e.getKey()) ? dly : cyc;
            b.append(b.length() == 0 ? "" : ",").append(e.getKey()).append(':').append(e.getValue());
        }
        stepsDone = cyc.toString();
        stepsKey = stepCycle(now);
        dailyDone = dly.toString();
        dailyKey = day(now);
    }

    public int stepCount(int i, long now) {
        Integer v = counts(now).get(i);
        return v == null ? 0 : v;
    }

    public boolean stepDone(int i, long now) { return stepCount(i, now) >= stepTarget(i); }

    /** 횟수를 바꾼다. 모든 항목이 다 차면 이번 회차 완료(lastDone)로 기록한다. */
    public void setCount(int i, int n, long now) {
        Map<Integer, Integer> m = counts(now);
        int before = stepsLeft(now);
        m.put(i, Math.max(0, Math.min(stepTarget(i), n)));
        putCounts(m, now);
        if (before > 0 && stepsLeft(now) == 0) lastDone = now;
    }

    public void setStep(int i, boolean on, long now) { setCount(i, on ? stepTarget(i) : 0, now); }

    /** 이번 회차를 통째로 완료 처리 (건너뛰기 / 다 했어요). */
    public void finishCycle(long now) {
        if (type != AFTER) {
            Map<Integer, Integer> m = new HashMap<>();
            for (int i = 0; i < stepList().size(); i++) m.put(i, stepTarget(i));
            putCounts(m, now);
        }
        lastDone = now;
    }

    /** 아직 안 한 항목 이름들. */
    public List<String> remaining(long now) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < stepList().size(); i++) if (!stepDone(i, now)) {
            int t = stepTarget(i);
            out.add(stepLabel(i) + (t > 1 ? " " + stepCount(i, now) + "/" + t : ""));
        }
        return out;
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
            // 직접 고른 시각은 활동 시간과 상관없이 그대로 (06:00을 골랐는데 활동 시간 07:00 때문에 안 울리면 안 되니까)
            out.addAll(timeList());
        } else if (type == DAILY) {
            List<Integer> tl = timeList();
            out.add(tl.isEmpty() ? start : tl.get(0));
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

    public static int minuteOfDay(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    /** t 이후(초과) 첫 알림 시각. 없으면 -1. */
    public long nextAfter(long t) {
        if (!enabled || ended(t)) return -1;
        if (fromDay > 0 && day(t) < fromDay) t = dayStart(fromDay) - 1; // 시작일 전이면 시작일부터
        long x = nextAfterRaw(t);
        return (x > 0 && inPeriod(x)) ? x : -1;
    }

    private long nextAfterRaw(long t) {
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
        if (!inPeriod(now)) return false;
        if (type == AFTER) {
            if (!inWindow(minuteOfDay(now))) return false;
            return lastDone == 0 || now >= lastDone + Math.max(1, after) * 60_000L;
        }
        long prev = prevAtOrBefore(now);
        if (prev <= 0 || prev <= lastDone || !inPeriod(prev)) return false;
        // 지난 회차는 그날 자정까지만 (하루 한 번·놓친 시각이 다음 날까지 남지 않게). 활동 시간이 자정을 넘기면 예외.
        return day(prev) == day(now) || start > end;
    }

    /** 이번 회차에 이미 열어 봤거나 '나중에'를 눌러서 뒤로 보낸 미션인가. */
    public boolean deferred(long now) {
        long ds = dueSince(now);
        return (lastOpen > 0 && lastOpen >= ds) || (laterAt > 0 && laterAt >= ds);
    }

    /** 뒤로 보낸 시각 (먼저 뒤로 보낸 것이 먼저 다시 나온다). */
    public long deferAt() { return Math.max(lastOpen, laterAt); }

    /** 미리 할 수 있는 미션인가: 하루 한 번·정해진 시각이고 체크 항목이 0~1개. */
    public boolean canPreDone() {
        return (type == DAILY || type == TIMES) && stepList().size() <= 1;
    }

    /** 다음 회차를 미리 완료 처리한다 (출석을 알림 전에 이미 한 경우). 처리한 회차 시각, 못 하면 -1. */
    public long preDone(long now) {
        if (type == AFTER) return -1;
        long n = nextAfter(now);
        if (n <= 0) return -1;
        Map<Integer, Integer> all = new HashMap<>();
        for (int i = 0; i < stepList().size(); i++) all.put(i, stepTarget(i));
        putCounts(all, n);
        lastDone = n;
        return n;
    }

    /** n 회차를 미리 해 뒀나. */
    public boolean preDoneFor(long n) { return n > 0 && lastDone >= n; }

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
            case DAILY: {
                List<Integer> tl = timeList();
                return "하루 한 번 · " + hm(tl.isEmpty() ? start : tl.get(0)) + "부터";
            }
            case AFTER:
                return "쿨타임 · 끝낸 뒤 " + after + "분";
            default: {
                int mm = ((offset % 60) + 60) % 60;
                String at = mm == 0 ? "정각" : String.format(Locale.US, "%02d분", mm);
                if (every % 60 != 0) return every + "분마다" + w;
                return (every == 60 ? "매시 " : (every / 60) + "시간마다 ") + at + w;
            }
        }
    }

    public String name() {
        return (appLabel == null || appLabel.isEmpty() ? pkg : appLabel) + (title == null || title.isEmpty() ? "" : " · " + title);
    }
}
