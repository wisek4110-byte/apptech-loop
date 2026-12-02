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

import java.util.List;
import java.util.UUID;

/** 미션 추가/수정: 앱 고르기 + 언제 열지. */
public class EditActivity extends Activity {
    private Mission m;
    private boolean isNew;
    private LinearLayout root, everyBox, timesBox, afterBox, dailyBox;
    private Button appBtn;
    private EditText title, every, offset, times, after, start, end, link, nag, dailyAt;
    private LinearLayout stepsBox;
    private CheckBox main;
    private RadioGroup kind;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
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

    private EditText num(int v) {
        EditText e = Ui.input(this, String.valueOf(v), "");
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        return e;
    }

    private void build() {
        final Context c = this;
        ScrollView sv = new ScrollView(c);
        sv.setBackgroundColor(Ui.bg(c));
        root = Ui.col(c);
        int p = Ui.dp(c, 18);
        root.setPadding(p, Ui.dp(c, 24), p, Ui.dp(c, 40));
        sv.addView(root);
        setContentView(sv);
        getWindow().setStatusBarColor(Ui.bg(c));

        root.addView(Ui.text(c, isNew ? "미션 추가" : "미션 수정", 26, true, Ui.ink(c)));

        if (isNew) {
            Button manbo = Ui.button(c, "만보기 미션으로 채우기 (저녁 " + Store.MANBO_TIME + " 한 번, 안 받으면 30분마다)", false);
            manbo.setOnClickListener(v -> {
                if (title.getText().toString().trim().isEmpty()) title.setText("만보기 받기");
                kind.check(100 + Mission.DAILY);
                dailyAt.setText(Store.MANBO_TIME);
                nag.setText("30");
                Toast.makeText(c, "돈이돼지처럼 중간 미션이 있으면 아래 체크리스트에 적어 두세요", Toast.LENGTH_LONG).show();
            });
            root.addView(manbo, Ui.lp(c, -1, -2, 12));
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

        root.addView(label("언제 알릴까요"));
        kind = new RadioGroup(c);
        // 보이는 순서: 매시 정각 · 정해진 시각 · 하루 한 번 · 쿨타임
        int[] order = {Mission.EVERY, Mission.TIMES, Mission.DAILY, Mission.AFTER};
        String[] names = {
                "매시 정각 — 시계 기준으로 매시간",
                "정해진 시각 — 적은 시각마다",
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
        every = num(m.every % 60 == 0 ? Math.max(1, m.every / 60) : 1);
        er.addView(every, Ui.weight(c, 0));
        er.addView(Ui.text(c, "  시간마다,  ", 15, false, Ui.ink(c)));
        offset = num(((m.offset % 60) + 60) % 60);
        er.addView(offset, Ui.weight(c, 0));
        er.addView(Ui.text(c, "  분에", 15, false, Ui.ink(c)));
        everyBox.addView(er, Ui.lp(c, -1, -2, 8));
        everyBox.addView(hint("1시간마다 0분에 = 매시 정각, 1시간마다 30분에 = 10:30, 11:30…"));
        root.addView(everyBox);

        timesBox = Ui.col(c);
        timesBox.addView(hint("적은 시각마다 새 회차가 시작돼요. 예: 카카오페이 습관 08:00, 12:00, 18:00"));
        times = Ui.input(c, m.type == Mission.DAILY ? "" : m.times, "08:00, 12:00, 18:00");
        timesBox.addView(times, Ui.lp(c, -1, -2, 8));
        root.addView(timesBox);

        dailyBox = Ui.col(c);
        dailyBox.addView(hint("이 시각부터 할 일로 뜨고, 그날 끝내면 끝이에요. 0시에 새로 시작해요. 예: 만보기 21:00, 영끌 복권·광고 09:00"));
        List<Integer> tl = m.timeList();
        dailyAt = Ui.input(c, tl.isEmpty() ? "" : Mission.hm(tl.get(0)), "21:00");
        dailyBox.addView(dailyAt, Ui.lp(c, -1, -2, 8));
        root.addView(dailyBox);

        afterBox = Ui.col(c);
        afterBox.addView(hint("내가 끝낸 시각부터 셉니다. 10:17에 끝내면 60분 뒤 11:17에 다시 울려요. 예: 영끌 냉장고 선물, 하나머니 보석모으기"));
        LinearLayout ar = Ui.row(c);
        after = num(m.after);
        ar.addView(after, Ui.weight(c, 0));
        ar.addView(Ui.text(c, "  분 뒤에 다시", 15, false, Ui.ink(c)));
        afterBox.addView(ar, Ui.lp(c, -1, -2, 8));
        afterBox.addView(hint("체크 항목이 없으면 앱을 연 시각, 있으면 다 체크한 시각이 '끝낸 시각'이에요."));
        root.addView(afterBox);

        root.addView(label("안 했으면 다시 알림 (분, 0 = 끔)"));
        nag = num(m.nag);
        root.addView(nag, Ui.lp(c, -1, -2, 6));
        root.addView(hint("빼먹으면 안 되는 루틴은 30이나 60으로. 완료할 때까지 그 간격으로 다시 울려요."));

        root.addView(label("활동 시간 (이 시간 밖에는 안 울림)"));
        LinearLayout se = Ui.row(c);
        start = Ui.input(c, Mission.hm(m.start), "07:00");
        end = Ui.input(c, Mission.hm(m.end), "23:59");
        se.addView(start, Ui.weight(c, 0));
        se.addView(Ui.text(c, "  ~  ", 16, false, Ui.ink(c)));
        se.addView(end, Ui.weight(c, 0));
        root.addView(se, Ui.lp(c, -1, -2, 6));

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

        Button save = Ui.button(c, "저장", true);
        save.setOnClickListener(v -> save());
        root.addView(save, Ui.lp(c, -1, -2, 24));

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
            root.addView(del, Ui.lp(c, -1, -2, 10));
        }

        kind.setOnCheckedChangeListener((g, id) -> showKind());
        showKind();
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
        m.every = toInt(every, 1, 1, 24) * 60;
        m.offset = toInt(offset, 0, 0, 59);
        m.times = (m.type == Mission.DAILY ? dailyAt : times).getText().toString().trim();
        m.after = toInt(after, 60, 1, 1440);
        m.start = Mission.parseHm(start.getText().toString(), 0);
        m.end = Mission.parseHm(end.getText().toString(), 23 * 60 + 59);
        m.link = link.getText().toString().trim();
        String newSteps = collectSteps();
        if (!newSteps.equals(m.steps)) { m.stepsDone = ""; m.stepsKey = 0; }
        m.nag = toInt(nag, 0, 0, 720);
        m.steps = newSteps;
        m.main = main.isChecked();
        if ((m.type == Mission.TIMES || m.type == Mission.DAILY) && m.timeList().isEmpty()) {
            Toast.makeText(this, "시각을 08:00 처럼 적어 주세요", Toast.LENGTH_SHORT).show();
            return;
        }

        List<Mission> list = Store.load(this);
        Mission old = Store.find(list, m.id);
        if (old != null) {
            m.lastDone = old.lastDone;
            list.set(list.indexOf(old), m);
        } else {
            m.lastDone = System.currentTimeMillis(); // 새로 만든 순간은 '이미 한 것'으로 시작
            list.add(m);
        }
        if (m.main) for (Mission x : list) if (x != m) x.main = false;
        Store.save(this, list);
        Scheduler.refresh(this, false);
        Toast.makeText(this, "저장했어요", Toast.LENGTH_SHORT).show();
        finish();
    }
}
