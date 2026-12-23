package com.apptech.loop;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** 미션 목록과 설정을 휴대폰 안에 저장한다. */
public class Store {
    private static final String PREF = "apptech";

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static List<Mission> load(Context c) {
        return fromJsonArray(prefs(c).getString("missions", "[]"));
    }

    static List<Mission> fromJsonArray(String json) {
        List<Mission> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Mission m = new Mission();
                m.id = o.optString("id", UUID.randomUUID().toString());
                m.pkg = o.optString("pkg");
                m.appLabel = o.optString("appLabel");
                m.title = o.optString("title");
                m.type = o.optInt("type", Mission.EVERY);
                m.every = o.optInt("every", 60);
                m.offset = o.optInt("offset", 0);
                m.times = o.optString("times");
                m.after = o.optInt("after", 60);
                m.start = o.optInt("start", 7 * 60);
                m.end = o.optInt("end", 23 * 60 + 59);
                m.link = o.optString("link");
                m.main = o.optBoolean("main");
                m.enabled = o.optBoolean("enabled", true);
                m.lastDone = o.optLong("lastDone");
                m.steps = o.optString("steps");
                m.stepsDone = o.optString("stepsDone");
                m.stepsKey = o.optLong("stepsKey");
                m.nag = o.optInt("nag");
                m.lastOpen = o.optLong("lastOpen");
                m.tpl = o.optBoolean("tpl");
                m.dailyDone = o.optString("dailyDone");
                m.dailyKey = o.optInt("dailyKey");
                m.doneMode = o.optInt("doneMode", Mission.DONE_AUTO);
                m.laterAt = o.optLong("laterAt");
                m.fromDay = o.optInt("fromDay");
                m.fromMin = o.optInt("fromMin", 0);
                m.toDay = o.optInt("toDay");
                m.toMin = o.optInt("toMin", Mission.DAY_END); // 예전 데이터: 마감일 하루 끝까지
                m.urgent = o.optBoolean("urgent");
                m.windowMin = o.optInt("windowMin");
                m.warnMin = o.optInt("warnMin", 30);
                m.maxPerDay = o.optInt("maxPerDay");
                m.doneCount = o.optInt("doneCount");
                m.doneDay = o.optInt("doneDay");
                m.once = o.optBoolean("once");
                m.finished = o.optBoolean("finished");
                // 예전 데이터·백업에는 없음: 출석·만보기 미션이면 '조용히'로 (소리 없이 목록에만)
                m.quiet = o.has("quiet") ? o.optBoolean("quiet") : Mission.looksQuiet(m);
                out.add(m);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<Mission> list) {
        prefs(c).edit().putString("missions", toJsonArray(list)).apply();
    }

