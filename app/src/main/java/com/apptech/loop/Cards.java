package com.apptech.loop;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 할 차례인 미션 하나를 카드 한 장으로 그린다. 첫 화면과 알림 팝업이 같이 쓴다. */
public class Cards {
    public interface Actions {
        void open(Mission m);
        void done(Mission m);
        void changed();
        /** 카드 안에 '나중에' 버튼을 둘지 (팝업은 카드 밖에 따로 둔다). */
        default boolean canLater() { return false; }
        default void later(Mission m) { }
        /** 항목 체크로 미션이 다 채워져 완료됐을 때 (되돌리기를 보여 주는 화면용). */
        default void completed(Mission m) { changed(); }
    }

    /** 이번 회차 설명: "13:00 회차", "1시간마다", "오늘 하루". */
    static String roundText(Mission m, long now) {
        if (m.isOnce()) return "한 번만 하면 끝";
        if (m.type == Mission.AFTER) return "쿨타임 · 끝낸 뒤 " + m.after + "분";
        if (m.type == Mission.DAILY) return "오늘 안에";
        long p = m.prevAtOrBefore(now);
        if (m.type == Mission.TIMES && m.timeList().size() == 1) return "오늘 하루";
        return p > 0 ? MainActivity.clock(p) + " 회차" : "";
    }

    /**
     * 마감 표시. 마감 임박(마감 N분 전부터)이면 "⏰ 12:00 마감 · 40분 남음",
     * 그 전에는 "12:00 마감 · 3시간 남음 · 11:00에 한 번 더 알림". 시간 미션이거나 마감이 하루 안쪽일 때만, 없으면 "".
     */
    static String deadlineText(Mission m, long now) {
        long e = m.expiresAt(now);
        if (e <= 0) return "";
        if (!m.isUrgent() && e - now > 24 * 3_600_000L) return ""; // 기간 마감이 한참 남았으면 D-day 표시로 충분
        String s = MainActivity.clockEnd(e) + " 마감 · " + Mission.leftText(e - now) + " 남음";
        if (m.imminent(now)) return "⏰ " + s;
        long w = m.imminentAt(now);
        return w > now ? s + " · " + MainActivity.clock(w) + "에 한 번 더 알림" : s;
    }

    /** 마감 줄 글자: 마감 임박이면 붉고 굵게, 아니면 흐리게. */
    static TextView deadlineView(Context c, Mission m, long now, String dl, int size) {
        boolean im = m.imminent(now);
        return Ui.text(c, dl, size, im, im ? Ui.urgentInk(c) : Ui.mute(c));
    }

    /** "나중에로 미룸 · 10:30 다시 알림". 이번 회차에 미루지 않았거나 다시 앞줄로 돌아왔으면 "". */
    static String laterText(Context c, Mission m, long now) {
        if (!m.laterNow(now) || !m.deferred(now)) return "";
        long r = Scheduler.soundAt(c, m, now, m.nextAlertAt(now)); // 조용한 시간·알림 끈 동안이면 끝난 뒤
        return "나중에로 미룸" + (r > 0 ? " · " + MainActivity.clock(r) + " 다시 알림" : "");
    }

    /** '나중에'를 지금 누르면 다시 울리는 시각. 다시 안 울리면(조용히 미션·횟수·활동 시간 끝·마감) -1. */
    static long laterAt(Context c, Mission m, long now) {
        return Scheduler.soundAt(c, m, now, m.laterAlertAt(now));
    }

    /** '나중에' 버튼에 붙일 말: "30분 뒤 다시 알림". 다시 안 울리면 "". */
    static String laterHint(Context c, Mission m, long now) {
        long t = laterAt(c, m, now);
        return t > 0 ? Mission.leftText(t - now) + " 뒤 다시 알림" : "";
    }

    /** 마감 임박 미션 카드는 붉은 바탕으로. */
    static int tint(Context c, Mission m, long now, int normal) {
        return m.imminent(now) ? Ui.urgentBg(c) : normal;
    }

