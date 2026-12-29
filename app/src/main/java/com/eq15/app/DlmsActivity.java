package com.eq15.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;
import java.util.function.*;

public class DlmsActivity extends Activity {
    private static final int AMBER = 0xFFFFB020, CYAN = 0xFF22D3EE, GREEN = 0xFF4ADE80, PURPLE = 0xFFC084FC,
            RED = 0xFFF87171, WHITE = 0xFFF4F7FB, CARD = 0xCC121722, MUTE = 0xFF8B96AB;
    private static final String[] TABS = {"MIXER", "EQ", "LOW", "HIGH", "PLAYER", "PRESET"};

    private SharedPreferences p;
    private CurveView curve;
    private TextView power;
    private LinearLayout page;
    private final TextView[] tabs = new TextView[6];
    private int tab = 0, band = 0, side = 0;
    private float d;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MixerView mixer;
    private final Runnable tick = new Runnable() {
        public void run() {
            if (mixer != null) mixer.invalidate();
            handler.postDelayed(this, 50);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        p = Store.prefs(this);
        d = getResources().getDisplayMetrics().density;
        if (state != null) { tab = state.getInt("tab"); band = state.getInt("band"); side = state.getInt("side"); }
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        getWindow().setStatusBarColor(0xFF07090E);
        getWindow().setNavigationBarColor(0xFF07090E);
        getWindow().setBackgroundDrawableResource(R.drawable.wallpaper);

        LinearLayout root = column();
        root.setPadding(dp(12), dp(12), dp(12), dp(24));

        LinearLayout head = row(root);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        head.addView(logo, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = text("  DLMS MINI\n  2-WAY PROCESSOR", 17, WHITE);
        title.setLetterSpacing(0.08f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        power = chip("", v -> {
            boolean on = !p.getBoolean("on", false);
            if (on) Player.stop(); // jangan diolah dua kali
            setPower(on);
        });
        head.addView(power);

        TextView open = chip("\u25B6  BUKA GOTUBE", v -> {
            Player.stop();
            setPower(true);
            openGoTube();
        });
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{AMBER, CYAN});
        g.setCornerRadius(dp(30));
        open.setBackground(g);
        open.setTextColor(0xFF07090E);
        open.setTextSize(17);
        root.addView(open, spaced(dp(56)));

        curve = new CurveView(this);
        root.addView(curve, spaced(dp(200)));

        LinearLayout bar = row(root);
        bar.setBackground(box(0xE60D1118, 16));
        bar.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < TABS.length; i++) {
            final int n = i;
            tabs[i] = chip(TABS[i], v -> { tab = n; build(); });
            tabs[i].setTextSize(10);
            tabs[i].setPadding(0, dp(11), 0, dp(11));
            weighted(bar, tabs[i]);
        }
        page = column();
        root.addView(page);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);

        setPower(p.getBoolean("on", false));
        build();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        out.putInt("band", band);
        out.putInt("side", side);
    }

    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }

    @Override protected void onDestroy() {
        if (isFinishing()) Player.stop();
        super.onDestroy();
    }

    // ---------- halaman ----------

    private void build() {
        page.removeAllViews();
        mixer = null;
        int[] colors = {WHITE, GREEN, AMBER, CYAN, GREEN, WHITE};
        for (int i = 0; i < tabs.length; i++) style(tabs[i], i == tab, colors[i]);
        curve.side = tab == 1 ? side : tab == 3 ? 1 : 0;
        curve.invalidate();
        if (tab == 0) mixerPage();
        else if (tab == 1) eqPage();
        else if (tab == 4) playerPage();
        else if (tab == 5) presetPage();
        else outputPage(tab - 2, colors[tab]);
    }

    private void mixerPage() {
        LinearLayout m = card("MIXER", WHITE);
        mixer = new MixerView(this, this::changed);
        m.addView(mixer, spaced(dp(320)));
        slider(m, "Preamp", 48, Math.round((get("pre", -6) + 18) * 2), GREEN,
                n -> (n / 2f - 18) + " dB", n -> put("pre", n / 2f - 18));

        LinearLayout tone = card("TONE CONTROL", AMBER);
        LinearLayout knobs = row(tone);
        knob(knobs, "BASS", "bass", AMBER);
        knob(knobs, "MIDDLE", "mid", GREEN);
        knob(knobs, "TREBLE", "treble", CYAN);
        TextView hint = text("geser knob ke atas/bawah \u00B7 ketuk dua kali = 0 dB", 10, MUTE);
        hint.setGravity(Gravity.CENTER);
        tone.addView(hint);

        LinearLayout r = card("ROUTING (lagu dari file)", GREEN);
        source(r, 0, "LOW", AMBER);
        source(r, 1, "HIGH", CYAN);
    }

    private void knob(LinearLayout row, String label, String key, int color) {
        weighted(row, new KnobView(this, label, color, get(key, 0), v -> { put(key, v); changed(); }));
        row.getChildAt(row.getChildCount() - 1).getLayoutParams().height = dp(130);
    }

    private void source(LinearLayout parent, int ch, String name, int color) {
        LinearLayout r = row(parent);
        r.addView(text(name, 13, color), new LinearLayout.LayoutParams(dp(52), -2));
        int now = Store.load(this).src[ch];
        String[] names = {"IN L", "IN R", "L + R"};
        for (int i = 0; i < 3; i++) {
            final int n = i;
            TextView t = chip(names[i], v -> {
                p.edit().putInt("src" + ch, n).apply();
                changed();
                build();
            });
            style(t, i == now, color);
            weighted(r, t);
        }
    }

    private void eqPage() {
        LinearLayout e = card("EQ GRAFIS 15 BAND  L / R", GREEN);
        toggle(row(e), "eqOn", true, "EQ AKTIF", "EQ BYPASS", GREEN);
        LinearLayout sides = row(e);
        for (int i = 0; i < 2; i++) {
            final int n = i;
            TextView t = chip(i == 0 ? "KIRI (L)" : "KANAN (R)", v -> { side = n; build(); });
            style(t, side == i, i == 0 ? AMBER : CYAN);
            weighted(sides, t);
        }
        toggle(sides, "link", true, "LINK ON", "LINK OFF", WHITE);
        FaderView faders = new FaderView(this, (i, db) -> {
            SharedPreferences.Editor edit = p.edit();
            for (int ch : targets()) edit.putFloat("g" + ch + "_" + i, db);
            edit.apply();
            changed();
        });
        faders.color = side == 0 ? AMBER : CYAN;
        for (int i = 0; i < faders.value.length; i++) faders.value[i] = get("g" + side + "_" + i, 0);
        e.addView(faders, spaced(dp(290)));
        LinearLayout r = row(e);
        preset(r, "FLAT", new float[15]);
        preset(r, "BASS", new float[]{6, 6, 5, 4, 3, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        preset(r, "VOKAL", new float[]{-3, -3, -2, -1, 0, 0, 1, 2, 4, 4, 3, 1, 0, -1, -2});
        preset(r, "TREBLE", new float[]{0, 0, 0, 0, 0, 0, 0, 0, 0, 1, 2, 3, 4, 5, 6});
        preset(r, "ROCK", new float[]{4, 4, 3, 2, 0, -1, -2, -1, 0, 1, 2, 3, 4, 4, 3});
    }

    private void outputPage(int ch, int color) {
        LinearLayout level = card("LEVEL", color);
        LinearLayout r = row(level);
        toggle(r, "mute" + ch, false, "DIBISUKAN", "MUTE", RED);
        toggle(r, "inv" + ch, false, "FASE 180\u00B0", "FASE 0\u00B0", PURPLE);
        slider(level, "Gain", 72, Math.round((get("vol" + ch, 0) + 24) * 2), color,
                n -> (n / 2f - 24) + " dB", n -> put("vol" + ch, n / 2f - 24));

        filter(ch, "hp", "HIGH PASS (HPF)", ch == 1, color);
        filter(ch, "lp", "LOW PASS (LPF)", ch == 0, color);

        LinearLayout peq = card("PARAMETRIK EQ", color);
        LinearLayout bands = row(peq);
        for (int i = 0; i < Dsp.PEQ; i++) {
            final int n = i;
            TextView t = chip("P" + (i + 1), v -> { band = n; build(); });
            style(t, i == band, color);
            weighted(bands, t);
        }
        String k = ch + "_" + band;
        freq(peq, "Frekuensi", "pF" + k, (float) Dsp.PEQ_F[band], color);
        slider(peq, "Gain", 60, Math.round((get("pG" + k, 0) + 15) * 2), color,
                n -> (n / 2f - 15) + " dB", n -> put("pG" + k, n / 2f - 15));
        slider(peq, "Q (lebar)", 97, Math.round((get("pQ" + k, 1.4f) - 0.3f) * 10), color,
                n -> String.format(Locale.US, "%.1f", 0.3f + n / 10f), n -> put("pQ" + k, 0.3f + n / 10f));

        LinearLayout lim = card("LIMITER", color);
        toggle(row(lim), "limOn" + ch, false, "LIMITER AKTIF", "LIMITER MATI", color);
        slider(lim, "Ambang", 60, Math.round((get("limDb" + ch, 0) + 30) * 2), color,
                n -> (n / 2f - 30) + " dB", n -> put("limDb" + ch, n / 2f - 30));
        slider(lim, "Release", 99, Math.round(get("limRel" + ch, 120) / 10) - 1, color,
                n -> (n + 1) * 10 + " ms", n -> put("limRel" + ch, (n + 1) * 10));

        LinearLayout delay = card("DELAY (hanya pemutar di aplikasi)", color);
        SeekBar bar = slider(delay, "Waktu", 2500, Math.round(get("delay" + ch, 0) * 50), color,
                n -> String.format(Locale.US, "%.2f ms = %.1f cm", n / 50f, n / 50f * 34.3f),
                n -> put("delay" + ch, n / 50f));
        LinearLayout steps = row(delay);
        for (int step : new int[]{-50, -5, -1, 1, 5, 50})
            weighted(steps, chip((step > 0 ? "+" : "") + String.valueOf(step / 50f),
                    v -> nudge(bar, step)));
    }

    /** Panel filter: saklar, tipe, kemiringan, dan frekuensi besar di tengah. */
    private void filter(int ch, String key, String title, boolean defOn, int color) {
        boolean on = p.getBoolean(key + "On" + ch, defOn);
        boolean lr = p.getBoolean(key + "Lr" + ch, true);
        int slope = p.getInt(key + "S" + ch, 24);
        LinearLayout c = column();
        c.setBackground(glass(color));
        c.setPadding(dp(14), dp(12), dp(14), dp(14));
        page.addView(c, spaced(-2));

        LinearLayout head = row(c);
        TextView name = text(title, 15, on ? color : MUTE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        TextView power = chip(on ? "\u25CF ON" : "\u25CB OFF", v -> {
            p.edit().putBoolean(key + "On" + ch, !on).apply();
            changed();
            build();
        });
        style(power, on, color);
        head.addView(power, new LinearLayout.LayoutParams(dp(78), -2));

        float f = get(key + "F" + ch, 3000);
        TextView big = text("", 34, on ? WHITE : MUTE);
        big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        big.setGravity(Gravity.CENTER);
        big.setText(Math.round(f) + " Hz");
        SeekBar bar = new SeekBar(this);
        bar.setMax(300);
        bar.setProgress((int) Math.round(Math.log(f / 20) / Math.log(1000) * 300));
        bar.getProgressDrawable().setTint(color);
        bar.getThumb().setTint(color);
        bar.setPadding(dp(12), dp(10), dp(12), dp(10));
        Runnable apply = () -> {
            put(key + "F" + ch, hz(bar.getProgress()));
            big.setText(Math.round(hz(bar.getProgress())) + " Hz");
            changed();
        };
        bar.setTag(apply);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int n, boolean user) { if (user) apply.run(); }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        LinearLayout tune = row(c);
        tune.addView(chip("\u2212", v -> nudge(bar, -1)), new LinearLayout.LayoutParams(dp(52), dp(48)));
        tune.addView(big, new LinearLayout.LayoutParams(0, -2, 1));
        tune.addView(chip("+", v -> nudge(bar, 1)), new LinearLayout.LayoutParams(dp(52), dp(48)));
        c.addView(bar);

        LinearLayout quick = segment(c);
        for (int q : new int[]{80, 120, 500, 1500, 3000, 5000}) {
            TextView t = chip(q < 1000 ? "" + q : (q % 1000 == 0 ? q / 1000 + "k" : q / 1000f + "k"), v -> {
                put(key + "F" + ch, q);
                changed();
                build();
            });
            style(t, Math.round(f) == q, color);
            weighted(quick, t);
        }

        c.addView(text("TIPE FILTER", 10, MUTE), spaced(-2));
        LinearLayout types = segment(c);
        for (boolean isLr : new boolean[]{true, false}) {
            TextView t = chip(isLr ? "Linkwitz-Riley" : "Butterworth", v -> {
                p.edit().putBoolean(key + "Lr" + ch, isLr)
                        .putInt(key + "S" + ch, isLr ? Math.max(12, slope / 12 * 12) : slope).apply();
                changed();
                build();
            });
            style(t, isLr == lr, color);
            weighted(types, t);
        }
        c.addView(text("KEMIRINGAN (dB per oktaf)", 10, MUTE), spaced(-2));
        LinearLayout slopes = segment(c);
        for (int sl : lr ? new int[]{12, 24, 36, 48} : new int[]{6, 12, 18, 24, 36, 48}) {
            TextView t = chip(sl + "", v -> {
                p.edit().putInt(key + "S" + ch, sl).apply();
                changed();
                build();
            });
            style(t, sl == slope, color);
            weighted(slopes, t);
        }
    }

    /** Baris tombol dalam satu wadah gelap. */
    private LinearLayout segment(LinearLayout parent) {
        LinearLayout r = row(parent);
        r.setBackground(box(0xFF090C12, 14));
        r.setPadding(dp(3), dp(3), dp(3), dp(3));
        return r;
    }

    private void presetPage() {
        LinearLayout c = card("PRESET TERSIMPAN", WHITE);
        for (int i = 1; i <= 6; i++) {
            final int n = i;
            SharedPreferences slot = getSharedPreferences("preset" + i, MODE_PRIVATE);
            LinearLayout r = row(c);
            r.addView(text("Preset " + i + (slot.getAll().isEmpty() ? "  (kosong)" : "  \u2713"), 14, WHITE),
                    new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(chip("SIMPAN", v -> {
                Store.copy(p, slot);
                toast("Disimpan ke preset " + n);
                build();
            }));
            TextView load = chip("MUAT", v -> {
                if (slot.getAll().isEmpty()) { toast("Preset masih kosong"); return; }
                Store.copy(slot, p);
                changed();
                toast("Preset " + n + " dimuat");
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.leftMargin = dp(8);
            r.addView(load, lp);
        }
        TextView reset = chip("RESET SEMUA PENGATURAN", v -> new AlertDialog.Builder(this)
                .setMessage("Kembalikan semua pengaturan ke awal?")
                .setPositiveButton("Ya", (dialog, which) -> {
                    boolean on = p.getBoolean("on", false);
                    p.edit().clear().putBoolean("on", on).apply();
                    changed();
                    build();
                })
                .setNegativeButton("Batal", null).show());
        reset.setTextColor(RED);
        c.addView(reset, spaced(-2));
    }

    private void playerPage() {
        LinearLayout play = card("PEMUTAR DLMS", GREEN);
        LinearLayout r1 = row(play);
        weighted(r1, chip("PILIH LAGU", v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 2)));
        TextView loop = chip("ULANG", null);
        style(loop, Player.repeat, GREEN);
        loop.setOnClickListener(v -> {
            Player.repeat = !Player.repeat;
            style(loop, Player.repeat, GREEN);
        });
        weighted(r1, loop);
        LinearLayout r2 = row(play);
        weighted(r2, chip("\u25B6 / \u23F8", v -> Player.paused = !Player.paused));
        weighted(r2, chip("\u25A0 STOP", v -> Player.stop()));

        LinearLayout test = card("BUNYI TES", GREEN);
        LinearLayout r3 = row(test);
        weighted(r3, chip("KLIK", v -> start(null, Player.CLICK)));
        weighted(r3, chip("PINK NOISE", v -> start(null, Player.NOISE)));
        weighted(r3, chip("SINUS", v -> start(null, Player.SINE)));
        int at = (int) Math.round(Math.log(Player.sineHz / 20) / Math.log(1000) * 300);
        slider(test, "Nada sinus", 300, at, GREEN, n -> Math.round(hz(n)) + " Hz", n -> Player.sineHz = hz(n));
    }

    // ---------- logika ----------

    /** Kanal EQ yang ikut diubah. */
    private int[] targets() { return p.getBoolean("link", true) ? new int[]{0, 1} : new int[]{side}; }

    private float get(String key, float def) { return p.getFloat(key, def); }
    private void put(String key, float value) { p.edit().putFloat(key, value).apply(); }

    private void changed() {
        Player.version++;
        curve.invalidate();
        if (EqService.running != null) EqService.running.apply();
    }

    private void setPower(boolean on) {
        p.edit().putBoolean("on", on).apply();
        Intent i = new Intent(this, EqService.class);
        if (on) startForegroundService(i); else stopService(i);
        power.setText(on ? "\u25CF GOTUBE ON" : "\u25CB GOTUBE OFF");
        power.setTextColor(on ? 0xFF07090E : MUTE);
        power.setBackground(box(on ? GREEN : CARD, 30));
    }

    private void start(android.net.Uri uri, int kind) {
        setPower(false); // efek global dimatikan agar tidak diolah dua kali
        Player.play(this, uri, kind, () -> runOnUiThread(() -> toast("Audio tidak bisa diputar")));
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (request == 2 && result == RESULT_OK && data != null && data.getData() != null)
            start(data.getData(), Player.NOISE);
    }

    // dicari lewat nama aplikasi di daftar aplikasi HP
    private void openGoTube() {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(query, 0)) {
            if (r.loadLabel(getPackageManager()).toString().replace(" ", "").equalsIgnoreCase("GoTube")) {
                startActivity(new Intent(query)
                        .setClassName(r.activityInfo.packageName, r.activityInfo.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
        }
        toast("GoTube tidak ditemukan di HP ini");
    }

    // ---------- komponen ----------

    private static float hz(int n) { return (float) (20 * Math.pow(1000, n / 300.0)); }

    private void freq(LinearLayout parent, String label, String key, float def, int color) {
        int at = (int) Math.round(Math.log(get(key, def) / 20) / Math.log(1000) * 300);
        SeekBar bar = slider(parent, label, 300, at, color, n -> Math.round(hz(n)) + " Hz", n -> put(key, hz(n)));
        LinearLayout r = row(parent);
        weighted(r, chip("\u2212", v -> nudge(bar, -1)));
        weighted(r, chip("+", v -> nudge(bar, 1)));
    }

    /** Menggeser slider lewat tombol; tag slider menyimpan aksinya. */
    private void nudge(SeekBar bar, int step) {
        bar.setProgress(bar.getProgress() + step);
        ((Runnable) bar.getTag()).run();
    }

    private SeekBar slider(LinearLayout parent, String label, int max, int at, int color,
                           IntFunction<String> show, IntConsumer save) {
        LinearLayout r = row(parent);
        r.addView(text(label, 12, MUTE), new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(show.apply(at), 13, color);
        r.addView(value);
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setProgress(at);
        bar.getProgressDrawable().setTint(color);
        bar.getThumb().setTint(color);
        bar.setPadding(dp(12), dp(8), dp(12), dp(8));
        Runnable apply = () -> {
            value.setText(show.apply(bar.getProgress()));
            save.accept(bar.getProgress());
            changed();
        };
        bar.setTag(apply);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int n, boolean user) { if (user) apply.run(); }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {}
        });
        parent.addView(bar);
        return bar;
    }

    private void toggle(LinearLayout row, String key, boolean def, String yes, String no, int color) {
        TextView t = chip("", null);
        Runnable paint = () -> {
            boolean on = p.getBoolean(key, def);
            t.setText(on ? yes : no);
            style(t, on, color);
        };
        paint.run();
        t.setOnClickListener(v -> {
            p.edit().putBoolean(key, !p.getBoolean(key, def)).apply();
            paint.run();
            changed();
        });
        weighted(row, t);
    }

    private void preset(LinearLayout row, String name, float[] gains) {
        TextView t = chip(name, v -> {
            SharedPreferences.Editor e = p.edit();
            for (int ch : targets())
                for (int i = 0; i < gains.length; i++) e.putFloat("g" + ch + "_" + i, gains[i]);
            e.apply();
            changed();
            build();
        });
        t.setTextSize(11);
        weighted(row, t);
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(float v) { return Math.round(v * d); }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    /** Kartu gradasi dengan garis tepi berwarna tipis. */
    private GradientDrawable glass(int accent) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xE61A2233, 0xE60C1019});
        g.setCornerRadius(dp(16));
        g.setStroke(dp(1), accent & 0x55FFFFFF);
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
        lp.topMargin = dp(8);
        return lp;
    }

    private LinearLayout card(String title, int color) {
        LinearLayout c = column();
        c.setBackground(glass(color));
        c.setPadding(dp(10), dp(10), dp(10), dp(10));
        TextView t = text(title, 12, color);
        t.setLetterSpacing(0.1f);
        c.addView(t);
        page.addView(c, spaced(-2));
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
        TextView t = text(s, 12, MUTE);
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
