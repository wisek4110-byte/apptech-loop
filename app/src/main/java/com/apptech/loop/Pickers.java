package com.apptech.loop;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.NumberPicker;

import java.util.Calendar;

/**
 * 시간·숫자·날짜를 고르는 선택창.
 * 시각: 시계 선택창 (왼쪽 아래 키보드 아이콘을 누르면 숫자로 입력).
 * 숫자: 돌려서 고르거나, 가운데 숫자를 눌러 직접 입력. 자주 쓰는 값은 위쪽 버튼으로 바로.
 */
public class Pickers {
    public interface IntCb { void on(int v); }

    public static void time(Context c, String title, int minuteOfDay, IntCb cb) {
        int v = Math.max(0, Math.min(1439, minuteOfDay));
        TimePickerDialog d = new TimePickerDialog(c, (view, h, mi) -> cb.on(h * 60 + mi), v / 60, v % 60, true);
        if (title != null) d.setTitle(title);
        d.show();
    }

    /** min~max 사이 숫자. zeroLabel 이 있으면 0을 그 글자로 보여 준다 (예: "끔"). */
    public static void number(Context c, String title, int min, int max, int current, String unit,
                              String zeroLabel, int[] presets, IntCb cb) {
        final NumberPicker np = new NumberPicker(c);
        String[] labels = new String[max - min + 1];
        for (int i = min; i <= max; i++) labels[i - min] = (i == 0 && zeroLabel != null) ? zeroLabel : i + unit;
        np.setMinValue(min);
        np.setMaxValue(max);
        np.setDisplayedValues(labels);
        np.setWrapSelectorWheel(false);
        np.setValue(Math.max(min, Math.min(max, current)));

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
                b.setOnClickListener(v -> np.setValue(pv));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(c, 44), 1);
                lp.rightMargin = Ui.dp(c, 4);
                row.addView(b, lp);
            }
            box.addView(row);
        }
        box.addView(np, Ui.lp(c, -1, -2, 8));
        box.addView(Ui.text(c, "돌려서 고르거나, 가운데 숫자를 눌러 직접 입력하세요.", 13, false, Ui.mute(c)), Ui.lp(c, -1, -2, 4));

        new AlertDialog.Builder(c).setTitle(title).setView(box)
                .setPositiveButton("확인", (d, w) -> {
                    np.clearFocus(); // 직접 입력한 숫자를 반영
                    cb.on(np.getValue());
                })
                .setNegativeButton("취소", null).show();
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
