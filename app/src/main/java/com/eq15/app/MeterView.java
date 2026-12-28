package com.eq15.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** VU meter masuk L/R dan keluar LOW/HIGH (hanya untuk pemutar di aplikasi). */
class MeterView extends View {
    private static final String[] NAMES = {"IN L", "IN R", "LOW", "HIGH"};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] shown = {-60, -60, -60, -60};
    private final float d;

    MeterView(Context c) {
        super(c);
        d = getResources().getDisplayMetrics().density;
    }

    @Override protected void onDraw(Canvas c) {
        float row = getHeight() / 4f, left = 34 * d, width = getWidth() - left - 62 * d;
        paint.setTextSize(9 * d);
        for (int i = 0; i < 4; i++) {
            float db = (float) Math.max(-60, 20 * Math.log10(Player.peak[i] + 1e-6));
            shown[i] = Math.max(db, shown[i] - 2); // turun pelan
            paint.setColor(0xFF8B96AB);
            c.drawText(NAMES[i], 0, row * i + row * 0.75f, paint);
            for (int k = 0; k < 30; k++) {
                float level = -60 + k * 2;
                int color = level >= -4 ? 0xFFF87171 : level >= -14 ? 0xFFFBBF24 : 0xFF4ADE80;
                paint.setColor(shown[i] > level ? color : 0xFF1C2330);
                float x = left + width * k / 30;
                c.drawRect(x, row * i + 2 * d, x + width / 30 - 1.5f * d, row * (i + 1) - 2 * d, paint);
            }
            paint.setColor(0xFF8B96AB);
            String text = i > 1 && Player.limit[i - 2] > 0.1f
                    ? "LIM -" + Math.round(Player.limit[i - 2]) : Math.round(shown[i]) + " dB";
            c.drawText(text, left + width + 8 * d, row * i + row * 0.75f, paint);
        }
    }
}
