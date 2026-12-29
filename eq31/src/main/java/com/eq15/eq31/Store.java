package com.eq15.eq31;

import android.content.Context;
import android.content.SharedPreferences;

class Store {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("eq31", Context.MODE_PRIVATE); }

    static Dsp.Settings load(Context context) {
        SharedPreferences p = prefs(context);
        Dsp.Settings s = new Dsp.Settings();
        s.preDb = p.getFloat("pre", -6);
        s.bypass = p.getBoolean("bypass", false);
        for (int c = 0; c < 2; c++) {
            for (int i = 0; i < Dsp.F.length; i++) s.eq[c][i] = p.getFloat("g" + c + "_" + i, 0);
            s.gainDb[c] = p.getFloat("vol" + c, 0);
            s.delayMs[c] = p.getFloat("delay" + c, 0);
            s.mute[c] = p.getBoolean("mute" + c, false);
        }
        return s;
    }
}
