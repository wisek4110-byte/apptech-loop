package com.apptech.loop;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;

import java.util.Calendar;

/**
 * 시간·숫자·날짜를 고르는 선택창.
 * 시각: 시·분을 위아래로 돌려서 고른다. 숫자: 한 줄을 돌려서 고르고, 자주 쓰는 값은 위쪽 버튼으로 바로.
 * 둘 다 가운데 숫자를 두 번 누르면 그 자리에서 직접 입력한다.
 */
public class Pickers {
    public interface IntCb { void on(int v); }

    private static final String WHEEL_HINT = "위아래로 돌리거나, 숫자를 두 번 누르면 직접 입력해요.";

    /**
     * 위아래로 돌려 고르는 숫자 한 줄. 가운데 숫자를 두 번 누르면 그 자리에 입력 칸이 열린다.
     * NumberPicker 자체의 입력 기능은 휴대폰 제조사마다 동작이 달라서 막아 두고, 입력 칸을 따로 얹는다.
     */
    static final class Wheel extends FrameLayout {
        private final int min, max, pad;
        private final NumberPicker np;
        private final EditText edit;
        private final GestureDetector taps;
        private final int slop;
        private boolean editing, filling;
        private float twiceY = -1;   // 두 번째로 누른 위치 (-1 = 두 번 누르기 아님)
        Runnable onChange;           // 값이 바뀜
        Runnable onTouched;          // 이 줄을 만지기 시작함 (다른 줄의 입력을 마무리하게)
        Wheel next;                  // 입력을 마치면 이어서 입력할 줄

