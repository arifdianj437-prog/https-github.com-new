package com.eq15.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Mixer 5 jalur: IN L, IN R, LOW, HIGH, MASTER, dengan VU meter dan mute. */
class MixerView extends View {
    private static final String[] NAME = {"IN L", "IN R", "LOW", "HIGH", "MASTER"};
    private static final String[] GAIN = {"inG0", "inG1", "vol0", "vol1", "master"};
    private static final String[] MUTE = {"inM0", "inM1", "mute0", "mute1", "masterM"};
    private static final int[] COLOR = {0xFF4ADE80, 0xFF4ADE80, 0xFFFFB020, 0xFF22D3EE, 0xFFF4F7FB};
    private static final float MIN = -40, MAX = 12;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SharedPreferences p;
    private final Runnable changed;
    private final float[] meter = {-60, -60, -60, -60, -60};
    private final float d;
    private int active = -1;

    MixerView(Context c, Runnable onChange) {
        super(c);
        p = Store.prefs(c);
        changed = onChange;
        d = getResources().getDisplayMetrics().density;
    }

    private float top() { return 42 * d; }
    private float bottom() { return getHeight() - 52 * d; }
    private float y(float db) { return top() + (bottom() - top()) * (MAX - db) / (MAX - MIN); }

    @Override protected void onDraw(Canvas c) {
        float strip = getWidth() / 5f;
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 5; i++) {
            float left = strip * i, x = left + strip * 0.42f, value = p.getFloat(GAIN[i], 0);
            boolean muted = p.getBoolean(MUTE[i], false);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x66000000);
            c.drawRoundRect(left + 2 * d, 4 * d, left + strip - 2 * d, getHeight() - 4 * d, 8 * d, 8 * d, paint);
            paint.setColor(COLOR[i]);
            paint.setTextSize(10 * d);
            c.drawText(NAME[i], left + strip / 2, 19 * d, paint);
            paint.setTextSize(9 * d);
            paint.setColor(0xFF8B96AB);
            c.drawText((value > 0 ? "+" : "") + value + " dB", left + strip / 2, 32 * d, paint);

            paint.setColor(0xFF05070B); // alur fader
            c.drawRoundRect(x - 3 * d, top(), x + 3 * d, bottom(), 3 * d, 3 * d, paint);
            paint.setColor(0x55FFFFFF);
            c.drawRect(x - 9 * d, y(0), x + 9 * d, y(0) + d, paint);

            float peak = i < 4 ? Player.peak[i] : Math.max(Player.peak[2], Player.peak[3]);
            float db = (float) Math.max(-60, 20 * Math.log10(peak + 1e-6));
            meter[i] = Math.max(db, meter[i] - 2);
            float mx = left + strip * 0.78f;
            for (int k = 0; k < 24; k++) {
                float level = -48 + k * 2;
                int lit = level >= -4 ? 0xFFF87171 : level >= -14 ? 0xFFFBBF24 : 0xFF4ADE80;
                paint.setColor(meter[i] > level ? lit : 0xFF1C2330);
                float h = (bottom() - top()) / 24;
                c.drawRect(mx - 3 * d, bottom() - h * (k + 1) + d, mx + 3 * d, bottom() - h * k, paint);
            }

            float v = y(value), half = Math.min(15 * d, strip * 0.26f);
            paint.setShader(new LinearGradient(0, v - 13 * d, 0, v + 13 * d,
                    new int[]{0xFFF8FAFC, 0xFF9AA5B8, 0xFF434C60}, null, Shader.TileMode.CLAMP));
            c.drawRoundRect(x - half, v - 13 * d, x + half, v + 13 * d, 4 * d, 4 * d, paint);
            paint.setShader(null);
            paint.setColor(COLOR[i]);
            c.drawRect(x - half + 3 * d, v - 1.5f * d, x + half - 3 * d, v + 1.5f * d, paint);

            paint.setColor(muted ? 0xFFF87171 : 0xFF1C2330);
            c.drawRoundRect(left + 8 * d, getHeight() - 40 * d, left + strip - 8 * d, getHeight() - 12 * d, 6 * d, 6 * d, paint);
            paint.setColor(muted ? 0xFF07090E : 0xFF8B96AB);
            paint.setTextSize(9 * d);
            c.drawText("MUTE", left + strip / 2, getHeight() - 23 * d, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            int i = Math.max(0, Math.min(4, (int) (e.getX() * 5 / getWidth())));
            if (e.getY() > getHeight() - 46 * d) {
                p.edit().putBoolean(MUTE[i], !p.getBoolean(MUTE[i], false)).apply();
                active = -1;
                changed.run();
                invalidate();
                return true;
            }
            active = i;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || active < 0) return true;
        getParent().requestDisallowInterceptTouchEvent(true);
        float db = MAX - (MAX - MIN) * (e.getY() - top()) / (bottom() - top());
        db = Math.round(Math.max(MIN, Math.min(MAX, db)) * 2) / 2f;
        p.edit().putFloat(GAIN[active], db).apply();
        changed.run();
        invalidate();
        return true;
    }
}
