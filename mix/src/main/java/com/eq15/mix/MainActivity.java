package com.eq15.mix;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int AMBER = 0xFFFFB020, CYAN = 0xFF22D3EE, GREEN = 0xFF4ADE80, RED = 0xFFF87171,
            WHITE = 0xFFF4F7FB, MUTE = 0xFF8B96AB, BG = 0xFF07090E;
    private static final String[] TABS = {"MIXER", "PEQ", "DINAMIKA", "FILTER/DELAY", "SCENE"};

    private SharedPreferences p;
    private FrameLayout content;
    private final TextView[] tabs = new TextView[5];
    private TextView status, mode;
    private DeskView desk;
    private int tab = 0, point = 0;
    private float d;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        public void run() {
            status.setText(Engine.status);
            mode.setText(CaptureService.running ? "\u25A0 MATIKAN" : "\u25CF MODE YMUSIC");
            if (desk != null) desk.invalidate();
            handler.postDelayed(this, 60);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        p = Store.prefs(this);
        d = getResources().getDisplayMetrics().density;
        if (state != null) tab = state.getInt("tab");
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (!CaptureService.running) CaptureService.restoreVolume(this);

        LinearLayout root = column();
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);
        root.setPadding(dp(6), dp(4), dp(6), dp(4));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        bar.addView(logo, new LinearLayout.LayoutParams(dp(34), dp(34)));
        for (int i = 0; i < TABS.length; i++) {
            final int n = i;
            tabs[i] = chip(TABS[i], v -> { tab = n; show(); });
            weighted(bar, tabs[i]);
        }
        mode = chip("", v -> toggleCapture());
        mode.setBackground(box(0xFF166534, 10));
        mode.setTextColor(WHITE);
        weighted(bar, mode);
        TextView yt = chip("YMUSIC", v -> openYMusic());
        yt.setBackground(box(0xFFDC2626, 10));
        yt.setTextColor(WHITE);
        weighted(bar, yt);
        weighted(bar, chip("FILE", v -> {
            if (CaptureService.running) stopService(new Intent(this, CaptureService.class));
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 2);
        }));
        weighted(bar, chip("STOP", v -> {
            stopService(new Intent(this, CaptureService.class));
            Engine.stop();
        }));

        status = text("", 10, MUTE);
        status.setSingleLine(true);
        root.addView(status);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        show();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
    }

    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { handler.removeCallbacks(tick); super.onPause(); }

    private void changed() { Engine.version++; }

    private void show() {
        content.removeAllViews();
        desk = null;
        for (int i = 0; i < tabs.length; i++) style(tabs[i], i == tab, CYAN);
        if (tab == 0) {
            desk = new DeskView(this, this::changed);
            content.addView(desk);
        } else if (tab == 1) peqPage();
        else {
            ScrollView scroll = new ScrollView(this);
            LinearLayout page = column();
            scroll.addView(page);
            content.addView(scroll);
            if (tab == 2) dynamicsPage(page);
            else if (tab == 3) filterPage(page);
            else scenePage(page);
        }
    }

    private void peqPage() {
        LinearLayout page = column();
        content.addView(page);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout q = column();
        Runnable fillQ = () -> {
            q.removeAllViews();
            slider(q, "Q titik " + (point + 1), 77, Math.round((p.getFloat("pq" + point, point == 0 || point == 4 ? 0.7f : 1.4f) - 0.3f) * 10),
                    PeqView.COLORS[point], n -> String.format(Locale.US, "%.1f", 0.3f + n / 10f),
                    n -> p.edit().putFloat("pq" + point, 0.3f + n / 10f).apply());
        };
        PeqView[] graph = new PeqView[1];
        graph[0] = new PeqView(this, this::changed, () -> { point = graph[0].selected; fillQ.run(); });
        graph[0].selected = point;
        page.addView(graph[0], new LinearLayout.LayoutParams(-1, 0, 1));
        page.addView(controls);
        TextView on = chip("", null);
        Runnable paint = () -> {
            boolean v = p.getBoolean("peqOn", true);
            on.setText(v ? "PEQ ON" : "PEQ OFF");
            style(on, v, GREEN);
        };
        paint.run();
        on.setOnClickListener(v -> {
            p.edit().putBoolean("peqOn", !p.getBoolean("peqOn", true)).apply();
            paint.run();
            changed();
            graph[0].invalidate();
        });
        controls.addView(on, new LinearLayout.LayoutParams(dp(90), -2));
        controls.addView(chip("FLAT", v -> {
            SharedPreferences.Editor e = p.edit();
            for (int i = 0; i < 5; i++) e.remove("pg" + i).remove("pf" + i).remove("pq" + i);
            e.apply();
            changed();
            show();
        }), new LinearLayout.LayoutParams(dp(70), -2));
        controls.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
        fillQ.run();
    }

    private LinearLayout panel(LinearLayout page, String title, String key, boolean def, int color) {
        LinearLayout c = column();
        c.setBackground(box(0xFF121826, 12));
        c.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(title, 13, color);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (key != null) {
            TextView t = chip("", null);
            Runnable paint = () -> {
                boolean v = p.getBoolean(key, def);
                t.setText(v ? "ON" : "OFF");
                style(t, v, color);
            };
            paint.run();
            t.setOnClickListener(v -> {
                p.edit().putBoolean(key, !p.getBoolean(key, def)).apply();
                paint.run();
                changed();
            });
            head.addView(t, new LinearLayout.LayoutParams(dp(80), -2));
        }
        c.addView(head);
        page.addView(c, spaced(-2));
        return c;
    }

    private void value(LinearLayout c, String label, String key, float min, float max, float step, float def, String unit, int color) {
        slider(c, label, Math.round((max - min) / step), Math.round((p.getFloat(key, def) - min) / step), color,
                n -> String.format(Locale.US, step < 0.1f ? "%.2f %s" : "%.1f %s", min + n * step, unit),
                n -> p.edit().putFloat(key, min + n * step).apply());
    }

    private void dynamicsPage(LinearLayout page) {
        LinearLayout g = panel(page, "GATE", "gateOn", false, GREEN);
        value(g, "Ambang", "gateDb", -70, -20, 1, -50, "dB", GREEN);
        LinearLayout c = panel(page, "COMPRESSOR", "compOn", false, AMBER);
        value(c, "Ambang", "compDb", -40, 0, 1, -18, "dB", AMBER);
        value(c, "Rasio", "ratio", 1, 20, 0.5f, 3, ": 1", AMBER);
        value(c, "Release", "release", 20, 1000, 10, 150, "ms", AMBER);
        value(c, "Make-up", "makeup", 0, 18, 0.5f, 0, "dB", AMBER);
        LinearLayout l = panel(page, "LIMITER", "limOn", true, RED);
        value(l, "Ambang", "limDb", -24, 0, 0.5f, -1, "dB", RED);
    }

    private void filterPage(LinearLayout page) {
        LinearLayout h = panel(page, "HIGH PASS 24 dB", "hpOn", false, CYAN);
        value(h, "Frekuensi", "hpF", 20, 1000, 5, 80, "Hz", CYAN);
        LinearLayout l = panel(page, "LOW PASS 24 dB", "lpOn", false, AMBER);
        value(l, "Frekuensi", "lpF", 1000, 20000, 100, 12000, "Hz", AMBER);
        LinearLayout delay = panel(page, "DELAY", null, false, GREEN);
        value(delay, "Kiri", "delay0", 0, 50, 0.02f, 0, "ms", GREEN);
        value(delay, "Kanan", "delay1", 0, 50, 0.02f, 0, "ms", GREEN);
    }

    private void scenePage(LinearLayout page) {
        for (int i = 1; i <= 6; i++) {
            final int n = i;
            SharedPreferences slot = getSharedPreferences("scene" + i, MODE_PRIVATE);
            LinearLayout c = new LinearLayout(this);
            c.setGravity(Gravity.CENTER_VERTICAL);
            c.setBackground(box(0xFF121826, 12));
            c.setPadding(dp(12), dp(4), dp(12), dp(4));
            c.addView(text("Scene " + i + (slot.getAll().isEmpty() ? "  (kosong)" : "  \u2713"), 14, WHITE),
                    new LinearLayout.LayoutParams(0, -2, 1));
            c.addView(chip("SIMPAN", v -> { copy(p, slot); toast("Scene " + n + " disimpan"); show(); }),
                    new LinearLayout.LayoutParams(dp(100), -2));
            c.addView(chip("MUAT", v -> {
                if (slot.getAll().isEmpty()) { toast("Scene masih kosong"); return; }
                copy(slot, p);
                changed();
                toast("Scene " + n + " dimuat");
            }), new LinearLayout.LayoutParams(dp(100), -2));
            page.addView(c, spaced(-2));
        }
    }

    private static void copy(SharedPreferences from, SharedPreferences to) {
        int media = to.getInt("oldMedia", -1);
        SharedPreferences.Editor e = to.edit().clear();
        for (java.util.Map.Entry<String, ?> x : from.getAll().entrySet()) {
            if (x.getKey().equals("oldMedia")) continue;
            if (x.getValue() instanceof Float) e.putFloat(x.getKey(), (Float) x.getValue());
            if (x.getValue() instanceof Boolean) e.putBoolean(x.getKey(), (Boolean) x.getValue());
        }
        if (media >= 0) e.putInt("oldMedia", media);
        e.apply();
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

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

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
        lp.topMargin = dp(8);
        return lp;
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
