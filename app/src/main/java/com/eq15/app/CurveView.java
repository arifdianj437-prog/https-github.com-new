package com.eq15.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Grafik respons kiri (amber) dan kanan (cyan), termasuk crossover. */
class CurveView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    int side = 0;

    CurveView(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
    }

    private float eqAt(Dsp.Settings s, int ch, double f) {
        if (!s.eqOn) return 0;
        int[] F = Dsp.F;
        if (f <= F[0]) return (float) s.eq[ch][0];
        for (int i = 1; i < F.length; i++) {
            if (f <= F[i]) {
                double t = Math.log(f / F[i - 1]) / Math.log((double) F[i] / F[i - 1]);
                t = (1 - Math.cos(Math.PI * t)) / 2;
                return (float) (s.eq[ch][i - 1] + (s.eq[ch][i] - s.eq[ch][i - 1]) * t);
            }
        }
        return (float) s.eq[ch][F.length - 1];
    }

    private static final float TOP_DB = 15, BOTTOM_DB = -36;

    private float plotTop() { return 24 * d; }
    private float plotBottom() { return getHeight() - 18 * d; }
    private float y(float db) { return plotTop() + (plotBottom() - plotTop()) * (TOP_DB - db) / (TOP_DB - BOTTOM_DB); }
    private float x(double f) { return (float) (getWidth() * Math.log(f / 20) / Math.log(1000)); }
    private static String name(double f) {
        return f < 1000 ? "" + Math.round(f) : String.format(java.util.Locale.US, f % 1000 < 50 ? "%.0fk" : "%.1fk", f / 1000);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h, 0xF0141B28, 0xF0070A10, Shader.TileMode.CLAMP));
        c.drawRoundRect(0, 0, w, h, 16 * d, 16 * d, paint);
        paint.setShader(null);

        paint.setStrokeWidth(d);
        paint.setTextSize(8.5f * d);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int f : new int[]{50, 100, 200, 500, 1000, 2000, 5000, 10000}) {
            paint.setColor(f == 100 || f == 1000 || f == 10000 ? 0xFF2B3546 : 0xFF1A2130);
            c.drawLine(x(f), plotTop(), x(f), plotBottom(), paint);
            paint.setColor(0xFF66728A);
            c.drawText(name(f), x(f), h - 6 * d, paint);
        }
        paint.setTextAlign(Paint.Align.LEFT);
        for (int db = 12; db >= -36; db -= 12) {
            paint.setColor(db == 0 ? 0xFF55627A : 0xFF1C2433);
            c.drawLine(0, y(db), w, y(db), paint);
            paint.setColor(0xFF66728A);
            c.drawText((db > 0 ? "+" : "") + db, 5 * d, y(db) - 2 * d, paint);
        }

        Dsp.Settings s = Store.load(getContext());
        draw(c, s, 1 - side);
        draw(c, s, side); // kanal yang sedang diatur digambar paling atas
        marker(c, s.lpOn[0], s.lpF[0], 0xFFFFB020, plotTop() + 11 * d);
        marker(c, s.hpOn[1], s.hpF[1], 0xFF22D3EE,
                s.lpOn[0] && Math.abs(x(s.hpF[1]) - x(s.lpF[0])) < 40 * d ? plotTop() + 27 * d : plotTop() + 11 * d);

        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(10 * d);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setColor(0xFFFFB020);
        c.drawText("\u25CF LOW", 10 * d, 15 * d, paint);
        paint.setColor(0xFF22D3EE);
        c.drawText("\u25CF HIGH", 62 * d, 15 * d, paint);
        paint.setColor(0xFF8B96AB);
        paint.setTextAlign(Paint.Align.RIGHT);
        c.drawText("RESPON FREKUENSI", w - 10 * d, 15 * d, paint);
        paint.setTextAlign(Paint.Align.LEFT);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d);
        paint.setColor(0x33FFFFFF);
        c.drawRoundRect(d / 2, d / 2, w - d / 2, h - d / 2, 16 * d, 16 * d, paint);
    }

    /** Garis putus-putus dan label frekuensi potong. */
    private void marker(Canvas c, boolean on, double f, int color, float at) {
        if (!on) return;
        float x = x(f);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(d);
        paint.setColor(color & 0x99FFFFFF);
        paint.setPathEffect(new DashPathEffect(new float[]{4 * d, 4 * d}, 0));
        c.drawLine(x, plotTop(), x, plotBottom(), paint);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        float cx = Math.max(20 * d, Math.min(getWidth() - 20 * d, x));
        paint.setColor(color);
        c.drawRoundRect(cx - 18 * d, at - 8 * d, cx + 18 * d, at + 7 * d, 7 * d, 7 * d, paint);
        paint.setColor(0xFF07090E);
        paint.setTextSize(9 * d);
        paint.setTextAlign(Paint.Align.CENTER);
        c.drawText(name(f), cx, at + 3 * d, paint);
        paint.setTextAlign(Paint.Align.LEFT);
    }

    private void draw(Canvas c, Dsp.Settings s, int ch) {
        float w = getWidth();
        int color = ch == 0 ? 0xFFFFB020 : 0xFF22D3EE;
        Dsp.Biquad[] chain = Dsp.chain(s, ch, 48000);
        Path line = new Path();
        for (int i = 0; i <= 240; i++) {
            double f = 20 * Math.pow(1000, i / 240.0);
            float db = eqAt(s, ch, f) + (float) Dsp.responseDb(chain, f);
            if (i == 0) line.moveTo(0, y(db)); else line.lineTo(w * i / 240f, y(db));
        }
        c.save();
        c.clipRect(0, plotTop(), w, plotBottom());
        Path fill = new Path(line);
        fill.lineTo(w, plotBottom());
        fill.lineTo(0, plotBottom());
        fill.close();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, plotTop(), 0, plotBottom(),
                color & (ch == side ? 0x70FFFFFF : 0x2AFFFFFF), color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawPath(fill, paint);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color & 0x1FFFFFFF); // pendar dua lapis
        paint.setStrokeWidth(12 * d);
        c.drawPath(line, paint);
        paint.setColor(color & 0x44FFFFFF);
        paint.setStrokeWidth(6 * d);
        c.drawPath(line, paint);
        paint.setColor(color);
        paint.setStrokeWidth(2.4f * d);
        c.drawPath(line, paint);
        if (ch == side) { // titik pada 15 frekuensi band
            paint.setStyle(Paint.Style.FILL);
            for (int f : Dsp.F) {
                float db = eqAt(s, ch, f) + (float) Dsp.responseDb(chain, f);
                paint.setColor(0xFFF4F7FB);
                c.drawCircle(x(f), y(db), 3 * d, paint);
                paint.setColor(color);
                c.drawCircle(x(f), y(db), 1.6f * d, paint);
            }
        }
        c.restore();
    }
}