    /** 체크 진행 막대. */
    static View progress(Context c, int done, int total) {
        LinearLayout bar = new LinearLayout(c);
        bar.setBackground(Ui.round(c, Ui.line(c), 0, 4));
        bar.setWeightSum(Math.max(1, total));
        View fill = new View(c);
        fill.setBackground(Ui.round(c, 0xFFE0A800, 0, 4));
        bar.addView(fill, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, Math.max(0, done)));
        return bar;
    }

    public static LinearLayout build(final Context c, final Mission m, final long now, boolean highlight,
                                     int fill, final Actions act) {
        LinearLayout box = Ui.cardBox(c, fill);
        boolean im = m.imminent(now);
        if (im) box.setBackground(Ui.round(c, fill, Ui.URGENT, 16, 2));

        // 머리: 아이콘 + 이름 + 회차 + 진행
        LinearLayout hr = Ui.row(c);
        hr.addView(Ui.iconView(c, m.pkg, 36));
        LinearLayout tx = Ui.col(c);
        tx.addView(Ui.text(c, (im ? "⏰ " : "") + m.name(), 17, true, Ui.ink(c)));
        String sub = roundText(m, now);
        String dl = deadlineText(m, now);
        String per = m.periodText(now, dl.isEmpty()); // 남은 시간을 아래 빨간 줄로 보여 주면 여기서는 뺀다
        if (!per.isEmpty()) sub += (sub.isEmpty() ? "" : " · ") + per;
        String lat = laterText(c, m, now);
        if (!lat.isEmpty()) sub += " · " + lat;
        if (m.quiet) sub += " · 조용히";
        tx.addView(Ui.text(c, sub, 13, false, Ui.mute(c)));
        if (!dl.isEmpty()) tx.addView(deadlineView(c, m, now, dl, 14));
        hr.addView(tx, Ui.weight(c, 10));
        List<String> st = m.stepList();
        int left = m.stepsLeft(now);
        if (st.size() >= 2) hr.addView(Ui.text(c, (st.size() - left) + "/" + st.size(), 16, true, Ui.ink(c)));
        box.addView(hr);
        if (st.size() >= 2) box.addView(progress(c, st.size() - left, st.size()), Ui.lp(c, -1, Ui.dp(c, 6), 10));

        // 하루 최대 횟수: 오늘 몇 번 했는지 막대로
        if (m.maxPerDay > 1 && !m.isOnce()) {
            LinearLayout cr = Ui.row(c);
            cr.addView(Ui.text(c, "오늘 " + m.doneToday(now) + "/" + m.maxPerDay + "회", 13, true, Ui.ink(c)));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, Ui.dp(c, 6), 1f);
            bp.leftMargin = Ui.dp(c, 10);
            cr.addView(progress(c, Math.min(m.doneToday(now), m.maxPerDay), m.maxPerDay), bp);
            box.addView(cr, Ui.lp(c, -1, -2, 10));
        }

        // 체크 항목이 없으면 미션 자체를 체크 한 줄로 (출석처럼 이미 했으면 바로 체크)
        if (st.isEmpty()) {
            CheckBox cb = new CheckBox(c);
            String what = (m.title == null || m.title.trim().isEmpty()) ? m.appLabel : m.title.trim();
            cb.setText(what + " 했어요");
            cb.setTextSize(16);
            cb.setTextColor(Ui.ink(c));
            cb.setMinHeight(Ui.dp(c, 48));
            cb.setOnCheckedChangeListener((v, on) -> { if (on) act.done(m); });
            box.addView(cb, Ui.lp(c, -1, -2, 8));
        }

        // 남은 항목만 크게, 한 항목은 한 줄로 접는다 (다시 왔을 때 남은 것만 보이게)
        List<String> doneNames = new ArrayList<>();
        boolean firstRow = true;
        for (int i = 0; i < st.size(); i++) {
            final int idx = i;
            if (m.stepDone(i, now)) {
                doneNames.add(m.stepLabel(i));
                continue;
            }
            final int target = m.stepTarget(i);
            String label = m.stepLabel(i) + (m.stepDaily(i) ? "  (하루 1번)" : "");
            if (target > 1) {
                final int cnt = m.stepCount(i, now);
                LinearLayout cr = Ui.row(c);
                cr.setMinimumHeight(Ui.dp(c, 48));
                cr.addView(Ui.text(c, label, 16, false, Ui.ink(c)), Ui.weight(c, 6));
                Button minus = Ui.button(c, "−", false);
                minus.setPadding(0, 0, 0, 0);
                minus.setEnabled(cnt > 0);
                minus.setContentDescription(m.stepLabel(i) + " 한 번 빼기");
                minus.setOnClickListener(v -> change(c, m.id, idx, -1, act));
                cr.addView(minus, new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
                Button plus = Ui.gold(c, "+1  " + cnt + "/" + target);
                plus.setMinHeight(Ui.dp(c, 48));
                plus.setTextSize(15);
                plus.setContentDescription(m.stepLabel(i) + " 한 번 더하기, " + target + "번 중 " + cnt + "번 함");
                plus.setOnClickListener(v -> change(c, m.id, idx, 1, act));
                LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(c, 104), Ui.dp(c, 48));
                pp.leftMargin = Ui.dp(c, 8);
                cr.addView(plus, pp);
                box.addView(cr, Ui.lp(c, -1, -2, firstRow ? 8 : 4));
            } else {
                CheckBox cb = new CheckBox(c);
                cb.setText(label);
                cb.setTextSize(16);
                cb.setTextColor(Ui.ink(c));
                cb.setMinHeight(Ui.dp(c, 48));
                cb.setOnCheckedChangeListener((v, on) -> change(c, m.id, idx, on ? target : -target, act));
                box.addView(cb, Ui.lp(c, -1, -2, firstRow ? 6 : 0));
            }
            firstRow = false;
        }
        if (!doneNames.isEmpty()) {
            // 한 것은 한 줄로 접고, 잘못 체크했으면 눌러서 하나씩 풀 수 있게
            StringBuilder b = new StringBuilder("✓ 한 것: ");
            for (int i = 0; i < doneNames.size(); i++) b.append(i == 0 ? "" : ", ").append(doneNames.get(i));
            b.append("  · 눌러서 체크 풀기");
            android.widget.TextView dt = Ui.text(c, b.toString(), 13, false, Ui.mute(c));
            dt.setGravity(Gravity.CENTER_VERTICAL);
            dt.setMinHeight(Ui.dp(c, 48));
            dt.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(Ui.dark(c) ? 0x33FFFFFF : 0x22000000),
                    null, Ui.round(c, 0xFFFFFFFF, 0, 8))); // 눌렀을 때 줄 안쪽만 물결
            dt.setOnClickListener(v -> uncheck(c, m, act));
            box.addView(dt, Ui.lp(c, -1, -2, 2));
        }

        // 버튼: 열기 (+ 항목이 2개 이상이면 '다 했어요')
        LinearLayout br = Ui.row(c);
        Button o = highlight ? Ui.gold(c, "▶  " + m.appLabel + " 열기") : Ui.button(c, m.appLabel + " 열기", true);
        o.setOnClickListener(v -> act.open(m));
        br.addView(o, Ui.weight(c, 0));
        if (st.size() >= 2) {
            Button d = Ui.button(c, "다 했어요", false);
            d.setOnClickListener(v -> act.done(m));
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                    highlight ? Ui.dp(c, 60) : LinearLayout.LayoutParams.WRAP_CONTENT);
            dp.leftMargin = Ui.dp(c, 8);
            br.addView(d, dp);
        }
        box.addView(br, Ui.lp(c, -1, -2, 12));

        // 앱에서 여러 번을 이어서 했으면 남은 횟수를 한꺼번에 (한 번만 세져서 또 울리지 않게)
        if (m.canFinishDay(now) && m.maxPerDay - m.doneToday(now) >= 2) {
            Button all = Ui.button(c, "오늘 " + m.maxPerDay + "번 다 했어요 · 오늘은 그만 알리기", false);
            all.setTextSize(14);
            all.setOnClickListener(v -> {
                Scheduler.finishDay(c, m.id);
                act.completed(m);
            });
            box.addView(all, Ui.lp(c, -1, -2, 8));
        }

        if (act.canLater()) {
            String lh = laterHint(c, m, now);
            Button later = Ui.button(c, (left > 0 && left < st.size() ? "나머지는 나중에 ↓" : "나중에 ↓")
                    + (lh.isEmpty() ? " 뒤로 보내기" : " · " + lh), false);
            later.setTextSize(14);
            later.setTextColor(Ui.mute(c));
            later.setBackground(null);
            later.setGravity(Gravity.CENTER);
            later.setOnClickListener(v -> act.later(m));
            box.addView(later, Ui.lp(c, -1, Ui.dp(c, 48), 2));
        }
        return box;
    }

    /** 한 것으로 체크한 항목 중 골라서 체크를 푼다. */
    static void uncheck(final Context c, final Mission m, final Actions act) {
        long now = System.currentTimeMillis();
        final List<Integer> idx = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < m.stepList().size(); i++) {
            if (!m.stepDone(i, now)) continue;
            idx.add(i);
            names.add(m.stepLabel(i) + (m.stepTarget(i) > 1 ? " (" + m.stepTarget(i) + "번)" : ""));
        }
        if (idx.isEmpty()) return;
        new android.app.AlertDialog.Builder(c)
                .setTitle("아직 안 한 항목으로 되돌리기")
                .setItems(names.toArray(new String[0]), (d, w) -> {
                    int i = idx.get(w);
                    change(c, m.id, i, -m.stepTarget(i), act);
                })
                .setNegativeButton("취소", null)
                .show();
    }

    /**
     * '다 했어요?' 묻기 ('열고 돌아오면 물어보기' 미션). 다 했어요 / 일부만 했어요(한 것 고르기) / 아직이요.
     * after: 답한 뒤 화면 다시 그리기.
     */
    static android.app.AlertDialog askDone(final Context c, final Mission m, final Runnable after) {
        long now = System.currentTimeMillis();
        final List<String> rest = m.remaining(now);
        boolean multi = m.multiStep() && rest.size() >= 2;
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(c)
                .setTitle(m.name() + " · 다 했어요?")
                .setMessage(multi ? "남은 것: " + String.join(", ", rest)
                        : "앱에서 미션을 끝냈으면 '다 했어요'를 눌러 주세요.")
                .setPositiveButton("다 했어요 ✓", (d, w) -> {
                    Scheduler.markDone(c, m.id);
                    after.run();
                })
                .setNegativeButton("아직이요", null);
        if (multi) b.setNeutralButton("일부만 했어요", (d, w) -> pickDone(c, m.id, after));
        return b.show();
    }

    /** 남은 항목 중 한 것만 골라 체크한다. 다 고르면 미션 완료(되돌리기 가능). */
    static void pickDone(final Context c, final String id, final Runnable after) {
        long now = System.currentTimeMillis();
        Mission m = Store.find(Store.load(c), id);
        if (m == null || !m.isDue(now)) return;
        final List<Integer> idx = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int i = 0; i < m.stepList().size(); i++) {
            if (m.stepDone(i, now)) continue;
            idx.add(i);
            names.add(m.stepLabel(i) + (m.stepTarget(i) > 1 ? " (" + m.stepTarget(i) + "번)" : ""));
        }
        if (idx.isEmpty()) return;
        final boolean[] on = new boolean[idx.size()];
        new android.app.AlertDialog.Builder(c)
                .setTitle("한 것만 골라 주세요")
                .setMultiChoiceItems(names.toArray(new String[0]), on, (d, w, ch) -> on[w] = ch)
                .setPositiveButton("확인", (d, w) -> {
                    List<Mission> l = Store.load(c);
                    Mission x = Store.find(l, id);
                    if (x == null) return;
                    long t = System.currentTimeMillis();
                    int n = 0;
                    for (boolean v : on) if (v) n++;
                    if (n == 0) return;
                    if (n >= x.stepsLeft(t)) Store.keepUndo(c, x); // 다 채우면 완료: 되돌릴 수 있게
                    for (int k = 0; k < on.length; k++) if (on[k]) x.setStep(idx.get(k), true, t);
                    Store.save(c, l);
                    Scheduler.refresh(c, false);
                    after.run();
                })
                .setNegativeButton("취소", null)
                .show();
    }

    /** 항목 횟수를 delta 만큼 바꾼다. 이걸로 마지막 항목이 채워져 미션이 완료되면 되돌릴 수 있게 기록한다. */
    static void change(Context c, String id, int idx, int delta, Actions act) {
        List<Mission> l = Store.load(c);
        Mission x = Store.find(l, id);
        if (x == null) return;
        long t = System.currentTimeMillis();
        boolean completes = delta > 0 && x.stepsLeft(t) == 1 && !x.stepDone(idx, t)
                && x.stepCount(idx, t) + delta >= x.stepTarget(idx);
        if (completes) Store.keepUndo(c, x);
        x.setCount(idx, x.stepCount(idx, t) + delta, t);
        Store.save(c, l);
        Scheduler.refresh(c, false);
        if (completes) act.completed(x);
        else act.changed();
    }
}
