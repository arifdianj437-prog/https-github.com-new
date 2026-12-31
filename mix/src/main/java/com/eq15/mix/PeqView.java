package com.eq15.mix;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.util.Locale;

/** Grafik PEQ: lima titik berwarna yang bisa digeser. */
class PeqView extends View {
    static final int[] COLORS = {0xFF22C55E, 0xFFEF4444, 0xFFA855F7, 0xFFEAB308, 0xFF06B6D4};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SharedPreferences p;
    private final Runnable changed, selectedChanged;
    private final float d;
    int selected = 0;
    private boolean dragging;

    PeqView(Context c, Runnable onChange, Runnable onSelect) {
        super(c);
        p = Store.prefs(c);
        changed = onChange;
        selectedChanged = onSelect;
        d = getResources().getDisplayMetrics().density;
    }

    private float x(double f) { return (float) (getWidth() * Math.log(f / 20) / Math.log(1000)); }
    private float y(double db) { return getHeight() / 2f - (float) db / 20f * (getHeight() / 2f - 10 * d); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF070A10);
        c.drawRoundRect(0, 0, w, h, 10 * d, 10 * d, paint);
        paint.setStrokeWidth(d);
        paint.setTextSize(9 * d);
        paint.setTextAlign(Paint.Align.LEFT);
        for (int f : new int[]{50, 100, 200, 500, 1000, 2000, 5000, 10000}) {
            paint.setColor(0xFF1B2332);
            c.drawLine(x(f), 0, x(f), h, paint);
            paint.setColor(0xFF66728A);
            c.drawText(f < 1000 ? "" + f : f / 1000 + "k", x(f) + 2 * d, h - 4 * d, paint);
        }
        for (int db = -10; db <= 10; db += 10) {
            paint.setColor(0xFF2A3446);
            c.drawLine(0, y(db), w, y(db), paint);
            paint.setColor(0xFF66728A);
            c.drawText((db > 0 ? "+" : "") + db, 4 * d, y(db) - 2 * d, paint);
        }
        Dsp.Settings s = Store.load(getContext());
        double[] freqs = new double[200];
        for (int i = 0; i < 200; i++) freqs[i] = 20 * Math.pow(1000, i / 199.0);
        double[] db = Dsp.curve(s, freqs);
        Path line = new Path();
        for (int i = 0; i < 200; i++) {
            float yy = y(Math.max(-20, Math.min(20, db[i])));
            if (i == 0) line.moveTo(0, yy); else line.lineTo(w * i / 199f, yy);
        }
        Path fill = new Path(line);
        fill.lineTo(w, h);
        fill.lineTo(0, h);
        fill.close();
        paint.setColor(0x22FFFFFF);
        c.drawPath(fill, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFFF4F7FB);
        paint.setStrokeWidth(2.5f * d);
        c.drawPath(line, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < 5; i++) {
            float px = x(s.pf[i]), py = y(s.pg[i]);
            paint.setColor(COLORS[i] & 0x55FFFFFF);
            c.drawCircle(px, py, (i == selected ? 19 : 13) * d, paint);
            paint.setColor(COLORS[i]);
            c.drawCircle(px, py, 10 * d, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(11 * d);
            c.drawText("" + (i + 1), px, py + 4 * d, paint);
        }
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setColor(0xFFFBBF24);
        c.drawText(String.format(Locale.US, "B%d  %.0f Hz  %+.1f dB  Q %.2f", selected + 1,
                s.pf[selected], s.pg[selected], s.pq[selected]), w - 8 * d, 15 * d, paint);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            Dsp.Settings s = Store.load(getContext());
            double best = 40 * d;
            dragging = false;
            for (int i = 0; i < 5; i++) {
                double dist = Math.hypot(e.getX() - x(s.pf[i]), e.getY() - y(s.pg[i]));
                if (dist < best) { best = dist; selected = i; dragging = true; }
            }
            selectedChanged.run();
            invalidate();
            return true;
        }
        if (action != MotionEvent.ACTION_MOVE || !dragging) return true;
        float f = (float) (20 * Math.pow(1000, Math.max(0, Math.min(1, e.getX() / getWidth()))));
        float db = (getHeight() / 2f - e.getY()) / (getHeight() / 2f - 10 * d) * 20;
        db = Math.round(Math.max(-18, Math.min(18, db)) * 2) / 2f;
        p.edit().putFloat("pf" + selected, f).putFloat("pg" + selected, db).apply();
        changed.run();
        invalidate();
        return true;
    }
}
