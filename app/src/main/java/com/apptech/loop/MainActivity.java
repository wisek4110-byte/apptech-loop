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

    /** 마감 시각 표시: 자정 마감은 '24:00'으로 ("12/8 00:00 마감"보다 "24:00 마감"이 알아보기 쉬움). */
    static String clockEnd(long e) {
        String s = clock(e - 60_000L);
        return s.endsWith("23:59") ? s.substring(0, s.length() - 5) + "24:00" : clock(e);
    }

    /** 접힌 할 일 한 줄: 아이콘 · 이름 · 남은 것 · 열기. 누르면 펼쳐진다. */
    private View compactRow(final Mission m, long now, final Cards.Actions act) {
        final Context c = this;
        LinearLayout r = Ui.row(c);
        if (m.isUrgent()) r.setBackground(Ui.round(c, Ui.urgentBg(c), Ui.URGENT, 14, 2));
        else r.setBackground(Ui.round(c, Ui.card(c), Ui.line(c), 14));
        r.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 8), Ui.dp(c, 10));
        r.setMinimumHeight(Ui.dp(c, 56));
        r.addView(Ui.iconView(c, m.pkg, 30));
        LinearLayout tx = Ui.col(c);
        tx.addView(Ui.text(c, (m.isUrgent() ? "⏰ " : "") + m.name(), 15, true, Ui.ink(c)));
        List<String> rest = m.remaining(now);
        String sub;
        if (m.stepList().isEmpty()) sub = Cards.roundText(m, now);
        else sub = "남은 " + rest.size() + "개 · " + String.join(", ", rest);
        if (m.maxPerDay > 0) sub += " · 오늘 " + m.doneToday(now) + "/" + m.maxPerDay + "회";
        String lat = Cards.laterText(m, now);
        if (!lat.isEmpty()) sub = lat + " · " + sub;
        String dl = Cards.deadlineText(m, now);
        if (!dl.isEmpty()) sub = dl + " · " + sub;
        TextView st = Ui.text(c, sub, 12, false, Ui.mute(c));
        st.setMaxLines(1);
        st.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(st);
        r.addView(tx, Ui.weight(c, 10));
        Button o = Ui.button(c, "열기", true);
        o.setTextSize(14);
        o.setOnClickListener(v -> act.open(m));
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(c, 40));
        op.leftMargin = Ui.dp(c, 8);
        r.addView(o, op);
        r.setOnClickListener(v -> { expanded.add(m.id); render(); });
        return r;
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

    private void render() {
        if (DragSort.busy()) return; // 끄는 중에는 다시 그리지 않음
        final Context c = this;
        CrashLog.note("첫 화면 그리기");
        root.removeAllViews();
        final List<Mission> list = Store.load(c);
        long now = System.currentTimeMillis();
        List<Mission> q = Store.queue(c, list, now);
        final Mission main = Store.mainMission(list);

        long mu = Scheduler.muteUntil(c);
        LinearLayout titleRow = Ui.row(c);
        titleRow.addView(Ui.text(c, "앱테크 루프", 28, true, Ui.ink(c)), Ui.weight(c, 0));
        Button muteBtn = Ui.button(c, mu > 0 ? "🔕 " + clock(mu) + "까지" : "🔕 알림 끄기", mu > 0);
        muteBtn.setTextSize(13);
        muteBtn.setOnClickListener(v -> {
            if (Scheduler.muteUntil(c) > 0) { Scheduler.setMute(c, 0); render(); } else askMute();
        });
        titleRow.addView(muteBtn, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(c, 40)));
        root.addView(titleRow);

        // ---- 지난번에 앱이 꺼졌으면 오류 내용 보여 주기 ----
        final String crash = CrashLog.read(c);
        if (crash != null) {
            LinearLayout cb = Ui.cardBox(c, Ui.card(c));
            cb.addView(Ui.text(c, "지난번에 앱이 갑자기 꺼졌어요", 17, true, 0xFFD9480F));
            cb.addView(Ui.text(c, "아래 '복사'를 눌러 내용을 보내 주시면 원인을 찾아 고칠게요.", 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 4));
            String[] lines = crash.split("\n");
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(lines.length, 18); i++) sb.append(lines[i]).append('\n');
            android.widget.TextView tv = Ui.text(c, sb.toString().trim(), 11, false, Ui.ink(c));
            tv.setTypeface(android.graphics.Typeface.MONOSPACE);
            tv.setTextIsSelectable(true);
            cb.addView(tv, Ui.lp(c, -1, -2, 8));
            LinearLayout br = Ui.row(c);
            Button copy = Ui.button(c, "복사", true);
            copy.setOnClickListener(v -> {
                android.content.ClipboardManager cm = c.getSystemService(android.content.ClipboardManager.class);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("앱테크 루프 오류", crash));
                android.widget.Toast.makeText(c, "복사했어요. 대화창에 붙여 넣어 주세요.", android.widget.Toast.LENGTH_SHORT).show();
            });
            br.addView(copy, Ui.weight(c, 0));
            Button clr = Ui.button(c, "지우기", false);
            clr.setOnClickListener(v -> { CrashLog.clear(c); render(); });
            LinearLayout.LayoutParams clp = Ui.weight(c, 0);
            clp.leftMargin = Ui.dp(c, 8);
            br.addView(clr, clp);
            cb.addView(br, Ui.lp(c, -1, -2, 10));
            root.addView(cb, Ui.lp(c, -1, -2, 12));
        }
        long next = Store.prefs(c).getLong("nextAlarm", -1);
        String status = (q.isEmpty() ? "지금 할 일 없음" : "지금 할 일 " + q.size() + "개")
                + " · " + (next > 0 ? "다음 알림 " + clock(next) : "예약된 알림 없음");
        if (mu > 0) status += "\n알림 꺼짐 — " + clock(mu) + "까지 소리·팝업 없이 목록만 쌓여요 (위 버튼으로 다시 켜기)";
        root.addView(Ui.text(c, status, 14, false, Ui.mute(c)), Ui.lp(c, -1, -2, 4));

        // ---- 방금 완료 처리한 것 되돌리기 ----
        String un = Store.undoName(c);
        if (un != null) {
            LinearLayout ub = Ui.row(c);
            ub.setBackground(Ui.round(c, Ui.card(c), Ui.line(c), 12));
            ub.setPadding(Ui.dp(c, 14), Ui.dp(c, 4), Ui.dp(c, 4), Ui.dp(c, 4));
            ub.addView(Ui.text(c, "✓ " + un + " 완료 처리함", 14, false, Ui.ink(c)), Ui.weight(c, 0));
            Button u = Ui.button(c, "되돌리기", false);
            u.setOnClickListener(v -> {
                Store.undo(c);
                Scheduler.refresh(c, false);
                render();
            });
            ub.addView(u);
            root.addView(ub, Ui.lp(c, -1, -2, 10));
        }

        // ---- 지금 할 일: 미션 하나당 카드 한 장 (루프 순서대로) ----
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
            none.addView(Ui.text(c, "지금은 할 일이 없어요", 18, true, Ui.ink(c)));
            if (main != null) {
                Button bm = Ui.button(c, "메인 앱 열기 · " + main.appLabel, true);
                bm.setOnClickListener(v -> Scheduler.open(c, main, main.isDue(System.currentTimeMillis())));
                none.addView(bm, Ui.lp(c, -1, -2, 12));
            }
            root.addView(none, Ui.lp(c, -1, -2, 18));
        } else {
            root.addView(Ui.text(c, "지금 할 일 · 위에서부터 차례로", 18, true, Ui.ink(c)), Ui.lp(c, -1, -2, 20));
            for (int i = 0; i < q.size(); i++) {
                final Mission m = q.get(i);
                if (i == 0 || expanded.contains(m.id)) {
                    root.addView(Cards.build(c, m, now, i == 0, Cards.tint(c, m, i == 0 ? Ui.goldBg(c) : Ui.card(c)), act), Ui.lp(c, -1, -2, 8));
                } else {
                    root.addView(compactRow(m, now, act), Ui.lp(c, -1, -2, 8));
                }
            }
            if (main != null && !q.contains(main)) {
                Button bm = Ui.button(c, "메인으로 돌아가기 · " + main.appLabel, false);
                bm.setOnClickListener(v -> Scheduler.open(c, main, false));
                root.addView(bm, Ui.lp(c, -1, -2, 10));
            }
            root.addView(Ui.text(c, "체크하면 완료 · '나중에'는 맨 뒤로 갔다가 때 되면 다시 알림 · 접힌 줄은 눌러서 펼치기", 13, false, Ui.mute(c)),
                    Ui.lp(c, -1, -2, 8));
        }

        // ---- 다가오는 일정 ----
        List<long[]> up = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            Mission m = list.get(i);
            if (!m.enabled || m.pkg.isEmpty()) continue;
            if (m.isDue(now)) {
                // 지금 할 일에 이미 있음. '나중에'로 미룬 것은 다시 알릴 시각을 보여 준다
                long r = m.laterNow(now) && m.deferred(now) ? m.nagAt(now) : -1;
                if (r > 0) up.add(new long[]{r, i, 1});
                continue;
            }
            long t = now;
            for (int k = 0; k < 1; k++) {
                t = m.nextAfter(t);
                if (t <= 0 || m.type == Mission.AFTER) { if (t > 0) up.add(new long[]{t, i}); break; }
                up.add(new long[]{t, i});
            }
        }
        Collections.sort(up, (a, bb) -> Long.compare(a[0], bb[0]));
        if (!up.isEmpty()) {
            root.addView(Ui.text(c, "다음 알림", 18, true, Ui.ink(c)), Ui.lp(c, -1, -2, 26));
            LinearLayout box = Ui.cardBox(c, Ui.card(c));
            for (int i = 0; i < Math.min(8, up.size()); i++) {
                final Mission m = list.get((int) up.get(i)[1]);
                long at = up.get(i)[0];
                boolean again = up.get(i).length > 2; // 나중에로 미룬 것을 다시 알리는 시각
                boolean pre = !again && m.preDoneFor(at);
                LinearLayout r = Ui.row(c);
                r.setMinimumHeight(Ui.dp(c, 44));
                LinearLayout tc = Ui.col(c);
                TextView tm = Ui.text(c, clock(at), 17, true, pre ? Ui.mute(c) : Ui.ink(c));
                tc.addView(tm);
                tc.addView(Ui.text(c, untilText(at - now), 12, false, Ui.mute(c)));
                tc.setMinimumWidth(Ui.dp(c, 84));
                r.addView(tc);
                r.addView(Ui.iconView(c, m.pkg, 24));
                r.addView(Ui.text(c, (m.isUrgent() ? "⏰ " : "") + m.name() + (again ? " · 미룬 것 다시" : ""), 15, false,
                        pre ? Ui.mute(c) : Ui.ink(c)), Ui.weight(c, 8));
                if (pre) {
                    r.addView(Ui.text(c, "✓ 미리 함", 13, true, Ui.mute(c)));
                } else if (!again && m.canPreDone() && !m.isDue(now)) {
                    // 출석처럼 알림 전에 이미 했으면 미리 완료 → 그 시각에 안 울림
                    Button pb = Ui.button(c, "미리 ✓", false);
                    pb.setTextSize(13);
                    pb.setPadding(Ui.dp(c, 10), 0, Ui.dp(c, 10), 0);
                    pb.setOnClickListener(v -> { Scheduler.preDone(c, m.id); render(); });
                    r.addView(pb, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(c, 40)));
                }
                box.addView(r, Ui.lp(c, -1, -2, i == 0 ? 0 : 6));
            }
            root.addView(box, Ui.lp(c, -1, -2, 8));
            root.addView(Ui.text(c, "알림 전에 이미 했으면(출석 등) '미리 ✓' — 그 시각에 안 울려요.", 12, false, Ui.mute(c)),
                    Ui.lp(c, -1, -2, 6));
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
            String nm = (m.isUrgent() ? "⏰ " : "") + m.name() + (m.main ? "  ★메인" : "");
            tx.addView(Ui.text(c, nm, 16, true, m.enabled ? Ui.ink(c) : Ui.mute(c)));
            String sub = m.scheduleText();
            if (!m.stepList().isEmpty()) sub += " · 체크 " + m.stepList().size();
            if (m.nag > 0) sub += " · 다시 " + m.nag + "분";
            if (m.doneMode != Mission.DONE_AUTO) sub += " · " + Mission.doneModeText(m.doneModeEff());
            if (m.isOnce()) sub += " · 한 번만";
            if (m.isUrgent()) sub += " · " + m.urgentText();
            if (m.maxPerDay > 0) sub += " · " + m.limitText(now);
            String per = m.periodText(now);
            if (!per.isEmpty()) sub += " · " + per;
            if (m.enabled && m.isDue(now)) sub = "● 지금 · " + sub;
            else if (m.isOnce() && m.finished) sub = "✓ 끝냄 (다시 하려면 눌러서 '다시 시작') · " + sub;
            else if (m.enabled && m.limitReached(now)) {
                long nx = m.nextAfter(now);
                sub = "✓ 오늘 " + m.maxPerDay + "번 다 함" + (nx > 0 ? " · 다음 " + clock(nx) : "") + " · " + sub;
            } else if (m.enabled && m.type == Mission.AFTER && m.lastDone > 0) {
                long nx = m.nextAfter(now);
                if (nx > 0) sub = "다음 " + clock(nx) + " · " + sub;
            }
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
        Button tpl = Ui.button(c, "추천 미션 다시 불러오기 (지운 추천 미션도 다시 들어와요)", false);
        tpl.setTextSize(13);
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
        at.addView(Ui.text(c, "시각이 되면 팝업을 바로 띄우기", 15, true, Ui.ink(c)));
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

        LinearLayout pr = Ui.row(c);
        LinearLayout pt = Ui.col(c);
        pt.addView(Ui.text(c, "알림 누르면 팝업으로 먼저 보여 주기", 15, true, Ui.ink(c)));
        pt.addView(Ui.text(c, "반투명 팝업에 이번에 할 것과 남은 항목을 띄우고, '열기'를 누르면 그 앱으로 가요. 끄면 바로 그 앱이 열려요.", 13, false, Ui.mute(c)));
        pr.addView(pt, Ui.weight(c, 0));
        Switch pop = new Switch(c);
        pop.setChecked(Store.getFlag(c, "popup", true));
        pop.setOnCheckedChangeListener((v, on) -> Store.setFlag(c, "popup", on));
        pr.addView(pop);
        set.addView(pr, Ui.lp(c, -1, -2, 14));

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

        TextView foot = Ui.text(c, "언제 '했다'로 칠지는 미션마다 정해요 (기본: 체크 항목 없으면 앱 열면, 있으면 다 체크하면). "
                + "놓친 미션은 그날 자정까지 '지금 할 일'에 남아 있어요.", 13, false, Ui.mute(c));
        foot.setGravity(Gravity.START);
        root.addView(foot, Ui.lp(c, -1, -2, 18));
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
