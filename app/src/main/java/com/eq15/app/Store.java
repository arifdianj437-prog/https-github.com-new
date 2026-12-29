package com.eq15.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Map;

/** Semua pengaturan disimpan di SharedPreferences. */
class Store {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("eq", Context.MODE_PRIVATE); }

    static Dsp.Settings load(Context context) {
        SharedPreferences p = prefs(context);
        Dsp.Settings s = new Dsp.Settings();
        for (int c = 0; c < 2; c++)
            for (int b = 0; b < Dsp.F.length; b++) s.eq[c][b] = p.getFloat("g" + c + "_" + b, 0);
        s.eqOn = p.getBoolean("eqOn", true);
        s.bassDb = p.getFloat("bass", 0);
        s.midDb = p.getFloat("mid", 0);
        s.trebleDb = p.getFloat("treble", 0);
        s.masterDb = p.getFloat("master", 0);
        s.masterMute = p.getBoolean("masterM", false);
        for (int c = 0; c < 2; c++) {
            s.inDb[c] = p.getFloat("inG" + c, 0);
            s.inMute[c] = p.getBoolean("inM" + c, false);
            s.src[c] = p.getInt("src" + c, p.getBoolean("mono", true) ? 2 : c);
        }
        s.preDb = p.getFloat("pre", -6);
        for (int c = 0; c < 2; c++) {
            s.hpOn[c] = p.getBoolean("hpOn" + c, c == 1);
            s.lpOn[c] = p.getBoolean("lpOn" + c, c == 0);
            s.hpLr[c] = p.getBoolean("hpLr" + c, true);
            s.lpLr[c] = p.getBoolean("lpLr" + c, true);
            s.hpF[c] = p.getFloat("hpF" + c, 3000);
            s.lpF[c] = p.getFloat("lpF" + c, 3000);
            s.hpS[c] = p.getInt("hpS" + c, 24);
            s.lpS[c] = p.getInt("lpS" + c, 24);
            for (int i = 0; i < Dsp.PEQ; i++) {
                s.pF[c][i] = p.getFloat("pF" + c + "_" + i, (float) Dsp.PEQ_F[i]);
                s.pG[c][i] = p.getFloat("pG" + c + "_" + i, 0);
                s.pQ[c][i] = p.getFloat("pQ" + c + "_" + i, 1.4f);
            }
            s.gainDb[c] = p.getFloat("vol" + c, 0);
            s.delayMs[c] = p.getFloat("delay" + c, 0);
            s.mute[c] = p.getBoolean("mute" + c, false);
            s.invert[c] = p.getBoolean("inv" + c, false);
            s.limOn[c] = p.getBoolean("limOn" + c, false);
            s.limDb[c] = p.getFloat("limDb" + c, 0);
            s.limRel[c] = p.getFloat("limRel" + c, 120);
        }
        return s;
    }

    /** Menyalin seluruh pengaturan (kecuali status aktif) dari satu tempat ke tempat lain. */
    static void copy(SharedPreferences from, SharedPreferences to) {
        boolean on = to.getBoolean("on", false);
        SharedPreferences.Editor e = to.edit().clear();
        for (Map.Entry<String, ?> x : from.getAll().entrySet()) {
            Object v = x.getValue();
            if (v instanceof Float) e.putFloat(x.getKey(), (Float) v);
            else if (v instanceof Integer) e.putInt(x.getKey(), (Integer) v);
            else if (v instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) v);
        }
        e.putBoolean("on", on).apply();
    }
}
