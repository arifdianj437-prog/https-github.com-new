package com.eq15.app;

/** Inti DLMS 2-way (Java murni). Indeks 0 = LOW (keluar kiri), 1 = HIGH (keluar kanan). */
class Dsp {
    static final int[] F = {25,40,63,100,160,250,400,630,1000,1600,2500,4000,6300,10000,16000};
    static final int PEQ = 4;
    static final double[] PEQ_F = {80, 400, 2000, 8000};

    static class Settings {
        double[][] eq = new double[2][F.length]; // [0] = kiri, [1] = kanan
        boolean eqOn = true, masterMute;
        double bassDb, midDb, trebleDb;
        double preDb, masterDb;
        double[] inDb = new double[2];
        boolean[] inMute = new boolean[2];
        int[] src = {2, 2}; // sumber tiap keluaran: 0 = L, 1 = R, 2 = L+R
        boolean[] hpOn = {false, true}, lpOn = {true, false}, hpLr = {true, true}, lpLr = {true, true};
        double[] hpF = {3000, 3000}, lpF = {3000, 3000};
        int[] hpS = {24, 24}, lpS = {24, 24};
        double[][] pF = {PEQ_F.clone(), PEQ_F.clone()}, pG = new double[2][PEQ], pQ = {{1.4,1.4,1.4,1.4},{1.4,1.4,1.4,1.4}};
        double[] gainDb = new double[2], delayMs = new double[2], limDb = {0, 0}, limRel = {120, 120};
        boolean[] mute = new boolean[2], invert = new boolean[2], limOn = new boolean[2];
    }

    static class Biquad {
        double b0 = 1, b1, b2, a1, a2, z1, z2;
        Biquad set(double nb0, double nb1, double nb2, double a0, double na1, double na2) {
            b0 = nb0 / a0; b1 = nb1 / a0; b2 = nb2 / a0; a1 = na1 / a0; a2 = na2 / a0;
            return this;
        }
        double run(double x) {
            double y = b0 * x + z1;
            z1 = b1 * x - a1 * y + z2;
            z2 = b2 * x - a2 * y;
            return y;
        }
        /** q <= 0 berarti filter orde satu. */
        Biquad filter(boolean high, double f, double q, double rate) {
            double w = 2 * Math.PI * Math.min(f, rate * 0.45) / rate;
            if (q <= 0) {
                double k = Math.tan(w / 2);
                return high ? set(1, -1, 0, k + 1, k - 1, 0) : set(k, k, 0, k + 1, k - 1, 0);
            }
            double c = Math.cos(w), al = Math.sin(w) / (2 * q), b = high ? (1 + c) / 2 : (1 - c) / 2;
            return set(b, high ? -(1 + c) : 1 - c, b, 1 + al, -2 * c, 1 - al);
        }
        /** Shelving nada (RBJ): high = treble, selain itu bass. */
        Biquad shelf(boolean high, double f, double gainDb, double rate) {
            double w = 2 * Math.PI * f / rate, c = Math.cos(w), a = Math.pow(10, gainDb / 40);
            double k = 2 * Math.sqrt(a) * Math.sin(w) / Math.sqrt(2), g = high ? -1 : 1;
            return set(a * ((a + 1) - g * (a - 1) * c + k), 2 * g * a * ((a - 1) - g * (a + 1) * c),
                    a * ((a + 1) - g * (a - 1) * c - k), (a + 1) + g * (a - 1) * c + k,
                    -2 * g * ((a - 1) + g * (a + 1) * c), (a + 1) + g * (a - 1) * c - k);
        }
        Biquad peak(double f, double gainDb, double q, double rate) {
            double w = 2 * Math.PI * Math.min(f, rate * 0.45) / rate, c = Math.cos(w), al = Math.sin(w) / (2 * q);
            double a = Math.pow(10, gainDb / 40);
            return set(1 + al * a, -2 * c, 1 - al * a, 1 + al / a, -2 * c, 1 - al / a);
        }
        double magnitude(double w) {
            double c = Math.cos(w), s = Math.sin(w), c2 = Math.cos(2 * w), s2 = Math.sin(2 * w);
            double num = Math.hypot(b0 + b1 * c + b2 * c2, b1 * s + b2 * s2);
            return num / Math.hypot(1 + a1 * c + a2 * c2, a1 * s + a2 * s2);
        }
    }

    /** Q tiap bagian. LR = dua Butterworth berorde setengahnya. 0 = orde satu. */
    static double[] qs(boolean lr, int slope) {
        int order = (lr ? slope / 2 : slope) / 6;
        int n = order / 2 + order % 2;
        double[] q = new double[lr ? n * 2 : n];
        for (int k = 0; k < order / 2; k++) q[k] = 1 / (2 * Math.sin((2 * k + 1) * Math.PI / (2 * order)));
        if (lr) for (int k = 0; k < n; k++) q[n + k] = q[k];
        return q;
    }

