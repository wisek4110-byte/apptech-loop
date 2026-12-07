package com.apptech.loop;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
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
    private Mission m;
    private boolean isNew;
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
    private Button windowBtn, warnBtn, maxBtn, todayBtn, fromTimeBtn, toTimeBtn;
    private CheckBox urgentCb, onceCb;
    private Button restartBtn;
    private TextView onceHint;
    private boolean restart;   // 끝낸 '한 번만' 미션을 다시 시작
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
            m = new Mission();
            m.id = UUID.randomUUID().toString();
        }
        build();
        if (isNew) Ui.pickApp(this, this::setApp);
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

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 14, true, Ui.ink(this));
        t.setLayoutParams(Ui.lp(this, -1, -2, 18));
        return t;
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
        nagBtn.setText(vNag == 0 ? "다시 알림 끔" : vNag + "분마다 다시 알림");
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
        warnBtn.setText(vWarn == 0 ? "마감 임박 알림 끔" : "마감 " + span(vWarn) + " 전에 한 번 더 알림");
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
            x.setPadding(0, 0, 0, 0);
            x.setOnClickListener(v -> { vTimes.remove(idx); refreshValues(); });
            LinearLayout.LayoutParams xp = new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48));
            xp.leftMargin = Ui.dp(c, 6);
            r.addView(x, xp);
            timesList.addView(r, Ui.lp(c, -1, -2, 6));
        }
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

    private void build() {
        final Context c = this;
        ScrollView sv = new ScrollView(c);
        sv.setBackgroundColor(Ui.bg(c));
        root = Ui.col(c);
        int p = Ui.dp(c, 18);
        root.setPadding(p, Ui.dp(c, 24), p, Ui.dp(c, 40));
        sv.addView(root);
        LinearLayout frame = Ui.col(c);
        frame.setBackgroundColor(Ui.bg(c));
        frame.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bar = Ui.row(c);
        bar.setBackgroundColor(Ui.card(c));
        int bp = Ui.dp(c, 12);
        bar.setPadding(bp, Ui.dp(c, 8), bp, Ui.dp(c, 8));
        Button cancel = Ui.button(c, "취소", false);
        cancel.setOnClickListener(v -> finish());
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

        root.addView(Ui.text(c, isNew ? "미션 추가" : "미션 수정", 26, true, Ui.ink(c)));

        if (isNew) {
            root.addView(hint("빠르게 채우기 (채운 뒤 아래에서 고칠 수 있어요)"), Ui.lp(c, -1, -2, 12));
            Button manbo = Ui.button(c, "만보기 — 저녁 " + Store.MANBO_TIME + " 한 번, 안 받으면 30분마다", false);
            manbo.setOnClickListener(v -> {
                if (title.getText().toString().trim().isEmpty()) title.setText("만보기 받기");
                kind.check(100 + Mission.DAILY);
                vDaily = Mission.parseHm(Store.MANBO_TIME, 21 * 60);
                vNag = 30;
                refreshValues();
                Toast.makeText(c, "돈이돼지처럼 중간 미션이 있으면 아래 체크리스트에 적어 두세요", Toast.LENGTH_LONG).show();
            });
            root.addView(manbo, Ui.lp(c, -1, -2, 6));
            Button raffle = Ui.button(c, "기간 래플 — 마감 전까지 매일 출석·응모", false);
            raffle.setOnClickListener(v -> fillRaffle(false));
            root.addView(raffle, Ui.lp(c, -1, -2, 6));
            Button single = Ui.button(c, "단발 래플 — 마감 전까지 한 번만 응모", false);
            single.setOnClickListener(v -> fillRaffle(true));
            root.addView(single, Ui.lp(c, -1, -2, 6));
        }

        root.addView(label("열 앱"));
        appBtn = Ui.button(c, m.pkg.isEmpty() ? "앱 고르기…" : m.appLabel, false);
        appBtn.setOnClickListener(v -> Ui.pickApp(c, this::setApp));
        root.addView(appBtn, Ui.lp(c, -1, -2, 6));

        root.addView(label("미션 이름"));
        title = Ui.input(c, m.title, "예: 정각 미션, 냉장고 열기, 습관기록");
        root.addView(title, Ui.lp(c, -1, -2, 6));

        main = new CheckBox(c);
        main.setText("메인 앱 (할 일이 없을 때 돌아갈 앱, 하나만)");
        main.setTextColor(Ui.ink(c));
        main.setChecked(m.main);
        root.addView(main, Ui.lp(c, -1, -2, 12));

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

        root.addView(label("언제 알릴까요"));
        kind = new RadioGroup(c);
        // 보이는 순서: 매시 정각 · 정해진 시각 · 하루 한 번 · 쿨타임
        int[] order = {Mission.EVERY, Mission.TIMES, Mission.DAILY, Mission.AFTER};
        String[] names = {
                "매시 정각 — 시계 기준으로 매시간",
                "정해진 시각 — 고른 시각마다",
                "하루 한 번 — 오늘 안에만 하면 됨",
                "쿨타임 — 끝낸 뒤 N분 지나면 다시"};
        for (int i = 0; i < order.length; i++) {
            RadioButton r = new RadioButton(c);
            r.setId(100 + order[i]);
            r.setText(names[i]);
            r.setTextColor(Ui.ink(c));
            r.setTextSize(15);
            r.setMinHeight(Ui.dp(c, 44));
            kind.addView(r);
        }
        kind.check(100 + m.type);
        root.addView(kind);

        everyBox = Ui.col(c);
        everyBox.addView(hint("언제 끝냈든 상관없이 시계가 그 분이 되면 울려요. 예: 하나머니 정각 미션 → 10:00, 11:00, 12:00…"));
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
        root.addView(everyBox);

        timesBox = Ui.col(c);
        timesBox.addView(hint("고른 시각마다 새 회차가 시작돼요. 예: 카카오페이 습관 08:00, 12:00, 18:00"));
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
        root.addView(timesBox);

        dailyBox = Ui.col(c);
        dailyBox.addView(hint("이 시각부터 할 일로 뜨고, 그날 끝내면 끝이에요. 0시에 새로 시작해요. 예: 만보기 21:00, 영끌 복권·광고 09:00"));
        dailyBtn = valueBtn();
        dailyBtn.setOnClickListener(v -> Pickers.time(c, "몇 시부터 알릴까요", vDaily, nv -> { vDaily = nv; refreshValues(); }));
        dailyBox.addView(dailyBtn, Ui.lp(c, -1, -2, 8));
        root.addView(dailyBox);

        afterBox = Ui.col(c);
        afterBox.addView(hint("내가 끝낸 시각부터 셉니다. 10:17에 끝내면 60분 뒤 11:17에 다시 울려요. 예: 영끌 냉장고 선물, 하나머니 보석모으기"));
        afterBtn = valueBtn();
        afterBtn.setOnClickListener(v -> Pickers.number(c, "끝낸 뒤 몇 분 뒤에", 1, 1440, vAfter, "분", null,
                new int[]{30, 60, 90, 120, 180}, nv -> { vAfter = nv; refreshValues(); }));
        afterBox.addView(afterBtn, Ui.lp(c, -1, -2, 8));
        root.addView(afterBox);

        // ---- 하루 최대 횟수 (하루 한 번 방식에는 필요 없음) ----
        maxBox = Ui.col(c);
        maxBox.addView(label("하루 최대 횟수"));
        maxBox.addView(hint("하루에 할 수 있는 횟수가 정해진 미션이면 정해 두세요. 그 횟수만큼 끝내면 그날은 더 안 울리고, 내일 처음부터 다시 시작해요. 예: 정각마다 뜨지만 하루 5번까지만 되는 미션"));
        maxBtn = valueBtn();
        maxBtn.setOnClickListener(v -> Pickers.number(c, "하루 최대 몇 번", 0, 99, vMax, "번", "제한 없음",
                new int[]{0, 1, 2, 3, 5, 10}, nv -> { vMax = nv; refreshValues(); }));
        maxBox.addView(maxBtn, Ui.lp(c, -1, -2, 6));
        todayBtn = valueBtn();
        todayBtn.setTextSize(14);
        todayBtn.setOnClickListener(v -> Pickers.number(c, "오늘 몇 번 했나요 (앱 밖에서 한 것까지)", 0, Math.max(99, vToday), vToday, "번", null,
                null, nv -> { vToday = nv; todayEdited = true; refreshValues(); }));
        maxBox.addView(todayBtn, Ui.lp(c, -1, -2, 6));
        root.addView(maxBox);

        // ---- 긴급 (쿨타임 방식에는 정해진 시각이 없어서 필요 없음) ----
        urgentCb = new CheckBox(c);
        urgentCb.setText("⏰ 긴급 — 놓치면 다시 못 하는 미션");
        urgentCb.setTextColor(Ui.ink(c));
        urgentCb.setTextSize(15);
        urgentCb.setMinHeight(Ui.dp(c, 44));
        urgentCb.setChecked(m.urgent);
        urgentCb.setOnCheckedChangeListener((v, on) -> {
            if (on && vNag == 0) vNag = 15; // 긴급은 안 하면 자주 다시 알리는 게 안전
            refreshValues();
            showKind();
        });
        root.addView(urgentCb, Ui.lp(c, -1, -2, 18));
        urgentBox = Ui.col(c);
        urgentBox.addView(hint("아침·저녁처럼 시각이 정해져 있고 지나면 다시 못 하는 미션에 켜세요. "
                + "안 했으면 지금 할 일 맨 위로(메인 앱보다 먼저) 올라오고, 알람처럼 크게 울리고, 마감이 지나면 놓친 것으로 치고 사라져요."));
        windowBtn = valueBtn();
        windowBtn.setTextSize(15);
        windowBtn.setOnClickListener(v -> Pickers.number(c, "마감: 회차 시각부터 몇 분 안에", 0, 1440, vWindow, "분",
                kind.getCheckedRadioButtonId() - 100 == Mission.DAILY ? "그날 끝까지" : "다음 회차 전까지",
                new int[]{0, 60, 120, 180, 360}, nv -> { vWindow = nv; refreshValues(); }));
        urgentBox.addView(windowBtn, Ui.lp(c, -1, -2, 8));
        warnBtn = valueBtn();
        warnBtn.setTextSize(15);
        warnBtn.setOnClickListener(v -> Pickers.number(c, "마감 몇 분 전에 한 번 더 알릴까요", 0, 720, vWarn, "분", "끔",
                new int[]{0, 10, 30, 60, 120}, nv -> { vWarn = nv; refreshValues(); }));
        urgentBox.addView(warnBtn, Ui.lp(c, -1, -2, 6));
        root.addView(urgentBox);

        // ---- 한 번만 (단발) ----
        onceCb = new CheckBox(c);
        onceCb.setText("한 번만 하면 끝 — 단발 래플 응모 등");
        onceCb.setTextColor(Ui.ink(c));
        onceCb.setTextSize(15);
        onceCb.setMinHeight(Ui.dp(c, 44));
        onceCb.setChecked(m.once);
        onceCb.setOnCheckedChangeListener((v, on) -> showKind());
        root.addView(onceCb, Ui.lp(c, -1, -2, 12));
        onceHint = hint("끝낼 때까지는 날이 바뀌어도 할 일에 남고 회차 시각마다 다시 알려요. 한 번 끝내면 다시 안 떠요. "
                + "기간 마감 시각이 지나면 그대로 끝나요. 긴급을 같이 켜면 기간 마감 시각 전에 한 번 더 알려요.");
        root.addView(onceHint);
        restartBtn = Ui.button(c, "✓ 끝낸 미션이에요 — 다시 시작하기", false);
        restartBtn.setOnClickListener(v -> {
            restart = true;
            restartBtn.setVisibility(View.GONE);
            Toast.makeText(c, "저장하면 다시 할 일로 떠요", Toast.LENGTH_SHORT).show();
        });
        restartBtn.setVisibility(!isNew && m.finished && m.isOnce() ? View.VISIBLE : View.GONE);
        root.addView(restartBtn, Ui.lp(c, -1, -2, 6));

        root.addView(label("언제 '했다'로 칠까요"));
        doneKind = new RadioGroup(c);
        String[] dn = {
                "자동 — 체크 항목 없으면 앱 열면, 있으면 직접 체크",
                "알림(팝업) 누르면 바로 완료",
                "앱을 열면 완료",
                "직접 체크하거나 '다 했어요'를 눌러야 완료"};
        int[] dv = {Mission.DONE_AUTO, Mission.DONE_TAP, Mission.DONE_OPEN, Mission.DONE_MANUAL};
        for (int i = 0; i < dv.length; i++) {
            RadioButton r = new RadioButton(c);
            r.setId(200 + dv[i] + 1);
            r.setText(dn[i]);
            r.setTextColor(Ui.ink(c));
            r.setTextSize(15);
            r.setMinHeight(Ui.dp(c, 44));
            doneKind.addView(r);
        }
        doneKind.check(200 + m.doneMode + 1);
        root.addView(doneKind);
        root.addView(hint("체크 항목이 2개 이상이면 앱을 열거나 알림을 눌러도 다 한 것으로 치지 않아요. "
                + "한 것만 체크하고 나머지는 '나중에'로 미루면 돼요 (한 번에 다 했으면 '다 했어요'). "
                + "잘못 체크한 항목은 카드의 '✓ 한 것' 줄을 눌러서 풀고, 잘못 완료됐으면 '되돌리기'로 10분 안에 되돌려요."));

        root.addView(label("안 했으면 다시 알림"));
        nagBtn = valueBtn();
        nagBtn.setOnClickListener(v -> Pickers.number(c, "몇 분마다 다시 알릴까요", 0, 720, vNag, "분", "끔",
                new int[]{0, 20, 30, 60, 180}, nv -> { vNag = nv; refreshValues(); }));
        root.addView(nagBtn, Ui.lp(c, -1, -2, 6));
        root.addView(hint("빼먹으면 안 되는 루틴은 30분이나 60분으로. 완료할 때까지 그 간격으로 다시 울려요."));

        root.addView(label("활동 시간"));
        root.addView(hint("매시 정각·쿨타임 알림과 '다시 알림'은 이 시간 안에서만 울려요. 정해진 시각·하루 한 번은 고른 시각에 그대로 울려요."));
        LinearLayout se = Ui.row(c);
        startBtn = valueBtn();
        startBtn.setOnClickListener(v -> Pickers.time(c, "활동 시작", vStart, nv -> { vStart = nv; refreshValues(); }));
        endBtn = valueBtn();
        endBtn.setOnClickListener(v -> Pickers.time(c, "활동 끝", vEnd, nv -> { vEnd = nv; refreshValues(); }));
        se.addView(startBtn, Ui.weight(c, 0));
        se.addView(Ui.text(c, "  ~  ", 16, false, Ui.ink(c)));
        se.addView(endBtn, Ui.weight(c, 0));
        root.addView(se, Ui.lp(c, -1, -2, 6));

        root.addView(label("기간 (선택)"));
        period = new CheckBox(c);
        period.setText("정해진 기간에만 (기간 래플·이벤트 등)");
        period.setTextColor(Ui.ink(c));
        period.setMinHeight(Ui.dp(c, 44));
        period.setChecked(m.fromDay > 0 || m.toDay > 0);
        period.setOnCheckedChangeListener((v, on) -> {
            if (on && vFrom == 0) vFrom = Pickers.today();
            refreshValues();
        });
        root.addView(period);
        periodBox = Ui.col(c);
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
        periodBox.addView(fr, Ui.lp(c, -1, -2, 0));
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
        root.addView(periodBox, Ui.lp(c, -1, -2, 6));
        root.addView(hint("래플처럼 '몇 월 며칠 몇 시 전까지'인 이벤트는 마감 시각까지 정하세요. 그 시각이 되면 저절로 멈추고, 마감이 가까워지면 첫 화면·팝업에 남은 시간이 보여요. "
                + "마감 시각을 안 고르면 마감일 하루 끝까지예요 (시각을 00:00으로 고르면 그 상태로 돌아가요)."));

        root.addView(label("바로 갈 링크 (선택)"));
        link = Ui.input(c, m.link, "비우면 앱 첫 화면");
        root.addView(link, Ui.lp(c, -1, -2, 6));
        root.addView(hint("앱의 이벤트 화면에서 '공유'로 복사한 링크를 붙이면 그 화면으로 열려요."));

        root.addView(label("체크리스트 (선택)"));
        root.addView(hint("≡를 끌어 순서를 바꿔요. 숫자 칸은 몇 번 하는지(예: 영끌복권 3), '하루' 버튼을 켜면 회차가 바뀌어도 그날 한 번 하면 끝인 항목(출석 등)이에요."));
        stepsBox = Ui.col(c);
        root.addView(stepsBox, Ui.lp(c, -1, -2, 6));
        for (String line : m.stepList()) {
            Object[] sp = Mission.splitStep(line);
            addStepRow((String) sp[0], (Integer) sp[1], (Boolean) sp[2], false);
        }
        Button addStep = Ui.button(c, "+ 항목 추가", false);
        addStep.setOnClickListener(v -> addStepRow("", 1, false, true));
        root.addView(addStep, Ui.lp(c, -1, -2, 6));
        root.addView(hint("첫 화면에 체크 목록이 생기고 회차마다(정각 미션은 매시, 시각 미션은 그 시각마다) 새로 시작해요. 다 채워야 완료예요."));

        if (!isNew) {
            Button del = Ui.button(c, "삭제", false);
            del.setTextColor(0xFFD9480F);
            del.setOnClickListener(v -> new AlertDialog.Builder(c).setMessage("이 미션을 지울까요?")
                    .setPositiveButton("삭제", (d, w) -> {
                        List<Mission> l = Store.load(c);
                        Mission x = Store.find(l, m.id);
                        if (x != null) l.remove(x);
                        Store.save(c, l);
                        Scheduler.refresh(c, false);
                        finish();
                    }).setNegativeButton("취소", null).show());
            root.addView(del, Ui.lp(c, -1, -2, 28));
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
        day.setOnClickListener(v -> {
            boolean on = !(Boolean) day.getTag();
            day.setTag(on);
            day.setTextColor(on ? Ui.bg(c) : Ui.ink(c));
            day.setBackground(Ui.round(c, on ? Ui.ink(c) : Ui.card(c), on ? 0 : Ui.line(c), 12));
        });
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48));
        yp.leftMargin = Ui.dp(c, 6);
        r.addView(day, yp);
        Button del = Ui.button(c, "✕", false);
        del.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 48));
        dp.leftMargin = Ui.dp(c, 6);
        r.addView(del, dp);
        del.setOnClickListener(v -> stepsBox.removeView(r));
        r.setTag(new Object[]{name, cnt, day});
        r.setBackgroundColor(Ui.bg(c));
        stepsBox.addView(r, Ui.lp(c, -1, -2, 6));
        DragSort.attach(stepsBox, r, h, null);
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
        onceHint.setVisibility(t == Mission.AFTER ? View.GONE : View.VISIBLE);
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

    private void save() {
        if (m.pkg.isEmpty()) {
            Toast.makeText(this, "열 앱을 먼저 골라 주세요", Toast.LENGTH_SHORT).show();
            return;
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
        if (m.doneMode < Mission.DONE_AUTO || m.doneMode > Mission.DONE_MANUAL) m.doneMode = Mission.DONE_AUTO;
        m.urgent = urgentCb.isChecked() && m.type != Mission.AFTER;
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
                return;
            }
        } else {
            m.fromDay = 0;
            m.fromMin = 0;
            m.toDay = 0;
            m.toMin = Mission.DAY_END;
        }
        if (m.type == Mission.TIMES && m.timeList().isEmpty()) {
            Toast.makeText(this, "'+ 시각 추가'로 시각을 하나 이상 골라 주세요", Toast.LENGTH_SHORT).show();
            return;
        }

        List<Mission> list = Store.load(this);
        Mission old = Store.find(list, m.id);
        if (old != null) {
            m.lastDone = old.lastDone;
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
    }
}