        /** pad: 최소 자릿수 (2면 07). labels: 보이는 글자 (min 부터). */
        Wheel(Context c, int min, int max, int value, int pad, String[] labels, boolean wrap, String desc) {
            super(c);
            this.min = min;
            this.max = max;
            this.pad = pad;
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
            np = new NumberPicker(c) {
                // 한 번 누르기·길게 누르기로는 입력이 열리지 않게 (돌리다가 키보드가 튀어나오지 않게). 화면 읽기 사용자는 예외
                @Override public boolean performClick() {
                    AccessibilityManager am = getContext().getSystemService(AccessibilityManager.class);
                    if (am != null && am.isTouchExplorationEnabled()) startEdit();
                    return true;
                }
                @Override public boolean performLongClick() { return true; }
            };
            np.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            np.setMinValue(min);
            np.setMaxValue(max);
            np.setDisplayedValues(labels);
            np.setWrapSelectorWheel(wrap);
            np.setValue(clamp(value));
            np.setContentDescription(desc);
            if (Build.VERSION.SDK_INT >= 29) {
                np.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 26, getResources().getDisplayMetrics()));
                np.setTextColor(Ui.ink(c));
            }
            np.setOnValueChangedListener((v, o, n) -> changed());
            addView(np, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

            edit = new EditText(c);
            edit.setInputType(InputType.TYPE_CLASS_NUMBER);
            edit.setTextSize(26);
            edit.setTypeface(Typeface.DEFAULT_BOLD);
            edit.setTextColor(Ui.ink(c));
            edit.setGravity(Gravity.CENTER);
            edit.setPadding(0, 0, 0, 0);
            edit.setSelectAllOnFocus(true);
            edit.setBackground(Ui.round(c, Ui.goldBg(c), Ui.GOLD, 12, 2));
            edit.setContentDescription(desc + " 직접 입력");
            edit.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            edit.setVisibility(INVISIBLE);
            // 범위를 넘는 숫자는 아예 안 들어가게 (시 23, 분 59까지)
            edit.setFilters(new InputFilter[]{(src, st, en, dst, ds, de) -> {
                String t = dst.subSequence(0, ds).toString() + src.subSequence(st, en) + dst.subSequence(de, dst.length());
                if (t.isEmpty()) return null;
                int v = parse(t);
                return v >= 0 && v <= max && t.length() <= digits() ? null : dst.subSequence(ds, de);
            }});
            edit.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int n) { }
                public void onTextChanged(CharSequence s, int a, int b, int n) { }
                public void afterTextChanged(Editable e) {
                    if (filling || !editing) return;
                    changed(); // 치는 동안에도 위쪽 시각에 바로 보이게
                    if (next == null || e.length() == 0) return;
                    // 더 칠 숫자가 없으면 다음 줄로 (시 '18' 또는 '7' → 분)
                    if (e.length() >= digits() || parse(e.toString()) * 10 > max) edit.post(() -> { if (editing) next.startEdit(); });
                }
            });
            edit.setOnEditorActionListener((v, id, ev) -> {
                if (id == EditorInfo.IME_ACTION_NEXT && next != null) next.startEdit();
                else commit(true);
                return true;
            });
            edit.setOnFocusChangeListener((v, on) -> { if (!on) commit(false); });
            addView(edit, new LayoutParams(LayoutParams.MATCH_PARENT, Ui.dp(c, 56), Gravity.CENTER));

            taps = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override public boolean onDoubleTap(MotionEvent e) {
                    if (middle(e.getY())) twiceY = e.getY();
                    return true;
                }
            });
        }

        private int digits() { return String.valueOf(max).length(); }

        private int clamp(int v) { return Math.max(min, Math.min(max, v)); }

        private static int parse(String s) {
            try {
                return Integer.parseInt(s);
            } catch (Exception e) {
                return -1;
            }
        }

        private boolean middle(float y) { return y > getHeight() / 3f && y < getHeight() * 2 / 3f; }

        private void changed() { if (onChange != null) onChange.run(); }

        @Override
        public boolean dispatchTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                twiceY = -1;
                if (onTouched != null) onTouched.run();
                if (editing && !middle(e.getY())) commit(true); // 입력하다가 줄을 돌리면 입력은 마무리
            }
            if (!editing) taps.onTouchEvent(e);
            super.dispatchTouchEvent(e);
            if (a == MotionEvent.ACTION_UP && twiceY >= 0) {
                boolean still = Math.abs(e.getY() - twiceY) <= slop;
                twiceY = -1;
                if (still) post(this::startEdit);
            }
            return true;
        }

        void startEdit() {
            if (editing) return;
            editing = true;
            filling = true;
            String s = String.valueOf(np.getValue());
            while (s.length() < pad) s = "0" + s;
            edit.setText(s);
            filling = false;
            if (next != null) edit.setImeOptions(EditorInfo.IME_ACTION_NEXT | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
            edit.setVisibility(VISIBLE);
            edit.requestFocus();
            edit.selectAll();
            edit.post(() -> {
                InputMethodManager im = getContext().getSystemService(InputMethodManager.class);
                if (im != null && editing) im.showSoftInput(edit, 0);
            });
        }

        /** 입력하던 숫자를 반영하고 입력 칸을 닫는다. 비워 뒀으면 원래 값 그대로. */
        void commit(boolean hideKeyboard) {
            if (!editing) return;
            editing = false;
            int v = parse(edit.getText().toString());
            if (v >= 0) np.setValue(clamp(v));
            if (hideKeyboard) {
                InputMethodManager im = getContext().getSystemService(InputMethodManager.class);
                if (im != null) im.hideSoftInputFromWindow(getWindowToken(), 0);
            }
            edit.setVisibility(INVISIBLE);
            changed();
        }

        void set(int v) {
            commit(true);
            np.setValue(clamp(v));
            changed();
        }

        /** 지금 값 (입력하는 중이면 입력한 숫자). */
        int value() {
            int v = editing ? parse(edit.getText().toString()) : -1;
            return v >= 0 ? clamp(v) : np.getValue();
        }
    }

    /** 휠이 든 선택창을 띄운다. 입력 칸을 열기 전에는 키보드가 나오지 않게. */
    private static void show(AlertDialog d) {
        d.show();
        d.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private static String[] twoDigits(int n) {
        String[] s = new String[n];
        for (int i = 0; i < n; i++) s[i] = String.format(java.util.Locale.US, "%02d", i);
        return s;
    }

    /** 1080 → "오후 6:00", 0 → "오전 12:00 (자정)", 720 → "오후 12:00 (낮 12시)". */
    static String ampm(int minuteOfDay) {
        int h = minuteOfDay / 60, m = minuteOfDay % 60;
        return (h < 12 ? "오전 " : "오후 ") + (h % 12 == 0 ? 12 : h % 12) + ":" + (m < 10 ? "0" : "") + m
                + (minuteOfDay == 0 ? " (자정)" : minuteOfDay == 720 ? " (낮 12시)" : "");
    }

    /** 시각 고르기: 시와 분을 위아래로 돌린다. */
    public static void time(Context c, String title, int minuteOfDay, IntCb cb) {
        int v = Math.max(0, Math.min(1439, minuteOfDay));
        final Wheel h = new Wheel(c, 0, 23, v / 60, 2, twoDigits(24), true, "시");
        final Wheel m = new Wheel(c, 0, 59, v % 60, 2, twoDigits(60), true, "분");
        final TextView now = Ui.text(c, ampm(v), 16, true, Ui.ink(c));
        now.setGravity(Gravity.CENTER);
        h.next = m;
        h.onTouched = () -> m.commit(true);
        m.onTouched = () -> h.commit(true);
        h.onChange = m.onChange = () -> now.setText(ampm(h.value() * 60 + m.value()));

        LinearLayout box = Ui.col(c);
        int p = Ui.dp(c, 16);
        box.setPadding(p, Ui.dp(c, 8), p, 0);
        box.addView(now, Ui.lp(c, -1, -2, 0));
        LinearLayout row = Ui.row(c);
        row.setGravity(Gravity.CENTER);
        row.addView(h, new LinearLayout.LayoutParams(Ui.dp(c, 96), Ui.dp(c, 192)));
        TextView colon = Ui.text(c, ":", 26, true, Ui.ink(c));
        colon.setGravity(Gravity.CENTER);
        row.addView(colon, new LinearLayout.LayoutParams(Ui.dp(c, 28), LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(m, new LinearLayout.LayoutParams(Ui.dp(c, 96), Ui.dp(c, 192)));
        box.addView(row, Ui.lp(c, -1, -2, 4));
        TextView hint = Ui.text(c, WHEEL_HINT, 13, false, Ui.mute(c));
        hint.setGravity(Gravity.CENTER);
        box.addView(hint, Ui.lp(c, -1, -2, 4));

        show(new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setPositiveButton("확인", (d, w) -> {
                    h.commit(true); // 입력하던 숫자도 반영
                    m.commit(true);
                    cb.on(h.value() * 60 + m.value());
                })
                .setNegativeButton("취소", null).create());
    }

    /** min~max 사이 숫자. zeroLabel 이 있으면 0을 그 글자로 보여 준다 (예: "끔"). */
    public static void number(Context c, String title, int min, int max, int current, String unit,
                              String zeroLabel, int[] presets, IntCb cb) {
        String[] labels = new String[max - min + 1];
        for (int i = min; i <= max; i++) labels[i - min] = (i == 0 && zeroLabel != null) ? zeroLabel : i + unit;
        final Wheel np = new Wheel(c, min, max, current, 1, labels, false, title);

        LinearLayout box = Ui.col(c);
        int p = Ui.dp(c, 16);
        box.setPadding(p, Ui.dp(c, 8), p, 0);
        if (presets != null && presets.length > 0) {
            LinearLayout row = Ui.row(c);
            for (final int pv : presets) {
                if (pv < min || pv > max) continue;
                Button b = Ui.button(c, (pv == 0 && zeroLabel != null) ? zeroLabel : pv + unit, false);
                b.setTextSize(14);
                b.setPadding(0, 0, 0, 0);
                b.setOnClickListener(v -> np.set(pv));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(c, 48), 1);
                lp.rightMargin = Ui.dp(c, 4);
                row.addView(b, lp);
            }
            box.addView(row);
        }
        box.addView(np, Ui.lp(c, -1, Ui.dp(c, 192), 8));
        box.addView(Ui.text(c, WHEEL_HINT, 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 4));

        show(new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setPositiveButton("확인", (d, w) -> {
                    np.commit(true); // 입력하던 숫자도 반영
                    cb.on(np.value());
                })
                .setNegativeButton("취소", null).create());
    }

    /** 날짜 (yyyymmdd). 0이면 오늘부터. */
    public static void date(Context c, String title, int yyyymmdd, IntCb cb) {
        Calendar cal = Calendar.getInstance();
        int y = cal.get(Calendar.YEAR), mo = cal.get(Calendar.MONTH), d = cal.get(Calendar.DAY_OF_MONTH);
        if (yyyymmdd > 0) {
            y = yyyymmdd / 10000;
            mo = (yyyymmdd / 100) % 100 - 1;
            d = yyyymmdd % 100;
        }
        DatePickerDialog dlg = new DatePickerDialog(c, (v, yy, mm, dd) -> cb.on(yy * 10000 + (mm + 1) * 100 + dd), y, mo, d);
        if (title != null) dlg.setTitle(title);
        dlg.show();
    }

    public static int today() {
        return Mission.day(System.currentTimeMillis());
    }

    /** yyyymmdd 에 n일 더하기. */
    public static int addDays(int yyyymmdd, int n) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(Mission.dayStart(yyyymmdd));
        cal.add(Calendar.DAY_OF_MONTH, n);
        return Mission.day(cal.getTimeInMillis());
    }
}
