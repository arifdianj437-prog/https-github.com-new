package com.eq15.eq31;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Sebagian band sebagai fader; jari bisa disapukan untuk menggambar kurva. */
class BandsView extends View {
    interface Listener { void changed(int band, float db); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private final int first, count;
    private final Listener listener;
    final float[] value = new float[Dsp.F.length];
    int color = 0xFFFFB020;
    private int active = -1;

    BandsView(Context c, int first, int count, Listener l) {
        super(c);
        this.first = first;
        this.count = count;
        listener = l;
        d = getResources().getDisplayMetrics().density;
    }

    private float top() { return 24 * d; }
    private float bottom() { return getHeight() - 18 * d; }
    private float y(float db) { return top() + (bottom() - top()) * (12 - db) / 24f; }

    private static String name(double f) {
        if (f < 1000) return f == Math.floor(f) ? "" + (int) f : "" + f;
        double k = f / 1000;
        return (k == Math.floor(k) ? "" + (int) k : "" + k) + "k";
    }

    @Override protected void onDraw(Canvas c) {
        float step = getWidth() / 16f; // baris kedua memakai lebar yang sama
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(null);
        paint.setColor(0xF00C111B);
        c.drawRoundRect(0, 0, getWidth(), getHeight(), 14 * d, 14 * d, paint);
        paint.setColor(0x44FFFFFF);
        c.drawRect(0, y(0), getWidth(), y(0) + d, paint);
        paint.setTextAlign(Paint.Align.CENTER);
        float offset = (getWidth() - step * count) / 2;
        for (int i = 0; i < count; i++) {
            int band = first + i;
            float x = offset + step * (i + 0.5f), v = y(value[band]), zero = y(0);
            paint.setColor(0xFF020306);
            c.drawRoundRect(x - 2 * d, top(), x + 2 * d, bottom(), 2 * d, 2 * d, paint);
            paint.setColor(color);
            c.drawRoundRect(x - 2 * d, Math.min(v, zero), x + 2 * d, Math.max(v, zero), 2 * d, 2 * d, paint);
            float half = step * 0.42f;
            paint.setShader(new LinearGradient(0, v - 8 * d, 0, v + 8 * d,
                    new int[]{0xFFF8FAFC, 0xFF97A2B6, 0xFF404859}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(x - half, v - 8 * d, x + half, v + 8 * d, 3 * d, 3 * d, paint);
            paint.setShader(null);
            paint.setColor(color);
            c.drawRect(x - half + d, v - d, x + half - d, v + d, paint);
            paint.setColor(band == active ? color : 0xFF8B96AB);
            paint.setTextSize(7 * d);
            c.drawText(name(Dsp.F[band]), x, getHeight() - 6 * d, paint);
        }
        paint.setTextSize(11 * d);
        paint.setColor(color);
        boolean mine = active >= 0;
        c.drawText(mine ? name(Dsp.F[active]) + " Hz   " + (value[active] > 0 ? "+" : "") + value[active] + " dB"
                : name(Dsp.F[first]) + " \u2013 " + name(Dsp.F[first + count - 1]) + " Hz", getWidth() / 2f, 15 * d, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            active = -1;
            invalidate();
            return true;
        }
        getParent().requestDisallowInterceptTouchEvent(true);
        float step = getWidth() / 16f;
        int i = (int) ((e.getX() - (getWidth() - step * count) / 2) / step);
        i = Math.max(0, Math.min(count - 1, i));
        float db = 12 - 24 * (e.getY() - top()) / (bottom() - top());
        db = Math.round(Math.max(-12, Math.min(12, db)) * 2) / 2f;
        active = first + i;
        value[active] = db;
        listener.changed(active, db);
        invalidate();
        return true;
    }
}
