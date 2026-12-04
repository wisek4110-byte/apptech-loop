package com.apptech.loop;

import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.List;

/**
 * 세로 목록에서 손잡이(≡)를 끌어 줄 순서를 바꾸는 작은 도우미.
 * 끄는 줄은 그대로 두고 이웃 줄을 옮겨서, 끄는 도중 터치가 끊기지 않게 한다.
 */
public class DragSort {
    /** 끄는 중에는 화면을 다시 그리지 않도록 알려 준다. */
    public static boolean active = false;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static long activeAt = 0;

    /** 지금 끄는 중인가. 손을 뗀 신호가 안 와도 5초가 지나면 풀린다 (화면이 멈춘 채로 남지 않게). */
    public static boolean busy() {
        return active && System.currentTimeMillis() - activeAt < 5000;
    }

    /** 놓은 뒤의 줄 순서 (각 줄의 tag). */
    public interface Dropped { void on(List<Object> tags); }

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
                        activeAt = System.currentTimeMillis();
                        CrashLog.note("끌기 시작");
                        list.requestDisallowInterceptTouchEvent(true); // 위쪽 스크롤이 터치를 뺏지 않게
                        row.setElevation(Ui.dp(row.getContext(), 8));
                        row.setAlpha(0.92f);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        activeAt = System.currentTimeMillis();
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
                        CrashLog.note("끌기 놓음 (옮김=" + moved + ")");
                        if (moved && dropped != null) {
                            // 순서는 지금 읽어 두고, 저장·다시 그리기는 터치 처리가 끝난 뒤에 한다.
                            // (터치를 처리하는 도중에 화면을 지우면 안드로이드가 튕긴다)
                            final List<Object> tags = new ArrayList<>();
                            for (int k = 0; k < list.getChildCount(); k++) tags.add(list.getChildAt(k).getTag());
                            MAIN.post(() -> {
                                try {
                                    dropped.on(tags);
                                } catch (Throwable err) {
                                    CrashLog.note("놓은 뒤 처리 실패: " + err);
                                }
                            });
                        }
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
