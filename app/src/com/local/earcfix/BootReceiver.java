package com.local.earcfix;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.*;
import android.os.SystemClock;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Log.i(FixService.TAG, "boot receiver: " + i.getAction());
        try {
            FixService.start(c);
        } catch (Throwable t) {
            Log.w(FixService.TAG, "FGS start refused, retrying via alarm: " + t);
            // exact alarms that fire while idle are an allowed FGS-start path
            PendingIntent pi = PendingIntent.getForegroundService(c, 1, new Intent(c, FixService.class), PendingIntent.FLAG_IMMUTABLE);
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 15000, pi);
        }
    }
}
