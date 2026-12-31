package dev.marocto.cleanhome;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Счётчик кадров в углу: частота и время тяжёлого кадра. */
final class Counter extends View {
    private final Home h; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private String a = "", b = ""; private final Runnable tick = this::tick;
    Counter(Home h) { super(h); this.h = h; p.setTextSize(12 * Look.dp); p.setTypeface(android.graphics.Typeface.MONOSPACE); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    @Override protected void onMeasure(int w, int hh) { setMeasuredDimension(Ui.dp(92), h.desk.inT + Ui.dp(42)); }
    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(tick); } @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }
    private void tick() { if (h.visible) { String x = Math.round(h.gfx.fps) + " / " + Math.round(h.gfx.hz), y = String.format(java.util.Locale.ROOT, "%.1f ms%s", h.gfx.part(.9f), h.gfx.cut > 0 ? " −" + h.gfx.cut : ""); if (!x.equals(a) || !y.equals(b)) { a = x; b = y; invalidate(); } } postDelayed(tick, 600); }
    @Override protected void onDraw(Canvas c) { float t = h.desk.inT, r = 8 * Look.dp; p.setColor(0xB0000000); c.drawRoundRect(0, t, getWidth() - r, t + 38 * Look.dp, r, r, p); p.setColor(0xFFFFFFFF); c.drawText(a, r, t + 16 * Look.dp, p); p.setColor(0xFFBDBDC2); c.drawText(b, r, t + 31 * Look.dp, p); }
}
