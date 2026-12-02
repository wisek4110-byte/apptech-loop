package com.apptech.loop;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

/**
 * 세로 목록에서 손잡이(≡)를 끌어 줄 순서를 바꾸는 작은 도우미.
 * 끄는 줄은 그대로 두고 이웃 줄을 옮겨서, 끄는 도중 터치가 끊기지 않게 한다.
 */
public class DragSort {
    /** 끄는 중에는 화면을 다시 그리지 않도록 알려 준다. */
    public static boolean active = false;

    public interface Dropped { void on(LinearLayout list); }

    private static int fullHeight(View v) {
        int h = v.getHeight();
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) lp;
            h += m.topMargin + m.bottomMargin;
        }
        return h;
    }

    /** list 안의 row 를 handle 로 끌 수 있게 한다. 놓으면 dropped 가 불린다. */
    public static void attach(final LinearLayout list, final View row, View handle, final Dropped dropped) {
        handle.setOnTouchListener(new View.OnTouchListener() {
            float startY, shift;
            boolean moved;

            @Override
            public boolean onTouch(View h, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startY = e.getRawY();
                        shift = 0;
                        moved = false;
                        active = true;
                        list.requestDisallowInterceptTouchEvent(true); // 위쪽 스크롤이 터치를 뺏지 않게
                        row.setElevation(Ui.dp(row.getContext(), 8));
                        row.setAlpha(0.92f);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - startY - shift;
                        int idx = list.indexOfChild(row);
                        if (dy > 0 && idx < list.getChildCount() - 1) {
                            View next = list.getChildAt(idx + 1);
                            int nh = fullHeight(next);
                            if (dy > nh / 2f) {
                                list.removeView(next);
                                list.addView(next, idx);
                                shift += nh;
                                moved = true;
                            }
                        } else if (dy < 0 && idx > 0) {
                            View prev = list.getChildAt(idx - 1);
                            int ph = fullHeight(prev);
                            if (-dy > ph / 2f) {
                                list.removeView(prev);
                                list.addView(prev, idx);
                                shift -= ph;
                                moved = true;
                            }
                        }
                        row.setTranslationY(e.getRawY() - startY - shift);
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        row.setTranslationY(0);
                        row.setElevation(0);
                        row.setAlpha(1f);
                        active = false;
                        list.requestDisallowInterceptTouchEvent(false);
                        if (moved && dropped != null) dropped.on(list);
                        return true;
                }
                return false;
            }
        });
    }

    /** 손잡이 모양 (≡). */
    public static View handle(android.content.Context c) {
        android.widget.TextView t = Ui.text(c, "≡", 24, true, Ui.mute(c));
        t.setGravity(android.view.Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 48)));
        t.setContentDescription("끌어서 순서 바꾸기");
        return t;
    }
}
