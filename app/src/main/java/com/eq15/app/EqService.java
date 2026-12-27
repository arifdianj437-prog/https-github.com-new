package com.eq15.app;

import android.app.*;
import android.content.*;
import android.media.audiofx.DynamicsProcessing;
import android.os.IBinder;
import android.widget.Toast;

public class EqService extends Service {
    static final int[] F = {25,40,63,100,160,250,400,630,1000,1600,2500,4000,6300,10000,16000};
    static final int XN = 64; // jumlah titik untuk kurva crossover
    static EqService running;
    private DynamicsProcessing dp;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("eq", MODE_PRIVATE); }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("eq", "Equalizer", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "eq").setContentTitle("Equalizer aktif")
                .setSmallIcon(android.R.drawable.ic_media_play).setContentIntent(open).build());
        try {
            if (dp == null) {
                DynamicsProcessing.Config cfg = new DynamicsProcessing.Config.Builder(
                        DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                        2, true, F.length, false, 0, true, XN, true)
                        .setPreferredFrameDuration(40) // bingkai lebih panjang: frekuensi rendah lebih teliti
                        .build();
                dp = new DynamicsProcessing(0, 0, cfg); // sesi 0 = output seluruh HP
            }
            running = this;
            apply();
            dp.setEnabled(true);
        } catch (RuntimeException e) {
            Toast.makeText(this, "HP ini menolak equalizer global: " + e.getMessage(), Toast.LENGTH_LONG).show();
            prefs(this).edit().putBoolean("on", false).apply();
            stopSelf();
        }
        return START_STICKY;
    }

    /** Redaman crossover Linkwitz-Riley (dB) pada frekuensi f untuk kanal ch. */
    static float crossover(SharedPreferences p, int ch, double f) {
        double db = 0;
        if (p.getBoolean("hpOn" + ch, false))
            db -= 20 * Math.log10(1 + Math.pow(p.getFloat("hpF" + ch, 100) / f, p.getInt("hpS" + ch, 24) / 6.0));
        if (p.getBoolean("lpOn" + ch, false))
            db -= 20 * Math.log10(1 + Math.pow(f / p.getFloat("lpF" + ch, 3000), p.getInt("lpS" + ch, 24) / 6.0));
        return (float) Math.max(db, -80);
    }

    void apply() {
        if (dp == null) return;
        SharedPreferences p = prefs(this);
        for (int ch = 0; ch < 2; ch++) {
            DynamicsProcessing.Eq eq = new DynamicsProcessing.Eq(true, true, F.length);
            for (int b = 0; b < F.length; b++) {
                // nilai frekuensi = batas atas tiap band
                float top = b < F.length - 1 ? (float) Math.sqrt((double) F[b] * F[b + 1]) : 20000f;
                eq.setBand(b, new DynamicsProcessing.EqBand(true, top, p.getFloat("g" + ch + "_" + b, 0)));
            }
            dp.setPreEqByChannelIndex(ch, eq);

            DynamicsProcessing.Eq x = new DynamicsProcessing.Eq(true, true, XN);
            for (int b = 0; b < XN; b++) {
                double top = 20 * Math.pow(1000, (b + 1.0) / XN);
                double mid = 20 * Math.pow(1000, (b + 0.5) / XN);
                x.setBand(b, new DynamicsProcessing.EqBand(true, (float) top, crossover(p, ch, mid)));
            }
            dp.setPostEqByChannelIndex(ch, x);
            dp.setInputGainbyChannel(ch, p.getBoolean("mute" + ch, false) ? -120f
                    : p.getFloat("pre", -6) + p.getFloat("vol" + ch, 0));
        }
    }

    @Override public void onDestroy() {
        if (dp != null) { dp.release(); dp = null; }
        running = null;
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
