package com.eq15.app;

import android.app.*;
import android.content.*;
import android.media.audiofx.DynamicsProcessing;
import android.os.IBinder;
import android.widget.Toast;

public class EqService extends Service {
    static final int[] F = Dsp.F;
    static final int XN = 96; // jumlah titik kurva PEQ + crossover
    static EqService running;
    private DynamicsProcessing dp;

    @Override public int onStartCommand(Intent i, int flags, int id) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("eq", "Equalizer", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, DlmsActivity.class), PendingIntent.FLAG_IMMUTABLE);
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
            Store.prefs(this).edit().putBoolean("on", false).apply();
            stopSelf();
        }
        return START_STICKY;
    }

    /** Delay dan balik fase tidak tersedia pada efek global Android; sisanya diterapkan. */
    void apply() {
        if (dp == null) return;
        Dsp.Settings s = Store.load(this);
        for (int ch = 0; ch < 2; ch++) {
            DynamicsProcessing.Eq eq = new DynamicsProcessing.Eq(true, true, F.length);
            for (int b = 0; b < F.length; b++) {
                float top = b < F.length - 1 ? (float) Math.sqrt((double) F[b] * F[b + 1]) : 20000f;
                eq.setBand(b, new DynamicsProcessing.EqBand(true, top, s.eqOn ? (float) s.eq[ch][b] : 0));
            }
            dp.setPreEqByChannelIndex(ch, eq);

            Dsp.Biquad[] chain = Dsp.chain(s, ch, 48000);
            DynamicsProcessing.Eq x = new DynamicsProcessing.Eq(true, true, XN);
            for (int b = 0; b < XN; b++) {
                double top = 20 * Math.pow(1000, (b + 1.0) / XN);
                double mid = 20 * Math.pow(1000, (b + 0.5) / XN);
                x.setBand(b, new DynamicsProcessing.EqBand(true, (float) top, (float) Dsp.responseDb(chain, mid)));
            }
            dp.setPostEqByChannelIndex(ch, x);
            dp.setInputGainbyChannel(ch, s.mute[ch] || s.masterMute || s.inMute[ch] ? -120f
                    : (float) (s.preDb + s.gainDb[ch] + s.masterDb + s.inDb[ch]));
            dp.setLimiterByChannelIndex(ch, new DynamicsProcessing.Limiter(true, s.limOn[ch], ch,
                    1, (float) s.limRel[ch], 20, (float) s.limDb[ch], 0));
        }
    }

    @Override public void onDestroy() {
        if (dp != null) { dp.release(); dp = null; }
        running = null;
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
