package com.apptech.loop;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * 알림을 눌렀을 때 거치는 화면.
 * 팝업이 켜져 있으면(기본) 반투명 팝업으로 '이번에 할 것'을 한 번 더 보여 주고, 열기를 누르면 그 앱으로 간다.
 * 꺼져 있으면 화면 없이 바로 그 앱을 연다.
 */
public class LaunchActivity extends Activity {
    private FrameLayout dim;
    private String tapDoneId;   // 알림을 눌러서 바로 완료 처리한 미션
    private String justDone;    // 이 팝업에서 방금 완료 처리한 미션 이름 (되돌리기용)
    private String focusId;     // 알림에 보였던 미션: 팝업에서 그것부터 보여 준다
    private boolean askMode;    // '다 했어요?' 알림에서 열림
    private final java.util.Set<String> skipped = new java.util.HashSet<>(); // 이 팝업에서 '나중에'로 넘긴 미션

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        CrashLog.note("알림 팝업 열기");
        Intent in = getIntent();
        String act = in.getAction() == null ? Scheduler.ACT_NEXT : in.getAction();
        List<Mission> list = Store.load(this);

        if (Scheduler.ACT_MAIN.equals(act)) {
            Mission main = Store.mainMission(list);
            go(main, main != null && main.isDue(System.currentTimeMillis()));
            return;
        }
        if (Scheduler.ACT_ONE.equals(act)) {
            go(Store.find(list, in.getStringExtra(Scheduler.EXTRA_ID)), true);
            return;
        }
        // 알림에 보였던 미션 (알림을 띄운 뒤 순서가 바뀌었어도 그 미션을 다룬다)
        String shownId = in.getStringExtra(Scheduler.EXTRA_ID);
        focusId = shownId;
        // '다 했어요?' 알림에서 왔으면: 그 미션 카드를 보여 주고 한 것만 체크하게 (팝업을 꺼 뒀어도)
        askMode = Scheduler.ACT_ASK.equals(act);
        if (askMode) Scheduler.clearAsk(this);
        if (!askMode && !Store.getFlag(this, "popup", true)) {
            long now = System.currentTimeMillis();
            List<Mission> q = Store.queue(this, list, now);
            Mission shown = shownId == null ? null : Store.find(list, shownId);
            if (shown != null && shown.isDue(now)) go(shown, true);
            else if (!q.isEmpty()) go(q.get(0), true);
            else go(Store.mainMission(list), false); // 할 일이 없으면 메인 앱으로 복귀
            return;
        }

        // '알림 누르면 완료' 미션은 누른 순간 완료로 기록 (자동으로 뜬 팝업은 제외)
        if (!askMode && b == null && !in.getBooleanExtra("auto", false)) {
            long now = System.currentTimeMillis();
            List<Mission> q = Store.queue(this, list, now);
            // 알림에 보인 미션이 있으면 그것만 (이미 끝냈으면 아무것도 완료하지 않음)
            Mission f = shownId != null ? Store.find(list, shownId) : (q.isEmpty() ? null : q.get(0));
            if (f != null && f.isDue(now) && f.doneModeEff() == Mission.DONE_TAP) {
                Store.keepUndo(this, f);
                f.finishCycle(now);
                Store.save(this, list);
                Scheduler.refresh(this, false);
                tapDoneId = f.id;
            }
        }

