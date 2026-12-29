package com.eq15.app;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Knob putar -12..+12 dB. Geser ke atas/bawah untuk mengubah, ketuk dua kali untuk nol. */
class KnobView extends View {
    interface Listener { void changed(float db); }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private final String label;
    private final int color;
    private final Listener listener;
    private float value, startY, startValue;
    private long lastTap;

    KnobView(Context c, String label, int color, float value, Listener l) {
        super(c);
        this.label = label;
        this.color = color;
        this.value = value;
        listener = l;
        d = getResources().getDisplayMetrics().density;
    }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f - 4 * d;
        float r = Math.min(getWidth() / 2f - 14 * d, getHeight() / 2f - 24 * d);
        float angle = 270 * (value + 12) / 24;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(5 * d);
        paint.setColor(0xFF1C2330);
        RectF arc = new RectF(x - r - 6 * d, y - r - 6 * d, x + r + 6 * d, y + r + 6 * d);
        c.drawArc(arc, 135, 270, false, paint);
        paint.setColor(color);
        c.drawArc(arc, 270, angle - 135, false, paint); // dari tengah (0 dB)

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0, y - r, 0, y + r, 0xFF6B768C, 0xFF151A24, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, paint);
        paint.setShader(null);
        double a = Math.toRadians(135 + angle);
        paint.setStrokeWidth(3.5f * d);
        paint.setColor(0xFFF4F7FB);
        c.drawLine(x + (float) Math.cos(a) * r * 0.35f, y + (float) Math.sin(a) * r * 0.35f,
                x + (float) Math.cos(a) * r * 0.85f, y + (float) Math.sin(a) * r * 0.85f, paint);

        paint.setTextSize(10 * d);
        paint.setColor(0xFF8B96AB);
        c.drawText(label, x, getHeight() - 16 * d, paint);
        paint.setTextSize(11 * d);
        paint.setColor(color);
        c.drawText((value > 0 ? "+" : "") + value + " dB", x, getHeight() - 3 * d, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            getParent().requestDisallowInterceptTouchEvent(true);
            long now = e.getEventTime();
            if (now - lastTap < 300) set(0);
            lastTap = now;
            startY = e.getY();
            startValue = value;
        } else if (action == MotionEvent.ACTION_MOVE) {
            float delta = (startY - e.getY()) / (6 * d);
            if (Math.abs(delta) >= 0.5f) set(Math.round(Math.max(-12, Math.min(12, startValue + delta)) * 2) / 2f);
        }
        return true;
    }

    private void set(float v) {
        if (v == value) return;
        value = v;
        listener.changed(v);
        invalidate();
    }
}