    /** Rantai filter satu keluaran: parametrik EQ lalu crossover. */
    static Biquad[] chain(Settings s, int c, double rate) {
        java.util.ArrayList<Biquad> list = new java.util.ArrayList<>();
        list.add(new Biquad().shelf(false, 120, s.bassDb, rate));
        list.add(new Biquad().peak(1000, s.midDb, 0.7, rate));
        list.add(new Biquad().shelf(true, 8000, s.trebleDb, rate));
        for (int i = 0; i < PEQ; i++) list.add(new Biquad().peak(s.pF[c][i], s.pG[c][i], s.pQ[c][i], rate));
        if (s.hpOn[c]) for (double q : qs(s.hpLr[c], s.hpS[c])) list.add(new Biquad().filter(true, s.hpF[c], q, rate));
        if (s.lpOn[c]) for (double q : qs(s.lpLr[c], s.lpS[c])) list.add(new Biquad().filter(false, s.lpF[c], q, rate));
        return list.toArray(new Biquad[0]);
    }

    static double responseDb(Biquad[] chain, double f) {
        double m = 1;
        for (Biquad b : chain) m *= b.magnitude(2 * Math.PI * f / 48000);
        return Math.max(-90, 20 * Math.log10(m + 1e-12));
    }

    private final int rate;
    private final Biquad[][] eq = new Biquad[2][F.length];
    private Biquad[][] out = new Biquad[2][0];
    private final double[][] ring;
    private final double[] gain = new double[2], thr = {1, 1}, rel = new double[2], reduce = {1, 1};
    private final int[] delay = new int[2];
    private int pos;
    private boolean eqOn;
    private final double[] in = new double[2];
    private final int[] src = new int[2];
    private double pre;

    Dsp(int rate) {
        this.rate = rate;
        ring = new double[2][rate / 10 + 2]; // sampai 100 ms
        for (int c = 0; c < 2; c++) for (int i = 0; i < F.length; i++) eq[c][i] = new Biquad();
    }

    void set(Settings s) {
        for (int i = 0; i < 2; i++) {
            in[i] = s.inMute[i] ? 0 : Math.pow(10, s.inDb[i] / 20);
            src[i] = s.src[i];
        }
        eqOn = s.eqOn;
        pre = Math.pow(10, s.preDb / 20);
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < F.length; i++) eq[c][i].peak(F[i], s.eq[c][i], 2.15, rate);
            Biquad[] next = chain(s, c, rate);
            if (next.length == out[c].length) // pertahankan status agar tidak berbunyi klik
                for (int i = 0; i < next.length; i++) { next[i].z1 = out[c][i].z1; next[i].z2 = out[c][i].z2; }
            out[c] = next;
            gain[c] = s.mute[c] || s.masterMute ? 0
                    : Math.pow(10, (s.gainDb[c] + s.masterDb) / 20) * (s.invert[c] ? -1 : 1);
            thr[c] = s.limOn[c] ? Math.pow(10, s.limDb[c] / 20) : 1;
            rel[c] = 1 - Math.exp(-1000 / (s.limRel[c] * rate));
            delay[c] = (int) Math.max(0, Math.min(ring[c].length - 1, Math.round(s.delayMs[c] * rate / 1000)));
        }
    }

    /** Proses satu frame stereo, hasil ditulis ke result[0] (LOW) dan result[1] (HIGH). */
    void process(double left, double right, double[] result) {
        int len = ring[0].length;
        // EQ kiri dan kanan bekerja pada masukan, sebelum digabung ke mono
        if (eqOn) {
            for (Biquad b : eq[0]) left = b.run(left);
            for (Biquad b : eq[1]) right = b.run(right);
        }
        left *= in[0];
        right *= in[1];
        for (int c = 0; c < 2; c++) {
            double x = (src[c] == 0 ? left : src[c] == 1 ? right : (left + right) / 2) * pre;
            for (Biquad b : out[c]) x = b.run(x);
            ring[c][pos] = x;
            double y = ring[c][(pos - delay[c] + len) % len] * gain[c];
            double need = Math.abs(y) > thr[c] ? thr[c] / Math.abs(y) : 1;
            reduce[c] = need < reduce[c] ? need : reduce[c] + (need - reduce[c]) * rel[c];
            result[c] = y * reduce[c];
        }
        pos = (pos + 1) % len;
    }

    /** Pengurangan limiter saat ini dalam dB (0 = tidak bekerja). */
    double limiting(int c) { return -20 * Math.log10(reduce[c]); }
}
