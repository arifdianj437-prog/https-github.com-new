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
    private static final int[] SLOPES = {12, 24, 48};

    private SharedPreferences p;
    private CurveView curve;
    private FaderView faders;
    private TextView power, tabL, tabR, link;
    private LinearLayout controls;
    private int side = 0;
    private float d;

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        p = EqService.prefs(this);
        d = getResources().getDisplayMetrics().density;
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        getWindow().setStatusBarColor(0xFF07090E);
        getWindow().setNavigationBarColor(0xFF07090E);

        LinearLayout root = column();
        root.setPadding(dp(12), dp(12), dp(12), dp(24));

        LinearLayout head = row(root);
        TextView title = text("EQ\u00B715  STEREO", 22, 0xFFF4F7FB);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.08f);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        power = chip("", v -> setPower(!p.getBoolean("on", false)));
        head.addView(power);

        ImageView banner = new ImageView(this);
        banner.setImageResource(R.drawable.banner);
        banner.setAdjustViewBounds(true);
        root.addView(banner, spaced(-2));

        curve = new CurveView(this);
        root.addView(curve, spaced(dp(150)));

        LinearLayout tabs = row(root);
        tabL = chip("KIRI  (L)", v -> select(0));
        tabR = chip("KANAN  (R)", v -> select(1));
        link = chip("LINK", v -> {
            p.edit().putBoolean("link", !p.getBoolean("link", true)).apply();
            paintTabs();
        });
        weighted(tabs, tabL);
        weighted(tabs, tabR);
        weighted(tabs, link);

        LinearLayout mutes = row(root);
        for (int ch = 0; ch < 2; ch++) weighted(mutes, muteButton(ch));

        faders = new FaderView(this, (band, db) -> {
            SharedPreferences.Editor e = p.edit();
            for (int ch : targets()) e.putFloat("g" + ch + "_" + band, db);
            e.apply();
            changed();
        });
        faders.setBackground(box(CARD, 14));
        root.addView(faders, spaced(dp(260)));

        LinearLayout presets = row(root);
        preset(presets, "FLAT", new float[15]);
        preset(presets, "BASS", new float[]{6, 6, 5, 4, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        preset(presets, "VOKAL", new float[]{-3, -3, -2, -1, 0, 0, 1, 2, 4, 4, 3, 1, 0, -1, -2});
        preset(presets, "TREBLE", new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 5, 6});
        preset(presets, "ROCK", new float[]{4, 4, 3, 2, 0, -1, -2, -1, 0, 1, 2, 3, 4, 4, 3});

        controls = column();
        root.addView(controls);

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

        select(0);
        setPower(p.getBoolean("on", false));
    }

    // ---------- logika ----------

    private int[] targets() { return p.getBoolean("link", true) ? new int[]{0, 1} : new int[]{side}; }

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

    private void select(int ch) {
        side = ch;
        curve.side = ch;
        faders.color = color();
        for (int b = 0; b < faders.value.length; b++) faders.value[b] = p.getFloat("g" + ch + "_" + b, 0);
        faders.invalidate();
        curve.invalidate();
        paintTabs();
        buildControls();
    }

    private int color() { return side == 0 ? AMBER : CYAN; }

    private void paintTabs() {
        boolean linked = p.getBoolean("link", true);
        style(tabL, side == 0, AMBER);
        style(tabR, side == 1, CYAN);
        style(link, linked, 0xFFF4F7FB);
    }

    // mute selalu per kanal, tidak ikut LINK
    private TextView muteButton(int ch) {
        TextView t = chip("", null);
        paintMute(t, ch);
        t.setOnClickListener(v -> {
            p.edit().putBoolean("mute" + ch, !p.getBoolean("mute" + ch, false)).apply();
            paintMute(t, ch);
            changed();
        });
        return t;
    }

    private void paintMute(TextView t, int ch) {
        boolean muted = p.getBoolean("mute" + ch, false);
        t.setText((muted ? "DIBISUKAN " : "MUTE ") + (ch == 0 ? "KIRI" : "KANAN"));
        style(t, muted, 0xFFF87171);
    }

    private void preset(LinearLayout row, String name, float[] gains) {
        TextView t = chip(name, v -> {
            SharedPreferences.Editor e = p.edit();
            for (int ch : targets())
                for (int b = 0; b < gains.length; b++) e.putFloat("g" + ch + "_" + b, gains[b]);
            e.apply();
            select(side);
            changed();
        });
        t.setTextSize(11);
        weighted(row, t);
    }

    private void buildControls() {
        controls.removeAllViews();
        String name = side == 0 ? "KIRI" : "KANAN";

        LinearLayout x = card("CROSSOVER " + name);
        filter(x, "hp", "HPF", 100);
        filter(x, "lp", "LPF", 3000);

        LinearLayout v = card("LEVEL");
        slider(v, "Volume " + name.toLowerCase(), 60, Math.round((p.getFloat("vol" + side, 0) + 24) * 2),
                n -> (n / 2f - 24) + " dB", n -> {
                    for (int ch : targets()) p.edit().putFloat("vol" + ch, n / 2f - 24).apply();
                });
        slider(v, "Preamp", 48, Math.round((p.getFloat("pre", -6) + 18) * 2),
                n -> (n / 2f - 18) + " dB", n -> p.edit().putFloat("pre", n / 2f - 18).apply());
    }

    /** Satu filter crossover: tombol nyala, kemiringan, dan frekuensi (20 Hz - 20 kHz). */
    private void filter(LinearLayout parent, String key, String label, float def) {
        LinearLayout r = row(parent);
        boolean on = p.getBoolean(key + "On" + side, false);
        int slope = p.getInt(key + "S" + side, 24);
        TextView toggle = chip(label + (on ? "  ON" : "  OFF"), v -> {
            for (int ch : targets()) p.edit().putBoolean(key + "On" + ch, !on).apply();
            buildControls();
            changed();
        });
        style(toggle, on, color());
        weighted(r, toggle);
        for (int s : SLOPES) {
            TextView t = chip(s + " dB", v -> {
                for (int ch : targets()) p.edit().putInt(key + "S" + ch, s).apply();
                buildControls();
                changed();
            });
            style(t, s == slope, color());
            weighted(r, t);
        }
        int at = (int) Math.round(Math.log(p.getFloat(key + "F" + side, def) / 20) / Math.log(1000) * 300);
        slider(parent, label + " frekuensi", 300, at, n -> Math.round(hz(n)) + " Hz", n -> {
            for (int ch : targets()) p.edit().putFloat(key + "F" + ch, hz(n)).apply();
        });
    }

    private static float hz(int n) { return (float) (20 * Math.pow(1000, n / 300.0)); }

    private void slider(LinearLayout parent, String label, int max, int at,
                        IntFunction<String> show, IntConsumer save) {
        LinearLayout r = row(parent);
        r.addView(text(label, 13, MUTE), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(show.apply(at), 13, color());
        r.addView(value);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(at);
        bar.getProgressDrawable().setTint(color());
        bar.getThumb().setTint(color());
        bar.setPadding(dp(14), dp(8), dp(14), dp(8));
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
