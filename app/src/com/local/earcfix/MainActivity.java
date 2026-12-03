package com.local.earcfix;

import android.app.Activity;
import android.content.Intent;
import android.os.*;
import android.view.Gravity;
import android.widget.*;

public class MainActivity extends Activity {
    TextView tv;
    final Handler h = new Handler(Looper.getMainLooper());
    final Runnable tick = new Runnable() { public void run() { tv.setText("eARC Atmos Fix\n\nStatus: " + FixService.status + "\n\nRuns in the background; nothing to do here."); h.postDelayed(this, 1000); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        FixService.start(this);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(80, 80, 80, 80);
        tv = new TextView(this);
        tv.setTextSize(24);
        Button btn = new Button(this);
        btn.setText("Apply now");
        btn.setOnClickListener(v -> startService(new Intent(this, FixService.class).setAction("apply")));
        l.addView(tv);
        l.addView(btn);
        setContentView(l);
    }

    @Override protected void onResume() { super.onResume(); h.post(tick); }
    @Override protected void onPause() { h.removeCallbacks(tick); super.onPause(); }
}
