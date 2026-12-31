package com.eq15.mix;

import android.content.Context;
import android.content.SharedPreferences;

class Store {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("mix", Context.MODE_PRIVATE); }

    static Dsp.Settings load(Context context) {
        SharedPreferences p = prefs(context);
        Dsp.Settings s = new Dsp.Settings();
        for (int i = 0; i < 16; i++) {
            s.band[i] = p.getFloat("b" + i, 0);
            s.mute[i] = p.getBoolean("m" + i, false);
            s.solo[i] = p.getBoolean("s" + i, false);
        }
        for (int i = 0; i < 5; i++) {
            s.pf[i] = p.getFloat("pf" + i, (float) s.pf[i]);
            s.pg[i] = p.getFloat("pg" + i, 0);
            s.pq[i] = p.getFloat("pq" + i, (float) s.pq[i]);
        }
        for (int c = 0; c < 2; c++) {
            s.master[c] = p.getFloat("master" + c, -6);
            s.masterMute[c] = p.getBoolean("masterM" + c, false);
            s.delayMs[c] = p.getFloat("delay" + c, 0);
        }
        s.peqOn = p.getBoolean("peqOn", true);
        s.hpOn = p.getBoolean("hpOn", false);
        s.lpOn = p.getBoolean("lpOn", false);
        s.gateOn = p.getBoolean("gateOn", false);
        s.compOn = p.getBoolean("compOn", false);
        s.limOn = p.getBoolean("limOn", true);
        s.hpF = p.getFloat("hpF", 80);
        s.lpF = p.getFloat("lpF", 12000);
        s.gateDb = p.getFloat("gateDb", -50);
        s.compDb = p.getFloat("compDb", -18);
        s.ratio = p.getFloat("ratio", 3);
        s.release = p.getFloat("release", 150);
        s.makeup = p.getFloat("makeup", 0);
        s.limDb = p.getFloat("limDb", -1);
        return s;
    }
}
