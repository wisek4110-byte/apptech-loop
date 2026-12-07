package com.apptech.loop;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;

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

    /** 마감 표시: "⏰ 12:00 마감 · 40분 남음". 긴급이거나 마감이 하루 안쪽일 때만, 없으면 "". */
    static String deadlineText(Mission m, long now) {
        long e = m.expiresAt(now);
        if (e <= 0) return "";
        if (!m.isUrgent() && e - now > 24 * 3_600_000L) return ""; // 기간 마감이 한참 남았으면 D-day 표시로 충분
        return "⏰ " + MainActivity.clockEnd(e) + " 마감 · " + Mission.leftText(e - now) + " 남음";
    }

    /** 긴급 미션 카드는 붉은 바탕으로. */
    static int tint(Context c, Mission m, int normal) {
        return m.isUrgent() ? Ui.urgentBg(c) : normal;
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
        if (m.isUrgent()) box.setBackground(Ui.round(c, fill, Ui.URGENT, 16, 2));

        // 머리: 아이콘 + 이름 + 회차 + 진행
        LinearLayout hr = Ui.row(c);
        hr.addView(Ui.iconView(c, m.pkg, 36));
        LinearLayout tx = Ui.col(c);
        tx.addView(Ui.text(c, (m.isUrgent() ? "⏰ " : "") + m.name(), 17, true, Ui.ink(c)));
        String sub = roundText(m, now);
        String dl = deadlineText(m, now);
        String per = m.periodText(now, dl.isEmpty()); // 남은 시간을 아래 빨간 줄로 보여 주면 여기서는 뺀다
        if (!per.isEmpty()) sub += (sub.isEmpty() ? "" : " · ") + per;
        if (m.maxPerDay > 0) sub += (sub.isEmpty() ? "" : " · ") + "오늘 " + m.doneToday(now) + "/" + m.maxPerDay + "회";
        if (m.laterAt > 0 && m.laterAt >= m.dueSince(now)) sub += " · 나중에로 미룸";
        tx.addView(Ui.text(c, sub, 13, false, Ui.mute(c)));
        if (!dl.isEmpty()) tx.addView(Ui.text(c, dl, 14, true, Ui.URGENT));
        hr.addView(tx, Ui.weight(c, 10));
        List<String> st = m.stepList();
        int left = m.stepsLeft(now);
        if (st.size() >= 2) hr.addView(Ui.text(c, (st.size() - left) + "/" + st.size(), 16, true, Ui.ink(c)));
        box.addView(hr);
        if (st.size() >= 2) box.addView(progress(c, st.size() - left, st.size()), Ui.lp(c, -1, Ui.dp(c, 6), 10));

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
                minus.setOnClickListener(v -> change(c, m.id, idx, -1, act));
                cr.addView(minus, new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
                Button plus = Ui.gold(c, "+1  " + cnt + "/" + target);
                plus.setMinHeight(Ui.dp(c, 44));
                plus.setTextSize(15);
                plus.setOnClickListener(v -> change(c, m.id, idx, 1, act));
                LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(c, 104), Ui.dp(c, 44));
                pp.leftMargin = Ui.dp(c, 6);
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
            StringBuilder b = new StringBuilder("✓ 한 것: ");
            for (int i = 0; i < doneNames.size(); i++) b.append(i == 0 ? "" : ", ").append(doneNames.get(i));
            box.addView(Ui.text(c, b.toString(), 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 6));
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

        if (act.canLater()) {
            Button later = Ui.button(c, left > 0 && left < st.size() ? "나머지는 나중에 ↓" : "나중에 ↓ 뒤로 보내기", false);
            later.setTextSize(14);
            later.setTextColor(Ui.mute(c));
            later.setBackground(null);
            later.setGravity(Gravity.CENTER);
            later.setOnClickListener(v -> act.later(m));
            box.addView(later, Ui.lp(c, -1, Ui.dp(c, 44), 2));
        }
        return box;
    }

    /** 항목 횟수를 delta 만큼 바꾼다. */
    static void change(Context c, String id, int idx, int delta, Actions act) {
        List<Mission> l = Store.load(c);
        Mission x = Store.find(l, id);
        if (x == null) return;
        long t = System.currentTimeMillis();
        x.setCount(idx, x.stepCount(idx, t) + delta, t);
        Store.save(c, l);
        Scheduler.refresh(c, false);
        act.changed();
    }
}
