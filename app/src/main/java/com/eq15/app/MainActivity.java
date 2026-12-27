package com.eq15.app;

import android.app.Activity;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.function.*;

public class MainActivity extends Activity {
    private static final int AMBER = 0xFFFFB020, CYAN = 0xFF22D3EE, CARD = 0xFF121722, MUTE = 0xFF8B96AB;
    private SharedPreferences p;
    private CurveView curve;
    private FaderView faders;
    private TextView power;
    private final SeekBar[] freqBar = new SeekBar[2];
    private final TextView[] freqText = new TextView[2];
    private float d;

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        p = EqService.prefs(this);
        d = getResources().getDisplayMetrics().density;
        float xo = p.getFloat("lpF0", 3000);
        p.edit().putBoolean("lpOn0", true).putBoolean("hpOn0", false)
                .putBoolean("hpOn1", true).putBoolean("lpOn1", false)
                .putFloat("lpF0", xo).putFloat("hpF1", p.getBoolean("sameXo", true) ? xo : p.getFloat("hpF1", xo)).apply();
        for (int b = 0; b < EqService.F.length; b++)
            p.edit().putFloat("g1_" + b, p.getFloat("g0_" + b, 0)).apply();
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        getWindow().setStatusBarColor(0xFF07090E);
        getWindow().setNavigationBarColor(0xFF07090E);

        LinearLayout root = column();
        root.setPadding(dp(12), dp(12), dp(12), dp(24));

        LinearLayout head = row(root);
        TextView title = text("DLMS MINI  2-WAY", 21, 0xFFF4F7FB);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        power = chip("", v -> setPower(!p.getBoolean("on", false)));
        head.addView(power);

        ImageView banner = new ImageView(this);
        banner.setImageResource(R.drawable.banner);
        banner.setAdjustViewBounds(true);
        root.addView(banner, spaced(-2));

        curve = new CurveView(this);
        root.addView(curve, spaced(dp(150)));

        // keluaran: kiri = LOW (LPF), kanan = HIGH (HPF)
        LinearLayout outs = row(root);
        outs.setBaselineAligned(false);
        weighted(outs, output(0, "LOW \u00B7 kiri", "lp", 3000, AMBER));
        weighted(outs, output(1, "HIGH \u00B7 kanan", "hp", 3000, CYAN));

        TextView same = chip("", null);
        paintSame(same);
        same.setOnClickListener(v -> {
            boolean on = !p.getBoolean("sameXo", true);
            p.edit().putBoolean("sameXo", on).apply();
            if (on) setFreq(0, freqBar[0].getProgress());
            paintSame(same);
            changed();
        });
        root.addView(same, spaced(-2));

        LinearLayout eqHead = row(root);
        eqHead.addView(text("EQ INPUT 15 BAND", 12, MUTE), new LinearLayout.LayoutParams(0, -2, 1));
        TextView flat = chip("FLAT", v -> {
            SharedPreferences.Editor e = p.edit();
            for (int b = 0; b < faders.value.length; b++) { e.putFloat("g0_" + b, 0); e.putFloat("g1_" + b, 0); faders.value[b] = 0; }
            e.apply();
            faders.invalidate();
            changed();
        });
        eqHead.addView(flat);

        faders = new FaderView(this, (band, db) -> {
            p.edit().putFloat("g0_" + band, db).putFloat("g1_" + band, db).apply();
            changed();
        });
        faders.color = 0xFF4ADE80;
        for (int b = 0; b < faders.value.length; b++) faders.value[b] = p.getFloat("g0_" + b, 0);
        faders.setBackground(box(CARD, 14));
        root.addView(faders, spaced(dp(240)));

        slider(root, "Preamp", 48, Math.round((p.getFloat("pre", -6) + 18) * 2), 0xFF4ADE80,
                n -> (n / 2f - 18) + " dB", n -> p.edit().putFloat("pre", n / 2f - 18).apply());

