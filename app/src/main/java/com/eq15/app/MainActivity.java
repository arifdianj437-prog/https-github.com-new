package com.eq15.app;

import android.app.Activity;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;

public class MainActivity extends Activity {
    private final SeekBar[] bars = new SeekBar[EqService.F.length];
    private final TextView[] labels = new TextView[EqService.F.length];
    private int side = 0;
    private SharedPreferences p;

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        p = EqService.prefs(this);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(32, 32, 32, 32);
        root.setFitsSystemWindows(true);

        Switch on = new Switch(this);
        on.setText("Equalizer aktif");
        on.setChecked(p.getBoolean("on", false));
        on.setOnCheckedChangeListener((v, c) -> {
            p.edit().putBoolean("on", c).apply();
            if (c) startForegroundService(new Intent(this, EqService.class));
            else stopService(new Intent(this, EqService.class));
        });
        root.addView(on);
        if (on.isChecked()) startForegroundService(new Intent(this, EqService.class));

        button(root, "Buka YMusic", v -> openYMusic());

        Switch link = new Switch(this);
        link.setText("Link kiri + kanan");
        link.setChecked(true);
        root.addView(link);

        Button sideBtn = button(root, "Sedang diatur: KIRI (ketuk untuk ganti)", null);
        sideBtn.setOnClickListener(v -> {
            side = 1 - side;
            sideBtn.setText("Sedang diatur: " + (side == 0 ? "KIRI" : "KANAN") + " (ketuk untuk ganti)");
            refresh();
        });

        button(root, "Flat", v -> {
            SharedPreferences.Editor e = p.edit();
            for (int b = 0; b < bars.length; b++) {
                if (link.isChecked()) { e.putFloat("g0_" + b, 0); e.putFloat("g1_" + b, 0); }
                else e.putFloat("g" + side + "_" + b, 0);
            }
            e.apply();
            refresh();
            push();
        });

        for (int b = 0; b < bars.length; b++) {
            final int band = b;
            labels[b] = new TextView(this);
            bars[b] = new SeekBar(this);
            bars[b].setMax(48); // -12..+12 dB, langkah 0,5
            bars[b].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar sb, int v, boolean user) {
                    float db = (v - 24) / 2f;
                    label(band, db);
                    if (!user) return;
                    SharedPreferences.Editor e = p.edit();
                    if (link.isChecked()) { e.putFloat("g0_" + band, db); e.putFloat("g1_" + band, db); }
                    else e.putFloat("g" + side + "_" + band, db);
                    e.apply();
                    push();
                }
                public void onStartTrackingTouch(SeekBar sb) {}
                public void onStopTrackingTouch(SeekBar sb) {}
            });
            root.addView(labels[b]);
            root.addView(bars[b]);
        }
        refresh();
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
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

    private Button button(ViewGroup root, String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(l);
        root.addView(b);
        return b;
    }

    private void label(int b, float db) { labels[b].setText(EqService.F[b] + " Hz    " + db + " dB"); }

    private void refresh() {
        for (int b = 0; b < bars.length; b++) {
            float db = p.getFloat("g" + side + "_" + b, 0);
            bars[b].setProgress(Math.round(db * 2) + 24);
            label(b, db);
        }
    }

    private void push() { if (EqService.running != null) EqService.running.apply(); }
}
