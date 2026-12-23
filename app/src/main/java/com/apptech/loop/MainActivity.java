package com.apptech.loop;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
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

/**
 * 첫 화면. 아래 탭 세 개로 나눈다:
 * '할 일'(지금 할 것과 다음 알림), '미션 목록'(등록한 미션·순서·켜고 끄기), '설정'(제때 울리게 하는 설정·옵션).
 */
public class MainActivity extends Activity {
    public static final String EXTRA_TAB = "tab";
    static final int TAB_TODAY = 0, TAB_MISSIONS = 1, TAB_SETTINGS = 2;

    private int tab = TAB_TODAY;
    private ScrollView sv;
    private LinearLayout root, nav;
    /** 접힌 할 일 중 눌러서 펼친 것 (화면이 너무 길어지지 않게 첫 번째만 기본으로 펼침). */
    private final java.util.Set<String> expanded = new java.util.HashSet<>();
    private final Handler h = new Handler(Looper.getMainLooper());
    /** 순서를 바꾼 뒤 한 번 다시 그리기 (오류가 나도 앱이 꺼지지 않게). */
    private final Runnable redraw = () -> {
        if (isFinishing() || isDestroyed()) return;
        try {
            render();
        } catch (Throwable e) {
            CrashLog.note("다시 그리기 실패: " + e);
        }
    };

    private final Runnable tick = new Runnable() {
        public void run() {
            render();
            h.postDelayed(this, 30_000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        CrashLog.note("첫 화면 열기");
        tab = b != null ? b.getInt(EXTRA_TAB, TAB_TODAY) : getIntent().getIntExtra(EXTRA_TAB, TAB_TODAY);

        LinearLayout outer = Ui.col(this);
        outer.setBackgroundColor(Ui.bg(this));
        sv = new ScrollView(this);
        sv.setFillViewport(true);
        root = Ui.col(this);
        int p = Ui.dp(this, 18);
        root.setPadding(p, Ui.dp(this, 22), p, Ui.dp(this, 28));
        sv.addView(root);
        outer.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        View line = new View(this);
        line.setBackgroundColor(Ui.line(this));
        outer.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(this, 1))));
        nav = Ui.row(this);
        nav.setBackgroundColor(Ui.card(this));
        outer.addView(nav, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(outer);
        getWindow().setStatusBarColor(Ui.bg(this));
        getWindow().setNavigationBarColor(Ui.card(this));

        Store.upgradeTemplates(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i.hasExtra(EXTRA_TAB)) switchTab(i.getIntExtra(EXTRA_TAB, TAB_TODAY));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(EXTRA_TAB, tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Scheduler.refresh(this, false);
        h.removeCallbacks(tick);
        h.post(tick);
        maybeAsk();
    }

    private android.app.AlertDialog askDlg;

    /** '열고 돌아오면 물어보기' 미션을 열었다가 돌아왔으면 다 했는지 한 번 묻는다. */
    private void maybeAsk() {
        if (askDlg != null && askDlg.isShowing()) return;
        long now = System.currentTimeMillis();
        Mission m = Store.askMission(this, Store.load(this), now);
        if (m == null || now - Store.askAt(this) < 3000) return; // 여는 도중에 다시 보이는 경우는 빼고
        Scheduler.clearAsk(this); // 한 번만 묻는다 ('아직이요'면 평소처럼 다시 알림)
        CrashLog.note("다 했어요? 묻기");
        askDlg = Cards.askDone(this, m, this::render);
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(tick);
    }

    @Override
    public void onBackPressed() {
        // 다른 탭에서 뒤로 가기 → '할 일' 탭으로
        if (tab != TAB_TODAY) { switchTab(TAB_TODAY); return; }
        super.onBackPressed();
    }

    private void switchTab(int t) {
        if (t < TAB_TODAY || t > TAB_SETTINGS) t = TAB_TODAY;
        boolean changed = t != tab;
        tab = t;
        render();
        if (changed) sv.post(() -> sv.scrollTo(0, 0));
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

    /** 마감 시각 표시: 자정 마감은 '24:00'으로 ("12/8 00:00 마감"보다 "24:00 마감"이 알아보기 쉬움). */
    static String clockEnd(long e) {
        String s = clock(e - 60_000L);
        return s.endsWith("23:59") ? s.substring(0, s.length() - 5) + "24:00" : clock(e);
    }

    /** "40분 뒤", "2시간 10분 뒤", "내일". */
    static String untilText(long ms) {
        long min = Math.max(0, (ms + 59_999L) / 60_000L);
        if (min < 1) return "곧";
        if (min < 60) return min + "분 뒤";
        if (min >= 24 * 60) return (min / (24 * 60)) + "일 뒤";
        long h = min / 60, mm = min % 60;
        return h + "시간" + (mm > 0 ? " " + mm + "분" : "") + " 뒤";
    }

    // ================= 공통 =================

    private void render() {
        if (DragSort.busy()) return; // 끄는 중에는 다시 그리지 않음
        CrashLog.note("첫 화면 그리기 " + tab);
        root.removeAllViews();
        List<Mission> list = Store.load(this);
        long now = System.currentTimeMillis();
        List<Mission> q = Store.queue(this, list, now);
        if (tab == TAB_MISSIONS) renderMissions(list, now);
        else if (tab == TAB_SETTINGS) renderSettings();
        else renderToday(list, q, now);
        renderNav(q.size(), problems());
    }

    /** 아래 탭 막대. */
    private void renderNav(int due, int problems) {
        nav.removeAllViews();
        nav.addView(navItem(R.drawable.ic_today, due > 0 ? "할 일 " + due : "할 일", TAB_TODAY, false), Ui.weight(this, 0));
        nav.addView(navItem(R.drawable.ic_list, "미션 목록", TAB_MISSIONS, false), Ui.weight(this, 0));
        nav.addView(navItem(R.drawable.ic_settings, "설정", TAB_SETTINGS, problems > 0), Ui.weight(this, 0));
    }

    private View navItem(int icon, String label, final int t, boolean warn) {
        Context c = this;
        boolean on = tab == t;
        LinearLayout it = Ui.col(c);
        it.setGravity(Gravity.CENTER);
        it.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 8));
        it.setMinimumHeight(Ui.dp(c, 60));
        View ic = Ui.glyph(c, icon, on ? 0xFF1A1400 : Ui.mute(c));
        ic.setBackground(Ui.round(c, on ? Ui.GOLD : 0x00000000, 0, 16));
        it.addView(ic, new LinearLayout.LayoutParams(Ui.dp(c, 60), Ui.dp(c, 30))); // 고른 탭은 작은 알약 모양
        TextView lb = Ui.text(c, label + (warn ? " !" : ""), 12, on, warn ? Ui.urgentInk(c) : on ? Ui.ink(c) : Ui.mute(c));
        lb.setGravity(Gravity.CENTER);
        it.addView(lb, Ui.lp(c, -2, -2, 3));
        it.setBackground(Ui.press(c, null));
        it.setContentDescription(label + " 탭" + (warn ? ", 확인할 설정 있음" : ""));
        it.setSelected(on);
        it.setOnClickListener(v -> switchTab(t));
        return it;
    }