    static String toJsonArray(List<Mission> list) {
        JSONArray a = new JSONArray();
        try {
            for (Mission m : list) {
                JSONObject o = new JSONObject();
                o.put("id", m.id).put("pkg", m.pkg).put("appLabel", m.appLabel).put("title", m.title)
                        .put("type", m.type).put("every", m.every).put("offset", m.offset).put("times", m.times)
                        .put("after", m.after).put("start", m.start).put("end", m.end).put("link", m.link)
                        .put("main", m.main).put("enabled", m.enabled).put("lastDone", m.lastDone)
                        .put("steps", m.steps).put("stepsDone", m.stepsDone).put("stepsKey", m.stepsKey)
                        .put("nag", m.nag).put("lastOpen", m.lastOpen).put("tpl", m.tpl)
                        .put("dailyDone", m.dailyDone).put("dailyKey", m.dailyKey)
                        .put("doneMode", m.doneMode).put("fromDay", m.fromDay).put("toDay", m.toDay)
                        .put("fromMin", m.fromMin).put("toMin", m.toMin)
                        .put("urgent", m.urgent).put("windowMin", m.windowMin).put("warnMin", m.warnMin)
                        .put("maxPerDay", m.maxPerDay).put("doneCount", m.doneCount).put("doneDay", m.doneDay)
                        .put("once", m.once).put("finished", m.finished).put("quiet", m.quiet)
                        .put("laterAt", m.laterAt);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        return a.toString();
    }

    // ---------- 되돌리기: 완료 처리 직전 상태 하나를 보관 ----------
    public static void keepUndo(Context c, Mission before) {
        List<Mission> one = new ArrayList<>();
        one.add(before);
        String json = toJsonArray(one);
        prefs(c).edit().putString("undo", json).putLong("undoAt", System.currentTimeMillis())
                .putString("undoName", before.name()).apply();
    }

    /** 10분 안에 완료 처리한 게 있으면 그 이름, 없으면 null. */
    public static String undoName(Context c) {
        long at = prefs(c).getLong("undoAt", 0);
        if (System.currentTimeMillis() - at > 10 * 60_000L) return null;
        return prefs(c).getString("undoName", null);
    }

    /** 되돌리기 줄에 보일 말: "✓ 이름 완료 · 오늘 3/5회". 하루 횟수를 다 채웠으면 더 안 울린다고 알려 준다. */
    public static String undoText(Context c) {
        String name = undoName(c);
        if (name == null) return "";
        String s = "✓ " + name + " 완료";
        List<Mission> one = fromJsonArray(prefs(c).getString("undo", "[]"));
        Mission m = one.isEmpty() ? null : find(load(c), one.get(0).id);
        long now = System.currentTimeMillis();
        if (m == null || m.isOnce() || m.type == Mission.DAILY) return s;
        if (m.limitReached(now)) return s + " · 오늘 " + m.maxPerDay + "번 다 함, 오늘은 더 안 울려요";
        if (m.dayComplete(now)) return s + " · 오늘은 더 안 울려요";
        return m.maxPerDay > 0 ? s + " · 오늘 " + m.doneToday(now) + "/" + m.maxPerDay + "회" : s;
    }

    public static boolean undo(Context c) {
        String json = prefs(c).getString("undo", null);
        prefs(c).edit().remove("undo").remove("undoAt").remove("undoName").apply();
        if (json == null) return false;
        List<Mission> one = fromJsonArray(json);
        if (one.isEmpty()) return false;
        Mission b = one.get(0);
        List<Mission> list = load(c);
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(b.id)) {
                Mission cur = list.get(i);
                // 완료 상태만 되돌리고, 그 사이 바뀐 설정은 그대로 둔다
                cur.lastDone = b.lastDone;
                cur.stepsDone = b.stepsDone;
                cur.stepsKey = b.stepsKey;
                cur.dailyDone = b.dailyDone;
                cur.dailyKey = b.dailyKey;
                cur.doneCount = b.doneCount; // 하루 횟수도 완료 전으로
                cur.doneDay = b.doneDay;
                cur.finished = b.finished; // 한 번만 미션의 '끝냄'도
                // 열어서 완료됐던 것도 원래 자리로 (되돌린 뒤 '열어 본 미션'으로 뒤로 밀리거나 다시 알림이 빠지지 않게)
                cur.lastOpen = b.lastOpen;
                cur.laterAt = b.laterAt;
                save(c, list);
                return true;
            }
        }
        return false;
    }

    // ---------- 백업: 미션 목록을 글자로 복사해 두었다가 다시 붙여 넣기 ----------
    static final String BACKUP_HEAD = "앱테크루프 백업 v1\n";

    public static String backupText(Context c) {
        return BACKUP_HEAD + toJsonArray(load(c));
    }

    /** 백업 글에서 미션 목록을 읽는다. 백업이 아니거나 미션이 없으면 null. */
    public static List<Mission> parseBackup(String text) {
        if (text == null) return null;
        int at = text.indexOf('[');
        int end = text.lastIndexOf(']');
        if (at < 0 || end < at) return null;
        List<Mission> l = fromJsonArray(text.substring(at, end + 1));
        List<Mission> ok = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (Mission m : l) {
            if (m.pkg == null || m.pkg.isEmpty()) continue;
            if (!ids.add(m.id)) m.id = UUID.randomUUID().toString();
            ok.add(m);
        }
        return ok.isEmpty() ? null : ok;
    }

    /** 미션을 복제한다: 설정만 그대로, 완료 기록은 새로. */
    public static Mission copyOf(Mission src) {
        List<Mission> one = new ArrayList<>();
        one.add(src);
        Mission m = fromJsonArray(toJsonArray(one)).get(0);
        m.id = UUID.randomUUID().toString();
        m.lastDone = 0;
        m.stepsDone = "";
        m.stepsKey = 0;
        m.dailyDone = "";
        m.dailyKey = 0;
        m.lastOpen = 0;
        m.laterAt = 0;
        m.doneCount = 0;
        m.doneDay = 0;
        m.finished = false;
        m.main = false;
        m.tpl = false;
        return m;
    }

    public static Mission find(List<Mission> list, String id) {
        for (Mission m : list) if (m.id.equals(id)) return m;
        return null;
    }

