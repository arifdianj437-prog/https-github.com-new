package com.eq15.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;

/** Grafik respons kiri (amber) dan kanan (cyan), termasuk crossover. */
class CurveView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SharedPreferences p;
    private final float d;
    int side = 0;

    CurveView(Context c) {
        super(c);
        p = EqService.prefs(c);
        d = getResources().getDisplayMetrics().density;
    }

    private float eqAt(int ch, double f) {
        int[] F = EqService.F;
        if (f <= F[0]) return p.getFloat("g" + ch + "_0", 0);
        for (int i = 1; i < F.length; i++) {
            if (f <= F[i]) {
                double t = Math.log(f / F[i - 1]) / Math.log((double) F[i] / F[i - 1]);
                t = (1 - Math.cos(Math.PI * t)) / 2;
                float a = p.getFloat("g" + ch + "_" + (i - 1), 0), b = p.getFloat("g" + ch + "_" + i, 0);
                return (float) (a + (b - a) * t);
            }
        }
        return p.getFloat("g" + ch + "_" + (F.length - 1), 0);
    }

    private float y(float db) { return getHeight() * (15 - db) / 45f; } // +15 dB sampai -30 dB

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF0D1118);
        c.drawRoundRect(0, 0, w, h, 14 * d, 14 * d, paint);
        paint.setStrokeWidth(d);
        paint.setTextSize(9 * d);
        for (int db = 12; db >= -24; db -= 12) {
            paint.setColor(db == 0 ? 0xFF3A4556 : 0xFF1C2330);
            c.drawLine(0, y(db), w, y(db), paint);
            paint.setColor(0xFF66728A);
            c.drawText(db + " dB", 6 * d, y(db) - 3 * d, paint);
        }
        draw(c, 1 - side);
        draw(c, side); // kanal yang sedang diatur digambar paling atas
    }

    private void draw(Canvas c, int ch) {
        float w = getWidth(), h = getHeight();
        int color = ch == 0 ? 0xFFFFB020 : 0xFF22D3EE;
        Path line = new Path();
        for (int i = 0; i <= 160; i++) {
            double f = 20 * Math.pow(1000, i / 160.0);
            float db = eqAt(ch, f) + EqService.crossover(p, ch, f);
            float x = w * i / 160f;
            if (i == 0) line.moveTo(x, y(db)); else line.lineTo(x, y(db));
        }
        c.save();
        c.clipRect(0, 0, w, h);
        if (ch == side) {
            Path fill = new Path(line);
            fill.lineTo(w, h);
            fill.lineTo(0, h);
            fill.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(0, 0, 0, h, color & 0x66FFFFFF, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawPath(fill, paint);
            paint.setShader(null);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color & 0x33FFFFFF); // pendar
        paint.setStrokeWidth(8 * d);
        c.drawPath(line, paint);
        paint.setColor(color);
        paint.setStrokeWidth(2 * d);
        c.drawPath(line, paint);
        c.restore();
    }
}