    /** 화면 위 큰 제목 (+ 오른쪽 버튼). */
    private void header(String title, View right) {
        LinearLayout r = Ui.row(this);
        TextView ht = Ui.text(this, title, 26, true, Ui.ink(this));
        if (Build.VERSION.SDK_INT >= 28) ht.setAccessibilityHeading(true);
        r.addView(ht, Ui.weight(this, 0));
        if (right != null) r.addView(right, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(this, 48)));
        root.addView(r);
    }

    /** 구역 제목: 작고 흐린 글씨. */
    private void section(String s, float topDp) {
        TextView t = Ui.text(this, s, 14, true, Ui.mute(this));
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        root.addView(t, Ui.lp(this, -1, -2, topDp));
    }

    private TextView caption(String s) {
        return Ui.text(this, s, 12, false, Ui.mute(this));
    }

    /** 제때 울리는 데 필요한 설정 중 꺼진 것 개수. */
    private int problems() {
        int n = 0;
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (!nm.areNotificationsEnabled()) n++;
            if (Build.VERSION.SDK_INT >= 31 && !getSystemService(AlarmManager.class).canScheduleExactAlarms()) n++;
            if (!getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) n++;
        } catch (Exception ignored) {
        }
        return n;
    }

    // ================= 할 일 탭 =================

    private void renderToday(final List<Mission> list, List<Mission> q, long now) {
        final Context c = this;
        final Mission main = Store.mainMission(list);
        long mu = Scheduler.muteUntil(c);

        Button muteBtn = Ui.button(c, mu > 0 ? clock(mu) + "까지 꺼짐" : "알림 끄기", mu > 0);
        muteBtn.setTextSize(13);
        Ui.lead(muteBtn, mu > 0 ? R.drawable.ic_bell_off : R.drawable.ic_bell, 18);
        muteBtn.setOnClickListener(v -> {
            if (Scheduler.muteUntil(c) > 0) { Scheduler.setMute(c, 0); render(); } else askMute();
        });
        header("앱테크 루프", muteBtn);
        long next = Store.prefs(c).getLong("nextAlarm", -1);
        String status = (q.isEmpty() ? "지금 할 일 없음" : "할 일 " + q.size() + "개")
                + " · " + (next > 0 ? "다음 알림 " + clock(next) : "예약된 알림 없음");
        long qe = Store.quiet(c).endAt(now);
        if (qe > 0 && mu == 0) status += " · 조용한 시간 ~" + clock(qe);
        root.addView(Ui.text(c, status, 14, false, Ui.mute(c)), Ui.lp(c, -1, -2, 2));

        crashCard();

        // 알림이 제때 안 울릴 수 있으면 짧게 알리고 설정 탭으로
        int pr = problems();
        if (pr > 0) {
            LinearLayout b = Ui.row(c);
            b.setBackground(Ui.press(c, Ui.round(c, Ui.urgentBg(c), 0, 12)));
            b.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10));
            b.setMinimumHeight(Ui.dp(c, 48));
            b.addView(Ui.text(c, "! 알림이 늦거나 안 울릴 수 있어요 (설정 " + pr + "개)", 14, true, Ui.urgentInk(c)), Ui.weight(c, 0));
            b.addView(Ui.text(c, "고치기 ›", 14, true, Ui.urgentInk(c)));
            b.setOnClickListener(v -> switchTab(TAB_SETTINGS));
            root.addView(b, Ui.lp(c, -1, -2, 12));
        }

        // 알림 꺼 둔 동안
        if (mu > 0) {
            LinearLayout b = Ui.row(c);
            b.setBackground(Ui.round(c, Ui.card(c), Ui.line(c), 12));
            b.setPadding(Ui.dp(c, 14), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
            b.addView(Ui.text(c, clock(mu) + "까지 알림 꺼짐 · 소리 없이 목록만 쌓여요", 13, false, Ui.ink(c)), Ui.weight(c, 0));
            Button on = Ui.button(c, "다시 켜기", false);
            on.setTextSize(13);
            on.setOnClickListener(v -> { Scheduler.setMute(c, 0); render(); });
            b.addView(on);
            root.addView(b, Ui.lp(c, -1, -2, 12));
        }

        // 방금 완료 처리한 것 되돌리기
        String un = Store.undoName(c);
        if (un != null) {
            LinearLayout ub = Ui.row(c);
            ub.setBackground(Ui.round(c, Ui.card(c), Ui.line(c), 12));
            ub.setPadding(Ui.dp(c, 14), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
            ub.addView(Ui.text(c, Store.undoText(c), 14, false, Ui.ink(c)), Ui.weight(c, 0));
            Button u = Ui.button(c, "되돌리기", false);
            u.setTextSize(13);
            u.setOnClickListener(v -> {
                Store.undo(c);
                Scheduler.refresh(c, false);
                render();
            });
            ub.addView(u);
            root.addView(ub, Ui.lp(c, -1, -2, 12));
        }

        // 지금 할 일: 미션 하나당 카드 한 장 (루프 순서대로), 첫 번째만 펼침
        Cards.Actions act = new Cards.Actions() {
            public void open(Mission m) { Scheduler.open(c, m, true); }
            public void done(Mission m) { Scheduler.markDone(c, m.id); render(); }
            public void changed() { render(); }
            public boolean canLater() { return true; }
            public void later(Mission m) {
                long at = Scheduler.later(c, m.id);
                Scheduler.laterToast(c, m, at);
                render();
            }
        };
        if (q.isEmpty()) {
            LinearLayout none = Ui.cardBox(c, Ui.card(c));
            none.setGravity(Gravity.CENTER_HORIZONTAL);
            none.addView(Ui.cat(c), new LinearLayout.LayoutParams(Ui.dp(c, 132), ViewGroup.LayoutParams.WRAP_CONTENT));
            none.addView(Ui.text(c, "지금은 할 일이 없어요", 18, true, Ui.ink(c)), Ui.lp(c, -2, -2, 12));
            if (next > 0) none.addView(Ui.text(c, "다음 알림 " + clock(next) + " · " + untilText(next - now), 14, false, Ui.mute(c)), Ui.lp(c, -2, -2, 4));
            if (main != null) {
                Button bm = Ui.button(c, "메인 앱 열기 · " + main.appLabel, true);
                bm.setOnClickListener(v -> Scheduler.open(c, main, main.isDue(System.currentTimeMillis())));
                none.addView(bm, Ui.lp(c, -1, -2, 14));
            }
            if (list.isEmpty()) {
                Button first = Ui.gold(c, "첫 미션 추가하기");
                first.setOnClickListener(v -> startActivity(new Intent(c, EditActivity.class)));
                none.addView(first, Ui.lp(c, -1, -2, 14));
            }
            root.addView(none, Ui.lp(c, -1, -2, 18));
        } else {
            section("지금 할 일 · 위에서부터 차례로", 22);
            for (int i = 0; i < q.size(); i++) {
                final Mission m = q.get(i);
                if (i == 0 || expanded.contains(m.id)) {
                    root.addView(Cards.build(c, m, now, i == 0, Cards.tint(c, m, now, i == 0 ? Ui.goldBg(c) : Ui.card(c)), act), Ui.lp(c, -1, -2, 8));
                } else {
                    root.addView(compactRow(m, now, act), Ui.lp(c, -1, -2, 8));
                }
            }
            if (main != null && !q.contains(main)) {
                Button bm = Ui.button(c, "메인으로 돌아가기 · " + main.appLabel, false);
                bm.setOnClickListener(v -> Scheduler.open(c, main, false));
                root.addView(bm, Ui.lp(c, -1, -2, 10));
            }
        }

        upcoming(list, now);
        finishedToday(list, now);
    }

    /** 오늘 횟수를 다 채운 반복 미션: 오늘은 더 안 울린다는 걸 눈으로 확인하게. */
    private void finishedToday(List<Mission> list, long now) {
        final Context c = this;
        LinearLayout box = Ui.cardBox(c, Ui.card(c));
        for (Mission m : list) {
            if (!m.enabled || m.isOnce() || m.type == Mission.DAILY || !m.dayComplete(now) || m.isDue(now)) continue;
            LinearLayout r = Ui.row(c);
            r.addView(Ui.iconView(c, m.pkg, 24));
            r.addView(Ui.text(c, m.name(), 14, false, Ui.ink(c)), Ui.weight(c, 8));
            TextView n = Ui.text(c, m.limitReached(now) ? "✓ " + m.doneToday(now) + "/" + m.maxPerDay + "회" : "✓ 다 함", 13, true, Ui.mute(c));
            r.addView(n, Ui.lp(c, -2, -2, 0));
            box.addView(r, Ui.lp(c, -1, -2, box.getChildCount() == 0 ? 0 : 10));
        }
        if (box.getChildCount() == 0) return;
        section("오늘 횟수를 다 했어요 · 내일 다시 알려요", 26);
        root.addView(box, Ui.lp(c, -1, -2, 8));
    }

    /** 접힌 할 일 한 줄: 아이콘 · 이름 · 남은 것 · 열기. 누르면 펼쳐진다. */
    private View compactRow(final Mission m, long now, final Cards.Actions act) {
        final Context c = this;
        LinearLayout r = Ui.row(c);
        boolean im = m.imminent(now);
        if (im) r.setBackground(Ui.press(c, Ui.round(c, Ui.urgentBg(c), Ui.URGENT, 14, 2)));
        else r.setBackground(Ui.press(c, Ui.round(c, Ui.card(c), Ui.line(c), 14)));
        r.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10));
        r.setMinimumHeight(Ui.dp(c, 56));
        r.addView(Ui.iconView(c, m.pkg, 30));
        LinearLayout tx = Ui.col(c);
        tx.addView(Ui.text(c, (im ? "⏰ " : "") + m.name(), 15, true, Ui.ink(c)));
        List<String> rest = m.remaining(now);
        String sub;
        if (m.stepList().isEmpty()) sub = Cards.roundText(m, now);
        else sub = "남은 " + rest.size() + "개 · " + String.join(", ", rest);
        if (m.maxPerDay > 0) sub += " · 오늘 " + m.doneToday(now) + "/" + m.maxPerDay + "회";
        if (m.quiet) sub += " · 조용히";
        String lat = Cards.laterText(c, m, now);
        if (!lat.isEmpty()) sub = lat + " · " + sub;
        String dl = Cards.deadlineText(m, now);
        if (!dl.isEmpty()) sub = dl + " · " + sub;
        TextView st = Ui.text(c, sub, 12, im, im ? Ui.urgentInk(c) : Ui.mute(c));
        st.setMaxLines(1);
        st.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(st);
        r.addView(tx, Ui.weight(c, 10));
        Button o = Ui.button(c, "열기", true);
        o.setTextSize(14);
        o.setOnClickListener(v -> act.open(m));
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(c, 48));
        op.leftMargin = Ui.dp(c, 8);
        r.addView(o, op);
        r.setOnClickListener(v -> { expanded.add(m.id); render(); });
        return r;
    }

    /** 다음 알림 (가까운 것 5개). 출석처럼 이미 했으면 '미리 ✓'. */
    private void upcoming(List<Mission> list, long now) {
        final Context c = this;
        List<long[]> up = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Mission m = list.get(i);
            if (!m.enabled || m.pkg.isEmpty()) continue;
            if (m.isDue(now)) {
                // 지금 할 일에 이미 있음. '나중에'로 미룬 것은 다시 알릴 시각, 시간 미션은 마감 임박 알림 시각을 보여 준다
                long r = m.laterNow(now) && m.deferred(now) ? Scheduler.soundAt(c, m, now, m.nextAlertAt(now)) : -1;
                long ia = m.imminentAt(now);
                long wa = ia > now && (r <= 0 || r >= ia) ? Scheduler.soundAt(c, m, now, ia) : -1;
                if (wa > 0) up.add(new long[]{wa, i, 2});
                else if (r > 0) up.add(new long[]{r, i, 1});
                continue;
            }
            long t = m.nextAfter(now);
            if (t > 0) up.add(new long[]{t, i});
        }
        if (up.isEmpty()) return;
        Collections.sort(up, (a, bb) -> Long.compare(a[0], bb[0]));
        section("다음 알림", 26);
        LinearLayout box = Ui.cardBox(c, Ui.card(c));
        box.setPadding(Ui.dp(c, 14), Ui.dp(c, 8), Ui.dp(c, 10), Ui.dp(c, 8));
        boolean anyPre = false;
        for (int i = 0; i < Math.min(5, up.size()); i++) {
            final Mission m = list.get((int) up.get(i)[1]);
            long at = up.get(i)[0];
            boolean again = up.get(i).length > 2; // 나중에로 미룬 것을 다시 알리는 시각, 또는 마감 임박 알림
            boolean warn = again && up.get(i)[2] == 2;
            boolean pre = !again && m.preDoneFor(at);
            // 소리 없이 지나가는 것: 조용히 미션, 조용한 시간 (마감 임박은 그래도 울림)
            long qa = again ? -1 : Store.quiet(c).endAt(at);
            String how = warn ? " · 마감 임박 알림" : again ? " · 미룬 것 다시"
                    : m.quiet ? " · 소리 없이" : qa > 0 ? " · 조용한 시간 끝 " + clock(qa) + "에 알림" : "";
            LinearLayout r = Ui.row(c);
            r.setMinimumHeight(Ui.dp(c, 56));
            LinearLayout tc = Ui.col(c);
            tc.addView(Ui.text(c, clock(at), 16, true, pre ? Ui.mute(c) : Ui.ink(c)));
            tc.addView(Ui.text(c, untilText(at - now), 12, false, Ui.mute(c)));
            tc.setMinimumWidth(Ui.dp(c, 76));
            tc.setPadding(0, 0, Ui.dp(c, 8), 0);
            r.addView(tc);
            r.addView(Ui.iconView(c, m.pkg, 24));
            TextView nm = Ui.text(c, (warn ? "⏰ " : "") + m.name() + how, 14, false,
                    pre ? Ui.mute(c) : Ui.ink(c));
            nm.setMaxLines(2);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            r.addView(nm, Ui.weight(c, 8));
            if (pre) {
                r.addView(Ui.text(c, "✓ 미리 함", 12, true, Ui.mute(c)));
            } else if (!again && m.canPreDone() && !m.isDue(now) && !m.dayComplete(now)) {
                // 출석처럼 알림 전에 이미 했으면 미리 완료 → 그 시각에 안 울림
                anyPre = true;
                Button pb = Ui.button(c, "미리 ✓", false);
                pb.setTextSize(13);
                pb.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
                pb.setOnClickListener(v -> { Scheduler.preDone(c, m.id); render(); });
                r.addView(pb, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(c, 48)));
            }
            box.addView(r, Ui.lp(c, -1, -2, 0));
        }
        root.addView(box, Ui.lp(c, -1, -2, 8));
        if (anyPre) root.addView(caption("이미 했으면 '미리 ✓' — 그 시각에 안 울려요"), Ui.lp(c, -1, -2, 6));
    }

    /** 지난번에 앱이 꺼졌으면 오류 내용 보여 주기. */
    private void crashCard() {
        final Context c = this;
        final String crash = CrashLog.read(c);
        if (crash == null) return;
        LinearLayout cb = Ui.cardBox(c, Ui.card(c));
        cb.addView(Ui.text(c, "지난번에 앱이 갑자기 꺼졌어요", 17, true, Ui.urgentInk(c)));
        cb.addView(Ui.text(c, "아래 '복사'를 눌러 내용을 보내 주시면 원인을 찾아 고칠게요.", 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 4));
        String[] lines = crash.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, 18); i++) sb.append(lines[i]).append('\n');
        TextView tv = Ui.text(c, sb.toString().trim(), 11, false, Ui.ink(c));
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextIsSelectable(true);
        cb.addView(tv, Ui.lp(c, -1, -2, 8));
        LinearLayout br = Ui.row(c);
        Button copy = Ui.button(c, "복사", true);
        copy.setOnClickListener(v -> {
            android.content.ClipboardManager cm = c.getSystemService(android.content.ClipboardManager.class);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("앱테크 루프 오류", crash));
            Toast.makeText(c, "복사했어요. 대화창에 붙여 넣어 주세요.", Toast.LENGTH_SHORT).show();
        });
        br.addView(copy, Ui.weight(c, 0));
        Button clr = Ui.button(c, "지우기", false);
        clr.setOnClickListener(v -> { CrashLog.clear(c); render(); });
        br.addView(clr, Ui.weight(c, 8));
        cb.addView(br, Ui.lp(c, -1, -2, 10));
        root.addView(cb, Ui.lp(c, -1, -2, 12));
    }

    /** 알림을 얼마 동안 끌지 고르는 창. */
    private void askMute() {
        final Context c = this;
        final int morning = 7 * 60;
        String[] items = {"30분", "1시간", "2시간", "3시간", "내일 아침 7시까지", "몇 시까지 끌지 고르기", "몇 분 동안 끌지 입력"};
        new android.app.AlertDialog.Builder(c).setTitle("알림 잠시 끄기")
                .setItems(items, (d, w) -> {
                    long now = System.currentTimeMillis();
                    switch (w) {
                        case 0: Scheduler.setMute(c, now + 30 * 60_000L); break;
                        case 1: Scheduler.setMute(c, now + 60 * 60_000L); break;
                        case 2: Scheduler.setMute(c, now + 120 * 60_000L); break;
                        case 3: Scheduler.setMute(c, now + 180 * 60_000L); break;
                        case 4: Scheduler.setMute(c, Scheduler.nextMorning(c, morning)); break;
                        case 5:
                            Pickers.time(c, "몇 시까지 끌까요", Mission.minuteOfDay(now + 60 * 60_000L), t -> {
                                Scheduler.setMute(c, Scheduler.nextMorning(c, t));
                                render();
                            });
                            return;
                        default:
                            Pickers.number(c, "몇 분 동안 끌까요", 5, 720, 90, "분", null, new int[]{45, 90, 150, 240}, n -> {
                                Scheduler.setMute(c, System.currentTimeMillis() + n * 60_000L);
                                render();
                            });
                            return;
                    }
                    render();
                }).setNegativeButton("취소", null).show();
    }

    // ================= 미션 목록 탭 =================

    private void renderMissions(List<Mission> list, long now) {
        final Context c = this;
        Button add = Ui.button(c, "+ 추가", true);
        add.setOnClickListener(v -> startActivity(new Intent(c, EditActivity.class)));
        header("미션 목록", add);
        int on = 0, dueN = 0;
        for (Mission m : list) {
            if (m.enabled) on++;
            if (m.enabled && m.isDue(now)) dueN++;
        }
        root.addView(Ui.text(c, list.isEmpty() ? "아직 미션이 없어요"
                : "미션 " + list.size() + "개 · 켜짐 " + on + "개" + (dueN > 0 ? " · 지금 할 차례 " + dueN + "개" : ""),
                14, false, Ui.mute(c)), Ui.lp(c, -1, -2, 2));

        if (list.isEmpty()) {
            LinearLayout none = Ui.cardBox(c, Ui.card(c));
            none.addView(Ui.text(c, "'+ 추가'를 눌러 앱을 고르고 언제 열지 정하세요.", 15, false, Ui.ink(c)));
            root.addView(none, Ui.lp(c, -1, -2, 16));
        } else {
            int om = Store.orderMode(c);
            root.addView(caption(om == Mission.ORDER_DUE ? "지금은 먼저 밀린 미션부터 열어요 (설정 탭 '할 일 순서'에서 바꿔요)"
                    : (om == Mission.ORDER_HOURLY ? "매시 정각에 이 순서대로 처음부터 돌아요" : "이 순서대로 루프를 돌아요")
                    + " · 왼쪽 ≡를 끌어서 순서 바꾸기 · 눌러서 고치기 · 길게 눌러 복제·삭제"), Ui.lp(c, -1, -2, 14));
        }
        final LinearLayout mlist = Ui.col(c);
        root.addView(mlist, Ui.lp(c, -1, -2, 0));
        for (final Mission m : list) mlist.addView(missionRow(mlist, m, now), Ui.lp(c, -1, -2, 8));

        Button tpl = Ui.button(c, "추천 미션 다시 불러오기", false);
        tpl.setTextSize(14);
        tpl.setOnClickListener(v -> {
            List<Mission> l2 = Store.load(c);
            int n = Store.addTemplates(c, l2);
            Store.save(c, l2);
            Toast.makeText(c, n == 0 ? "추가할 게 없어요 (이미 있거나 앱이 설치 안 됨)" : n + "개 추가했어요. 시각을 확인해 주세요.", Toast.LENGTH_LONG).show();
            Scheduler.refresh(c, false);
            render();
        });
        root.addView(tpl, Ui.lp(c, -1, -2, 18));
        root.addView(caption("지운 추천 미션도 다시 들어와요. 휴대폰에 깔린 앱만 추가해요."), Ui.lp(c, -1, -2, 6));
    }

    /** 미션 목록 한 줄: ≡ · 아이콘 · 이름 / 상태 / 언제·특징 · 켜기. */
    private View missionRow(final LinearLayout mlist, final Mission m, long now) {
        final Context c = this;
        final LinearLayout r = Ui.row(c);
        r.setBackground(Ui.press(c, Ui.round(c, Ui.card(c), m.imminent(now) && m.enabled ? Ui.URGENT : Ui.line(c), 14)));
        int p = Ui.dp(c, 12);
        r.setPadding(0, p, Ui.dp(c, 4), p);
        r.setTag(m.id);
        View hd = DragSort.handle(c);
        r.addView(hd);
        DragSort.attach(mlist, r, hd, tags -> {
            List<String> ids = new ArrayList<>();
            for (Object t : tags) if (t instanceof String) ids.add((String) t);
            CrashLog.note("순서 바꿈 저장 " + ids.size() + "개");
            Store.reorder(c, ids);
            Scheduler.refresh(c, false);
            // 목록은 이미 새 순서로 보이고 있으니, 화면 전체 다시 그리기는 조금 뒤에 한 번만
            h.removeCallbacks(redraw);
            h.postDelayed(redraw, 400);
        });
        r.addView(Ui.iconView(c, m.pkg, 40));
        LinearLayout tx = Ui.col(c);
        String nm = (m.imminent(now) ? "⏰ " : "") + m.name() + (m.main ? "  ★메인" : "");
        tx.addView(Ui.text(c, nm, 16, true, m.enabled ? Ui.ink(c) : Ui.mute(c)));

        // 상태 한 줄 (지금 할 차례 / 다음 알림 / 끝냄 …)
        String st;
        int col = Ui.mute(c);
        boolean bold = false;
        if (c.getPackageManager().getLaunchIntentForPackage(m.pkg) == null) {
            st = "앱을 찾을 수 없음 — 눌러서 다시 고르기";
            col = Ui.urgentInk(c);
            bold = true;
        } else if (!m.enabled) {
            st = "꺼 둠";
        } else if (m.isDue(now)) {
            String lat = Cards.laterText(c, m, now);
            st = (m.imminent(now) ? "⏰ 마감 임박" : "● 지금 할 차례") + (lat.isEmpty() ? "" : " · " + lat);
            col = m.imminent(now) ? Ui.urgentInk(c) : Ui.ink(c);
            bold = true;
        } else if (m.isOnce() && m.finished) {
            st = "✓ 끝냄 · 다시 하려면 눌러서 '다시 시작'";
        } else if (m.limitReached(now)) {
            long nx = m.nextAfter(now);
            st = "✓ 오늘 " + m.maxPerDay + "번 다 함" + (nx > 0 ? " · 다음 " + clock(nx) : "");
        } else if (m.type != Mission.DAILY && m.dayComplete(now)) {
            long nx = m.nextAfter(now);
            st = "✓ 오늘 할 것 다 함" + (nx > 0 ? " · 다음 " + clock(nx) : "");
        } else if (m.ended(now)) {
            st = "기간 끝남";
        } else {
            long nx = m.nextAfter(now);
            st = nx > 0 ? "다음 " + clock(nx) + " · " + untilText(nx - now) : "";
        }
        if (!st.isEmpty()) tx.addView(Ui.text(c, st, 13, bold, col), Ui.lp(c, -1, -2, 2));

        // 언제 + 특징만 짧게 (자세한 건 눌러서 고치는 화면에)
        StringBuilder d = new StringBuilder(m.scheduleText());
        if (!m.stepList().isEmpty()) d.append(" · 체크 ").append(m.stepList().size());
        if (m.isUrgent()) d.append(" · 시간 미션");
        if (m.quiet) d.append(" · 조용히");
        if (m.isOnce()) d.append(" · 한 번만");
        if (m.maxPerDay > 0) d.append(" · 하루 ").append(m.maxPerDay).append("번");
        String per = m.periodText(now);
        if (!per.isEmpty()) d.append(" · ").append(per);
        TextView dt = Ui.text(c, d.toString(), 12, false, Ui.mute(c));
        dt.setMaxLines(2);
        dt.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(dt, Ui.lp(c, -1, -2, 2));
        r.addView(tx, Ui.weight(c, 12));

        Switch sw = new Switch(c);
        sw.setChecked(m.enabled);
        sw.setContentDescription(m.name() + " 켜기");
        sw.setOnCheckedChangeListener((v, on) -> {
            List<Mission> l2 = Store.load(c);
            Mission x = Store.find(l2, m.id);
            if (x != null) { x.enabled = on; Store.save(c, l2); }
            Scheduler.refresh(c, false);
            render();
        });
        r.addView(sw);
        r.setOnClickListener(v -> startActivity(new Intent(c, EditActivity.class).putExtra(Scheduler.EXTRA_ID, m.id)));
        r.setOnLongClickListener(v -> { rowMenu(m); return true; });
        return r;
    }

    /** 미션 줄을 길게 누르면: 고치기 · 복제 · 켜기/끄기 · 삭제. */
    private void rowMenu(final Mission m) {
        final Context c = this;
        final List<String> items = new ArrayList<>(java.util.Arrays.asList(
                "고치기", "복제해서 새 미션 만들기", m.enabled ? "끄기" : "켜기", "삭제"));
        if (m.enabled && m.canFinishDay(System.currentTimeMillis())) items.add("오늘 " + m.maxPerDay + "번 다 했어요 (오늘은 그만 알리기)");
        new android.app.AlertDialog.Builder(c).setTitle(m.name()).setItems(items.toArray(new String[0]), (d, w) -> {
            if (w == 4) {
                Scheduler.finishDay(c, m.id);
                Toast.makeText(c, "오늘은 더 안 울려요. 할 일 탭에서 10분 안에 되돌릴 수 있어요.", Toast.LENGTH_LONG).show();
                render();
            } else if (w == 0) {
                startActivity(new Intent(c, EditActivity.class).putExtra(Scheduler.EXTRA_ID, m.id));
            } else if (w == 1) {
                startActivity(new Intent(c, EditActivity.class).putExtra(EditActivity.EXTRA_COPY, m.id));
            } else if (w == 2) {
                List<Mission> l2 = Store.load(c);
                Mission x = Store.find(l2, m.id);
                if (x != null) { x.enabled = !x.enabled; Store.save(c, l2); }
                Scheduler.refresh(c, false);
                render();
            } else {
                new android.app.AlertDialog.Builder(c).setMessage(m.name() + " 미션을 지울까요?")
                        .setPositiveButton("삭제", (d2, w2) -> {
                            List<Mission> l2 = Store.load(c);
                            Mission x = Store.find(l2, m.id);
                            if (x != null) l2.remove(x);
                            Store.save(c, l2);
                            Scheduler.refresh(c, false);
                            render();
                        }).setNegativeButton("취소", null).show();
            }
        }).show();
    }

    // ================= 설정 탭 =================

    private void renderSettings() {
        final Context c = this;
        header("설정", null);

        section("제때 울리게 하기", 18);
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
        root.addView(caption("세 가지가 모두 ✓여야 정해진 시각에 빠짐없이 울려요."), Ui.lp(c, -1, -2, 6));

        section("알림", 24);
        LinearLayout al = Ui.cardBox(c, Ui.card(c));
        root.addView(al, Ui.lp(c, -1, -2, 8));
        long mu = Scheduler.muteUntil(c);
        LinearLayout mr = Ui.row(c);
        LinearLayout mt = Ui.col(c);
        mt.addView(Ui.text(c, "알림 잠시 끄기", 15, true, Ui.ink(c)));
        mt.addView(Ui.text(c, mu > 0 ? clock(mu) + "까지 꺼짐 — 그동안은 소리 없이 목록만 쌓여요"
                : "회의·수면 중에 잠깐 끄기. 끝나면 밀린 것을 다시 알려요.", 13, false, Ui.mute(c)));
        mr.addView(mt, Ui.weight(c, 0));
        Button mb = Ui.button(c, mu > 0 ? "다시 켜기" : "끄기", false);
        mb.setTextSize(13);
        mb.setOnClickListener(v -> {
            if (Scheduler.muteUntil(c) > 0) { Scheduler.setMute(c, 0); render(); } else askMute();
        });
        mr.addView(mb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(c, 48)));
        al.addView(mr);
        switchRow(al, "알림 누르면 팝업으로 먼저 보여 주기",
                "이번에 할 것과 남은 항목을 반투명 팝업으로. 끄면 바로 그 앱이 열려요.",
                Store.getFlag(c, "popup", true), on -> Store.setFlag(c, "popup", on));
        switchRow(al, "시각이 되면 팝업을 바로 띄우기",
                "화면이 켜져 있을 때만. '다른 앱 위에 표시' 권한이 필요해요.",
                Store.getFlag(c, "autoOpen", false) && Settings.canDrawOverlays(c), on -> {
                    Store.setFlag(c, "autoOpen", on);
                    if (on && !Settings.canDrawOverlays(c)) {
                        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                    }
                });

        // 조용한 시간: 그동안은 마감 임박만 울리고, 나머지는 끝날 때 한 번에
        final Alerts.Quiet qh = Store.quiet(c);
        switchRow(al, "조용한 시간 · " + qh.text(),
                "회사·수업처럼 매일 반복되는 시간. 그동안은 마감 임박 알림만 울리고, 나머지는 목록에 쌓였다가 끝날 때 한 번에 알려요.",
                qh.on, on -> {
                    Store.setQuiet(c, new Alerts.Quiet(on, qh.start, qh.end, qh.days));
                    Scheduler.refresh(c, false);
                    h.post(redraw);
                });
        if (qh.on) {
            LinearLayout qr = Ui.row(c);
            Button qs = Ui.button(c, "시작 " + Mission.hm(qh.start), false);
            qs.setTextSize(13);
            qs.setOnClickListener(v -> Pickers.time(c, "조용한 시간 시작", qh.start, t -> setQuiet(new Alerts.Quiet(true, t, qh.end, qh.days))));
            qr.addView(qs, Ui.weight(c, 0));
            Button qe = Ui.button(c, "끝 " + Mission.hm(qh.end), false);
            qe.setTextSize(13);
            qe.setOnClickListener(v -> Pickers.time(c, "조용한 시간 끝", qh.end, t -> setQuiet(new Alerts.Quiet(true, qh.start, t, qh.days))));
            qr.addView(qe, Ui.weight(c, 8));
            final String[] dn = {"매일", "평일 (월~금)", "주말 (토·일)"};
            Button qd = Ui.button(c, dn[qh.days].split(" ")[0], false);
            qd.setTextSize(13);
            qd.setOnClickListener(v -> new android.app.AlertDialog.Builder(c).setTitle("어느 날에")
                    .setSingleChoiceItems(dn, qh.days, (dlg, w) -> {
                        dlg.dismiss();
                        setQuiet(new Alerts.Quiet(true, qh.start, qh.end, w));
                    }).setNegativeButton("취소", null).show());
            qr.addView(qd, Ui.weight(c, 8));
            al.addView(qr, Ui.lp(c, -1, -2, 8));
        }

        // 알림 시험: 소리·진동이 어떻게 나는지 바로 들어 보기
        LinearLayout tr = Ui.row(c);
        Button t1 = Ui.button(c, "알림 시험", false);
        t1.setTextSize(13);
        t1.setOnClickListener(v -> testNoti());
        tr.addView(t1, Ui.weight(c, 0));
        Button snd = Ui.button(c, "소리·진동 바꾸기 ›", false);
        snd.setTextSize(13);
        snd.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
            }
        });
        tr.addView(snd, Ui.weight(c, 8));
        al.addView(tr, Ui.lp(c, -1, -2, 16));
        al.addView(caption("모든 알림은 '미션 시간 알림' 하나의 보통 알림 소리로 울려요. 방해 금지 모드에서는 울리지 않아요."), Ui.lp(c, -1, -2, 4));

        section("할 일 순서", 24);
        LinearLayout or = Ui.cardBox(c, Ui.card(c));
        root.addView(or, Ui.lp(c, -1, -2, 8));
        final String[][] ord = {
                {"목록 순서대로", "'미션 목록' 순서대로 돌아요. '나중에'로 미루거나 열어만 본 것은 다시 알릴 때까지 뒤로 가요."},
                {"정각마다 처음부터", "매시 정각에 미뤄 둔 것을 풀고 '미션 목록' 순서대로 처음부터 다시 돌아요. 남은 미션은 지우지 않고 제자리로."},
                {"밀린 것부터", "오래 밀린 미션부터 열어요 (같으면 메인 앱부터). 정각에 새로 시작한 미션은 뒤로 가요."}};
        RadioGroup rg = new RadioGroup(c);
        for (int i = 0; i < ord.length; i++) {
            RadioButton rb = new RadioButton(c);
            rb.setId(700 + i);
            rb.setText(ord[i][0]);
            rb.setTextSize(15);
            rb.setTextColor(Ui.ink(c));
            rb.setMinHeight(Ui.dp(c, 48));
            rg.addView(rb, new RadioGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            TextView od = Ui.text(c, ord[i][1], 13, false, Ui.mute(c));
            od.setPadding(Ui.dp(c, 32), 0, 0, Ui.dp(c, i == ord.length - 1 ? 0 : 8));
            rg.addView(od);
        }
        rg.check(700 + Store.orderMode(c));
        rg.setOnCheckedChangeListener((g, id) -> {
            Store.setOrderMode(c, id - 700);
            CrashLog.note("할 일 순서 " + ord[id - 700][0]);
            Scheduler.refresh(c, false);
        });
        or.addView(rg);

        section("백업", 24);
        LinearLayout bk = Ui.cardBox(c, Ui.card(c));
        root.addView(bk, Ui.lp(c, -1, -2, 8));
        bk.addView(Ui.text(c, "휴대폰을 바꾸거나 앱을 다시 깔 때 미션을 옮겨요. '미션 복사'를 누른 뒤 카톡 '나와의 채팅'이나 메모에 붙여 두었다가, 새 휴대폰에서 그 글을 통째로 복사하고 '붙여 넣어 되살리기'를 누르세요.",
                13, false, Ui.mute(c)));
        LinearLayout brow = Ui.row(c);
        Button bcopy = Ui.button(c, "미션 복사", false);
        bcopy.setTextSize(13);
        bcopy.setOnClickListener(v -> {
            int n = Store.load(c).size();
            android.content.ClipboardManager cm = c.getSystemService(android.content.ClipboardManager.class);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("앱테크 루프 백업", Store.backupText(c)));
            Toast.makeText(c, "미션 " + n + "개를 복사했어요. 메모나 카톡에 붙여 두세요.", Toast.LENGTH_LONG).show();
        });
        brow.addView(bcopy, Ui.weight(c, 0));
        Button bpaste = Ui.button(c, "붙여 넣어 되살리기", false);
        bpaste.setTextSize(13);
        bpaste.setOnClickListener(v -> restore());
        brow.addView(bpaste, Ui.weight(c, 8));
        bk.addView(brow, Ui.lp(c, -1, -2, 10));

        section("알아 두기", 24);
        root.addView(Ui.text(c, "· 평소에는 '미션 목록' 순서대로 떠요. 시간이 정해진 미션은 마감 N분 전부터 맨 위로 올라오고, 그때 한 번만 알려요.\n"
                + "· 안 한 미션은 다시 알림 간격마다 최대 " + Mission.NAG_MAX + "번까지 다시 울리고, 그다음엔 목록에만 남아요.\n"
                + "· '나중에'로 미룬 미션은 그때부터 다시 셈해요 (다시 알림을 꺼 뒀으면 30분 뒤 한 번). 알림의 '나중에' 버튼으로도 돼요.\n"
                + "· 조용히 미션(출석·만보기)은 소리 없이 목록에만 떠요.\n"
                + "· 놓친 미션은 그날 자정까지 '할 일'에 남아 있어요.\n"
                + "· 언제 '했다'로 칠지는 미션마다 정해요.", 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 8));
    }

    /** 시험 알림. 알림이 꺼져 있으면 켜는 곳으로. */
    private void setQuiet(Alerts.Quiet q) {
        Store.setQuiet(this, q);
        Scheduler.refresh(this, false);
        render();
    }

    private void testNoti() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (!nm.areNotificationsEnabled()) {
            Toast.makeText(this, "알림이 꺼져 있어요. 위의 '알림 허용'부터 켜 주세요.", Toast.LENGTH_LONG).show();
            return;
        }
        Scheduler.test(this);
        Toast.makeText(this, "알림을 보냈어요. 소리가 안 나면 '소리·진동 바꾸기'에서 확인하세요.", Toast.LENGTH_SHORT).show();
    }

    /** 복사해 둔 백업 글로 미션 목록을 되살린다 (지금 목록과 바꿈). */
    private void restore() {
        final Context c = this;
        android.content.ClipboardManager cm = c.getSystemService(android.content.ClipboardManager.class);
        CharSequence txt = null;
        try {
            if (cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0)
                txt = cm.getPrimaryClip().getItemAt(0).coerceToText(c);
        } catch (Exception ignored) {
        }
        final List<Mission> got = Store.parseBackup(txt == null ? null : txt.toString());
        if (got == null) {
            Toast.makeText(c, "복사한 백업 글이 없어요. '미션 복사'로 만든 글 전체를 먼저 복사해 주세요.", Toast.LENGTH_LONG).show();
            return;
        }
        int missing = 0;
        for (Mission m : got) if (c.getPackageManager().getLaunchIntentForPackage(m.pkg) == null) missing++;
        int cur = Store.load(c).size();
        new android.app.AlertDialog.Builder(c).setTitle("미션 " + got.size() + "개 되살리기")
                .setMessage((cur > 0 ? "지금 있는 미션 " + cur + "개는 이걸로 바뀌어요." : "백업한 미션을 불러와요.")
                        + (missing > 0 ? "\n이 휴대폰에 없는 앱의 미션 " + missing + "개는 '앱을 찾을 수 없음'으로 보여요 — 눌러서 앱을 다시 고르세요." : ""))
                .setPositiveButton("되살리기", (d, w) -> {
                    Store.save(c, got);
                    Scheduler.refresh(c, false);
                    Toast.makeText(c, "미션 " + got.size() + "개를 되살렸어요", Toast.LENGTH_SHORT).show();
                    switchTab(TAB_MISSIONS);
                }).setNegativeButton("취소", null).show();
    }

    interface OnToggle { void on(boolean on); }

    private void switchRow(LinearLayout parent, String title, String desc, boolean checked, OnToggle t) {
        Context c = this;
        LinearLayout r = Ui.row(c);
        LinearLayout tx = Ui.col(c);
        tx.addView(Ui.text(c, title, 15, true, Ui.ink(c)));
        tx.addView(Ui.text(c, desc, 13, false, Ui.mute(c)));
        r.addView(tx, Ui.weight(c, 0));
        Switch sw = new Switch(c);
        sw.setChecked(checked);
        sw.setContentDescription(title);
        sw.setOnCheckedChangeListener((v, on) -> t.on(on));
        r.addView(sw);
        parent.addView(r, Ui.lp(c, -1, -2, parent.getChildCount() == 0 ? 0 : 16));
    }

    private void setting(LinearLayout parent, String label, boolean ok, Runnable fix) {
        LinearLayout r = Ui.row(this);
        r.addView(Ui.text(this, (ok ? "✓  " : "!  ") + label, 15, true, ok ? Ui.ink(this) : Ui.urgentInk(this)), Ui.weight(this, 0));
        if (!ok) {
            Button b = Ui.button(this, "켜기", true);
            b.setOnClickListener(v -> {
                try { fix.run(); } catch (Exception e) {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
                }
            });
            r.addView(b);
        }
        r.setMinimumHeight(Ui.dp(this, 48));
        parent.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