    /**
     * 지금 해야 할 미션들. 마감 임박(마감 N분 전부터) 미션이 메인 앱보다도 먼저(마감 빠른 순),
     * 그다음은 '등록한 미션' 목록 순서(끌어서 바꿈) — 설정을 켜면 먼저 밀린 것부터.
     */
    public static List<Mission> queue(Context c, List<Mission> list, long now) {
        List<Mission> q = new ArrayList<>();
        for (Mission m : list) if (m.isDue(now)) q.add(m);
        Collections.sort(q, Mission.queueOrder(list, now, orderMode(c)));
        return q;
    }

    /** ids 순서대로 미션 목록을 다시 저장한다. */
    public static void reorder(Context c, List<String> ids) {
        List<Mission> list = load(c);
        List<Mission> out = new ArrayList<>();
        for (String id : ids) {
            Mission m = find(list, id);
            if (m != null) out.add(m);
        }
        for (Mission m : list) if (!out.contains(m)) out.add(m);
        save(c, out);
    }

    public static Mission mainMission(List<Mission> list) {
        for (Mission m : list) if (m.main && m.enabled && !m.pkg.isEmpty()) return m;
        return null;
    }

    // ---------- '다 했어요?' (열고 돌아오면 물어보기) ----------
    public static void setAsk(Context c, String id, long at) {
        prefs(c).edit().putString("askId", id).putLong("askAt", at).apply();
    }

    public static void clearAsk(Context c) {
        prefs(c).edit().remove("askId").remove("askAt").apply();
    }

    /** 지금 '다 했어요?'를 물을 미션. 없거나 이미 끝냈거나 오래됐으면 null. */
    public static Mission askMission(Context c, List<Mission> list, long now) {
        String id = prefs(c).getString("askId", null);
        if (id == null) return null;
        Mission m = find(list, id);
        return m != null && m.askPending(prefs(c).getLong("askAt", 0), now) ? m : null;
    }

    public static long askAt(Context c) {
        return prefs(c).getLong("askAt", 0);
    }

    // ---------- 할 일 순서 ----------
    /** Mission.ORDER_LIST · ORDER_HOURLY · ORDER_DUE. 예전 '먼저 밀린 미션부터' 스위치를 켰으면 ORDER_DUE. */
    public static int orderMode(Context c) {
        SharedPreferences p = prefs(c);
        if (p.contains("orderMode")) return p.getInt("orderMode", Mission.ORDER_LIST);
        return p.getBoolean("orderByDue", false) ? Mission.ORDER_DUE : Mission.ORDER_LIST;
    }

    public static void setOrderMode(Context c, int mode) {
        prefs(c).edit().putInt("orderMode", mode).apply();
    }

    // ---------- 조용한 시간 (매일 반복) ----------
    public static Alerts.Quiet quiet(Context c) {
        SharedPreferences p = prefs(c);
        return new Alerts.Quiet(p.getBoolean("quietOn", false), p.getInt("quietStart", 9 * 60),
                p.getInt("quietEnd", 18 * 60), p.getInt("quietDays", Alerts.Quiet.WEEKDAYS));
    }

    public static void setQuiet(Context c, Alerts.Quiet q) {
        prefs(c).edit().putBoolean("quietOn", q.on).putInt("quietStart", q.start).putInt("quietEnd", q.end)
                .putInt("quietDays", q.days).apply();
    }

    public static boolean getFlag(Context c, String k, boolean def) {
        return prefs(c).getBoolean(k, def);
    }

    public static void setFlag(Context c, String k, boolean v) {
        prefs(c).edit().putBoolean(k, v).apply();
    }

    // ---------- 추천 템플릿 ----------
    static final int TPL_VERSION = 5;
    public static final String MANBO_TIME = "21:00";
    static final String MANBO_HANA = "만보기 · 걷고머니쌓기 받기";
    static final String MANBO_KAKAO = "만보기 받기";

