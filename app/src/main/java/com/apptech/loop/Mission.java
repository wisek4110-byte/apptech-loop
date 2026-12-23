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
    public int nag = 0;             // 안 했으면 N분마다 다시 알림 (0 = 끔). 회차마다 최대 NAG_MAX 번
    public boolean quiet = false;   // 조용히: 소리 없이 목록에만 (출석·만보기처럼 아무 때나 해도 되는 것)
    public long lastOpen = 0;       // 마지막으로 이 앱을 연 시각
    public long laterAt = 0;        // '나중에'를 누른 시각 (이번 회차는 뒤로 보냄)
    public boolean tpl = false;     // 추천 미션에서 온 것

    // 완료 기준: 언제 '했다'로 칠까
    public static final int DONE_AUTO = -1;  // 기본: 체크 항목 없으면 앱 열면, 있으면 직접
    public static final int DONE_TAP = 0;    // 알림(팝업)을 누른 순간
    public static final int DONE_OPEN = 1;   // 앱을 연 순간
    public static final int DONE_MANUAL = 2; // 직접 체크하거나 '다 했어요'를 눌러야
    public static final int DONE_ASK = 3;    // 앱을 열고 돌아오면 '다 했어요?'를 묻는다 (알림으로도)
    public int doneMode = DONE_AUTO;

    /**
     * 기간 (yyyymmdd, 0 = 제한 없음). 기간 래플처럼 정해진 날짜·시각에만 뜨는 미션용.
     * fromMin: 시작 시각(하루 중 분, 0 = 시작일 0시부터). toMin: 마감 시각 — '이 시각 전까지' (DAY_END = 마감일 하루 끝까지).
     */
    public int fromDay = 0;
    public int fromMin = 0;
    public int toDay = 0;
    public int toMin = DAY_END;
    public static final int DAY_END = 24 * 60;

    // 긴급: 아침·저녁처럼 시각이 정해져 있고 지나면 다시 못 하는 미션
    // 평소엔 목록 순서대로 보통 알림. 마감 warnMin 분 전부터는 맨 위로 올라오고 한 번 더 알림. 마감이 지나면 놓친 것으로 사라짐
    public boolean urgent = false;
    public int windowMin = 0;       // 마감: 그 회차 시각부터 N분까지 (0 = 다음 회차 전까지, 마지막 회차는 그날 끝까지)
    public int warnMin = 30;        // 마감 N분 전 리마인드 (0 = 끔: 맨 위로 올라오지도 않음)

    // 하루 최대 횟수: 정해진 횟수를 채우면 그날은 더 알리지 않는다 (매시 정각·쿨타임 미션용)
    public int maxPerDay = 0;       // 0 = 제한 없음
    public int doneCount = 0;       // doneDay 날 완료한 횟수
    public int doneDay = 0;

    /**
     * 실제로 쓰는 완료 기준. 직접 고른 것은 체크 항목이 여러 개여도 그대로 따른다
     * ('앱 열면 완료'면 항목까지 한꺼번에 완료). 자동이면 항목이 없을 때만 앱 열면 완료, 있으면 직접 체크.
     */
    public int doneModeEff() {
        return effMode(doneMode, stepList().size());
    }

    static int effMode(int mode, int steps) {
        if (mode >= DONE_TAP && mode <= DONE_ASK) return mode;
        return steps == 0 ? DONE_OPEN : DONE_MANUAL;
    }

    /** 완료 기준이 실제로 어떻게 동작하는지 한 줄 (미션 수정 화면용). */
    public static String doneEffText(int mode, int steps) {
        String all = steps >= 2 ? " — 체크 항목 " + steps + "개 모두 한꺼번에" : "";
        switch (effMode(mode, steps)) {
            case DONE_TAP: return "알림·팝업을 누르면 바로 완료" + all;
            case DONE_OPEN: return "앱을 열면 바로 완료" + all;
            case DONE_ASK: return "앱을 열고 이 앱으로 돌아오면 '다 했어요?'를 물어요"
                    + (steps >= 2 ? ". 일부만 했으면 한 것만 골라요" : "") + ". 알림에서도 답할 수 있어요";
            default: return steps >= 2 ? "한 것만 직접 체크해요 (다 했으면 '다 했어요')" : "직접 체크하거나 '다 했어요'를 눌러야 완료";
        }
    }

    /** '다 했어요?'는 연 뒤 이 시간 안에만 묻는다. */
    public static final long ASK_MAX = 3 * 3_600_000L;

    /** askAt 에 열었던 이 미션에 '다 했어요?'를 물을 차례인가: 같은 회차이고 아직 안 끝냈고 너무 오래되지 않았으면. */
    public boolean askPending(long askAt, long now) {
        return askAt > 0 && now >= askAt && now - askAt < ASK_MAX && isDue(now) && askAt >= dueSince(now);
    }

    /** 체크 항목이 2개 이상인가. */
    public boolean multiStep() { return stepList().size() >= 2; }

    // 한 번만: 한 번 끝내면 그걸로 끝 (단발 래플 응모 등). 끝낼 때까지는 기간 마감까지 계속 할 일이고 회차 시각마다 다시 알린다.
    public boolean once = false;
    public boolean finished = false;  // 한 번만 미션을 끝냄

    /** 한 번만 미션인가 (쿨타임은 제외). */
    public boolean isOnce() { return once && type != AFTER; }

    /** 긴급으로 다룰 미션인가 (쿨타임은 정해진 시각이 없어서 제외). */
    public boolean isUrgent() { return urgent && type != AFTER; }

    public static String doneModeText(int mode) {
        switch (mode) {
            case DONE_TAP: return "알림 누르면 완료";
            case DONE_OPEN: return "앱 열면 완료";
            case DONE_MANUAL: return "직접 체크해야 완료";
            case DONE_ASK: return "열고 돌아오면 물어봄";
            default: return "자동";
        }
    }

    /** 기간 시작 시각 (시작일 + 시작 시각). 시작일이 없으면 0. */
    public long periodStart() { return fromDay > 0 ? dayStart(fromDay) + fromMin * 60_000L : 0; }

    /** 마감 시각 (이 시각 전까지). 마감일이 없으면 0. 마감 시각을 안 정했으면 마감일 하루 끝(다음 날 0시). */
    public long periodEnd() { return toDay > 0 ? dayStart(toDay) + toMin * 60_000L : 0; }

    public boolean inPeriod(long t) {
        return (fromDay == 0 || t >= periodStart()) && (toDay == 0 || t < periodEnd());
    }

    /** 기간이 끝났나 (마감 시각이 지남). */
    public boolean ended(long now) { return toDay > 0 && now >= periodEnd(); }

    // ---------- 하루 최대 횟수 ----------
    /** t 가 속한 날에 더 할 게 없나: 하루 최대 횟수를 채웠거나, 모두 '하루 1번'인 체크 항목을 다 했거나. */
    public boolean dayComplete(long t) { return limitReached(t) || dailyStepsDone(t); }

    /** 체크 항목이 모두 '하루 1번'이고 t 가 속한 날에 다 했나 (새 회차가 와도 할 게 없음). */
    private boolean dailyStepsDone(long t) {
        int n = stepList().size();
        if (n == 0 || dailyKey != day(t)) return false;
        for (int i = 0; i < n; i++) if (!stepDaily(i) || !stepDone(i, t)) return false;
        return true;
    }

    /** 하루에 여러 번 하는 미션인데 오늘 횟수가 남았나 ('오늘 N번 다 했어요'를 보여 줄지). */
    public boolean canFinishDay(long now) { return maxPerDay > 0 && !isOnce() && doneToday(now) < maxPerDay; }

    /** 오늘 횟수를 한꺼번에 다 채운다 (앱에서 여러 번을 이어서 했을 때). 그날은 더 안 울리고 내일 다시 시작. */
    public void finishDay(long now) {
        if (isDue(now)) finishCycle(now);
        if (maxPerDay > 0) setDoneToday(Math.max(maxPerDay, doneToday(now)), now);
    }

    /** t 가 속한 날의 횟수를 다 채웠나. */
    public boolean limitReached(long t) { return maxPerDay > 0 && doneDay == day(t) && doneCount >= maxPerDay; }

    /** 오늘 완료한 횟수. */
    public int doneToday(long now) { return doneDay == day(now) ? doneCount : 0; }

    /** 오늘 횟수를 직접 고친다 (앱 밖에서 이미 했을 때). */
    public void setDoneToday(int n, long now) {
        doneDay = day(now);
        doneCount = Math.max(0, n);
    }

    private void countDone(long t) {
        int d = day(t);
        if (doneDay != d) {
            doneDay = d;
            doneCount = 0;
        }
        doneCount++;
    }

    /** 이번 회차를 끝냈다고 기록하고 하루 횟수에 센다. 같은 회차를 체크했다 풀었다 해도 한 번만 센다. */
    private void complete(long now) {
        long cyc = type == AFTER ? 0 : prevAtOrBefore(now);
        boolean again = cyc > 0 && lastDone >= cyc;
        lastDone = now;
        if (!again) countDone(now);
        if (isOnce()) finished = true;
    }

    /** "하루 최대 5번 · 오늘 3번" 표시. 제한이 없으면 "". */
    public String limitText(long now) {
        if (maxPerDay <= 0) return "";
        return "하루 최대 " + maxPerDay + "번 · 오늘 " + doneToday(now) + "번";
    }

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

    /** "40분", "2시간 10분", "3일 4시간" 같은 남은 시간 (올림). */
    public static String leftText(long ms) {
        long min = Math.max(0, (ms + 59_999L) / 60_000L);
        if (min < 1) return "1분 미만";
        if (min < 60) return min + "분";
        if (min < 24 * 60) return (min / 60) + "시간" + (min % 60 > 0 ? " " + (min % 60) + "분" : "");
        long hh = (min % (24 * 60)) / 60;
        return (min / (24 * 60)) + "일" + (hh > 0 ? " " + hh + "시간" : "");
    }

    /** "12/1~12/20 18:00 · D-5", "12/1~12/20 18:00 · 오늘 18:00 마감 (3시간 남음)" 같은 기간 표시. 기간이 없으면 "". */
    public String periodText(long now) { return periodText(now, true); }

    /** countdown=false 면 마감까지 남은 시간은 뺀다 (카드처럼 남은 시간을 따로 보여 주는 곳용). */
    public String periodText(long now, boolean countdown) {
        if (fromDay == 0 && toDay == 0) return "";
        String r = (fromDay > 0 ? dayText(fromDay) + (fromMin > 0 ? " " + hm(fromMin) : "") : "")
                + "~" + (toDay > 0 ? dayText(toDay) + (toMin < DAY_END ? " " + hm(toMin) : "") : "");
        int today = day(now);
        if (fromDay > 0 && now < periodStart()) {
            long dd = Math.round((dayStart(fromDay) - dayStart(today)) / 86_400_000.0);
            return r + (dd == 0 ? " · 오늘 " + hm(fromMin) + " 시작" : " · " + dd + "일 뒤 시작");
        }
        if (toDay > 0) {
            if (now >= periodEnd()) return r + " · 끝남";
            long dd = Math.round((dayStart(toDay) - dayStart(today)) / 86_400_000.0);
            if (dd > 0) return r + " · D-" + dd;
            return r + (toMin < DAY_END ? " · 오늘 " + hm(toMin) + " 마감" + (countdown ? " (" + leftText(periodEnd() - now) + " 남음)" : "") : " · 오늘 마지막");
        }
        return r;
    }

    /** 체크리스트 회차: 정각/시각 미션은 그 회차 시각, 쿨타임 미션은 마지막으로 다 한 시각. */
    public long stepCycle(long now) {
        if (isOnce()) return 1; // 한 번만: 체크한 것이 끝낼 때까지 그대로 남게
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
        if (before > 0 && stepsLeft(now) == 0) complete(now);
    }

    public void setStep(int i, boolean on, long now) { setCount(i, on ? stepTarget(i) : 0, now); }

    /** 이번 회차를 통째로 완료 처리 (건너뛰기 / 다 했어요). */
    public void finishCycle(long now) {
        // 쿨타임은 끝내면 회차가 새로 시작하니 보통 항목은 비워 두고, '하루 1번' 항목은 오늘 한 것으로 남긴다
        // (안 남기면 횟수를 다 채웠는데도 쿨타임 뒤에 또 울린다)
        Map<Integer, Integer> m = new HashMap<>();
        for (int i = 0; i < stepList().size(); i++) if (type != AFTER || stepDaily(i)) m.put(i, stepTarget(i));
        putCounts(m, now);
        complete(now);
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

    /**
     * 그날의 minuteOfDay 회차 시각. 기간 시작 시각이 그날 회차보다 늦으면 시작 시각에 맞춘다
     * (래플이 14:00에 열리는데 09:00 회차라서 다음 날까지 기다리지 않게).
     */
    private long slotAt(long base, int dayOffset, int minuteOfDay) {
        long x = at(base, dayOffset, minuteOfDay);
        if (fromDay > 0) {
            long ps = periodStart();
            if (x < ps && day(x) == fromDay) x = ps;
        }
        return x;
    }

    /** t 이후(초과) 첫 알림 시각. 없으면 -1. */
    public long nextAfter(long t) {
        if (!enabled || ended(t) || (isOnce() && finished)) return -1;
        if (fromDay > 0 && t < periodStart()) t = periodStart() - 1; // 시작 전이면 시작 시각부터
        for (int guard = 0; guard < 3; guard++) {
            long x = nextAfterRaw(t);
            if (x <= 0 || !inPeriod(x)) return -1;
            // 그날 횟수(또는 하루 1번 항목)를 다 채웠으면 그날은 건너뛰고 다음 날 첫 회차부터
            if (!isOnce() && dayComplete(x)) {
                t = at(x, 1, 0) - 1;
                continue;
            }
            return x;
        }
        return -1;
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
                long x = slotAt(t, d, m);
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
                long x = slotAt(t, d, slots.get(i));
                if (x <= t) return x;
            }
        }
        return -1;
    }

    // ---------- 긴급: 마감 ----------
    /** 회차 시각 ds 의 마감 시각. 긴급 미션이 아니면 0. 마감이 지나면 그 회차는 놓친 것으로 친다. */
    long windowEnd(long ds) {
        if (!isUrgent() || ds <= 0 || isOnce()) return 0; // 한 번만 미션은 회차가 아니라 기간 마감이 마감
        if (windowMin > 0) return ds + windowMin * 60_000L;
        long mid = at(ds, 1, 0);          // 그날 끝
        long nx = nextAfterRaw(ds);       // 다음 회차
        if (start > end) return nx > 0 ? nx : mid;  // 활동 시간이 자정을 넘기면 다음 회차까지
        return nx > 0 ? Math.min(nx, mid) : mid;
    }

    /**
     * 지금 회차의 마감 시각: 긴급 미션의 마감과 기간(래플) 마감 시각 중 빠른 것. 없으면 -1.
     * 지금 할 일에 올라 있는 미션에만 의미가 있다.
     */
    public long expiresAt(long now) {
        long e = isUrgent() ? windowEnd(prevAtOrBefore(now)) : 0;
        long pe = periodEnd();
        if (pe > 0 && (e <= 0 || pe < e)) e = pe;
        return e > 0 ? e : -1;
    }

    /** 마감 임박 알림 시각 (마감 warnMin 분 전). 긴급 미션이 아니거나 알림을 껐으면 -1. */
    public long warnAt(long now) {
        if (!isUrgent() || warnMin <= 0) return -1;
        long e = expiresAt(now);
        if (e <= 0) return -1;
        long w = e - warnMin * 60_000L;
        return w > prevAtOrBefore(now) ? w : -1; // 회차 시각보다 앞서면 그 회차 알림이 곧 경고
    }

    /** 마감 임박 구간이 시작되는 시각 (마감 warnMin 분 전). 긴급이 아니거나 리마인드를 껐으면 -1. */
    public long imminentAt(long now) {
        if (!isUrgent() || warnMin <= 0) return -1;
        long e = expiresAt(now);
        return e > 0 ? e - warnMin * 60_000L : -1;
    }

    /** 마감 임박인가: 이때만 맨 위로 올라오고 한 번 알린다. 지금 할 일인 미션에만 의미가 있다. */
    public boolean imminent(long now) {
        long w = imminentAt(now);
        return w > 0 && now >= w && now < expiresAt(now);
    }

    /**
     * 알림 키: 이 키가 새로 생기면 울린다. 회차가 바뀌거나, 다시 알림 차례가 되거나, 마감 임박 구간에 들어설 때.
     * 마감 임박 구간에서는 키가 그대로라서 한 번만 울린다.
     */
    public String alertKey(long now) {
        String k = id + "@" + dueSince(now);
        if (imminent(now)) return warnAt(now) > 0 ? k + "!w" : k; // 회차 시각부터 임박이면 그 회차 알림이 곧 임박 알림
        long n = nagCount(now);
        if (n > 0) k += "#" + nagBase(now) + ":" + n;
        return k;
    }

    /** 출석·만보기처럼 아무 때나 해도 되는 미션인가 (조용히를 기본으로 켤 대상). */
    public static boolean looksQuiet(Mission m) {
        String t = m.title == null ? "" : m.title;
        if (t.contains("만보기")) return true;
        if (!t.contains("출석")) return false;
        for (String st : m.stepList()) if (!st.contains("출석")) return false; // 출석 말고 다른 것도 있으면 제때 해야 할 수 있음
        return true;
    }

    /** 긴급 설명: "⏰ 긴급 · 다음 회차 전까지 · 마감 30분 전에 맨 위로 + 한 번 알림". 긴급이 아니면 "". */
    public String urgentText() {
        if (!isUrgent()) return "";
        String w = isOnce() ? (toDay > 0 ? "기간 마감까지" : "마감 없음")
                : windowMin > 0 ? "회차 시각부터 " + windowMin + "분 안에" : (type == DAILY ? "그날 끝까지" : "다음 회차 전까지");
        return "⏰ 긴급 · " + w + (warnMin > 0 ? " · 마감 " + warnMin + "분 전에 맨 위로 + 한 번 알림" : "");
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
        if (!dueRaw(now)) return false;
        // 체크 항목이 모두 '하루 1번'이라 오늘 이미 다 했으면, 새 회차가 와도 할 게 없음 (이미 한 것으로 울리지 않게)
        return stepList().isEmpty() || stepsLeft(now) > 0;
    }

    private boolean dueRaw(long now) {
        if (!enabled || pkg == null || pkg.isEmpty()) return false;
        if (!inPeriod(now)) return false;
        if (isOnce()) {
            // 한 번만: 첫 회차 시각부터 끝낼 때까지(기간이 있으면 마감까지) 날이 바뀌어도 계속 할 일
            if (finished) return false;
            long first = nextAfterRaw(lastDone);
            return first > 0 && now >= first;
        }
        if (limitReached(now)) return false; // 오늘 정한 횟수를 다 했음
        if (type == AFTER) {
            if (!inWindow(minuteOfDay(now))) return false;
            return lastDone == 0 || now >= lastDone + Math.max(1, after) * 60_000L;
        }
        long prev = prevAtOrBefore(now);
        if (prev <= 0 || prev <= lastDone || !inPeriod(prev)) return false;
        // 지난 회차는 그날 자정까지만 (하루 한 번·놓친 시각이 다음 날까지 남지 않게). 활동 시간이 자정을 넘기면 예외.
        if (!(day(prev) == day(now) || start > end)) return false;
        if (limitReached(prev)) return false; // 자정을 넘긴 어제 회차: 어제 횟수를 다 채웠으면 0시에 다시 뜨지 않게
        long we = windowEnd(prev);
        return we <= 0 || now < we; // 긴급 미션은 마감이 지나면 놓친 것
    }

    /** 할 일 순서: 목록 순서대로 / 정각마다 처음부터 (미룬 것을 풀고 목록 순서로) / 먼저 밀린 것부터. */
    public static final int ORDER_LIST = 0, ORDER_HOURLY = 1, ORDER_DUE = 2;

    /** t 가 속한 시각의 정각 (10:37 → 10:00). */
    public static long hourStart(long t) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /**
     * 순서를 정할 때 뒤로 보낼 미션인가. '정각마다 처음부터'면 이번 정각 전에 미룬 것은 풀어서 목록 자리로 돌린다
     * (알림·다시 알림 시각은 그대로, 순서만).
     */
    public boolean deferredInOrder(long now, int mode) {
        if (!deferred(now)) return false;
        return mode != ORDER_HOURLY || deferAt() >= hourStart(now);
    }

    /**
     * 지금 할 일 순서: 마감 임박(마감 빠른 순) → 안 미룬 것 → 등록 순서(또는 먼저 밀린 순).
     * 긴급 미션도 평소엔 등록 순서를 따르고, 마감 N분 전부터만 메인 앱보다 먼저 맨 위로 온다.
     */
    public static java.util.Comparator<Mission> queueOrder(final List<Mission> all, final long now, final int mode) {
        final boolean byDue = mode == ORDER_DUE;
        return (a, b) -> {
            boolean ua = a.imminent(now), ub = b.imminent(now);
            if (ua != ub) return ua ? -1 : 1;
            // 이번 회차에 이미 열어 봤거나 '나중에'를 누른 미션은 뒤로, 먼저 미룬 것부터 다시
            boolean oa = a.deferredInOrder(now, mode), ob = b.deferredInOrder(now, mode);
            if (oa != ob) return oa ? 1 : -1;
            if (ua) {
                long ea = a.expiresAt(now), eb = b.expiresAt(now);
                if (ea <= 0) ea = Long.MAX_VALUE;
                if (eb <= 0) eb = Long.MAX_VALUE;
                if (ea != eb) return Long.compare(ea, eb);
                return Integer.compare(all.indexOf(a), all.indexOf(b));
            }
            if (oa) {
                int k = Long.compare(a.deferAt(), b.deferAt());
                if (k != 0) return k;
            }
            if (!byDue) return Integer.compare(all.indexOf(a), all.indexOf(b));
            long da = a.dueSince(now), db = b.dueSince(now);
            if (da != db) return Long.compare(da, db);
            if (a.main != b.main) return a.main ? -1 : 1;
            return Integer.compare(all.indexOf(a), all.indexOf(b));
        };
    }

    // ---------- 나중에 · 다시 알림 ----------
    /** '다시 알림'을 꺼 둔 미션도 '나중에'를 누르면 이만큼(분) 뒤에 한 번 더 알린다. */
    public static final int LATER_MIN = 30;
    /** 다시 알림은 회차마다(나중에를 누르면 그때부터) 최대 이만큼만. 그 뒤로는 목록에만 남는다. */
    public static final int NAG_MAX = 2;

    /** 이번 회차에 '나중에'를 눌렀나. */
    public boolean laterNow(long now) {
        return laterAt > 0 && laterAt >= dueSince(now) && laterAt <= now;
    }

    /** 이번 회차에 미룬(나중에·앱 열기) 마지막 시각. 없으면 0. */
    long deferredSince(long now) {
        long ds = dueSince(now), d = 0;
        if (lastOpen > 0 && lastOpen >= ds && lastOpen <= now) d = lastOpen;
        if (laterAt > 0 && laterAt >= ds && laterAt <= now) d = Math.max(d, laterAt);
        return d;
    }

    /** 다시 알림 간격(ms). 0 = 다시 안 알림. */
    long nagStep(long now) {
        if (nag > 0) return nag * 60_000L;
        return laterNow(now) ? LATER_MIN * 60_000L : 0;
    }

    /** 다시 알림을 세는 기준: 이번 회차에 미뤘으면 미룬 시각부터, 아니면 회차 시각부터. 없으면 0. */
    public long nagBase(long now) {
        long d = deferredSince(now);
        if (d > 0) return d;
        long ds = dueSince(now);
        return ds > 0 ? ds : 0;
    }

    /** 기준 시각 뒤로 지금까지 지난 다시 알림 횟수 (같은 알림을 두 번 울리지 않게 세는 용도). */
    public long nagCount(long now) {
        long step = nagStep(now), base = nagBase(now);
        if (step <= 0 || base <= 0 || now < base) return 0;
        long n = (now - base) / step;
        return Math.min(n, nag > 0 ? NAG_MAX : 1);
    }

    /**
     * 다음 다시 알림 시각 (활동 시간 안에서만). 없으면 -1. 지금 할 일인지는 부르는 쪽에서 본다.
     * '나중에'를 누르면 그때부터 다시 센다: 다시 알림 간격 뒤에, 꺼 뒀으면 LATER_MIN 분 뒤에 한 번.
     */
    public long nagAt(long now) {
        long step = nagStep(now), base = nagBase(now);
        if (step <= 0 || base <= 0) return -1;
        long n = now < base ? 1 : (now - base) / step + 1;
        if (n > (nag > 0 ? NAG_MAX : 1)) return -1; // 최대 횟수까지만 (다시 알림을 꺼 둔 미션은 '나중에' 뒤 한 번만)
        long t = base + n * step;
        long ia = imminentAt(now);
        if (ia > 0 && t >= ia) return -1; // 마감 임박 알림이 한 번 대신 울림
        return inWindow(minuteOfDay(t)) ? t : -1;
    }

    /**
     * 지금 할 일인 이 미션이 다음에 다시 울릴 시각: 다시 알림(마감 전까지만), 마감 임박 알림,
     * 같은 날 다음 회차(한 번만 미션은 날이 바뀌어도) 중 가장 이른 것. 없으면 -1.
     */
    public long nextAlertAt(long now) {
        if (!isDue(now)) return -1;
        long t = quiet ? -1 : nagAt(now); // 조용히 미션은 다시 알림도 소리 없이
        long ex = expiresAt(now);
        if (ex > 0 && t >= ex) t = -1; // 마감이 먼저 오면 그 다시 알림은 안 울림
        long w = warnAt(now);
        if (w > now && (t < 0 || w < t)) t = w; // 마감 임박 알림은 조용히 미션도 울림
        if (!quiet && type != AFTER) {
            long nx = nextAfter(now);
            if (nx > 0 && (isOnce() || day(nx) == day(now)) && (t < 0 || nx < t)) t = nx;
        }
        return t;
    }

    /** 지금 '나중에'를 누르면 다시 울릴 시각. 없으면 -1. */
    public long laterAlertAt(long now) {
        long keep = laterAt;
        laterAt = now;
        try {
            return nextAlertAt(now);
        } finally {
            laterAt = keep;
        }
    }

    /**
     * 이번 회차에 이미 열어 봤거나 '나중에'를 눌러서 뒤로 보낸 미션인가.
     * 다시 알릴 때가 되면 다시 앞줄로 돌아온다 (다시 알림이 없으면 이번 회차 내내 뒤).
     */
    public boolean deferred(long now) {
        long d = deferredSince(now);
        if (d <= 0) return false;
        long step = nagStep(now);
        return step <= 0 || now < d + step;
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
        countDone(n);
        if (isOnce()) finished = true;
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
