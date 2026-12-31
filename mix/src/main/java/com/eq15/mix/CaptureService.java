package com.eq15.mix;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.media.projection.*;
import android.os.*;

/** Menangkap suara aplikasi lain, membisukan media asli, lalu memutar hasil olahan. */
public class CaptureService extends Service {
    static volatile boolean running;
    private MediaProjection projection;

    /** Mengembalikan volume media yang dibisukan. */
    static void restoreVolume(Context c) {
        SharedPreferences p = Store.prefs(c);
        int old = p.getInt("oldMedia", -1);
        if (old < 0) return;
        try { c.getSystemService(AudioManager.class).setStreamVolume(AudioManager.STREAM_MUSIC, old, 0); }
        catch (SecurityException ignored) {}
        p.edit().remove("oldMedia").apply();
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null || "stop".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("mix", "Meja Mix 16", NotificationManager.IMPORTANCE_LOW));
        PendingIntent halt = PendingIntent.getService(this, 1,
                new Intent(this, CaptureService.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification note = new Notification.Builder(this, "mix")
                .setContentTitle("Meja Mix 16 sedang mengolah suara")
                .setContentText("Ketuk untuk berhenti")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentIntent(halt).build();
        try {
            startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
            projection = manager.getMediaProjection(intent.getIntExtra("code", 0), intent.getParcelableExtra("data"));
            projection.registerCallback(new MediaProjection.Callback() {
                @Override public void onStop() { stopSelf(); }
            }, new Handler(Looper.getMainLooper()));

            AudioPlaybackCaptureConfiguration config = new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                    .build();
            int min = AudioRecord.getMinBufferSize(48000, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            AudioRecord record = new AudioRecord.Builder()
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(48000)
                            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(min * 4)
                    .setAudioPlaybackCaptureConfig(config)
                    .build();
            record.startRecording();

            AudioManager audio = getSystemService(AudioManager.class);
            SharedPreferences p = Store.prefs(this);
            if (!p.contains("oldMedia"))
                p.edit().putInt("oldMedia", audio.getStreamVolume(AudioManager.STREAM_MUSIC)).apply();
            try {
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
                // mulai pelan demi keamanan speaker
                audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) / 3, 0);
            } catch (SecurityException ignored) {}
            running = true;
            Engine.capture(this, record);
        } catch (Exception e) {
            Engine.status = "Gagal menangkap suara: " + e.getMessage();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        if (running) Engine.stop();
        running = false;
        if (projection != null) { MediaProjection old = projection; projection = null; old.stop(); }
        restoreVolume(this);
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
