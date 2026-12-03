package com.apptech.loop;

import android.content.Context;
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
    }

    /** 이번 회차 설명: "13:00 회차", "1시간마다", "오늘 하루". */
    static String roundText(Mission m, long now) {
        if (m.type == Mission.AFTER) return "쿨타임 · 끝낸 뒤 " + m.after + "분";
        if (m.type == Mission.DAILY) return "오늘 안에";
        long p = m.prevAtOrBefore(now);
        if (m.type == Mission.TIMES && m.timeList().size() == 1) return "오늘 하루";
        return p > 0 ? MainActivity.clock(p) + " 회차" : "";
    }

    public static LinearLayout build(final Context c, final Mission m, final long now, boolean highlight,
                                     int fill, final Actions act) {
        LinearLayout box = Ui.cardBox(c, fill);

        // 머리: 아이콘 + 이름 + 회차 + 진행
        LinearLayout hr = Ui.row(c);
        hr.addView(Ui.iconView(c, m.pkg, 36));
        LinearLayout tx = Ui.col(c);
        tx.addView(Ui.text(c, m.name(), 17, true, Ui.ink(c)));
        String sub = roundText(m, now);
        String per = m.periodText(now);
        if (!per.isEmpty()) sub += (sub.isEmpty() ? "" : " · ") + per;
        tx.addView(Ui.text(c, sub, 13, false, Ui.mute(c)));
        hr.addView(tx, Ui.weight(c, 10));
        List<String> st = m.stepList();
        if (!st.isEmpty()) {
            int left = m.stepsLeft(now);
            hr.addView(Ui.text(c, (st.size() - left) + "/" + st.size(), 16, true, Ui.ink(c)));
        }
        box.addView(hr);

        // 남은 항목만 크게, 끝낸 항목은 한 줄로 접는다 (출석처럼 한 번 하면 끝인 것이 다시 안 보이게)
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
                box.addView(cr, Ui.lp(c, -1, -2, firstRow ? 10 : 4));
            } else {
                CheckBox cb = new CheckBox(c);
                cb.setText(label);
                cb.setTextSize(16);
                cb.setTextColor(Ui.ink(c));
                cb.setMinHeight(Ui.dp(c, 44));
                cb.setOnCheckedChangeListener((v, on) -> change(c, m.id, idx, on ? target : -target, act));
                box.addView(cb, Ui.lp(c, -1, -2, firstRow ? 10 : 0));
            }
            firstRow = false;
        }
        if (!doneNames.isEmpty()) {
            StringBuilder b = new StringBuilder("✓ 끝: ");
            for (int i = 0; i < doneNames.size(); i++) b.append(i == 0 ? "" : ", ").append(doneNames.get(i));
            box.addView(Ui.text(c, b.toString(), 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 8));
        }

        // 버튼
        LinearLayout br = Ui.row(c);
        Button o = highlight ? Ui.gold(c, "▶  " + m.appLabel + " 열기") : Ui.button(c, m.appLabel + " 열기", true);
        o.setOnClickListener(v -> act.open(m));
        br.addView(o, Ui.weight(c, 0));
        Button d = Ui.button(c, st.isEmpty() ? "건너뛰기" : "다 했어요", false);
        d.setOnClickListener(v -> act.done(m));
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                highlight ? Ui.dp(c, 60) : LinearLayout.LayoutParams.WRAP_CONTENT);
        dp.leftMargin = Ui.dp(c, 8);
        br.addView(d, dp);
        box.addView(br, Ui.lp(c, -1, -2, 12));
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
