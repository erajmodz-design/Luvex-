package com.luvex.player;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/** Держит процесс живым, пока звук играет при выключенном экране или в фоне. */
public class PlaybackService extends Service {

    public static final String ACTION_TOGGLE = "com.luvex.player.TOGGLE";
    public static final String ACTION_STOP = "com.luvex.player.STOP";
    private static final String CHANNEL = "luvex_playback";
    private static final int ID = 7;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String title = intent != null ? intent.getStringExtra("title") : null;
        boolean playing = intent == null || intent.getBooleanExtra("playing", true);
        if (title == null) title = "Luvex";

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Воспроизведение", NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }

        int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
        Intent open = new Intent(this, PlayerActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open, piFlags);

        Intent tg = new Intent(ACTION_TOGGLE).setPackage(getPackageName());
        PendingIntent tgPi = PendingIntent.getBroadcast(this, 1, tg, piFlags);
        Intent st = new Intent(ACTION_STOP).setPackage(getPackageName());
        PendingIntent stPi = PendingIntent.getBroadcast(this, 2, st, piFlags);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_play)
                .setContentTitle(title)
                .setContentText(playing ? "Luvex · воспроизведение" : "Luvex · пауза")
                .setContentIntent(openPi)
                .setOngoing(playing)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, playing ? "Пауза" : "Играть", tgPi).build())
                .addAction(new Notification.Action.Builder(null, "Закрыть", stPi).build());
        Notification n = b.build();

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(ID, n);
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
