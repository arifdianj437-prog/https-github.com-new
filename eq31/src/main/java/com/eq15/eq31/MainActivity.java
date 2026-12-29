package com.eq15.eq31;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int AMBER = 0xFFFFB020, CYAN = 0xFF22D3EE, GREEN = 0xFF4ADE80, RED = 0xFFF87171,
            WHITE = 0xFFF4F7FB, MUTE = 0xFF8B96AB, BG = 0xFF07090E;

    private SharedPreferences p;
    private LinearLayout root;
    private GraphView graph;
    private TextView status, main;
    private float d;
    private int side = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        public void run() {
            status.setText(Engine.status);
            main.setText(CaptureService.running ? "\u25A0  MATIKAN MODE DELAY" : "\u25CF  MODE YMUSIC + DELAY");
            handler.postDelayed(this, 400);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        p = Store.prefs(this);
        d = getResources().getDisplayMetrics().density;
        if (state != null) side = state.getInt("side");
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (!CaptureService.running) CaptureService.restoreVolume(this); // bila sebelumnya terputus
        build();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("side", side);
    }

    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }

    private void build() {
        int scrollY = root == null ? 0 : ((ScrollView) root.getParent()).getScrollY();
        root = column();
        root.setPadding(dp(10), dp(10), dp(10), dp(24));

        LinearLayout head = row(root);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        head.addView(logo, new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView title = text("  EQ 31\n  STEREO \u00B7 DELAY", 17, WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLetterSpacing(0.08f);
        head.addView(title);

        main = gradient("", v -> toggleCapture());
        root.addView(main, spaced(dp(52)));
        status = text(Engine.status, 11, MUTE);
        status.setGravity(Gravity.CENTER);
        root.addView(status, spaced(-2));
        LinearLayout apps = row(root);
        weighted(apps, chip("\u25B6 BUKA YMUSIC", v -> openYMusic()));
        weighted(apps, chip("PUTAR FILE", v -> {
            if (CaptureService.running) stopService(new Intent(this, CaptureService.class));
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 2);
        }));
        weighted(apps, chip("STOP", v -> {
            stopService(new Intent(this, CaptureService.class));
            Engine.stop();
        }));

        graph = new GraphView(this);
        graph.side = side;
        root.addView(graph, spaced(dp(170)));

        LinearLayout sides = row(root);
        for (int i = 0; i < 2; i++) {
            final int n = i;
            TextView t = chip(i == 0 ? "KIRI (L)" : "KANAN (R)", v -> { side = n; build(); });
            style(t, side == i, i == 0 ? AMBER : CYAN);
            weighted(sides, t);
        }
        toggle(sides, "link", true, "LINK ON", "LINK OFF", WHITE);
        toggle(sides, "bypass", false, "BYPASS", "EQ AKTIF", RED);

        BandsView[] views = new BandsView[2];
        for (int r = 0; r < 2; r++) {
            views[r] = new BandsView(this, r == 0 ? 0 : 16, r == 0 ? 16 : 15, (band, db) -> {
                SharedPreferences.Editor e = p.edit();
                for (int ch : targets()) e.putFloat("g" + ch + "_" + band, db);
                e.apply();
                changed();
            });
            views[r].color = side == 0 ? AMBER : CYAN;
            for (int i = 0; i < Dsp.F.length; i++) views[r].value[i] = p.getFloat("g" + side + "_" + i, 0);
            root.addView(views[r], spaced(dp(200)));
        }

        LinearLayout presets = row(root);
        weighted(presets, chip("FLAT", v -> {
            SharedPreferences.Editor e = p.edit();
            for (int ch : targets()) for (int i = 0; i < Dsp.F.length; i++) e.putFloat("g" + ch + "_" + i, 0);
            e.apply();
            changed();
            build();
        }));
        for (int n = 1; n <= 3; n++) {
            final String slot = "slot" + n + "_";
            final int number = n;
            TextView t = chip("PRESET " + n, v -> loadPreset(slot, number));
            t.setOnLongClickListener(v -> {
                SharedPreferences.Editor e = p.edit().putBoolean(slot + "used", true);
                for (int ch = 0; ch < 2; ch++)
                    for (int i = 0; i < Dsp.F.length; i++) e.putFloat(slot + ch + "_" + i, p.getFloat("g" + ch + "_" + i, 0));
                e.apply();
                toast("Tersimpan di preset " + number);
                return true;
            });
            weighted(presets, t);
        }
        root.addView(text("tekan lama preset untuk menyimpan", 10, MUTE));

        for (int ch = 0; ch < 2; ch++) channel(ch);
        LinearLayout out = card(GREEN);
        slider(out, "Preamp", 48, Math.round((p.getFloat("pre", -6) + 18) * 2), GREEN,
                n -> (n / 2f - 18) + " dB", n -> p.edit().putFloat("pre", n / 2f - 18).apply());
        AudioManager audio = getSystemService(AudioManager.class);
        slider(out, "Volume mode delay", audio.getStreamMaxVolume(AudioManager.STREAM_ALARM),
                audio.getStreamVolume(AudioManager.STREAM_ALARM), GREEN, n -> "" + n, n -> {
                    try { audio.setStreamVolume(AudioManager.STREAM_ALARM, n, 0); }
                    catch (SecurityException e) { toast("Volume ditolak oleh HP"); }
                });

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
        scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private void channel(int ch) {
        int color = ch == 0 ? AMBER : CYAN;
        LinearLayout c = card(color);
        LinearLayout head = row(c);
        TextView name = text(ch == 0 ? "DELAY KIRI" : "DELAY KANAN", 14, color);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        TextView mute = chip("", null);
        Runnable paint = () -> {
            boolean m = p.getBoolean("mute" + ch, false);
            mute.setText(m ? "DIBISUKAN" : "MUTE");
            style(mute, m, RED);
        };
        paint.run();
        mute.setOnClickListener(v -> {
            p.edit().putBoolean("mute" + ch, !p.getBoolean("mute" + ch, false)).apply();
            paint.run();
            changed();
        });
        head.addView(mute, new LinearLayout.LayoutParams(dp(100), -2));

        SeekBar bar = slider(c, "Waktu", 2500, Math.round(p.getFloat("delay" + ch, 0) * 50), color,
                n -> String.format(Locale.US, "%.2f ms = %.1f cm", n / 50f, n / 50f * 34.3f),
                n -> p.edit().putFloat("delay" + ch, n / 50f).apply());
        LinearLayout steps = row(c);
        for (int step : new int[]{-50, -5, -1, 1, 5, 50})
            weighted(steps, chip((step > 0 ? "+" : "") + String.valueOf(step / 50f), v -> {
                bar.setProgress(bar.getProgress() + step);
                ((Runnable) bar.getTag()).run();
            }));
        slider(c, "Volume", 72, Math.round((p.getFloat("vol" + ch, 0) + 24) * 2), color,
                n -> (n / 2f - 24) + " dB", n -> p.edit().putFloat("vol" + ch, n / 2f - 24).apply());
    }

    // ---------- logika ----------

    private int[] targets() { return p.getBoolean("link", true) ? new int[]{0, 1} : new int[]{side}; }

    private void changed() {
        Engine.version++;
        graph.invalidate();
    }

    private void loadPreset(String slot, int number) {
        if (!p.getBoolean(slot + "used", false)) { toast("Preset masih kosong. Tekan lama untuk menyimpan."); return; }
        SharedPreferences.Editor e = p.edit();
        for (int ch = 0; ch < 2; ch++)
            for (int i = 0; i < Dsp.F.length; i++) e.putFloat("g" + ch + "_" + i, p.getFloat(slot + ch + "_" + i, 0));
        e.apply();
        changed();
        build();
        toast("Preset " + number + " dimuat");
    }

    private void toggleCapture() {
        if (CaptureService.running) {
            stopService(new Intent(this, CaptureService.class));
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(Build.VERSION.SDK_INT >= 33
                    ? new String[]{Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"}
                    : new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        Engine.stop();
        MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
        startActivityForResult(Build.VERSION.SDK_INT >= 34
                ? manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                : manager.createScreenCaptureIntent(), 3);
    }

    @Override public void onRequestPermissionsResult(int request, String[] names, int[] results) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) toggleCapture();
        else toast("Izin rekam audio diperlukan untuk menangkap suara");
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        if (request == 3)
            startForegroundService(new Intent(this, CaptureService.class).putExtra("code", result).putExtra("data", data));
        if (request == 2 && data.getData() != null) Engine.file(this, data.getData());
    }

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
        toast("YMusic tidak ditemukan di HP ini");
    }

    // ---------- komponen ----------

    private SeekBar slider(LinearLayout parent, String label, int max, int at, int color,
                           java.util.function.IntFunction<String> show, java.util.function.IntConsumer save) {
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

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private int dp(float v) { return Math.round(v * d); }

    private GradientDrawable box(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private TextView gradient(String s, View.OnClickListener l) {
        TextView t = chip(s, l);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{AMBER, CYAN});
        g.setCornerRadius(dp(28));
        t.setBackground(g);
        t.setTextColor(BG);
        t.setTextSize(16);
        return t;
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

    private LinearLayout card(int accent) {
        LinearLayout c = column();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1A2233, 0xFF0C1019});
        g.setCornerRadius(dp(16));
        g.setStroke(dp(1), accent & 0x55FFFFFF);
        c.setBackground(g);
        c.setPadding(dp(10), dp(10), dp(10), dp(10));
        root.addView(c, spaced(-2));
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
        TextView t = text(s, 11, MUTE);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(11), dp(6), dp(11));
        t.setBackground(box(0xFF1C2330, 10));
        t.setOnClickListener(l);
        return t;
    }

    private void style(TextView t, boolean on, int color) {
        t.setTextColor(on ? BG : MUTE);
        t.setBackground(box(on ? color : 0xFF1C2330, 10));
    }

    private void weighted(LinearLayout row, View v) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.setMargins(dp(2), 0, dp(2), 0);
        row.addView(v, lp);
    }
}
