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
        List<Mission> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("missions", "[]"));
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
                m.stepsDay = o.optInt("stepsDay");
                out.add(m);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<Mission> list) {
        JSONArray a = new JSONArray();
        try {
            for (Mission m : list) {
                JSONObject o = new JSONObject();
                o.put("id", m.id).put("pkg", m.pkg).put("appLabel", m.appLabel).put("title", m.title)
                        .put("type", m.type).put("every", m.every).put("offset", m.offset).put("times", m.times)
                        .put("after", m.after).put("start", m.start).put("end", m.end).put("link", m.link)
                        .put("main", m.main).put("enabled", m.enabled).put("lastDone", m.lastDone)
                        .put("steps", m.steps).put("stepsDone", m.stepsDone).put("stepsDay", m.stepsDay);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        prefs(c).edit().putString("missions", a.toString()).apply();
    }

    public static Mission find(List<Mission> list, String id) {
        for (Mission m : list) if (m.id.equals(id)) return m;
        return null;
    }

    /** 지금 해야 할 미션들: 오래 밀린 순, 같으면 메인 앱 먼저. */
    public static List<Mission> queue(List<Mission> list, long now) {
        List<Mission> q = new ArrayList<>();
        for (Mission m : list) if (m.isDue(now)) q.add(m);
        Collections.sort(q, (a, b) -> {
            long da = a.dueSince(now), db = b.dueSince(now);
            if (da != db) return Long.compare(da, db);
            if (a.main != b.main) return a.main ? -1 : 1;
            return a.name().compareTo(b.name());
        });
        return q;
    }

    public static Mission mainMission(List<Mission> list) {
        for (Mission m : list) if (m.main && m.enabled && !m.pkg.isEmpty()) return m;
        return null;
    }

    public static boolean getFlag(Context c, String k, boolean def) {
        return prefs(c).getBoolean(k, def);
    }

    public static void setFlag(Context c, String k, boolean v) {
        prefs(c).edit().putBoolean(k, v).apply();
    }

    // ---------- 추천 템플릿 ----------
    static Mission tpl(String key, String title, int type, int n, String times, String steps, boolean main) {
        Mission m = new Mission();
        m.id = UUID.randomUUID().toString();
        m.appLabel = key;
        m.title = title;
        m.type = type;
        if (type == Mission.EVERY) m.every = n;
        if (type == Mission.AFTER) m.after = n;
        m.times = times;
        m.steps = steps;
        m.main = main;
        m.lastDone = System.currentTimeMillis(); // 불러온 순간부터 셈 (밀린 알림 폭탄 방지)
        return m;
    }

    /** 휴대폰에 깔린 앱 중 이름에 key가 들어간 앱의 패키지를 찾는다. */
    static String findPkg(Context c, String key) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
            String label = r.loadLabel(pm).toString().replace(" ", "");
            if (label.contains(key) && !r.activityInfo.packageName.equals(c.getPackageName()))
                return r.activityInfo.packageName;
        }
        return null;
    }

    /** 설치된 앱만 추가하고, 추가한 개수를 돌려준다. 시각은 예시이니 사용자가 고친다. */
    public static int addTemplates(Context c, List<Mission> list) {
        Mission[] t = {
                tpl("하나머니", "정각 미션", Mission.EVERY, 60, "", "", true),
                tpl("하나머니", "오늘 할 일", Mission.TIMES, 0, "07:00",
                        "출석체크\n행운상자\n오늘의 퀴즈\n걷기 머니 받기", false),
                tpl("영끌", "냉장고 열기", Mission.AFTER, 60, "", "", false),
                tpl("영끌", "출석체크", Mission.TIMES, 0, "08:00, 20:00", "", false),
                tpl("카카오페이", "습관기록", Mission.TIMES, 0, "08:00, 12:00, 19:00", "", false),
                tpl("네이버페이", "오늘의 미션·출석", Mission.TIMES, 0, "09:00", "", false),
        };
        PackageManager pm = c.getPackageManager();
        int added = 0;
        for (Mission m : t) {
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
}
