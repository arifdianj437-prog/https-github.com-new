package com.eq15.mix;

/** Mesin mixer stereo (Java murni): HPF/LPF, EQ 16 band, PEQ 5 titik, solo, gate, compressor, delay, limiter. */
class Dsp {
    static final double[] F = {20,31.5,50,80,125,200,315,500,800,1250,2000,3150,5000,8000,12500,18000};
    static final double[] PF = {60,250,1000,4000,12000};
    static final double BAND_Q = 2.15;

    static class Settings {
        double[] band = new double[16], pf = PF.clone(), pg = new double[5], pq = {0.7,1.4,1.4,1.4,0.7};
        boolean[] mute = new boolean[16], solo = new boolean[16];
        double[] master = new double[2], delayMs = new double[2];
        boolean[] masterMute = new boolean[2];
        boolean hpOn, lpOn, gateOn, compOn, limOn = true, peqOn = true;
        double hpF = 80, lpF = 12000, gateDb = -50, compDb = -18, ratio = 3, release = 150, makeup = 0, limDb = -1;
    }

    static final class Biquad {
        double b0 = 1, b1, b2, a1, a2, z1, z2;
        Biquad set(double n0, double n1, double n2, double a0, double m1, double m2) {
            b0 = n0 / a0; b1 = n1 / a0; b2 = n2 / a0; a1 = m1 / a0; a2 = m2 / a0;
            return this;
        }
        double run(double x) {
            double y = b0 * x + z1;
            z1 = b1 * x - a1 * y + z2;
            z2 = b2 * x - a2 * y;
            return y;
        }
        /** type: 0 peak, 1 low shelf, 2 high shelf, 3 HPF, 4 LPF, 5 bandpass. */
        Biquad make(int type, double f, double q, double db, double rate) {
            double w = 2 * Math.PI * Math.min(f, rate * 0.45) / rate, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            double a = Math.pow(10, db / 40), k = 2 * Math.sqrt(a) * al;
            switch (type) {
                case 0: return set(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a);
                case 1: return set(a * ((a + 1) - (a - 1) * c + k), 2 * a * ((a - 1) - (a + 1) * c), a * ((a + 1) - (a - 1) * c - k),
                        (a + 1) + (a - 1) * c + k, -2 * ((a - 1) + (a + 1) * c), (a + 1) + (a - 1) * c - k);
                case 2: return set(a * ((a + 1) + (a - 1) * c + k), -2 * a * ((a - 1) + (a + 1) * c), a * ((a + 1) + (a - 1) * c - k),
                        (a + 1) - (a - 1) * c + k, 2 * ((a - 1) - (a + 1) * c), (a + 1) - (a - 1) * c - k);
                case 3: return set((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + al, -2 * c, 1 - al);
                case 4: return set((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + al, -2 * c, 1 - al);
                default: return set(al, 0, -al, 1 + al, -2 * c, 1 - al);
            }
        }
        double magnitude(double w) {
            double c = Math.cos(w), s = Math.sin(w), c2 = Math.cos(2 * w), s2 = Math.sin(2 * w);
            return Math.hypot(b0 + b1 * c + b2 * c2, b1 * s + b2 * s2) / Math.hypot(1 + a1 * c + a2 * c2, a1 * s + a2 * s2);
        }
    }

    /** Filter nada yang membentuk kurva di layar: HPF, LPF, 16 band, PEQ. */
    private static void design(Settings s, Biquad[] t, double rate) {
        for (int i = 0; i < 2; i++) {
            t[i] = t[i] == null ? new Biquad() : t[i];
            t[2 + i] = t[2 + i] == null ? new Biquad() : t[2 + i];
            if (s.hpOn) t[i].make(3, s.hpF, 0.7071, 0, rate); else t[i].set(1, 0, 0, 1, 0, 0);
            if (s.lpOn) t[2 + i].make(4, s.lpF, 0.7071, 0, rate); else t[2 + i].set(1, 0, 0, 1, 0, 0);
        }
        for (int i = 0; i < 16; i++) {
            if (t[4 + i] == null) t[4 + i] = new Biquad();
            t[4 + i].make(0, F[i], BAND_Q, s.mute[i] ? -24 : s.band[i], rate);
        }
        for (int i = 0; i < 5; i++) {
            if (t[20 + i] == null) t[20 + i] = new Biquad();
            t[20 + i].make(i == 0 ? 1 : i == 4 ? 2 : 0, s.pf[i], s.pq[i], s.peqOn ? s.pg[i] : 0, rate);
        }
    }

    static double[] curve(Settings s, double[] freqs) {
        Biquad[] t = new Biquad[25];
        design(s, t, 48000);
        double[] db = new double[freqs.length];
        for (int k = 0; k < freqs.length; k++) {
            double m = 1;
            for (Biquad b : t) m *= b.magnitude(2 * Math.PI * freqs[k] / 48000);
            db[k] = 20 * Math.log10(m + 1e-9);
        }
        return db;
    }

    private final int rate;
    private final Biquad[][] tone = new Biquad[2][25];
    private final Biquad[][] solo = new Biquad[2][16];
    private final Biquad[] analyse = new Biquad[16];
    private final double[][] ring;
    private final double[] out = new double[2], gain = new double[2];
    private final int[] delay = new int[2];
    private Settings s = new Settings();
    private double env, gate = 1, limit = 1, attack, release;
    private boolean anySolo;
    private int pos;
    /** Puncak tiap band (masukan) sejak terakhir dibaca. */
    final float[] bandPeak = new float[16];

    Dsp(int rate) {
        this.rate = rate;
        ring = new double[2][rate / 10 + 2];
        for (int i = 0; i < 16; i++) {
            analyse[i] = new Biquad().make(5, F[i], BAND_Q, 0, rate);
            for (int c = 0; c < 2; c++) solo[c][i] = new Biquad().make(5, F[i], BAND_Q, 0, rate);
        }
    }

    void set(Settings next) {
        s = next;
        anySolo = false;
        for (boolean b : s.solo) anySolo |= b;
        attack = 1 - Math.exp(-1.0 / (0.01 * rate));
        release = 1 - Math.exp(-1000.0 / (s.release * rate));
        for (int c = 0; c < 2; c++) {
            design(s, tone[c], rate);
            gain[c] = s.masterMute[c] ? 0 : Math.pow(10, s.master[c] / 20);
            delay[c] = (int) Math.max(0, Math.min(ring[c].length - 1, Math.round(s.delayMs[c] * rate / 1000)));
        }
    }

    double[] process(double left, double right) {
        double mono = (left + right) / 2;
        for (int i = 0; i < 16; i++) bandPeak[i] = Math.max(bandPeak[i], (float) Math.abs(analyse[i].run(mono)));
        double[] x = out;
        x[0] = left;
        x[1] = right;
        for (int c = 0; c < 2; c++) {
            for (Biquad b : tone[c]) x[c] = b.run(x[c]);
            if (anySolo) {
                double sum = 0;
                for (int i = 0; i < 16; i++) {
                    double y = solo[c][i].run(x[c]);
                    if (s.solo[i]) sum += y;
                }
                x[c] = sum;
            }
        }
        // gate dan compressor memakai detektor gabungan agar citra stereo tetap
        double level = Math.max(Math.abs(x[0]), Math.abs(x[1]));
        env += (level - env) * (level > env ? attack : release);
        double db = 20 * Math.log10(env + 1e-9);
        double want = s.gateOn && db < s.gateDb ? 0 : 1;
        gate += (want - gate) * (want > gate ? attack : release);
        double g = gate;
        if (s.compOn) {
            double over = Math.max(0, db - s.compDb);
            g *= Math.pow(10, (s.makeup - over * (1 - 1 / s.ratio)) / 20);
        }
        int len = ring[0].length;
        for (int c = 0; c < 2; c++) {
            ring[c][pos] = x[c] * g;
            x[c] = ring[c][(pos - delay[c] + len) % len] * gain[c];
        }
        pos = (pos + 1) % len;
        double ceiling = s.limOn ? Math.pow(10, s.limDb / 20) : 1;
        double peak = Math.max(Math.abs(x[0]), Math.abs(x[1]));
        double need = peak > ceiling ? ceiling / peak : 1;
        limit = need < limit ? need : limit + (need - limit) * release;
        x[0] *= limit;
        x[1] *= limit;
        return x;
    }
}
