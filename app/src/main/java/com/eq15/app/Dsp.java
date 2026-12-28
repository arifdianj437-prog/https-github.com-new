package com.eq15.app;

/** Inti DLMS 2-way (Java murni): EQ 15 band, crossover Linkwitz-Riley, gain, mute, fase, delay. */
class Dsp {
    static final int[] F = {25,40,63,100,160,250,400,630,1000,1600,2500,4000,6300,10000,16000};

    static class Settings {
        double[] eq = new double[F.length];
        double preDb;
        boolean mono = true;
        // indeks 0 = LOW (keluar kiri), 1 = HIGH (keluar kanan)
        boolean[] hpOn = {false, true}, lpOn = {true, false}, mute = new boolean[2], invert = new boolean[2];
        double[] hpF = {3000, 3000}, lpF = {3000, 3000}, gainDb = new double[2], delayMs = new double[2];
        int[] hpS = {24, 24}, lpS = {24, 24};
    }

    private static class Biquad {
        double b0 = 1, b1, b2, a1, a2, z1, z2;
        void set(double nb0, double nb1, double nb2, double a0, double na1, double na2) {
            b0 = nb0 / a0; b1 = nb1 / a0; b2 = nb2 / a0; a1 = na1 / a0; a2 = na2 / a0;
        }
        double run(double x) {
            double y = b0 * x + z1;
            z1 = b1 * x - a1 * y + z2;
            z2 = b2 * x - a2 * y;
            return y;
        }
        void filter(boolean high, double f, double q, double rate) {
            double w = 2 * Math.PI * Math.min(f, rate * 0.45) / rate, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            double b = high ? (1 + c) / 2 : (1 - c) / 2;
            set(b, high ? -(1 + c) : 1 - c, b, 1 + al, -2 * c, 1 - al);
        }
        void peak(double f, double gainDb, double rate) {
            double w = 2 * Math.PI * Math.min(f, rate * 0.45) / rate, c = Math.cos(w), al = Math.sin(w) / (2 * 2.15);
            double a = Math.pow(10, gainDb / 40);
            set(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a);
        }
    }

    private final int rate;
    private final Biquad[][] eq = new Biquad[2][F.length];
    private final Biquad[][] hp = new Biquad[2][4], lp = new Biquad[2][4];
    private final int[] hpN = new int[2], lpN = new int[2], delay = new int[2];
    private final double[] gain = new double[2];
    private final double[][] ring;
    private int pos;
    private boolean mono;
    private double pre;

    Dsp(int rate) {
        this.rate = rate;
        ring = new double[2][rate / 10 + 2]; // sampai 100 ms
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < F.length; i++) eq[c][i] = new Biquad();
            for (int i = 0; i < 4; i++) { hp[c][i] = new Biquad(); lp[c][i] = new Biquad(); }
        }
    }

    /** Susunan Q Linkwitz-Riley untuk 12, 24, dan 48 dB per oktaf. */
    private static double[] qs(int slope) {
        if (slope == 12) return new double[]{0.5};
        if (slope == 48) return new double[]{0.5411961, 1.3065630, 0.5411961, 1.3065630};
        return new double[]{0.7071068, 0.7071068};
    }

    void set(Settings s) {
        mono = s.mono;
        pre = Math.pow(10, s.preDb / 20);
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < F.length; i++) eq[c][i].peak(F[i], s.eq[i], rate);
            double[] h = qs(s.hpS[c]), l = qs(s.lpS[c]);
            hpN[c] = s.hpOn[c] ? h.length : 0;
            lpN[c] = s.lpOn[c] ? l.length : 0;
            for (int i = 0; i < hpN[c]; i++) hp[c][i].filter(true, s.hpF[c], h[i], rate);
            for (int i = 0; i < lpN[c]; i++) lp[c][i].filter(false, s.lpF[c], l[i], rate);
            gain[c] = s.mute[c] ? 0 : Math.pow(10, s.gainDb[c] / 20) * (s.invert[c] ? -1 : 1);
            delay[c] = (int) Math.max(0, Math.min(ring[c].length - 1, Math.round(s.delayMs[c] * rate / 1000)));
        }
    }

    /** Proses satu frame stereo, hasil ditulis ke out[0] (LOW) dan out[1] (HIGH). */
    void process(double left, double right, double[] out) {
        int len = ring[0].length;
        for (int c = 0; c < 2; c++) {
            double x = (mono ? (left + right) / 2 : (c == 0 ? left : right)) * pre;
            for (Biquad b : eq[c]) x = b.run(x);
            for (int i = 0; i < hpN[c]; i++) x = hp[c][i].run(x);
            for (int i = 0; i < lpN[c]; i++) x = lp[c][i].run(x);
            ring[c][pos] = x;
            out[c] = Math.max(-1, Math.min(1, ring[c][(pos - delay[c] + len) % len] * gain[c]));
        }
        pos = (pos + 1) % len;
    }
}
