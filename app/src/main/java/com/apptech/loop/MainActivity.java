package com.apptech.loop;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private LinearLayout root;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        public void run() {
            render();
            h.postDelayed(this, 30_000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.bg(this));
        sv.setFillViewport(true);
        root = Ui.col(this);
        int p = Ui.dp(this, 18);
        root.setPadding(p, Ui.dp(this, 28), p, Ui.dp(this, 40));
        sv.addView(root);
        setContentView(sv);
        getWindow().setStatusBarColor(Ui.bg(this));

        Store.upgradeTemplates(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        Scheduler.refresh(this, false);
        h.removeCallbacks(tick);
        h.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(tick);
    }

    static String clock(long t) {
        if (t <= 0) return "-";
        SimpleDateFormat today = new SimpleDateFormat("HH:mm", Locale.KOREA);
        SimpleDateFormat other = new SimpleDateFormat("M/d HH:mm", Locale.KOREA);
        Date d = new Date(t);
        boolean same = new SimpleDateFormat("yyyyMMdd", Locale.US).format(d)
                .equals(new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()));
        return (same ? today : other).format(d);
    }

    private void render() {
        if (DragSort.active) return; // 끄는 중에는 다시 그리지 않음
        final Context c = this;
        root.removeAllViews();
        final List<Mission> list = Store.load(c);
        long now = System.currentTimeMillis();
        List<Mission> q = Store.queue(c, list, now);
        final Mission main = Store.mainMission(list);

        root.addView(Ui.text(c, "앱테크 루프", 28, true, Ui.ink(c)));
        long next = Store.prefs(c).getLong("nextAlarm", -1);
        root.addView(Ui.text(c, next > 0 ? "다음 알림 " + clock(next) : "예약된 알림 없음", 14, false, Ui.mute(c)),
                Ui.lp(c, -1, -2, 4));

        // ---- 지금 할 일 ----
        LinearLayout now1 = Ui.cardBox(c, q.isEmpty() ? Ui.card(c) : Ui.goldBg(c));
        root.addView(now1, Ui.lp(c, -1, -2, 18));
        if (q.isEmpty()) {
            now1.addView(Ui.text(c, "지금은 열 앱이 없어요", 18, true, Ui.ink(c)));
            if (main != null) {
                Button bm = Ui.button(c, "메인 앱 열기 · " + main.appLabel, true);
                bm.setOnClickListener(v -> Scheduler.open(c, main, main.isDue(System.currentTimeMillis())));
                now1.addView(bm, Ui.lp(c, -1, -2, 12));
            }
        } else {
            now1.addView(Ui.text(c, "지금 열 앱 " + q.size() + "개", 15, true, Ui.ink(c)));
            final Mission first = q.get(0);
            Button go = Ui.gold(c, "▶  " + first.name());
            go.setOnClickListener(v -> Scheduler.open(c, first, true));
            now1.addView(go, Ui.lp(c, -1, -2, 10));
            LinearLayout r = Ui.row(c);
            Button skip = Ui.button(c, first.stepList().isEmpty() ? "건너뛰기" : "다 했어요", false);
            skip.setOnClickListener(v -> { Scheduler.markDone(c, first.id); render(); });
            r.addView(skip, Ui.weight(c, 0));
            if (main != null && !main.id.equals(first.id)) {
                Button bm = Ui.button(c, "메인: " + main.appLabel, false);
                bm.setOnClickListener(v -> Scheduler.open(c, main, main.isDue(System.currentTimeMillis())));
                r.addView(bm, Ui.weight(c, 8));
            }
            now1.addView(r, Ui.lp(c, -1, -2, 8));
            for (int i = 1; i < q.size(); i++) {
                final Mission m = q.get(i);
                LinearLayout rr = Ui.row(c);
                rr.addView(Ui.iconView(c, m.pkg, 28));
                rr.addView(Ui.text(c, m.name(), 15, false, Ui.ink(c)), Ui.weight(c, 10));
                Button o = Ui.button(c, "열기", false);
                o.setOnClickListener(v -> Scheduler.open(c, m, true));
                rr.addView(o);
                now1.addView(rr, Ui.lp(c, -1, -2, 8));
            }
            now1.addView(Ui.text(c, "체크리스트가 없는 미션은 열면 완료, 있는 미션은 아래 목록을 다 체크해야 완료예요. 알림을 누르면 아직 안 연 앱부터 열려요.", 13, false, Ui.mute(c)),
                    Ui.lp(c, -1, -2, 10));
        }

        // ---- 지금 체크할 목록 (할 차례인 미션의 체크리스트) ----
        for (final Mission m : q) {
            List<String> st = m.stepList();
            if (st.isEmpty()) continue;
            int left = m.stepsLeft(now);
            LinearLayout box = Ui.cardBox(c, Ui.card(c));
            LinearLayout hr = Ui.row(c);
            hr.addView(Ui.iconView(c, m.pkg, 32));
            hr.addView(Ui.text(c, m.name(), 17, true, Ui.ink(c)), Ui.weight(c, 10));
            hr.addView(Ui.text(c, (st.size() - left) + "/" + st.size(), 15, true, Ui.ink(c)));
            box.addView(hr);
            for (int i = 0; i < st.size(); i++) {
                final int idx = i;
                final int target = m.stepTarget(i);
                if (target > 1) {
                    // 여러 번 하는 항목: 누를 때마다 1씩 (영끌복권 3번 등)
                    final int cnt = m.stepCount(i, now);
                    LinearLayout cr = Ui.row(c);
                    cr.setMinimumHeight(Ui.dp(c, 48));
                    boolean full = cnt >= target;
                    cr.addView(Ui.text(c, (full ? "✓ " : "") + m.stepLabel(i), 16, false, full ? Ui.mute(c) : Ui.ink(c)), Ui.weight(c, 6));
                    Button minus = Ui.button(c, "−", false);
                    minus.setPadding(0, 0, 0, 0);
                    minus.setOnClickListener(v -> changeCount(m.id, idx, -1));
                    cr.addView(minus, new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
                    Button plus = full ? Ui.button(c, cnt + "/" + target, false) : Ui.gold(c, "+1  " + cnt + "/" + target);
                    plus.setMinHeight(Ui.dp(c, 44));
                    plus.setTextSize(15);
                    plus.setOnClickListener(v -> changeCount(m.id, idx, 1));
                    LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(c, 104), Ui.dp(c, 44));
                    pp.leftMargin = Ui.dp(c, 6);
                    cr.addView(plus, pp);
                    box.addView(cr, Ui.lp(c, -1, -2, i == 0 ? 8 : 4));
                    continue;
                }
                CheckBox cb = new CheckBox(c);
                cb.setText(m.stepLabel(i));
                cb.setTextSize(16);
                cb.setTextColor(Ui.ink(c));
                cb.setMinHeight(Ui.dp(c, 44));
                cb.setChecked(m.stepDone(i, now));
                cb.setOnCheckedChangeListener((v, on) -> {
                    List<Mission> l2 = Store.load(c);
                    Mission x = Store.find(l2, m.id);
                    if (x != null) { x.setStep(idx, on, System.currentTimeMillis()); Store.save(c, l2); }
                    Scheduler.refresh(c, false);
                    render();
                });
                box.addView(cb, Ui.lp(c, -1, -2, i == 0 ? 8 : 0));
            }
            LinearLayout br = Ui.row(c);
            Button o = Ui.button(c, m.appLabel + " 열기", true);
            o.setOnClickListener(v -> Scheduler.open(c, m, true));
            br.addView(o, Ui.weight(c, 0));
            Button all = Ui.button(c, "다 했어요", false);
            all.setOnClickListener(v -> { Scheduler.markDone(c, m.id); render(); });
            br.addView(all, Ui.weight(c, 8));
            box.addView(br, Ui.lp(c, -1, -2, 8));
            root.addView(box, Ui.lp(c, -1, -2, 14));
        }

        // ---- 다가오는 일정 ----
        List<long[]> up = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Mission m = list.get(i);
            if (!m.enabled || m.pkg.isEmpty() || (m.type == Mission.AFTER && m.isDue(now))) continue;
            long t = now;
            for (int k = 0; k < 3; k++) {
                t = m.nextAfter(t);
                if (t <= 0 || m.type == Mission.AFTER) { if (t > 0) up.add(new long[]{t, i}); break; }
                up.add(new long[]{t, i});
            }
        }
        Collections.sort(up, (a, bb) -> Long.compare(a[0], bb[0]));
        if (!up.isEmpty()) {
            root.addView(Ui.text(c, "다가오는 시간", 18, true, Ui.ink(c)), Ui.lp(c, -1, -2, 26));
            LinearLayout box = Ui.cardBox(c, Ui.card(c));
            for (int i = 0; i < Math.min(8, up.size()); i++) {
                Mission m = list.get((int) up.get(i)[1]);
                LinearLayout r = Ui.row(c);
                TextView tm = Ui.text(c, clock(up.get(i)[0]), 17, true, Ui.ink(c));
                tm.setMinWidth(Ui.dp(c, 92));
                r.addView(tm);
                r.addView(Ui.iconView(c, m.pkg, 24));
                r.addView(Ui.text(c, m.name(), 15, false, Ui.ink(c)), Ui.weight(c, 8));
                box.addView(r, Ui.lp(c, -1, -2, i == 0 ? 0 : 10));
            }
            root.addView(box, Ui.lp(c, -1, -2, 8));
        }

        // ---- 등록한 미션 ----
        LinearLayout head = Ui.row(c);
        head.addView(Ui.text(c, "등록한 미션 " + list.size(), 18, true, Ui.ink(c)), Ui.weight(c, 0));
        Button add = Ui.button(c, "+ 추가", true);
        add.setOnClickListener(v -> startActivity(new Intent(c, EditActivity.class)));
        head.addView(add);
        root.addView(head, Ui.lp(c, -1, -2, 26));

        if (list.isEmpty()) {
            root.addView(Ui.text(c, "+ 추가를 눌러 앱을 고르고, 언제 열지 정하세요.", 15, false, Ui.mute(c)), Ui.lp(c, -1, -2, 8));
        } else {
            boolean byDue = Store.getFlag(c, "orderByDue", false);
            root.addView(Ui.text(c, byDue ? "지금은 먼저 밀린 미션부터 열어요 (아래 설정에서 바꿀 수 있어요)"
                    : "이 순서대로 루프를 돌아요. 왼쪽 ≡를 끌어서 순서를 바꾸세요.", 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 4));
        }
        final LinearLayout mlist = Ui.col(c);
        root.addView(mlist, Ui.lp(c, -1, -2, 0));
        for (final Mission m : list) {
            final LinearLayout r = Ui.row(c);
            r.setBackground(Ui.round(c, Ui.card(c), Ui.line(c), 14));
            int p = Ui.dp(c, 12);
            r.setPadding(0, p, Ui.dp(c, 4), p);
            r.setTag(m.id);
            View hd = DragSort.handle(c);
            r.addView(hd);
            DragSort.attach(mlist, r, hd, l -> {
                List<String> ids = new ArrayList<>();
                for (int k = 0; k < l.getChildCount(); k++) ids.add((String) l.getChildAt(k).getTag());
                Store.reorder(c, ids);
                Scheduler.refresh(c, false);
                render();
            });
            r.addView(Ui.iconView(c, m.pkg, 40));
            LinearLayout tx = Ui.col(c);
            String nm = m.name() + (m.main ? "  ★메인" : "");
            tx.addView(Ui.text(c, nm, 16, true, m.enabled ? Ui.ink(c) : Ui.mute(c)));
            String sub = m.scheduleText();
            if (!m.stepList().isEmpty()) sub += " · 체크 " + m.stepList().size() + "개";
            if (m.nag > 0) sub += " · 안 하면 " + m.nag + "분마다 다시";
            if (c.getPackageManager().getLaunchIntentForPackage(m.pkg) == null) sub = "앱을 찾을 수 없음 — 눌러서 다시 고르기";
            tx.addView(Ui.text(c, sub, 13, false, Ui.mute(c)));
            r.addView(tx, Ui.weight(c, 12));
            Switch sw = new Switch(c);
            sw.setChecked(m.enabled);
            sw.setOnCheckedChangeListener((v, on) -> {
                List<Mission> l2 = Store.load(c);
                Mission x = Store.find(l2, m.id);
                if (x != null) { x.enabled = on; Store.save(c, l2); }
                Scheduler.refresh(c, false);
                render();
            });
            r.addView(sw);
            r.setOnClickListener(v -> startActivity(new Intent(c, EditActivity.class).putExtra(Scheduler.EXTRA_ID, m.id)));
            mlist.addView(r, Ui.lp(c, -1, -2, 8));
        }
        Button tpl = Ui.button(c, "추천 미션 중 빠진 것 불러오기 (하나머니·카카오페이·네이버페이·영끌)", false);
        tpl.setOnClickListener(v -> {
            List<Mission> l2 = Store.load(c);
            int n = Store.addTemplates(c, l2);
            Store.save(c, l2);
            Toast.makeText(c, n == 0 ? "추가할 게 없어요 (이미 있거나 앱이 설치 안 됨)" : n + "개 추가했어요. 시각을 확인해 주세요.", Toast.LENGTH_LONG).show();
            Scheduler.refresh(c, false);
            render();
        });
        root.addView(tpl, Ui.lp(c, -1, -2, 10));

        // ---- 제대로 울리게 하는 설정 ----
        root.addView(Ui.text(c, "제때 울리게 하는 설정", 18, true, Ui.ink(c)), Ui.lp(c, -1, -2, 26));
        LinearLayout set = Ui.cardBox(c, Ui.card(c));
        root.addView(set, Ui.lp(c, -1, -2, 8));

        NotificationManager nm = getSystemService(NotificationManager.class);
        setting(set, "알림 허용", nm.areNotificationsEnabled(), () ->
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));

        if (Build.VERSION.SDK_INT >= 31) {
            AlarmManager am = getSystemService(AlarmManager.class);
            setting(set, "정확한 시각에 알람", am.canScheduleExactAlarms(), () ->
                    startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))));
        }
        PowerManager pm = getSystemService(PowerManager.class);
        setting(set, "배터리 최적화에서 제외", pm.isIgnoringBatteryOptimizations(getPackageName()), () ->
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))));

        LinearLayout ar = Ui.row(c);
        LinearLayout at = Ui.col(c);
        at.addView(Ui.text(c, "시각이 되면 알림 없이 바로 열기", 15, true, Ui.ink(c)));
        at.addView(Ui.text(c, "화면이 켜져 있을 때만. '다른 앱 위에 표시' 권한이 필요하고, 기종에 따라 알림으로만 올 수 있어요.", 13, false, Ui.mute(c)));
        ar.addView(at, Ui.weight(c, 0));
        Switch auto = new Switch(c);
        auto.setChecked(Store.getFlag(c, "autoOpen", false) && Settings.canDrawOverlays(c));
        auto.setOnCheckedChangeListener((v, on) -> {
            Store.setFlag(c, "autoOpen", on);
            if (on && !Settings.canDrawOverlays(c)) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            }
        });
        ar.addView(auto);
        set.addView(ar, Ui.lp(c, -1, -2, 14));

        LinearLayout orr = Ui.row(c);
        LinearLayout ot = Ui.col(c);
        ot.addView(Ui.text(c, "먼저 밀린 미션부터 열기", 15, true, Ui.ink(c)));
        ot.addView(Ui.text(c, "끄면 '등록한 미션' 순서대로 돌아요. 켜면 오래 밀린 것부터, 같으면 메인 앱부터.", 13, false, Ui.mute(c)));
        orr.addView(ot, Ui.weight(c, 0));
        Switch ord = new Switch(c);
        ord.setChecked(Store.getFlag(c, "orderByDue", false));
        ord.setOnCheckedChangeListener((v, on) -> {
            Store.setFlag(c, "orderByDue", on);
            Scheduler.refresh(c, false);
            render();
        });
        orr.addView(ord);
        set.addView(orr, Ui.lp(c, -1, -2, 14));

        TextView foot = Ui.text(c, "미션을 열면 그 시각 미션은 완료로 처리돼요. 놓친 미션은 열 때까지 '지금 열 앱'에 남아 있어요.",
                13, false, Ui.mute(c));
        foot.setGravity(Gravity.START);
        root.addView(foot, Ui.lp(c, -1, -2, 18));
    }

    private void changeCount(String id, int idx, int delta) {
        List<Mission> l2 = Store.load(this);
        Mission x = Store.find(l2, id);
        if (x == null) return;
        long t = System.currentTimeMillis();
        x.setCount(idx, x.stepCount(idx, t) + delta, t);
        Store.save(this, l2);
        Scheduler.refresh(this, false);
        render();
    }

    private void setting(LinearLayout parent, String label, boolean ok, Runnable fix) {
        LinearLayout r = Ui.row(this);
        r.addView(Ui.text(this, (ok ? "✓  " : "!  ") + label, 15, true, ok ? Ui.ink(this) : 0xFFD9480F), Ui.weight(this, 0));
        if (!ok) {
            Button b = Ui.button(this, "켜기", true);
            b.setOnClickListener(v -> {
                try { fix.run(); } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
                }
            });
            r.addView(b);
        }
        r.setMinimumHeight(Ui.dp(this, 44));
        parent.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
