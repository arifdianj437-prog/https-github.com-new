package com.eq15.mix;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.Locale;

/** Meja mixer: 16 jalur band dan master L/R. */
class DeskView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SharedPreferences p;
    private final Runnable changed;
    private final float[] meter = new float[18];
    private final float d;
    private int active = -1, selected = -1;

    DeskView(Context c, Runnable onChange) {
        super(c);
        p = Store.prefs(c);
        changed = onChange;
        d = getResources().getDisplayMetrics().density;
        java.util.Arrays.fill(meter, -60);
    }

    private float strip() { return getWidth() / 18.4f; }
    private float left(int i) { return strip() * i + (i >= 16 ? strip() * 0.4f : 0); }
    private float button() { return Math.min(26 * d, getHeight() * 0.09f); }
    private float buttonTop(int k) { return 20 * d + k * (button() + 3 * d); }
    private float top() { return buttonTop(3) + 24 * d; }
    private float bottom() { return getHeight() - 14 * d; }
    private float max(int i) { return i < 16 ? 12 : 6; }
    private float min(int i) { return i < 16 ? -12 : -40; }
    private String key(int i) { return i < 16 ? "b" + i : "master" + (i - 16); }
    private float value(int i) { return p.getFloat(key(i), i < 16 ? 0 : -6); }

    private static String name(int i) {
        if (i >= 16) return i == 16 ? "MAIN L" : "MAIN R";
        double f = Dsp.F[i];
        if (f < 1000) return f == Math.floor(f) ? "" + (int) f : "" + f;
        double k = f / 1000;
        return (k == Math.floor(k) ? "" + (int) k : "" + k) + "k";
    }

    private void key(Canvas c, float x0, float x1, float y, String label, boolean on, int color) {
        float h = button();
        paint.setShader(on ? null : new LinearGradient(0, y, 0, y + h, 0xFFF1F4F8, 0xFFAAB4C4, Shader.TileMode.CLAMP));
        paint.setColor(color);
        c.drawRoundRect(x0, y, x1, y + h, 4 * d, 4 * d, paint);
        paint.setShader(null);
        paint.setColor(0xFF151B26);
        paint.setTextSize(8.5f * d);
        c.drawText(label, (x0 + x1) / 2, y + h / 2 + 3 * d, paint);
    }

    @Override protected void onDraw(Canvas c) {
        float w = strip();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 18; i++) {
            float x0 = left(i) + d, x1 = left(i) + w - d, mid = (x0 + x1) / 2;
            int hue = i < 16 ? Color.HSVToColor(new float[]{i * 20, 0.75f, 1f}) : 0xFFEF4444;
            paint.setColor(i == selected ? 0xFF14283A : 0xFF10151F);
            c.drawRoundRect(x0, 0, x1, getHeight(), 5 * d, 5 * d, paint);
            paint.setColor(hue);
            c.drawRect(x0 + 2 * d, 0, x1 - 2 * d, 3 * d, paint);
            paint.setTextSize(9.5f * d);
            paint.setColor(0xFFE5ECF5);
            c.drawText(name(i), mid, 15 * d, paint);

            float a = x0 + 2 * d, b = x1 - 2 * d;
            if (i < 16) {
                key(c, a, b, buttonTop(0), "SEL", i == selected, 0xFF22D3EE);
                key(c, a, b, buttonTop(1), "MUTE", p.getBoolean("m" + i, false), 0xFFF87171);
                key(c, a, b, buttonTop(2), "SOLO", p.getBoolean("s" + i, false), 0xFFFBBF24);
            } else {
                key(c, a, b, buttonTop(1), "MUTE", p.getBoolean("masterM" + (i - 16), false), 0xFFF87171);
            }
            float value = value(i);
            paint.setTextSize(9 * d);
            paint.setColor(0xFF5EEAD4);
            c.drawText(String.format(Locale.US, "%.1f", value), mid, buttonTop(3) + 11 * d, paint);

            float fx = x0 + (x1 - x0) * 0.6f, mx = x0 + 6 * d;
            paint.setColor(0xFF020306);
            c.drawRoundRect(fx - 2 * d, top(), fx + 2 * d, bottom(), 2 * d, 2 * d, paint);
            float zero = top() + (bottom() - top()) * max(i) / (max(i) - min(i));
            paint.setColor(0xFF2DD4BF);
            c.drawRect(fx - 9 * d, zero, fx + 9 * d, zero + d, paint);

            float db = (float) Math.max(-60, 20 * Math.log10(Engine.peak[i] + 1e-6));
            meter[i] = Math.max(db, meter[i] - 2.5f);
            float level = Math.max(0, Math.min(1, (meter[i] + 54) / 54));
            paint.setShader(new LinearGradient(0, bottom(), 0, top(),
                    new int[]{0xFF22C55E, 0xFFEAB308, 0xFFEF4444}, new float[]{0f, 0.75f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(mx - 2 * d, bottom() - (bottom() - top()) * level, mx + 2 * d, bottom(), paint);
            paint.setShader(null);

            float y = top() + (bottom() - top()) * (max(i) - value) / (max(i) - min(i));
            float half = (x1 - x0) * 0.32f;
            paint.setColor(0x90000000);
            c.drawRoundRect(fx - half, y - 9 * d, fx + half, y + 15 * d, 3 * d, 3 * d, paint);
            paint.setShader(new LinearGradient(0, y - 12 * d, 0, y + 12 * d, i < 16
                    ? new int[]{0xFFF8FAFC, 0xFF9CA7BA, 0xFF525C70} : new int[]{0xFFFCA5A5, 0xFFDC2626, 0xFF7F1D1D},
                    null, Shader.TileMode.CLAMP));
            c.drawRoundRect(fx - half, y - 12 * d, fx + half, y + 12 * d, 3 * d, 3 * d, paint);
            paint.setShader(null);
            paint.setColor(i < 16 ? hue : 0xFFFFFFFF);
            c.drawRect(fx - half + d, y - 1.5f * d, fx + half - d, y + 1.5f * d, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            active = -1;
            for (int i = 0; i < 18; i++)
                if (e.getX() >= left(i) && e.getX() < left(i) + strip()) active = i;
            if (active < 0) return true;
            if (e.getY() < buttonTop(3)) {
                int k = (int) ((e.getY() - buttonTop(0)) / (button() + 3 * d));
                if (e.getY() >= buttonTop(0)) {
                    if (active < 16 && k == 0) selected = selected == active ? -1 : active;
                    else if (k == 1) flip(active < 16 ? "m" + active : "masterM" + (active - 16));
                    else if (active < 16 && k == 2) flip("s" + active);
                    changed.run();
                }
                active = -1;
                invalidate();
                return true;
            }
        }
        if (active < 0 || action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) return true;
        float v = max(active) - (max(active) - min(active)) * (e.getY() - top()) / (bottom() - top());
        v = Math.round(Math.max(min(active), Math.min(max(active), v)) * 2) / 2f;
        p.edit().putFloat(key(active), v).apply();
        changed.run();
        invalidate();
        return true;
    }

    private void flip(String key) { p.edit().putBoolean(key, !p.getBoolean(key, false)).apply(); }
}