        TextView open = chip("\u25B6  BUKA YMUSIC", v -> openYMusic());
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{AMBER, CYAN});
        g.setCornerRadius(dp(30));
        open.setBackground(g);
        open.setTextColor(0xFF07090E);
        open.setTextSize(17);
        root.addView(open, spaced(dp(56)));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF07090E);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);

        setPower(p.getBoolean("on", false));
    }

    // ---------- logika ----------

    private void changed() {
        curve.invalidate();
        if (EqService.running != null) EqService.running.apply();
    }

    private void setPower(boolean on) {
        p.edit().putBoolean("on", on).apply();
        Intent i = new Intent(this, EqService.class);
        if (on) startForegroundService(i); else stopService(i);
        power.setText(on ? "\u25CF AKTIF" : "\u25CB MATI");
        power.setTextColor(on ? 0xFF07090E : MUTE);
        power.setBackground(box(on ? 0xFF4ADE80 : CARD, 30));
    }

    private LinearLayout output(int ch, String name, String key, float def, int color) {
        LinearLayout c = column();
        c.setBackground(box(CARD, 14));
        c.setPadding(dp(6), dp(10), dp(6), dp(10));
        TextView t = text(name, 13, color);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        c.addView(t);

        TextView mute = chip("", null);
        paintMute(mute, ch);
        mute.setOnClickListener(v -> {
            p.edit().putBoolean("mute" + ch, !p.getBoolean("mute" + ch, false)).apply();
            paintMute(mute, ch);
            changed();
        });
        c.addView(mute, spaced(-2));

        slider(c, "Gain", 60, Math.round((p.getFloat("vol" + ch, 0) + 24) * 2), color,
                n -> (n / 2f - 24) + " dB", n -> p.edit().putFloat("vol" + ch, n / 2f - 24).apply());

        int at = (int) Math.round(Math.log(p.getFloat(key + "F" + ch, def) / 20) / Math.log(1000) * 300);
        freqBar[ch] = slider(c, key.equals("lp") ? "LPF" : "HPF", 300, at, color,
                n -> Math.round(hz(n)) + " Hz", n -> setFreq(ch, n));
        freqText[ch] = (TextView) freqBar[ch].getTag();

        TextView slope = chip(p.getInt(key + "S" + ch, 24) + " dB/okt", null);
        slope.setOnClickListener(v -> {
            int now = p.getInt(key + "S" + ch, 24);
            int next = now == 12 ? 24 : now == 24 ? 48 : 12;
            p.edit().putInt(key + "S" + ch, next).apply();
            slope.setText(next + " dB/okt");
            changed();
        });
        c.addView(slope, spaced(-2));
        return c;
    }

    private void setFreq(int ch, int n) {
        boolean same = p.getBoolean("sameXo", true);
        for (int i = 0; i < 2; i++) {
            if (i != ch && !same) continue;
            p.edit().putFloat(i == 0 ? "lpF0" : "hpF1", hz(n)).apply();
            freqBar[i].setProgress(n);
            freqText[i].setText(Math.round(hz(n)) + " Hz");
        }
    }

    private void paintMute(TextView t, int ch) {
        boolean muted = p.getBoolean("mute" + ch, false);
        t.setText(muted ? "DIBISUKAN" : "MUTE");
        style(t, muted, 0xFFF87171);
    }

    private void paintSame(TextView t) {
        boolean on = p.getBoolean("sameXo", true);
        t.setText(on ? "FREKUENSI LPF = HPF" : "FREKUENSI TERPISAH");
        style(t, on, 0xFFF4F7FB);
    }

    private static float hz(int n) { return (float) (20 * Math.pow(1000, n / 300.0)); }

    private SeekBar slider(LinearLayout parent, String label, int max, int at, int color,
                           IntFunction<String> show, IntConsumer save) {
        LinearLayout r = row(parent);
        r.addView(text(label, 12, MUTE), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(show.apply(at), 12, color);
        r.addView(value);
        SeekBar bar = new SeekBar(this);
        bar.setTag(value);
        bar.setMax(max);
        bar.setProgress(at);
        bar.getProgressDrawable().setTint(color);
        bar.getThumb().setTint(color);
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int n, boolean user) {
                if (!user) return;
                value.setText(show.apply(n));
                save.accept(n);
                changed();
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        parent.addView(bar);
        return bar;
    }

    // dicari lewat nama aplikasi di daftar aplikasi HP
    private void openYMusic() {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(query, 0)) {
            if (r.loadLabel(getPackageManager()).toString().equalsIgnoreCase("YMusic")) {
                startActivity(new Intent(query)
                        .setClassName(r.activityInfo.packageName, r.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
        }
        Toast.makeText(this, "YMusic tidak ditemukan di HP ini", Toast.LENGTH_LONG).show();
    }

    // ---------- tampilan ----------

    private int dp(float v) { return Math.round(v * d); }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout l = new LinearLayout(this);
        l.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(l, spaced(-2));
        return l;
    }

    private LinearLayout.LayoutParams spaced(int height) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, height);
        lp.topMargin = dp(10);
        return lp;
    }

    private LinearLayout card(String title) {
        LinearLayout c = column();
        c.setBackground(box(CARD, 14));
        c.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView t = text(title, 12, color());
        t.setLetterSpacing(0.12f);
        c.addView(t);
        controls.addView(c, spaced(-2));
        return c;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private TextView chip(String s, View.OnClickListener l) {
        TextView t = text(s, 13, MUTE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(8), dp(11), dp(8), dp(11));
        t.setBackground(box(0xFF1C2330, 10));
        t.setOnClickListener(l);
        return t;
    }

    private void style(TextView t, boolean on, int color) {
        t.setTextColor(on ? 0xFF07090E : MUTE);
        t.setBackground(box(on ? color : 0xFF1C2330, 10));
    }

    private void weighted(LinearLayout row, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(2), 0, dp(2), 0);
        row.addView(v, lp);
    }
}
