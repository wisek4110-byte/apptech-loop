package com.apptech.loop;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import java.util.List;

/** 화면 없이 지나가는 중계 화면: 알림을 누르면 여기서 대상 앱을 바로 연다. */
public class LaunchActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        String act = in.getAction() == null ? Scheduler.ACT_NEXT : in.getAction();
        List<Mission> list = Store.load(this);
        Mission target = null;
        boolean mark = true;
        if (Scheduler.ACT_ONE.equals(act)) {
            target = Store.find(list, in.getStringExtra(Scheduler.EXTRA_ID));
        } else if (Scheduler.ACT_MAIN.equals(act)) {
            target = Store.mainMission(list);
            mark = target != null && target.isDue(System.currentTimeMillis());
        } else {
            List<Mission> q = Store.queue(this, list, System.currentTimeMillis());
            if (!q.isEmpty()) target = q.get(0);
            else {
                target = Store.mainMission(list); // 할 일이 없으면 메인 앱으로 복귀
                mark = false;
            }
        }
        if (target == null) {
            startActivity(new Intent(this, MainActivity.class));
        } else if (!Scheduler.open(this, target, mark)) {
            Toast.makeText(this, target.name() + " 을(를) 열 수 없어요. 앱이 지워졌는지 확인하세요.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, MainActivity.class));
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
