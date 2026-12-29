package com.eq15.eq31;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Grafik respons EQ kiri (amber) dan kanan (cyan). */
class GraphView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    int side = 0;

    GraphView(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
    }

    private float x(double f) { return (float) (getWidth() * Math.log(f / 20) / Math.log(1000)); }
    private float y(double db) { return getHeight() / 2f - (float) db / 18f * (getHeight() / 2f - 14 * d); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, 0, 0, h, 0xFF151D2C, 0xFF06090F, Shader.TileMode.CLAMP));
        c.drawRoundRect(0, 0, w, h, 16 * d, 16 * d, paint);
        paint.setShader(null);
        paint.setStrokeWidth(d);
        paint.setTextSize(8.5f * d);
        for (int f : new int[]{50, 100, 200, 500, 1000, 2000, 5000, 10000}) {
            paint.setColor(0xFF1E2737);
            c.drawLine(x(f), 0, x(f), h, paint);
            paint.setColor(0xFF66728A);
            c.drawText(f < 1000 ? "" + f : f / 1000 + "k", x(f) + 2 * d, h - 4 * d, paint);
        }
        for (int db = -12; db <= 12; db += 6) {
            paint.setColor(db == 0 ? 0xFF55627A : 0xFF1E2737);
            c.drawLine(0, y(db), w, y(db), paint);
            paint.setColor(0xFF66728A);
            c.drawText((db > 0 ? "+" : "") + db, 4 * d, y(db) - 2 * d, paint);
        }
        Dsp.Settings s = Store.load(getContext());
        curve(c, s.eq[1 - side], 1 - side, false);
        curve(c, s.eq[side], side, true);
    }

    private void curve(Canvas c, double[] eq, int ch, boolean front) {
        float w = getWidth(), h = getHeight();
        int color = ch == 0 ? 0xFFFFB020 : 0xFF22D3EE;
        Path line = new Path();
        for (int i = 0; i <= 200; i++) {
            float yy = y(Math.max(-18, Math.min(18, Dsp.responseDb(eq, 20 * Math.pow(1000, i / 200.0)))));
            if (i == 0) line.moveTo(0, yy); else line.lineTo(w * i / 200f, yy);
        }
        if (front) {
            Path fill = new Path(line);
            fill.lineTo(w, h / 2);
            fill.lineTo(0, h / 2);
            fill.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color & 0x33FFFFFF);
            c.drawPath(fill, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(color & 0x33FFFFFF);
        paint.setStrokeWidth(8 * d);
        c.drawPath(line, paint);
        paint.setColor(front ? color : color & 0x99FFFFFF);
        paint.setStrokeWidth(2.2f * d);
        c.drawPath(line, paint);
    }
}
