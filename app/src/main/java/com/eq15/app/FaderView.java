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

    private float top() { return 30 * d; }
    private float bottom() { return getHeight() - 24 * d; }
    private float y(float db) { return top() + (bottom() - top()) * (12 - db) / 24f; }

    @Override protected void onDraw(Canvas c) {
        int n = value.length;
        float step = getWidth() / (float) n;
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            float x = step * (i + 0.5f), half = step * 0.3f;
            float zero = y(0), v = y(value[i]);
            for (float s = top(); s < bottom(); s += 6 * d) { // segmen LED
                boolean lit = s + 2 * d >= Math.min(zero, v) && s <= Math.max(zero, v);
                paint.setColor(lit ? color : 0xFF1C2330);
                c.drawRect(x - half / 2, s, x + half / 2, s + 4 * d, paint);
            }
            paint.setColor(color & 0x44FFFFFF);
            c.drawCircle(x, v, step * (i == active ? 0.75f : 0.55f), paint);
            paint.setColor(0xFFF4F7FB);
            c.drawRoundRect(x - step * 0.4f, v - 5 * d, x + step * 0.4f, v + 5 * d, 3 * d, 3 * d, paint);
            int f = EqService.F[i];
            String name = f < 1000 ? "" + f : (f % 1000 == 0 ? f / 1000 + "k" : f / 1000f + "k");
            paint.setColor(i == active ? color : 0xFF8B96AB);
            paint.setTextSize(8.5f * d);
            c.drawText(name, x, getHeight() - 8 * d, paint);
        }
        if (active >= 0) {
            paint.setColor(color);
            paint.setTextSize(15 * d);
            c.drawText(EqService.F[active] + " Hz   " + (value[active] > 0 ? "+" : "") + value[active] + " dB",
                    getWidth() / 2f, 18 * d, paint);
        }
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
