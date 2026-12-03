package com.local.earcfix;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.util.Log;

public class FixService extends Service {
    static final String TAG = "EarcFix";
    // Sonos Arc Ultra eARC SADs: MAT(Atmos), DD+, AC-3, DTS, LPCM 8ch
    static final String KVP = "tcl_audio_avr_arc_port=3;tcl_audio_avr_arc_mode=1;tcl_audio_avr_sadbyte=15;"
        + "tcl_audio_avr_sad_rawdata=[103 126 3 87 7 3 21 7 80 61 4 -64 15 7 7];"
        + "tcl_audio_avr_adbbyte=0;tcl_audio_avr_adb_extdata=[];";
    static final long[] BURST = {1500, 4000, 8000, 15000, 30000};
    static final long PERIOD = 20000;
    static volatile String status = "starting";
    static volatile int count = 0;

    Handler h;
    AudioManager am;
    CheckServer checkServer;

    final Runnable periodic = new Runnable() { public void run() { tryApply("periodic"); h.postDelayed(this, PERIOD); } };

    final AudioDeviceCallback cb = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] ds) {
            for (AudioDeviceInfo d : ds) if (d.isSink() && (d.getType() == AudioDeviceInfo.TYPE_HDMI_EARC || d.getType() == AudioDeviceInfo.TYPE_HDMI_ARC)) { burst("device-added"); return; }
        }
    };

    final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { burst(i.getAction()); }
    };

    @Override public void onCreate() {
        super.onCreate();
        h = new Handler(Looper.getMainLooper());
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("fix", "eARC fix", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "fix").setContentTitle("eARC Atmos fix active")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off).build();
        startForeground(1, n);
        checkServer = new CheckServer();
        checkServer.start();
        am.registerAudioDeviceCallback(cb, h);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction("android.media.action.HDMI_AUDIO_PLUG");
        registerReceiver(screen, f);
        burst("start");
        h.postDelayed(periodic, PERIOD);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "apply".equals(i.getAction())) tryApply("manual");
        return START_STICKY;
    }

    void burst(final String why) {
        Log.i(TAG, "trigger " + why);
        for (long d : BURST) h.postDelayed(new Runnable() { public void run() { tryApply(why); } }, d);
    }

    boolean earcActive() {
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS))
            if (d.getType() == AudioDeviceInfo.TYPE_HDMI_EARC) return true;
        return false;
    }

    void tryApply(String why) {
        if (!earcActive()) { status = "eARC output not present (" + why + ")"; return; }
        try {
            am.setParameters(KVP);
            count++;
            status = "applied (" + why + ") #" + count;
            if (!"periodic".equals(why)) Log.i(TAG, status);
        } catch (Throwable t) {
            status = "error: " + t;
            Log.e(TAG, "apply failed", t);
        }
    }

    @Override public void onDestroy() {
        am.unregisterAudioDeviceCallback(cb);
        unregisterReceiver(screen);
        h.removeCallbacksAndMessages(null);
        if (checkServer != null) checkServer.close();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    static void start(Context c) { c.startForegroundService(new Intent(c, FixService.class)); }
}
