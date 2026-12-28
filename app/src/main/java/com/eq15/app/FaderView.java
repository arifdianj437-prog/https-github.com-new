package com.eq15.app;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** 15 fader vertikal bergaya LED. Jari bisa disapukan melintasi band. */
class FaderView extends View {
    interface Listener { void changed(int band, float db); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    final float[] value = new float[EqService.F.length];
    int color = 0xFFFFB020;
    private int active = -1;
    private Listener listener;

    FaderView(Context c, Listener l) {
        super(c);
        listener = l;
        d = getResources().getDisplayMetrics().density;
    }

    private float top() { return 46 * d; }
    private float bottom() { return getHeight() - 24 * d; }
    private float y(float db) { return top() + (bottom() - top()) * (12 - db) / 24f; }

    @Override protected void onDraw(Canvas c) {
        int n = value.length;
        float step = getWidth() / (float) n;
        paint.setStyle(Paint.Style.FILL);
        paint.setStrokeWidth(d);
        for (int db = -12; db <= 12; db += 6) { // garis skala
            paint.setColor(db == 0 ? 0x66FFFFFF : 0x1AFFFFFF);
            c.drawLine(0, y(db), getWidth(), y(db), paint);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            float x = step * (i + 0.5f), zero = y(0), v = y(value[i]);
            paint.setColor(0xFF05070B); // alur
            c.drawRoundRect(x - 2.5f * d, top(), x + 2.5f * d, bottom(), 3 * d, 3 * d, paint);
            paint.setColor(color & 0x33FFFFFF); // pendar isi
            c.drawRoundRect(x - 5 * d, Math.min(zero, v), x + 5 * d, Math.max(zero, v), 5 * d, 5 * d, paint);
            paint.setColor(color);
            c.drawRoundRect(x - 2.5f * d, Math.min(zero, v), x + 2.5f * d, Math.max(zero, v), 3 * d, 3 * d, paint);

            float half = step * (i == active ? 0.52f : 0.43f);
            paint.setColor(0x80000000); // bayangan
            c.drawRoundRect(x - half, v - 9 * d, x + half, v + 13 * d, 4 * d, 4 * d, paint);
            paint.setShader(new LinearGradient(0, v - 11 * d, 0, v + 11 * d,
                    new int[]{0xFFF8FAFC, 0xFF9AA5B8, 0xFF4A5366}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(x - half, v - 11 * d, x + half, v + 11 * d, 4 * d, 4 * d, paint);
            paint.setShader(null);
            paint.setColor(color);
            c.drawRect(x - half + 2 * d, v - 1.5f * d, x + half - 2 * d, v + 1.5f * d, paint);

            paint.setTextSize(7.5f * d);
            paint.setColor(value[i] == 0 ? 0xFF66728A : color);
            float shown = value[i];
            c.drawText(shown == Math.round(shown) ? "" + Math.round(shown) : "" + shown, x, 34 * d, paint);
            int f = EqService.F[i];
            String name = f < 1000 ? "" + f : (f % 1000 == 0 ? f / 1000 + "k" : f / 1000f + "k");
            paint.setColor(i == active ? color : 0xFF8B96AB);
            paint.setTextSize(8.5f * d);
            c.drawText(name, x, getHeight() - 8 * d, paint);
        }
        paint.setColor(active >= 0 ? color : 0xFF66728A);
        paint.setTextSize(active >= 0 ? 15 * d : 9 * d);
        c.drawText(active >= 0 ? EqService.F[active] + " Hz   " + (value[active] > 0 ? "+" : "") + value[active] + " dB"
                : "GESER ATAU SAPU FADER  (dB)", getWidth() / 2f, 17 * d, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            active = -1;
            invalidate();
            return true;
        }
        getParent().requestDisallowInterceptTouchEvent(true);
        int i = Math.max(0, Math.min(value.length - 1, (int) (e.getX() * value.length / getWidth())));
        float db = 12 - 24 * (e.getY() - top()) / (bottom() - top());
        db = Math.round(Math.max(-12, Math.min(12, db)) * 2) / 2f;
        active = i;
        value[i] = db;
        listener.changed(i, db);
        invalidate();
        return true;
    }
}
