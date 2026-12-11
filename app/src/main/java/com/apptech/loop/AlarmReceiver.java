package com.apptech.loop;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 예약한 시각, 재부팅, 시간 변경, 알림의 '했어요'·'나중에'·'끄기'를 받는다. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        CrashLog.install(c);
        CrashLog.note("알람 받음 " + i.getAction());
        String a = i.getAction() == null ? "" : i.getAction();
        if (Scheduler.ACT_SKIP.equals(a)) {
            String id = i.getStringExtra(Scheduler.EXTRA_ID);
            if (id != null) Scheduler.markDone(c, id);
            return;
        }
        if (Scheduler.ACT_LATER.equals(a)) {
            // 알림의 '나중에': 그 미션을 뒤로 보내고, 언제 다시 울리는지 짧게 알려 준다
            String id = i.getStringExtra(Scheduler.EXTRA_ID);
            if (id == null) return;
            long at = Scheduler.later(c, id);
            Mission m = Store.find(Store.load(c), id);
            if (m != null) Scheduler.laterToast(c, m, at);
            return;
        }
        if (Scheduler.ACT_ASK_NO.equals(a)) {
            Scheduler.clearAsk(c); // '다 했어요?'에 '아직': 이번엔 그만 묻고 평소처럼 다시 알림
            return;
        }
        if (Scheduler.ACT_MUTE.equals(a)) {
            int min = i.getIntExtra("min", 60);
            Scheduler.setMute(c, System.currentTimeMillis() + min * 60_000L);
            return;
        }
        // ALARM, BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED, MY_PACKAGE_REPLACED
        Scheduler.refresh(c, Scheduler.ACT_ALARM.equals(a));
    }
}
