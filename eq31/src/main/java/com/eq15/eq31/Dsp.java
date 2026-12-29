package com.eq15.eq31;

/** EQ 31 band per kanal, gain, mute, dan delay (Java murni). Kanal 0 = kiri, 1 = kanan. */
class Dsp {
    static final double[] F = {20,25,31.5,40,50,63,80,100,125,160,200,250,315,400,500,630,800,1000,1250,1600,
            2000,2500,3150,4000,5000,6300,8000,10000,12500,16000,20000};
    static final double Q = 4.32; // lebar 1/3 oktaf

    static class Settings {
        double[][] eq = new double[2][F.length];
        double preDb;
        double[] gainDb = new double[2], delayMs = new double[2];
        boolean[] mute = new boolean[2];
        boolean bypass;
    }

    /** Koefisien peaking: b0, b1, b2, a1, a2. */
    static double[] peak(double f, double gainDb, double rate) {
        double w = 2 * Math.PI * Math.min(f, rate * 0.45) / rate, c = Math.cos(w), al = Math.sin(w) / (2 * Q);
        double a = Math.pow(10, gainDb / 40), a0 = 1 + al / a;
        return new double[]{(1 + al * a) / a0, -2 * c / a0, (1 - al * a) / a0, -2 * c / a0, (1 - al / a) / a0};
    }

    static double responseDb(double[] eq, double f) {
        double w = 2 * Math.PI * f / 48000, m = 1;
        for (int i = 0; i < F.length; i++) {
            if (eq[i] == 0) continue;
            double[] k = peak(F[i], eq[i], 48000);
            double num = Math.hypot(k[0] + k[1] * Math.cos(w) + k[2] * Math.cos(2 * w), k[1] * Math.sin(w) + k[2] * Math.sin(2 * w));
            double den = Math.hypot(1 + k[3] * Math.cos(w) + k[4] * Math.cos(2 * w), k[3] * Math.sin(w) + k[4] * Math.sin(2 * w));
            m *= num / den;
        }
        return 20 * Math.log10(m);
    }

    private final int rate;
    private final double[][][] k = new double[2][F.length][];
    private final double[][][] z = new double[2][F.length][2];
    private final double[][] ring;
    private final double[] gain = new double[2];
    private final int[] delay = new int[2];
    private boolean bypass;
    private int pos;

    Dsp(int rate) {
        this.rate = rate;
        ring = new double[2][rate / 10 + 2]; // sampai 100 ms
    }

    void set(Settings s) {
        bypass = s.bypass;
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < F.length; i++) k[c][i] = peak(F[i], s.eq[c][i], rate);
            gain[c] = s.mute[c] ? 0 : Math.pow(10, (s.gainDb[c] + (s.bypass ? 0 : s.preDb)) / 20);
            delay[c] = (int) Math.max(0, Math.min(ring[c].length - 1, Math.round(s.delayMs[c] * rate / 1000)));
        }
    }

    double process(int c, double x) {
        if (!bypass) {
            for (int i = 0; i < F.length; i++) {
                double[] q = k[c][i], h = z[c][i];
                double y = q[0] * x + h[0];
                h[0] = q[1] * x - q[3] * y + h[1];
                h[1] = q[2] * x - q[4] * y;
                x = y;
            }
        }
        ring[c][pos] = x;
        int len = ring[c].length;
        double out = ring[c][(pos - delay[c] + len) % len] * gain[c];
        return Math.max(-1, Math.min(1, out));
    }

    /** Dipanggil sekali setelah kedua kanal diproses. */
    void next() { pos = (pos + 1) % ring[0].length; }
}
