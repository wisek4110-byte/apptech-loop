package com.apptech.loop;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** 미션 추가/수정: 앱 고르기 + 언제 열지. */
public class EditActivity extends Activity {
    /** 이 id 의 미션을 복제해서 새 미션으로 연다. */
    public static final String EXTRA_COPY = "copy_from";

    private Mission m;
    private boolean isNew, copied;
    private String initialSig;  // 처음 연 상태 (저장 안 하고 나갈 때 물어보려고)
    private LinearLayout root, everyBox, timesBox, afterBox, dailyBox, timesList, periodBox;
    private Button appBtn, everyBtn, offsetBtn, dailyBtn, afterBtn, nagBtn, startBtn, endBtn, fromBtn, toBtn;
    private EditText title, link;
    private LinearLayout stepsBox;
    private CheckBox main, period;
    private RadioGroup kind, doneKind;

    // 선택창으로 고른 값들
    private int vHours, vOffset, vDaily, vAfter, vNag, vStart, vEnd, vFrom, vTo;
    private int vFromMin, vToMin, vWindow, vWarn, vMax, vToday;
    private boolean todayEdited;
    private LinearLayout urgentBox, maxBox;
    private TextView doneEff; // 완료 기준이 실제로 어떻게 동작하는지 한 줄
    private Button windowBtn, warnBtn, maxBtn, todayBtn, fromTimeBtn, toTimeBtn;
    private CheckBox urgentCb, onceCb, quietCb;
    private boolean quietTouched; // 사용자가 '조용히'를 직접 눌렀으면 이름으로 자동으로 바꾸지 않는다
    private Button restartBtn;
    private TextView onceHint, stepHint;
    private boolean restart;   // 끝낸 '한 번만' 미션을 다시 시작
    private LinearLayout advBox;  // 더 보기 설정 (접어 둠)
    private TextView advSum, advArrow;
    private boolean advOpen;
    private final List<Integer> vTimes = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        CrashLog.install(this);
        CrashLog.note("미션 편집 열기");
        String id = getIntent().getStringExtra(Scheduler.EXTRA_ID);
        List<Mission> list = Store.load(this);
        m = id == null ? null : Store.find(list, id);
        isNew = m == null;
        if (isNew) {
            String from = getIntent().getStringExtra(EXTRA_COPY);
            Mission src = from == null ? null : Store.find(list, from);
            if (src != null) {
                // 복제: 설정은 그대로, 이름 뒤에 (복사)
                m = Store.copyOf(src);
                m.title = (m.title == null || m.title.trim().isEmpty() ? "" : m.title.trim() + " ") + "(복사)";
                copied = true;
            } else {
                m = new Mission();
                m.id = UUID.randomUUID().toString();
            }
        }
        build();
        initialSig = formSig();
        if (isNew && !copied) Ui.pickApp(this, this::setApp);
    }

    /** 화면에 고른 값 전체 (바뀌었는지 보려고). */
    private String formSig() {
        return m.pkg + "|" + title.getText() + "|" + link.getText() + "|" + kind.getCheckedRadioButtonId()
                + "|" + doneKind.getCheckedRadioButtonId() + "|" + vHours + "," + vOffset + "," + vTimes + "," + vDaily
                + "," + vAfter + "," + vNag + "," + vStart + "," + vEnd + "|" + period.isChecked() + "," + vFrom + ","
                + vFromMin + "," + vTo + "," + vToMin + "|" + urgentCb.isChecked() + "," + vWindow + "," + vWarn
                + "|" + onceCb.isChecked() + "," + restart + "|" + vMax + "," + todayEdited + "," + vToday
                + "|" + main.isChecked() + "," + quietCb.isChecked() + "|" + collectSteps();
    }

    private boolean changed() {
        return initialSig != null && !initialSig.equals(formSig());
    }

    /** 나가기: 고친 게 있으면 저장할지 묻는다 (뒤로 가기로 날아가지 않게). */
    private void leave() {
        if (!changed()) { finish(); return; }
        new AlertDialog.Builder(this).setMessage("고친 내용을 저장할까요?")
                .setPositiveButton("저장", (d, w) -> save())
                .setNegativeButton("저장 안 함", (d, w) -> finish())
                .setNeutralButton("계속 고치기", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        leave();
    }

    /** 래플 빠른 채우기. single=true 면 마감 전까지 한 번만 응모하면 끝(단발), 아니면 기간 동안 매일. */
    private void fillRaffle(boolean single) {
        final Context c = this;
        if (title.getText().toString().trim().isEmpty()) title.setText(single ? "래플 응모 (한 번)" : "기간 래플 응모");
        kind.check(100 + Mission.DAILY);
        vDaily = 9 * 60;
        vNag = 120;
        vWarn = 60;                       // 마감 1시간 전에 한 번 더
        urgentCb.setChecked(true);        // 마감이 있으니 긴급으로
        onceCb.setChecked(single);
        doneKind.check(200 + Mission.DONE_MANUAL + 1);
        period.setChecked(true);
        if (vFrom == 0) vFrom = Pickers.today();
        if (!single && stepsBox.getChildCount() == 0) {
            addStepRow("출석체크", 1, false, false);
            addStepRow("래플 응모", 1, false, false);
        }
        refreshValues();
        // 마감 날짜 → 마감 시각 순서로 묻는다 ('이 시각 전까지 응모')
        Pickers.date(c, "래플 마감 날짜", vTo > 0 ? vTo : Pickers.addDays(Pickers.today(), single ? 6 : 13), nv -> {
            vTo = nv;
            refreshValues();
            Pickers.time(c, "래플 마감 시각 (이 시각 전까지 응모)", vToMin >= Mission.DAY_END ? 18 * 60 : vToMin, tv -> {
                vToMin = tv == 0 ? Mission.DAY_END : tv;
                refreshValues();
            });
        });
    }

    private void setApp(String pkg, String label) {
        m.pkg = pkg;
        m.appLabel = label;
        appBtn.setText(label);
        appBtn.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, null, null);
    }

    private TextView hint(String s) {
        return Ui.text(this, s, 13, false, Ui.mute(this));
    }

    /** 고른 값을 보여 주고, 누르면 선택창이 뜨는 버튼. */
    private Button valueBtn() {
        Button b = Ui.button(this, "", false);
        b.setTextSize(17);
        return b;
    }

    private void refreshValues() {
        everyBtn.setText(vHours == 1 ? "매시간" : vHours + "시간마다");
        offsetBtn.setText(vOffset == 0 ? "정각 (0분)" : vOffset + "분에");
        dailyBtn.setText(Mission.hm(vDaily) + "부터");
        afterBtn.setText(vAfter + "분 뒤에 다시");
        boolean qt = quietCb != null && quietCb.isChecked();
        nagBtn.setText(qt ? "조용히 미션 — 다시 알림 없음" : vNag == 0 ? "다시 알림 끔" : vNag + "분마다 다시 알림 (최대 " + Mission.NAG_MAX + "번)");
        nagBtn.setEnabled(!qt);
        startBtn.setText(Mission.hm(vStart));
        endBtn.setText(Mission.hm(vEnd));
        fromBtn.setText(vFrom > 0 ? Mission.dayText(vFrom) : "시작일 고르기");
        fromTimeBtn.setText(Mission.hm(vFromMin) + "부터");
        fromTimeBtn.setEnabled(vFrom > 0);
        toBtn.setText(vTo > 0 ? Mission.dayText(vTo) : "마감일 고르기");
        toTimeBtn.setText(vToMin >= Mission.DAY_END ? "하루 끝까지" : Mission.hm(vToMin) + " 전까지");
        toTimeBtn.setEnabled(vTo > 0);
        periodBox.setVisibility(period.isChecked() ? View.VISIBLE : View.GONE);
        // 하루 최대 횟수 · 긴급
        maxBtn.setText(vMax == 0 ? "제한 없음" : "하루 최대 " + vMax + "번");
        todayBtn.setText("오늘 한 횟수: " + vToday + "번 (눌러서 고치기)");
        todayBtn.setVisibility(!isNew && vMax > 0 ? View.VISIBLE : View.GONE);
        boolean daily = kind != null && kind.getCheckedRadioButtonId() - 100 == Mission.DAILY;
        windowBtn.setText(vWindow == 0 ? "마감: " + (daily ? "그날 끝까지" : "다음 회차 전까지") : "마감: 회차 시각부터 " + span(vWindow) + " 안에");
        warnBtn.setText(vWarn == 0 ? "마감 임박 끔 (맨 위로 안 올라옴)" : "마감 " + span(vWarn) + " 전에 맨 위로 + 한 번 알림");
        refreshAdv();
        refreshDone();
        // 정해진 시각 목록
        Collections.sort(vTimes);
        timesList.removeAllViews();
        final Context c = this;
        for (int i = 0; i < vTimes.size(); i++) {
            final int idx = i;
            LinearLayout r = Ui.row(c);
            Button t = valueBtn();
            t.setText(Mission.hm(vTimes.get(i)));
            t.setOnClickListener(v -> Pickers.time(c, "시각 바꾸기", vTimes.get(idx), nv -> {
                vTimes.set(idx, nv);
                dedupTimes();
                refreshValues();
            }));
            r.addView(t, Ui.weight(c, 0));
            Button x = Ui.button(c, "✕", false);
            x.setContentDescription(Mission.hm(vTimes.get(i)) + " 지우기");
            x.setPadding(0, 0, 0, 0);
            x.setOnClickListener(v -> { vTimes.remove(idx); refreshValues(); });
            LinearLayout.LayoutParams xp = new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48));
            xp.leftMargin = Ui.dp(c, 6);
            r.addView(x, xp);
            timesList.addView(r, Ui.lp(c, -1, -2, 6));
        }
    }

    /** 완료 기준 한 줄: 고른 기준과 체크 항목 수로 실제 동작을 보여 준다. */
    private void refreshDone() {
        if (doneEff == null || doneKind == null || stepsBox == null) return;
        refreshStepHint();
        int n = collectSteps().isEmpty() ? 0 : collectSteps().split("\n").length;
        doneEff.setText("→ " + Mission.doneEffText(doneKind.getCheckedRadioButtonId() - 200 - 1, n));
    }

    /** 횟수를 적었지만 '하루'를 안 켠 항목: 회차마다 다시 세서 또 울린다는 걸 미리 알려 준다. */
    private void refreshStepHint() {
        if (stepHint == null || onceCb == null) return;
        String s = "";
        int t = kind.getCheckedRadioButtonId() - 100;
        if (t != Mission.DAILY && !(t != Mission.AFTER && onceCb.isChecked())) {
            for (String ln : collectSteps().split("\n")) {
                Object[] sp = Mission.splitStep(ln);
                if ((Integer) sp[1] > 1 && !(Boolean) sp[2]) {
                    s = "'" + sp[0] + "'은(는) 회차마다 " + sp[1] + "번이라, 다 해도 다음 회차에 또 울려요. 하루에 모두 " + sp[1] + "번이면 '하루'를 켜세요.";
                    break;
                }
            }
        }
        stepHint.setText(s);
        stepHint.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
    }

    /** 더 보기 설정: 펼침 상태와, 기본값에서 바꾼 것 한 줄. */
    private void refreshAdv() {
        if (advSum == null) return;
        advBox.setVisibility(advOpen ? View.VISIBLE : View.GONE);
        advArrow.setText(advOpen ? "▴" : "▾");
        List<String> on = new ArrayList<>();
        if (vStart != 7 * 60 || vEnd != 23 * 60 + 59) on.add("활동 " + Mission.hm(vStart) + "~" + Mission.hm(vEnd));
        if (link != null && !link.getText().toString().trim().isEmpty()) on.add("링크");
        if (main != null && main.isChecked()) on.add("메인 앱");
        advSum.setText(on.isEmpty() ? "활동 시간 · 링크 · 메인 앱"
                : "바꾼 것: " + String.join(" · ", on));
        advSum.setTextColor(on.isEmpty() ? Ui.mute(this) : Ui.ink(this));
    }

    /** 90 → "1시간 30분", 120 → "2시간", 45 → "45분". */
    private static String span(int min) {
        if (min < 60) return min + "분";
        return (min / 60) + "시간" + (min % 60 > 0 ? " " + (min % 60) + "분" : "");
    }

    private void dedupTimes() {
        List<Integer> u = new ArrayList<>();
        for (int t : vTimes) if (!u.contains(t)) u.add(t);
        vTimes.clear();
        vTimes.addAll(u);
    }

    /** 구역 카드 (제목이 있으면 맨 위에). root 에 붙여서 돌려준다. */
    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout box = Ui.cardBox(this, Ui.card(this));
        if (title != null) box.addView(Ui.text(this, title, 16, true, Ui.ink(this)));
        parent.addView(box, Ui.lp(this, -1, -2, 14));
        return box;
    }

    /** 카드 안의 작은 제목. */
    private TextView sub(String s, float topDp) {
        TextView t = Ui.text(this, s, 14, true, Ui.ink(this));
        t.setLayoutParams(Ui.lp(this, -1, -2, topDp));
        return t;
    }

    /** 켜고 끄는 선택 (켜면 아래에 설명·설정이 펼쳐진다). */
    private CheckBox option(LinearLayout parent, String text, boolean checked, float topDp) {
        CheckBox cb = new CheckBox(this);
        cb.setText(text);
        cb.setTextColor(Ui.ink(this));
        cb.setTextSize(15);
        cb.setMinHeight(Ui.dp(this, 48));
        cb.setChecked(checked);
        parent.addView(cb, Ui.lp(this, -1, -2, topDp));
        return cb;
    }

    private void build() {
        final Context c = this;
        ScrollView sv = new ScrollView(c);
        sv.setBackgroundColor(Ui.bg(c));
        root = Ui.col(c);
        int p = Ui.dp(c, 16);
        root.setPadding(p, Ui.dp(c, 22), p, Ui.dp(c, 40));
        sv.addView(root);
        LinearLayout frame = Ui.col(c);
        frame.setBackgroundColor(Ui.bg(c));
        frame.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        View line = new View(c);
        line.setBackgroundColor(Ui.line(c));
        frame.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(c, 1))));
        LinearLayout bar = Ui.row(c);
        bar.setBackgroundColor(Ui.card(c));
        int bp = Ui.dp(c, 12);
        bar.setPadding(bp, Ui.dp(c, 8), bp, Ui.dp(c, 8));
        Button cancel = Ui.button(c, "취소", false);
        cancel.setOnClickListener(v -> leave());
        bar.addView(cancel, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(c, 52)));
        Button saveBar = Ui.button(c, "저장", true);
        saveBar.setTextSize(17);
        saveBar.setOnClickListener(v -> save());
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(0, Ui.dp(c, 52), 1f);
        sbp.leftMargin = Ui.dp(c, 8);
        bar.addView(saveBar, sbp);
        frame.addView(bar);
        setContentView(frame);
        getWindow().setStatusBarColor(Ui.bg(c));
        getWindow().setNavigationBarColor(Ui.card(c));

        root.addView(Ui.text(c, copied ? "미션 복제" : isNew ? "미션 추가" : "미션 수정", 26, true, Ui.ink(c)));
        if (copied) root.addView(hint("설정을 그대로 가져왔어요. 이름·시각을 고친 뒤 저장하세요."), Ui.lp(c, -1, -2, 6));

        if (isNew && !copied) {
            root.addView(hint("빠르게 채우기 — 채운 뒤 아래에서 고칠 수 있어요"), Ui.lp(c, -1, -2, 10));
            Button manbo = Ui.button(c, "만보기 · 저녁 " + Store.MANBO_TIME + " 한 번", false);
            manbo.setTextSize(14);
            manbo.setOnClickListener(v -> {
                if (title.getText().toString().trim().isEmpty()) title.setText("만보기 받기");
                kind.check(100 + Mission.DAILY);
                vDaily = Mission.parseHm(Store.MANBO_TIME, 21 * 60);
                vNag = 30;
                quietCb.setChecked(true);
                refreshValues();
                Toast.makeText(c, "돈이돼지처럼 중간 미션이 있으면 아래 체크리스트에 적어 두세요", Toast.LENGTH_LONG).show();
            });
            root.addView(manbo, Ui.lp(c, -1, -2, 6));
            LinearLayout rr = Ui.row(c);
            Button raffle = Ui.button(c, "기간 래플 · 매일", false);
            raffle.setTextSize(14);
            raffle.setOnClickListener(v -> fillRaffle(false));
            rr.addView(raffle, Ui.weight(c, 0));
            Button single = Ui.button(c, "단발 래플 · 한 번", false);
            single.setTextSize(14);
            single.setOnClickListener(v -> fillRaffle(true));
            rr.addView(single, Ui.weight(c, 8));
            root.addView(rr, Ui.lp(c, -1, -2, 6));
        }

        // ---- 기본: 앱 · 이름 ----
        LinearLayout basic = card(root, null);
        basic.addView(sub("열 앱", 0));
        appBtn = Ui.button(c, m.pkg.isEmpty() ? "앱 고르기…" : m.appLabel, false);
        appBtn.setOnClickListener(v -> Ui.pickApp(c, this::setApp));
        basic.addView(appBtn, Ui.lp(c, -1, -2, 6));
        basic.addView(sub("미션 이름", 14));
        title = Ui.input(c, m.title, "예: 정각 미션, 냉장고 열기, 습관기록");
        basic.addView(title, Ui.lp(c, -1, -2, 6));
        if (isNew) {
            // 새 미션: 이름이 '출석'·'만보기'면 '조용히'를 저절로 켠다 (직접 누른 뒤에는 그대로)
            title.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
                public void onTextChanged(CharSequence s, int a, int b, int n) { }
                public void afterTextChanged(android.text.Editable e) {
                    if (quietTouched || quietCb == null) return;
                    Mission t = new Mission();
                    t.title = e.toString();
                    t.steps = collectSteps();
                    quietCb.setChecked(Mission.looksQuiet(t));
                }
            });
        }

        // 지금 값으로 선택 상태 채우기
        vHours = m.every % 60 == 0 ? Math.max(1, m.every / 60) : 1;
        vOffset = ((m.offset % 60) + 60) % 60;
        List<Integer> tl = m.timeList();
        vDaily = tl.isEmpty() ? 9 * 60 : tl.get(0);
        if (m.type == Mission.TIMES) vTimes.addAll(tl);
        vAfter = m.after;
        vNag = m.nag;
        vStart = m.start;
        vEnd = m.end;
        vFrom = m.fromDay;
        vTo = m.toDay;
        vFromMin = m.fromMin;
        vToMin = m.toMin;
        vWindow = m.windowMin;
        vWarn = m.warnMin;
        vMax = m.maxPerDay;
        vToday = m.doneToday(System.currentTimeMillis());

        // ---- 언제 알릴까요 ----
        LinearLayout when = card(root, "언제 알릴까요");
        kind = new RadioGroup(c);
        // 보이는 순서: 매시 정각 · 정해진 시각 · 하루 한 번 · 쿨타임
        int[] order = {Mission.EVERY, Mission.TIMES, Mission.DAILY, Mission.AFTER};
        String[] names = {
                "매시 정각 — 시계 기준 매시간",
                "정해진 시각 — 고른 시각마다",
                "하루 한 번 — 오늘 안에만 하면 됨",
                "쿨타임 — 끝낸 뒤 N분 지나면 다시"};
        for (int i = 0; i < order.length; i++) {
            RadioButton r = new RadioButton(c);
            r.setId(100 + order[i]);
            r.setText(names[i]);
            r.setTextColor(Ui.ink(c));
            r.setTextSize(15);
            r.setMinHeight(Ui.dp(c, 48));
            kind.addView(r);
        }
        kind.check(100 + m.type);
        when.addView(kind, Ui.lp(c, -1, -2, 4));

        everyBox = Ui.col(c);
        everyBox.addView(hint("언제 끝냈든 시계가 그 분이 되면 울려요. 예: 10:00, 11:00, 12:00…"));
        LinearLayout er = Ui.row(c);
        everyBtn = valueBtn();
        everyBtn.setOnClickListener(v -> Pickers.number(c, "몇 시간마다", 1, 24, vHours, "시간", null,
                new int[]{1, 2, 3, 4, 6}, nv -> { vHours = nv; refreshValues(); }));
        er.addView(everyBtn, Ui.weight(c, 0));
        offsetBtn = valueBtn();
        offsetBtn.setOnClickListener(v -> Pickers.number(c, "몇 분에 울릴까요", 0, 59, vOffset, "분", "정각",
                new int[]{0, 10, 30, 50}, nv -> { vOffset = nv; refreshValues(); }));
        LinearLayout.LayoutParams op = Ui.weight(c, 0);
        op.leftMargin = Ui.dp(c, 8);
        er.addView(offsetBtn, op);
        everyBox.addView(er, Ui.lp(c, -1, -2, 8));
        when.addView(everyBox, Ui.lp(c, -1, -2, 6));

        timesBox = Ui.col(c);
        timesBox.addView(hint("고른 시각마다 새 회차가 시작돼요. 예: 08:00, 12:00, 18:00"));
        timesList = Ui.col(c);
        timesBox.addView(timesList);
        Button addTime = Ui.button(c, "+ 시각 추가", false);
        addTime.setOnClickListener(v -> Pickers.time(c, "시각 추가",
                vTimes.isEmpty() ? 8 * 60 : Math.min(23 * 60, vTimes.get(vTimes.size() - 1) + 60), nv -> {
                    vTimes.add(nv);
                    dedupTimes();
                    refreshValues();
                }));
        timesBox.addView(addTime, Ui.lp(c, -1, -2, 6));
        when.addView(timesBox, Ui.lp(c, -1, -2, 6));

        dailyBox = Ui.col(c);
        dailyBox.addView(hint("이 시각부터 할 일로 뜨고, 그날 끝내면 끝. 0시에 새로 시작해요."));
        dailyBtn = valueBtn();
        dailyBtn.setOnClickListener(v -> Pickers.time(c, "몇 시부터 알릴까요", vDaily, nv -> { vDaily = nv; refreshValues(); }));
        dailyBox.addView(dailyBtn, Ui.lp(c, -1, -2, 8));
        when.addView(dailyBox, Ui.lp(c, -1, -2, 6));

        afterBox = Ui.col(c);
        afterBox.addView(hint("끝낸 시각부터 세요. 10:17에 끝내면 60분 뒤 11:17에 다시."));
        afterBtn = valueBtn();
        afterBtn.setOnClickListener(v -> Pickers.number(c, "끝낸 뒤 몇 분 뒤에", 1, 1440, vAfter, "분", null,
                new int[]{30, 60, 90, 120, 180}, nv -> { vAfter = nv; refreshValues(); }));
        afterBox.addView(afterBtn, Ui.lp(c, -1, -2, 8));
        when.addView(afterBox, Ui.lp(c, -1, -2, 6));

        // 하루 최대 횟수 (하루 한 번·한 번만 방식에는 필요 없음)
        maxBox = Ui.col(c);
        maxBox.addView(sub("하루 최대 횟수", 18));
        maxBtn = valueBtn();
        maxBtn.setOnClickListener(v -> Pickers.number(c, "하루 최대 몇 번", 0, 99, vMax, "번", "제한 없음",
                new int[]{0, 1, 2, 3, 5, 10}, nv -> { vMax = nv; refreshValues(); }));
        maxBox.addView(maxBtn, Ui.lp(c, -1, -2, 6));
        todayBtn = valueBtn();
        todayBtn.setTextSize(14);
        todayBtn.setOnClickListener(v -> Pickers.number(c, "오늘 몇 번 했나요 (앱 밖에서 한 것까지)", 0, Math.max(99, vToday), vToday, "번", null,
                null, nv -> { vToday = nv; todayEdited = true; refreshValues(); }));
        maxBox.addView(todayBtn, Ui.lp(c, -1, -2, 6));
        maxBox.addView(hint("그 횟수만큼 끝내면 그날은 더 안 울리고, 내일 처음부터 다시 시작해요."), Ui.lp(c, -1, -2, 4));
        when.addView(maxBox);

        when.addView(sub("안 했으면 다시 알림", 18));
        nagBtn = valueBtn();
        nagBtn.setOnClickListener(v -> Pickers.number(c, "몇 분마다 다시 알릴까요 (최대 " + Mission.NAG_MAX + "번)", 0, 720, vNag, "분", "끔",
                new int[]{0, 20, 30, 60, 180}, nv -> { vNag = nv; refreshValues(); }));
        when.addView(nagBtn, Ui.lp(c, -1, -2, 6));
        when.addView(hint("안 했으면 이 간격으로 최대 " + Mission.NAG_MAX + "번까지 다시 울리고, 그다음엔 목록에만 남아요. '나중에'로 미루면 그때부터 다시 세요."), Ui.lp(c, -1, -2, 4));
        quietCb = option(when, "조용히 — 소리 없이 목록에만 (출석·만보기)", m.quiet, 8);
        quietCb.setOnClickListener(v -> quietTouched = true);
        quietCb.setOnCheckedChangeListener((v, on) -> refreshValues());
        when.addView(hint("아무 때나 하면 되는 출석·만보기용. 시각이 돼도 울리지 않고 할 일 목록에만 떠요. 마감 임박 알림은 울려요."), Ui.lp(c, -1, -2, 0));

        // ---- 마감 · 기간: 켜면 설명과 설정이 펼쳐진다 ----
        LinearLayout dl = card(root, "마감 · 기간");
        urgentCb = option(dl, "⏰ 시간 미션 — 마감이 지나면 못 하는 것", m.urgent, 4);
        urgentCb.setOnCheckedChangeListener((v, on) -> {
            if (on && vWarn == 0) vWarn = 30; // 마감 전에 맨 위로 올라와 한 번 알려야 놓치지 않는다
            refreshValues();
            showKind();
        });
        urgentBox = Ui.col(c);
        urgentBox.setPadding(Ui.dp(c, 8), 0, 0, Ui.dp(c, 6));
        urgentBox.addView(hint("평소엔 목록 순서대로 보통 알림으로 울려요. 마감 N분 전이 되면 맨 위로 올라오고 한 번 더 알려요. 마감이 지나면 놓친 것으로 치고 사라져요."));
        windowBtn = valueBtn();
        windowBtn.setTextSize(15);
        windowBtn.setOnClickListener(v -> Pickers.number(c, "마감: 회차 시각부터 몇 분 안에", 0, 1440, vWindow, "분",
                kind.getCheckedRadioButtonId() - 100 == Mission.DAILY ? "그날 끝까지" : "다음 회차 전까지",
                new int[]{0, 60, 120, 180, 360}, nv -> { vWindow = nv; refreshValues(); }));
        urgentBox.addView(windowBtn, Ui.lp(c, -1, -2, 8));
        warnBtn = valueBtn();
        warnBtn.setTextSize(15);
        warnBtn.setOnClickListener(v -> Pickers.number(c, "마감 몇 분 전에 맨 위로 올리고 알릴까요", 0, 720, vWarn, "분", "끔",
                new int[]{0, 10, 30, 60, 120}, nv -> { vWarn = nv; refreshValues(); }));
        urgentBox.addView(warnBtn, Ui.lp(c, -1, -2, 6));
        dl.addView(urgentBox);

        onceCb = option(dl, "한 번만 하면 끝 — 단발 래플 응모 등", m.once, 2);
        onceCb.setOnCheckedChangeListener((v, on) -> showKind());
        onceHint = hint("한 번 끝내면 다시 안 떠요. 끝낼 때까지는 날이 바뀌어도 할 일에 남고 회차 시각마다 다시 알려요.");
        onceHint.setPadding(Ui.dp(c, 8), 0, 0, Ui.dp(c, 6));
        dl.addView(onceHint);
        restartBtn = Ui.button(c, "✓ 끝낸 미션이에요 — 다시 시작하기", false);
        restartBtn.setOnClickListener(v -> {
            restart = true;
            restartBtn.setVisibility(View.GONE);
            Toast.makeText(c, "저장하면 다시 할 일로 떠요", Toast.LENGTH_SHORT).show();
        });
        restartBtn.setVisibility(!isNew && m.finished && m.isOnce() ? View.VISIBLE : View.GONE);
        dl.addView(restartBtn, Ui.lp(c, -1, -2, 4));

        period = option(dl, "정해진 기간에만 — 기간 래플·이벤트", m.fromDay > 0 || m.toDay > 0, 2);
        period.setOnCheckedChangeListener((v, on) -> {
            if (on && vFrom == 0) vFrom = Pickers.today();
            refreshValues();
        });
        periodBox = Ui.col(c);
        periodBox.setPadding(Ui.dp(c, 8), 0, 0, 0);
        fromBtn = valueBtn();
        fromBtn.setTextSize(15);
        fromBtn.setOnClickListener(v -> Pickers.date(c, "시작일", vFrom, nv -> { vFrom = nv; refreshValues(); }));
        fromTimeBtn = valueBtn();
        fromTimeBtn.setTextSize(15);
        fromTimeBtn.setOnClickListener(v -> Pickers.time(c, "시작 시각", vFromMin, nv -> { vFromMin = nv; refreshValues(); }));
        LinearLayout fr = Ui.row(c);
        fr.addView(Ui.text(c, "시작", 14, true, Ui.ink(c)), new LinearLayout.LayoutParams(Ui.dp(c, 40), LinearLayout.LayoutParams.WRAP_CONTENT));
        fr.addView(fromBtn, Ui.weight(c, 0));
        fr.addView(fromTimeBtn, Ui.weight(c, 6));
        periodBox.addView(fr, Ui.lp(c, -1, -2, 4));
        toBtn = valueBtn();
        toBtn.setTextSize(15);
        toBtn.setOnClickListener(v -> Pickers.date(c, "마감일", vTo > 0 ? vTo : Pickers.addDays(Pickers.today(), 13),
                nv -> { vTo = nv; refreshValues(); }));
        toTimeBtn = valueBtn();
        toTimeBtn.setTextSize(15);
        toTimeBtn.setOnClickListener(v -> Pickers.time(c, "마감 시각 (이 시각 전까지)", vToMin >= Mission.DAY_END ? 18 * 60 : vToMin,
                nv -> { vToMin = nv == 0 ? Mission.DAY_END : nv; refreshValues(); }));
        LinearLayout tr = Ui.row(c);
        tr.addView(Ui.text(c, "마감", 14, true, Ui.ink(c)), new LinearLayout.LayoutParams(Ui.dp(c, 40), LinearLayout.LayoutParams.WRAP_CONTENT));
        tr.addView(toBtn, Ui.weight(c, 0));
        tr.addView(toTimeBtn, Ui.weight(c, 6));
        periodBox.addView(tr, Ui.lp(c, -1, -2, 6));
        periodBox.addView(hint("마감 시각이 되면 저절로 멈춰요. 시각을 안 고르면 마감일 하루 끝까지 (00:00을 고르면 그 상태로)."),
                Ui.lp(c, -1, -2, 6));
        dl.addView(periodBox);

        // ---- 체크리스트 ----
        LinearLayout ck = card(root, "체크리스트 (선택)");
        ck.addView(hint("첫 화면에서 하나씩 체크해요. 숫자 = 한 회차에 몇 번 (예: 복권 3), '하루' = 하루에 그만큼만 하면 끝 (출석 등). ≡로 순서 바꾸기"),
                Ui.lp(c, -1, -2, 4));
        stepsBox = Ui.col(c);
        ck.addView(stepsBox, Ui.lp(c, -1, -2, 2));
        stepHint = Ui.text(c, "", 13, true, Ui.urgentInk(c));
        ck.addView(stepHint, Ui.lp(c, -1, -2, 8));
        for (String ln : m.stepList()) {
            Object[] sp = Mission.splitStep(ln);
            addStepRow((String) sp[0], (Integer) sp[1], (Boolean) sp[2], false);
        }
        Button addStep = Ui.button(c, "+ 항목 추가", false);
        addStep.setOnClickListener(v -> addStepRow("", 1, false, true));
        ck.addView(addStep, Ui.lp(c, -1, -2, 8));

        // ---- 언제 '했다'로 칠까요 (체크리스트 바로 아래: 항목 수에 따라 동작이 달라 보이게) ----
        LinearLayout dk = card(root, "언제 '했다'로 칠까요");
        doneKind = new RadioGroup(c);
        String[] dn = {
                "자동 — 체크 항목 없으면 앱 열면, 있으면 직접 체크",
                "알림(팝업) 누르면 바로 완료",
                "앱을 열면 완료 — 체크 항목도 한꺼번에",
                "앱을 열고 돌아오면 '다 했어요?' 물어보기",
                "직접 체크하거나 '다 했어요'를 눌러야 완료"};
        int[] dv = {Mission.DONE_AUTO, Mission.DONE_TAP, Mission.DONE_OPEN, Mission.DONE_ASK, Mission.DONE_MANUAL};
        for (int i = 0; i < dv.length; i++) {
            RadioButton r = new RadioButton(c);
            r.setId(200 + dv[i] + 1);
            r.setText(dn[i]);
            r.setTextColor(Ui.ink(c));
            r.setTextSize(15);
            r.setMinHeight(Ui.dp(c, 48));
            doneKind.addView(r);
        }
        doneKind.check(200 + m.doneMode + 1);
        doneKind.setOnCheckedChangeListener((g, id) -> refreshValues());
        dk.addView(doneKind, Ui.lp(c, -1, -2, 4));
        doneEff = Ui.text(c, "", 14, true, Ui.ink(c));
        dk.addView(doneEff, Ui.lp(c, -1, -2, 6));
        dk.addView(hint("잘못 완료하면 할 일 탭의 '되돌리기'(10분 안)나 카드의 '✓ 한 것' 줄로 풀어요."), Ui.lp(c, -1, -2, 4));

        // ---- 더 보기 설정 (자주 안 바꾸는 것): 접어 두고, 바꾼 게 있으면 한 줄로 보여 준다 ----
        LinearLayout advRow = Ui.row(c);
        advRow.setBackground(Ui.press(c, Ui.round(c, Ui.card(c), Ui.line(c), 16)));
        advRow.setPadding(Ui.dp(c, 16), Ui.dp(c, 12), Ui.dp(c, 16), Ui.dp(c, 12));
        advRow.setMinimumHeight(Ui.dp(c, 56));
        LinearLayout at = Ui.col(c);
        at.addView(Ui.text(c, "더 보기 설정", 16, true, Ui.ink(c)));
        advSum = Ui.text(c, "", 13, false, Ui.mute(c));
        at.addView(advSum, Ui.lp(c, -1, -2, 2));
        advRow.addView(at, Ui.weight(c, 0));
        advArrow = Ui.text(c, "▾", 18, true, Ui.mute(c));
        advRow.addView(advArrow);
        root.addView(advRow, Ui.lp(c, -1, -2, 14));
        advBox = Ui.col(c);
        root.addView(advBox);
        advRow.setOnClickListener(v -> {
            advOpen = !advOpen;
            refreshValues();
        });

        LinearLayout ac = card(advBox, "활동 시간");
        ac.addView(hint("정각·쿨타임 알림과 '다시 알림'은 이 시간 안에서만 울려요."), Ui.lp(c, -1, -2, 4));
        LinearLayout se = Ui.row(c);
        startBtn = valueBtn();
        startBtn.setOnClickListener(v -> Pickers.time(c, "활동 시작", vStart, nv -> { vStart = nv; refreshValues(); }));
        endBtn = valueBtn();
        endBtn.setOnClickListener(v -> Pickers.time(c, "활동 끝", vEnd, nv -> { vEnd = nv; refreshValues(); }));
        se.addView(startBtn, Ui.weight(c, 0));
        se.addView(Ui.text(c, "  ~  ", 16, false, Ui.ink(c)));
        se.addView(endBtn, Ui.weight(c, 0));
        ac.addView(se, Ui.lp(c, -1, -2, 8));

        LinearLayout ot = card(advBox, "그 밖에");
        ot.addView(sub("바로 갈 링크", 8));
        link = Ui.input(c, m.link, "비우면 앱 첫 화면");
        link.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
            public void onTextChanged(CharSequence s, int a, int b, int n) { }
            public void afterTextChanged(android.text.Editable e) { refreshAdv(); }
        });
        ot.addView(link, Ui.lp(c, -1, -2, 6));
        ot.addView(hint("앱의 이벤트 화면에서 '공유'로 복사한 링크를 붙이면 그 화면으로 바로 열려요."), Ui.lp(c, -1, -2, 4));
        main = option(ot, "메인 앱 — 할 일이 없을 때 돌아갈 앱 (하나만)", m.main, 10);
        main.setOnCheckedChangeListener((v, on) -> refreshValues());

        if (!isNew) {
            Button dup = Ui.button(c, "복제해서 새 미션 만들기", false);
            dup.setOnClickListener(v -> {
                if (changed() && !save()) return; // 고친 게 있으면 먼저 저장하고 복제
                startActivity(new Intent(c, EditActivity.class).putExtra(EXTRA_COPY, m.id));
                finish();
            });
            root.addView(dup, Ui.lp(c, -1, -2, 28));
            Button del = Ui.button(c, "이 미션 삭제", false);
            del.setTextColor(Ui.urgentInk(c));
            del.setOnClickListener(v -> new AlertDialog.Builder(c).setMessage("이 미션을 지울까요?")
                    .setPositiveButton("삭제", (d, w) -> {
                        List<Mission> l = Store.load(c);
                        Mission x = Store.find(l, m.id);
                        if (x != null) l.remove(x);
                        Store.save(c, l);
                        Scheduler.refresh(c, false);
                        finish();
                    }).setNegativeButton("취소", null).show());
            root.addView(del, Ui.lp(c, -1, -2, 8));
        }

        kind.setOnCheckedChangeListener((g, id) -> showKind());
        showKind();
        refreshValues();
    }

    /** 체크 항목 한 줄: ≡ 손잡이 + 이름 + 횟수 + 삭제. */
    private void addStepRow(String label, int target, boolean daily, boolean focus) {
        final Context c = this;
        final LinearLayout r = Ui.row(c);
        View h = DragSort.handle(c);
        r.addView(h);
        EditText name = Ui.input(c, label, "항목 이름");
        r.addView(name, Ui.weight(c, 0));
        EditText cnt = Ui.input(c, String.valueOf(target), "1");
        cnt.setInputType(InputType.TYPE_CLASS_NUMBER);
        cnt.setGravity(android.view.Gravity.CENTER);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Ui.dp(c, 56), LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.leftMargin = Ui.dp(c, 6);
        r.addView(cnt, cp);
        final Button day = Ui.button(c, "하루", daily);
        day.setTag(daily);
        day.setPadding(0, 0, 0, 0);
        day.setTextSize(13);
        day.setContentDescription(daily ? "하루에 그만큼만, 켜짐" : "하루에 그만큼만, 꺼짐");
        day.setOnClickListener(v -> {
            boolean on = !(Boolean) day.getTag();
            day.setTag(on);
            day.setTextColor(on ? Ui.bg(c) : Ui.ink(c));
            day.setBackground(Ui.round(c, on ? Ui.ink(c) : Ui.card(c), on ? 0 : Ui.line(c), 12));
            day.setContentDescription(on ? "하루에 그만큼만, 켜짐" : "하루에 그만큼만, 꺼짐");
            refreshDone();
        });
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48));
        yp.leftMargin = Ui.dp(c, 6);
        r.addView(day, yp);
        Button del = Ui.button(c, "✕", false);
        del.setContentDescription("항목 지우기");
        del.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48));
        dp.leftMargin = Ui.dp(c, 6);
        r.addView(del, dp);
        del.setOnClickListener(v -> { stepsBox.removeView(r); refreshDone(); });
        android.text.TextWatcher tw = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
            public void onTextChanged(CharSequence s, int a, int b, int n) { }
            public void afterTextChanged(android.text.Editable e) { refreshDone(); }
        };
        name.addTextChangedListener(tw);
        cnt.addTextChangedListener(tw);
        r.setTag(new Object[]{name, cnt, day});
        r.setBackgroundColor(Ui.bg(c));
        stepsBox.addView(r, Ui.lp(c, -1, -2, 6));
        DragSort.attach(stepsBox, r, h, null);
        refreshDone();
        if (focus) name.requestFocus();
    }

    private String collectSteps() {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < stepsBox.getChildCount(); i++) {
            Object tag = stepsBox.getChildAt(i).getTag();
            if (!(tag instanceof Object[])) continue;
            Object[] f = (Object[]) tag;
            String name = ((EditText) f[0]).getText().toString().replace("\n", " ").replace(Mission.DAILY_MARK, "").trim();
            if (name.isEmpty()) continue;
            int t = toInt((EditText) f[1], 1, 1, 99);
            boolean daily = (Boolean) ((Button) f[2]).getTag();
            b.append(b.length() == 0 ? "" : "\n").append(Mission.joinStep(name, t, daily));
        }
        return b.toString();
    }

    private void showKind() {
        int t = kind.getCheckedRadioButtonId() - 100;
        everyBox.setVisibility(t == Mission.EVERY ? View.VISIBLE : View.GONE);
        timesBox.setVisibility(t == Mission.TIMES ? View.VISIBLE : View.GONE);
        dailyBox.setVisibility(t == Mission.DAILY ? View.VISIBLE : View.GONE);
        afterBox.setVisibility(t == Mission.AFTER ? View.VISIBLE : View.GONE);
        boolean single = t != Mission.AFTER && onceCb.isChecked();
        maxBox.setVisibility(t == Mission.DAILY || single ? View.GONE : View.VISIBLE);
        urgentCb.setVisibility(t == Mission.AFTER ? View.GONE : View.VISIBLE);
        urgentBox.setVisibility(t != Mission.AFTER && urgentCb.isChecked() ? View.VISIBLE : View.GONE);
        windowBtn.setVisibility(single ? View.GONE : View.VISIBLE); // 한 번만은 기간 마감이 마감
        onceCb.setVisibility(t == Mission.AFTER ? View.GONE : View.VISIBLE);
        onceHint.setVisibility(t != Mission.AFTER && onceCb.isChecked() ? View.VISIBLE : View.GONE);
        refreshValues(); // '그날 끝까지 / 다음 회차 전까지' 문구가 방식에 따라 달라짐
    }

    private static int toInt(EditText e, int def, int min, int max) {
        try {
            int v = Integer.parseInt(e.getText().toString().trim());
            return Math.max(min, Math.min(max, v));
        } catch (Exception x) {
            return def;
        }
    }

    /** 저장하고 닫는다. 빠진 게 있어서 못 하면 false. */
    private boolean save() {
        if (m.pkg.isEmpty()) {
            Toast.makeText(this, "열 앱을 먼저 골라 주세요", Toast.LENGTH_SHORT).show();
            return false;
        }
        m.title = title.getText().toString().trim();
        m.type = Math.max(0, kind.getCheckedRadioButtonId() - 100);
        m.every = vHours * 60;
        m.offset = vOffset;
        if (m.type == Mission.DAILY) m.times = Mission.hm(vDaily);
        else if (m.type == Mission.TIMES) {
            StringBuilder tb = new StringBuilder();
            for (int t : vTimes) tb.append(tb.length() == 0 ? "" : ", ").append(Mission.hm(t));
            m.times = tb.toString();
        }
        m.after = Math.max(1, vAfter);
        m.start = vStart;
        m.end = vEnd;
        m.link = link.getText().toString().trim();
        String newSteps = collectSteps();
        if (!newSteps.equals(m.steps)) { m.stepsDone = ""; m.stepsKey = 0; m.dailyDone = ""; m.dailyKey = 0; }
        m.nag = vNag;
        m.steps = newSteps;
        m.main = main.isChecked();
        m.doneMode = doneKind.getCheckedRadioButtonId() - 200 - 1;
        if (m.doneMode < Mission.DONE_AUTO || m.doneMode > Mission.DONE_ASK) m.doneMode = Mission.DONE_AUTO;
        m.urgent = urgentCb.isChecked() && m.type != Mission.AFTER;
        m.quiet = quietCb.isChecked();
        m.once = onceCb.isChecked() && m.type != Mission.AFTER;
        m.windowMin = vWindow;
        m.warnMin = vWarn;
        m.maxPerDay = m.type == Mission.DAILY ? 0 : vMax;
        if (period.isChecked()) {
            m.fromDay = vFrom;
            m.fromMin = vFrom > 0 ? vFromMin : 0;
            m.toDay = vTo;
            m.toMin = vTo > 0 ? vToMin : Mission.DAY_END;
            if (m.fromDay > 0 && m.toDay > 0 && m.periodEnd() <= m.periodStart()) {
                Toast.makeText(this, "마감이 시작보다 빨라요", Toast.LENGTH_SHORT).show();
                return false;
            }
        } else {
            m.fromDay = 0;
            m.fromMin = 0;
            m.toDay = 0;
            m.toMin = Mission.DAY_END;
        }
        if (m.type == Mission.TIMES && m.timeList().isEmpty()) {
            Toast.makeText(this, "'+ 시각 추가'로 시각을 하나 이상 골라 주세요", Toast.LENGTH_SHORT).show();
            return false;
        }

        List<Mission> list = Store.load(this);
        Mission old = Store.find(list, m.id);
        if (old != null) {
            // 편집하는 사이 알림·팝업에서 바뀐 기록은 최신 것으로 (열 때 상태로 덮어쓰지 않게)
            m.lastDone = old.lastDone;
            m.lastOpen = old.lastOpen;
            m.laterAt = old.laterAt;
            m.enabled = old.enabled;
            if (m.steps.equals(old.steps)) {
                m.stepsDone = old.stepsDone;
                m.stepsKey = old.stepsKey;
                m.dailyDone = old.dailyDone;
                m.dailyKey = old.dailyKey;
            }
            m.doneCount = old.doneCount; // 편집하는 사이 완료한 횟수도 그대로
            m.doneDay = old.doneDay;
            if (todayEdited) m.setDoneToday(vToday, System.currentTimeMillis());
            m.finished = old.finished && m.once && !restart;
            if (restart) {
                // 다시 시작: 체크 기록을 지우고, 새로 만든 것처럼 오늘 회차부터
                long nowMs = System.currentTimeMillis();
                m.stepsDone = "";
                m.stepsKey = 0;
                m.dailyDone = "";
                m.dailyKey = 0;
                m.lastDone = m.type == Mission.DAILY ? Mission.dayStart(Mission.day(nowMs)) : nowMs;
            }
            list.set(list.indexOf(old), m);
        } else {
            // 새로 만든 미션: 하루 한 번짜리는 오늘 것부터 바로 뜨게, 나머지는 지금부터 셈
            long nowMs = System.currentTimeMillis();
            m.lastDone = m.type == Mission.DAILY ? Mission.dayStart(Mission.day(nowMs)) : nowMs;
            list.add(m);
        }
        if (m.main) for (Mission x : list) if (x != m) x.main = false;
        Store.save(this, list);
        Scheduler.refresh(this, false);
        Toast.makeText(this, "저장했어요", Toast.LENGTH_SHORT).show();
        finish();
        return true;
    }
}