        dim = new FrameLayout(this);
        dim.setBackgroundColor(0xD9000000);
        dim.setOnClickListener(v -> close());
        setContentView(dim);
        render();
    }

    private void go(Mission target, boolean mark) {
        if (target == null) {
            startActivity(new Intent(this, MainActivity.class));
        } else if (!Scheduler.open(this, target, mark)) {
            Toast.makeText(this, target.name() + " 을(를) 열 수 없어요. 앱이 지워졌는지 확인하세요.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, MainActivity.class));
        }
        close();
    }

    private void close() {
        finish();
        overridePendingTransition(0, 0);
    }

    private int glass(int color) {
        return (color & 0x00FFFFFF) | 0xF7000000; // 아주 살짝 비치는 카드
    }

    /** 팝업 내용: 지금 차례 미션 카드 한 장 + 남은 개수. */
    private void render() {
        dim.removeAllViews();
        final List<Mission> list = Store.load(this);
        long now = System.currentTimeMillis();
        List<Mission> q = Store.queue(this, list, now);
        final Mission main = Store.mainMission(list);

        LinearLayout col = Ui.col(this);
        col.setClickable(true); // 카드 안을 눌러도 닫히지 않게
        int p = Ui.dp(this, 16);

        Cards.Actions act = new Cards.Actions() {
            public void open(Mission m) { go(m, true); }
            public void done(Mission m) {
                if (m.isDue(System.currentTimeMillis())) {
                    Scheduler.markDone(LaunchActivity.this, m.id);
                    justDone = m.name();
                }
                tapDoneId = null;
                render();
            }
            public void changed() { render(); }
            public void completed(Mission m) {
                justDone = m.name();
                tapDoneId = null;
                render();
            }
        };

        // 방금 완료 처리한 것 되돌리기
        if (justDone != null && tapDoneId == null) {
            LinearLayout ub = Ui.row(this);
            ub.setBackground(Ui.round(this, 0xE6202326, 0, 12));
            ub.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 4));
            ub.addView(Ui.text(this, Store.undoName(this) != null ? Store.undoText(this) : "✓ " + justDone + " 완료", 14, false, Color.WHITE), Ui.weight(this, 0));
            Button u = Ui.button(this, "되돌리기", false);
            u.setOnClickListener(v -> {
                Store.undo(this);
                Scheduler.refresh(this, false);
                justDone = null;
                render();
            });
            ub.addView(u);
            col.addView(ub, Ui.lp(this, -1, -2, 0));
            col.addView(Ui.text(this, " ", 4, false, Color.WHITE));
        }

        Mission tapped = tapDoneId == null ? null : Store.find(list, tapDoneId);
        if (tapped != null) {
            // 알림을 누른 순간 완료로 기록한 미션: 그래도 한 번 보여 주고 되돌릴 수 있게
            col.addView(Ui.text(this, "✓ 알림을 눌러서 완료로 기록했어요", 15, true, Color.WHITE), Ui.lp(this, -1, -2, 0));
            col.addView(Cards.build(this, tapped, now, true, glass(Cards.tint(this, tapped, now, Ui.goldBg(this))), act), Ui.lp(this, -1, -2, 8));
            LinearLayout br = Ui.row(this);
            Button undo = Ui.button(this, "되돌리기 (아직 안 했어요)", false);
            undo.setOnClickListener(v -> {
                Store.undo(this);
                Scheduler.refresh(this, false);
                tapDoneId = null;
                render();
            });
            br.addView(undo, Ui.weight(this, 0));
            col.addView(br, Ui.lp(this, -1, -2, 10));
            if (!q.isEmpty()) {
                Button next = Ui.button(this, "다음 미션 보기 · " + q.size() + "개 남음", true);
                next.setOnClickListener(v -> { tapDoneId = null; render(); });
                col.addView(next, Ui.lp(this, -1, -2, 8));
            }
            Button later = Ui.button(this, "닫기", false);
            later.setBackground(Ui.round(this, 0x33FFFFFF, 0, 12));
            later.setTextColor(Color.WHITE);
            later.setOnClickListener(v -> close());
            col.addView(later, Ui.lp(this, -1, -2, 8));
        } else {
            // 이번에 보여 줄 미션: 이 팝업에서 '나중에'로 넘기지 않은 것 중 첫 번째
            // 알림에 보였던 미션이 아직 할 일이면 그것부터 (알림과 팝업이 다른 미션을 보여 주지 않게)
            Mission cur = null;
            if (focusId != null) for (Mission m : q) if (m.id.equals(focusId) && !skipped.contains(m.id)) cur = m;
            int rest = 0;
            for (Mission m : q) {
                if (skipped.contains(m.id) || m == cur) continue;
                if (cur == null) cur = m; else rest++;
            }
            if (cur == null) {
                LinearLayout box = Ui.cardBox(this, glass(Ui.card(this)));
                if (q.isEmpty()) {
                    box.addView(Ui.text(this, "지금 할 일은 다 끝났어요", 18, true, Ui.ink(this)));
                } else {
                    box.addView(Ui.text(this, "남은 " + q.size() + "개는 나중에 할게요", 18, true, Ui.ink(this)));
                    StringBuilder nb = new StringBuilder();
                    for (Mission m : q) nb.append("· ").append(m.name()).append('\n');
                    box.addView(Ui.text(this, nb.toString().trim(), 14, false, Ui.mute(this)), Ui.lp(this, -1, -2, 6));
                    box.addView(Ui.text(this, "다음 알림 때 이 순서대로 다시 보여 드려요.", 13, false, Ui.mute(this)), Ui.lp(this, -1, -2, 8));
                }
                if (main != null) {
                    Button bm = Ui.gold(this, "▶  메인으로 · " + main.appLabel);
                    bm.setOnClickListener(v -> go(main, false));
                    box.addView(bm, Ui.lp(this, -1, -2, 12));
                }
                Button close = Ui.button(this, "닫기", false);
                close.setOnClickListener(v -> close());
                box.addView(close, Ui.lp(this, -1, -2, 8));
                col.addView(box);
            } else {
                final Mission show = cur;
                final boolean hasNext = rest > 0;
                String head = askMode && show.id.equals(focusId) ? (show.multiStep() ? "다 했어요? 한 것을 체크해 주세요" : "다 했어요? 했으면 체크해 주세요")
                        : show.imminent(now) ? "⏰ 마감 임박 · " + MainActivity.clockEnd(show.expiresAt(now)) + " 마감" : "이번에 할 것";
                col.addView(Ui.text(this, head + (hasNext ? " · 뒤에 " + rest + "개 더" : ""),
                        15, true, Color.WHITE), Ui.lp(this, -1, -2, 0));
                col.addView(Cards.build(this, show, now, true, glass(Cards.tint(this, show, now, Ui.goldBg(this))), act), Ui.lp(this, -1, -2, 8));

                // 나중에: 이 미션은 뒤로 보내고 다음 미션을 보여 준다 (체크한 것은 그대로, 남은 것만 다음에 나옴)
                List<String> st = show.stepList();
                int left = show.stepsLeft(now);
                boolean partial = st.size() >= 2 && left > 0 && left < st.size();
                String lt = (partial ? "나머지는 나중에" : "나중에") + (hasNext ? " · 다음 미션 ▶" : " · 닫기");
                Button later = Ui.button(this, lt, false);
                later.setTextSize(16);
                later.setOnClickListener(v -> {
                    long at = Scheduler.later(this, show.id);
                    Scheduler.laterToast(this, show, at);
                    skipped.add(show.id);
                    if (hasNext) render(); else close();
                });
                col.addView(later, Ui.lp(this, -1, -2, 10));
                String lh = Cards.laterHint(this, show, now);
                if (!lh.isEmpty()) {
                    TextView lht = Ui.text(this, "나중에로 넘기면 " + lh + "  (" + MainActivity.clock(Cards.laterAt(this, show, now)) + ")",
                            13, false, 0xCCFFFFFF);
                    lht.setGravity(Gravity.CENTER);
                    col.addView(lht, Ui.lp(this, -1, -2, 4));
                }
                if (hasNext) {
                    Button close = Ui.button(this, "닫기", false);
                    close.setBackground(Ui.press(this, Ui.round(this, 0x00000000, 0x66FFFFFF, 12)));
                    close.setTextColor(Color.WHITE);
                    close.setOnClickListener(v -> close());
                    col.addView(close, Ui.lp(this, -1, Ui.dp(this, 48), 8));
                }
            }
        }

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(false);
        sv.addView(col);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        lp.setMargins(p, Ui.dp(this, 40), p, Ui.dp(this, 40));
        dim.addView(sv, lp);
    }
}