    static Mission tpl(String key, String title, int type, int n, String times, String steps, int nag, boolean main) {
        Mission m = new Mission();
        m.id = UUID.randomUUID().toString();
        m.appLabel = key;
        m.title = title;
        m.type = type;
        if (type == Mission.EVERY) m.every = n;
        if (type == Mission.AFTER) m.after = n;
        m.times = times;
        m.steps = steps;
        m.nag = nag;
        m.main = main;
        m.tpl = true;
        m.quiet = Mission.looksQuiet(m); // 만보기처럼 아무 때나 해도 되는 것은 소리 없이
        // 오늘 0시부터 셈: 오늘 이미 지난 회차는 할 일로 뜨고, 어제 회차나 아직 안 온 시각은 안 뜸
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0);
        cal.set(java.util.Calendar.MINUTE, 0);
        cal.set(java.util.Calendar.SECOND, 0);
        cal.set(java.util.Calendar.MILLISECOND, 0);
        m.lastDone = cal.getTimeInMillis();
        return m;
    }

    static final String[][] KNOWN = {
            {"하나머니", "kr.co.hanamembers.hmscustomer"},
            {"카카오페이", "com.kakaopay.app"},
            {"네이버페이", "com.naverfin.payapp"},
    };

    /** 휴대폰에 깔린 앱 중 key 앱의 패키지를 찾는다. 이름이 정확히 같은 앱을 먼저 고른다 (카카오페이 ≠ 카카오페이지). */
    static String findPkg(Context c, String key) {
        PackageManager pm = c.getPackageManager();
        for (String[] k : KNOWN)
            if (k[0].equals(key) && pm.getLaunchIntentForPackage(k[1]) != null) return k[1];
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        String loose = null;
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            String p = r.activityInfo.packageName;
            if (p.equals(c.getPackageName())) continue;
            String label = r.loadLabel(pm).toString().replace(" ", "");
            if (label.equals(key)) return p;
            int at = label.indexOf(key);
            if (at >= 0 && loose == null) {
                int after = at + key.length();
                // 바로 뒤에 한글이 붙으면 다른 앱 (예: 카카오페이 → 카카오페이지)
                boolean glued = after < label.length() && label.charAt(after) >= 0xAC00 && label.charAt(after) <= 0xD7A3;
                if (!glued) loose = p;
            }
        }
        return loose;
    }

    static Mission[] templates() {
        final String HOURLY = "머니사다리\n머니다트\n황금머니알\n"
                + "긁고머니쌓기 · 래플\n긁고머니쌓기 · 머니박스\n긁고머니쌓기 · 황금네잎클로버\n긁고머니쌓기 · 돼지저금통\n"
                + "이겨라머니\n머니운세\n머니타로";
        return new Mission[]{
                // 하나머니 (메인)
                tpl("하나머니", "정각 미션", Mission.EVERY, 60, "", HOURLY, 20, true),
                tpl("하나머니", "1시간마다", Mission.AFTER, 60, "", "보석모으기\n머니다트", 0, false),
                tpl("하나머니", "오늘 할 일", Mission.DAILY, 0, "07:00", "출석체크\n행운상자", 60, false),
                // 카카오페이
                tpl("카카오페이", "습관 기록", Mission.TIMES, 0, "08:00, 12:00, 18:00", "", 30, false),
                tpl("카카오페이", "출석체크 · 쿠팡 (오전/오후)", Mission.TIMES, 0, "08:00, 13:00",
                        "출석체크\n쿠팡 보는 버튼 누르기", 30, false),
                tpl("카카오페이", "하루 한 번", Mission.DAILY, 0, "12:00", "쬬르디뽑기", 60, false),
                // 네이버페이
                tpl("네이버페이", "오늘 할 일", Mission.DAILY, 0, "09:00", "출석체크\n오늘운세\n성장미션", 60, false),
                // 영끌
                tpl("영끌", "출석·냉장고 (오전/오후)", Mission.TIMES, 0, "08:00, 13:00", "출석체크\n냉장고 열기", 30, false),
                tpl("영끌", "냉장고 선물", Mission.AFTER, 60, "", "", 0, false),
                // 만보기: 걸음은 하루 종일 쌓이니 저녁에 한 번에 받기
                tpl("하나머니", MANBO_HANA, Mission.DAILY, 0, MANBO_TIME, "", 30, false),
                tpl("카카오페이", MANBO_KAKAO, Mission.DAILY, 0, MANBO_TIME, "", 30, false),
                tpl("영끌", "오늘 안에", Mission.DAILY, 0, "09:00", "영끌복권 ×3\n광고보고 포인트받기 ×7", 180, false),
        };
    }

    /** 설치된 앱만 추가하고, 추가한 개수를 돌려준다. 시각은 사용자가 고칠 수 있다. */
    public static int addTemplates(Context c, List<Mission> list) {
        return addTemplates(c, list, null);
    }

    /** onlyApp 이 있으면 그 앱의 추천 미션만 추가한다. */
    public static int addTemplates(Context c, List<Mission> list, String onlyApp) {
        return addTemplates(c, list, onlyApp, null);
    }

    /** onlyTitles 가 있으면 그 이름의 추천 미션만 추가한다. */
    public static int addTemplates(Context c, List<Mission> list, String onlyApp, java.util.Set<String> onlyTitles) {
        PackageManager pm = c.getPackageManager();
        int added = 0;
        for (Mission m : templates()) {
            if (onlyApp != null && !onlyApp.equals(m.appLabel)) continue;
            if (onlyTitles != null && !onlyTitles.contains(m.title)) continue;
            String pkg = findPkg(c, m.appLabel);
            if (pkg == null) continue;
            boolean dup = false;
            for (Mission e : list) if (e.pkg.equals(pkg) && e.title.equals(m.title)) dup = true;
            if (dup) continue;
            m.pkg = pkg;
            try {
                m.appLabel = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
            } catch (Exception ignored) {
            }
            if (m.main && mainMission(list) != null) m.main = false;
            list.add(m);
            added++;
        }
        return added;
    }

    /** 추천 미션 구성이 바뀌었으면 새 구성으로 바꾼다. 직접 만든 미션과 직접 고친 다른 미션은 그대로. */
    public static void upgradeTemplates(Context c) {
        int ver = prefs(c).getInt("tplVersion", 0);
        if (ver >= TPL_VERSION) return;
        List<Mission> list = load(c);
        if (ver < 2) {
            // 처음 버전: 예전 추천 미션(카카오페이지 오류 포함)을 지우고 전부 새로
            java.util.Set<String> oldTitles = new java.util.HashSet<>(java.util.Arrays.asList(
                    "정각 미션", "오늘 할 일", "냉장고 열기", "출석체크", "습관기록", "습관기록 (아침·점심·저녁)", "오늘의 미션·출석"));
            List<Mission> keep = new ArrayList<>();
            for (Mission m : list) {
                boolean wrongKakao = m.appLabel != null && m.appLabel.replace(" ", "").contains("카카오페이지");
                if (m.tpl || (ver == 0 && (oldTitles.contains(m.title) || wrongKakao))) continue;
                keep.add(m);
            }
            list = keep;
            addTemplates(c, list);
        } else {
            if (ver < 3) {
                // 2 → 3: 영끌 추천 미션만 새 구성으로 (출석·냉장고 오전/오후, 냉장고 선물 1시간, 오늘 안에 복권·광고)
                String yk = findPkg(c, "영끌");
                List<Mission> keep = new ArrayList<>();
                for (Mission m : list) {
                    boolean oldYk = m.tpl && yk != null && yk.equals(m.pkg)
                            && ("출석체크".equals(m.title) || "냉장고 열기".equals(m.title));
                    if (!oldYk) keep.add(m);
                }
                list = keep;
                addTemplates(c, list, "영끌");
            }
            if (ver < 4) {
                // 3 → 4: 만보기를 아침/낮 체크 항목에서 빼고, 저녁에 한 번 받는 미션으로 따로 (직접 고친 미션은 그대로)
                for (Mission m : list) {
                    if (!m.tpl) continue;
                    if ("오늘 할 일".equals(m.title) && "출석체크\n걷고머니쌓기\n행운상자".equals(m.steps)) {
                        m.steps = "출석체크\n행운상자";
                        m.stepsDone = "";
                        m.stepsKey = 0;
                    }
                    if ("하루 한 번".equals(m.title) && "쬬르디뽑기\n만보기".equals(m.steps)) {
                        m.steps = "쬬르디뽑기";
                        m.stepsDone = "";
                        m.stepsKey = 0;
                    }
                }
                addTemplates(c, list, null, new java.util.HashSet<>(java.util.Arrays.asList(MANBO_HANA, MANBO_KAKAO)));
            }
            if (ver < 5) {
                // 4 → 5: '하루 한 번' 방식이 따로 생겨서, 하루 한 번짜리 추천 미션을 그 방식으로
                java.util.Set<String> daily = new java.util.HashSet<>(java.util.Arrays.asList(
                        "오늘 할 일", "하루 한 번", "오늘 안에", MANBO_HANA, MANBO_KAKAO));
                for (Mission m : list) {
                    if (m.tpl && m.type == Mission.TIMES && m.timeList().size() == 1 && daily.contains(m.title))
                        m.type = Mission.DAILY;
                }
            }
        }
        save(c, list);
        prefs(c).edit().putInt("tplVersion", TPL_VERSION).putBoolean("init", true).apply();
    }
}
