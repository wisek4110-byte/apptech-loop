package com.apptech.loop;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 레이아웃 XML 없이 코드로 화면을 그리는 작은 도우미들. */
public class Ui {
    public static final int GOLD = 0xFFFFD20E; // 아이콘의 노란 동전 색

    public static boolean dark(Context c) {
        return (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static int bg(Context c) { return dark(c) ? 0xFF121417 : 0xFFF7F6F1; }
    public static int card(Context c) { return dark(c) ? 0xFF1C1F23 : 0xFFFFFFFF; }
    public static int ink(Context c) { return dark(c) ? 0xFFF0EEE7 : 0xFF16181B; }
    public static int mute(Context c) { return dark(c) ? 0xFFA3A6AC : 0xFF62656B; }
    public static int line(Context c) { return dark(c) ? 0xFF2C3036 : 0xFFE3E1D9; }
    public static int goldBg(Context c) { return dark(c) ? 0xFF2E2810 : 0xFFFFF4D1; }
    /** 긴급 미션 카드 색 (주황빛 붉은색). */
    public static final int URGENT = 0xFFD9480F;
    /** 긴급 색 글자: 흰 바탕·붉은 바탕 어디서나 읽히게 (대비 4.5:1 이상). */
    public static int urgentInk(Context c) { return dark(c) ? 0xFFFF9A6B : 0xFFB23A08; }
    public static int urgentBg(Context c) { return dark(c) ? 0xFF3A1D14 : 0xFFFFE4D6; }

    /** 눌렀을 때 물결이 퍼지는 배경. */
    public static Drawable press(Context c, Drawable content) {
        int ripple = dark(c) ? 0x33FFFFFF : 0x22000000;
        return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(ripple), content, null);
    }

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable round(Context c, int fill, int stroke, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radius));
        if (stroke != 0) g.setStroke(dp(c, 1), stroke);
        return g;
    }

    /** 테두리 두께(dp)를 정할 수 있는 둥근 배경. */
    public static GradientDrawable round(Context c, int fill, int stroke, float radius, float strokeDp) {
        GradientDrawable g = round(c, fill, 0, radius);
        if (stroke != 0) g.setStroke(Math.max(1, dp(c, strokeDp)), stroke);
        return g;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout cardBox(Context c, int fill) {
        LinearLayout l = col(c);
        l.setBackground(round(c, fill, line(c), 16));
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static TextView text(Context c, String s, float sp, boolean bold, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static Button button(Context c, String s, boolean primary) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setMinHeight(dp(c, 48));
        b.setTextColor(primary ? bg(c) : ink(c));
        b.setBackground(press(c, round(c, primary ? ink(c) : card(c), primary ? 0 : line(c), 12)));
        int p = dp(c, 14);
        b.setPadding(p, 0, p, 0);
        b.setStateListAnimator(null);
        return b;
    }

    public static Button gold(Context c, String s) {
        Button b = button(c, s, true);
        b.setBackground(press(c, round(c, GOLD, 0, 14)));
        b.setTextColor(0xFF1A1400);
        b.setTextSize(17);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setMinHeight(dp(c, 60));
        return b;
    }

    public static EditText input(Context c, String value, String hint) {
        EditText e = new EditText(c);
        e.setText(value);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(ink(c));
        e.setHintTextColor(mute(c));
        e.setSingleLine(true);
        e.setBackground(round(c, card(c), line(c), 10));
        int p = dp(c, 12);
        e.setPadding(p, p, p, p);
        return e;
    }

    /** 한 색 벡터 아이콘. 옆에 글자가 있는 장식용이라 화면 읽기에서는 건너뛴다. */
    public static ImageView glyph(Context c, int res, int color) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setColorFilter(color);
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    /** 버튼 글자 앞에 벡터 아이콘을 붙인다. */
    public static void lead(Button b, int res, int sizeDp) {
        Context c = b.getContext();
        Drawable d = c.getDrawable(res).mutate();
        d.setTint(b.getCurrentTextColor());
        d.setBounds(0, 0, dp(c, sizeDp), dp(c, sizeDp));
        b.setCompoundDrawablesRelative(d, null, null, null);
        b.setCompoundDrawablePadding(dp(c, 6));
    }

    /** 고양이 그림 (빈 화면용). */
    public static ImageView cat(Context c) {
        ImageView v = new ImageView(c);
        v.setImageResource(R.drawable.cat);
        v.setAdjustViewBounds(true);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }

    public static LinearLayout.LayoutParams lp(Context c, int w, int h, float topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(c, topDp);
        return p;
    }

    public static LinearLayout.LayoutParams weight(Context c, float leftDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p.leftMargin = dp(c, leftDp);
        return p;
    }

    public static Drawable icon(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationIcon(pkg);
        } catch (Exception e) {
            return null;
        }
    }

    public static ImageView iconView(Context c, String pkg, int sizeDp) {
        ImageView v = new ImageView(c);
        Drawable d = icon(c, pkg);
        if (d != null) v.setImageDrawable(d);
        else v.setBackground(round(c, line(c), 0, sizeDp / 2f));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    // ---------- 설치된 앱 고르기 ----------
    public interface Picked { void on(String pkg, String label); }

    static class App { String pkg, label; }

    public static void pickApp(final Context c, final Picked cb) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
        final List<App> all = new ArrayList<>();
        for (ResolveInfo r : ris) {
            String p = r.activityInfo.packageName;
            if (p.equals(c.getPackageName())) continue;
            boolean dup = false;
            for (App a : all) if (a.pkg.equals(p)) dup = true;
            if (dup) continue;
            App a = new App();
            a.pkg = p;
            a.label = r.loadLabel(pm).toString();
            all.add(a);
        }
        Collections.sort(all, (x, y) -> x.label.compareToIgnoreCase(y.label));
        final List<App> shown = new ArrayList<>(all);

        LinearLayout box = col(c);
        int p = dp(c, 16);
        box.setPadding(p, dp(c, 8), p, 0);
        EditText search = input(c, "", "앱 이름 검색");
        box.addView(search);
        final ListView lv = new ListView(c);
        box.addView(lv, lp(c, ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 420), 8));

        final BaseAdapter ad = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View v, ViewGroup parent) {
                App a = shown.get(i);
                LinearLayout r = row(c);
                r.setPadding(0, dp(c, 10), 0, dp(c, 10));
                r.addView(iconView(c, a.pkg, 36));
                TextView t = text(c, a.label, 16, false, ink(c));
                r.addView(t, weight(c, 12));
                return r;
            }
        };
        lv.setAdapter(ad);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            public void onTextChanged(CharSequence s, int a, int b, int d) {}
            public void afterTextChanged(Editable s) {
                String q = s.toString().trim().toLowerCase();
                shown.clear();
                for (App a : all) if (q.isEmpty() || a.label.toLowerCase().contains(q) || a.pkg.contains(q)) shown.add(a);
                ad.notifyDataSetChanged();
            }
        });
        final AlertDialog dlg = new AlertDialog.Builder(c).setTitle("열 앱 고르기").setView(box)
                .setNegativeButton("취소", null).create();
        lv.setOnItemClickListener((parent, view, pos, id) -> {
            App a = shown.get(pos);
            dlg.dismiss();
            cb.on(a.pkg, a.label);
        });
        dlg.show();
    }

    public static View gap(Context c, int dpH) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dpH)));
        v.setBackgroundColor(Color.TRANSPARENT);
        return v;
    }
}
