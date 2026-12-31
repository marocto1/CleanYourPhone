package dev.marocto.cleanhome;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Camera;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import java.util.Random;

/** Как открывается приложение: книга, сгорание, рассыпание. Окно приложения проявляется поверх, ждать эффект не нужно. */
final class Open extends View {
    private static Open now; private final int fx; private final RectF r, to = new RectF(), at = new RectF(); private final Bitmap icon; private final int color; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private final Path path = new Path(); private final Camera cam = new Camera(); private final Matrix m = new Matrix(); private float t; private final float[] rnd = new float[256]; private ValueAnimator run;
    private Open(Home h, int fx, Rect from, Bitmap b, int c) { super(h); this.fx = fx; r = new RectF(from); icon = b; color = c; Random q = new Random(7); for (int n = 0; n < rnd.length; n++) rnd[n] = q.nextFloat(); }

    static void play(Home h, int fx, Rect from, int ms, String key) {
        stop(h); View s = h.stage; if (fx == S.openfx_zoom || fx == S.openfx_fade) { s.setPivotX(from.exactCenterX()); s.setPivotY(from.exactCenterY()); float z = fx == S.openfx_zoom ? 2.6f : 1; s.animate().scaleX(z).scaleY(z).alpha(0).setDuration(ms).setInterpolator(Ui.OUT); s.postDelayed(late = () -> stop(h), 1800); return; }
        Bitmap b = null; int c = h.panel.ui.bg; try { b = Bitmap.createBitmap(Math.max(1, from.width()), Math.max(1, from.height()), Bitmap.Config.ARGB_8888); Canvas q = new Canvas(b); q.translate(-from.left, -from.top); boolean g = Glass.on; Glass.on = false; h.desk.draw(q); Glass.on = g; int[] k = Pics.colors(b); if (k != null) c = Fill.mix(k[0], h.cfg.dark ? 0xFF000000 : 0xFFFFFFFF, .35f) | 0xFF000000; } catch (RuntimeException e) { }
        final Open o = now = new Open(h, fx, from, b, c); h.root.addView(o, new FrameLayout.LayoutParams(-1, -1)); o.run = ValueAnimator.ofFloat(0, 1); o.run.setDuration(ms); o.run.setInterpolator(fx == S.openfx_burn ? new LinearInterpolator() : Ui.OUT); o.run.addUpdateListener(a -> { o.t = (Float) a.getAnimatedValue(); o.invalidate(); }); o.run.start(); s.postDelayed(late = () -> stop(h), 1800);
    }
    private static Runnable late; static void stop(Home h) { View s = h.stage; if (late != null) { s.removeCallbacks(late); late = null; s.animate().cancel(); s.setAlpha(1); if (!h.panel.open()) { s.setScaleX(1); s.setScaleY(1); } } if (now != null) { now.run.cancel(); Ui.gone(now); now = null; } }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), d = Look.dp; to.set(r.left * (1 - t), r.top * (1 - t), r.right + (w - r.right) * t, r.bottom + (h - r.bottom) * t); float rad = r.width() * .22f * (1 - t) + d * 2;
        if (fx == S.openfx_book) {
            p.setColor(0xFFF4EDDD); c.drawRoundRect(to, rad, rad, p); p.setColor(0x14000000); p.setStrokeWidth(d); for (int n = 1; n < 14; n++) { float y = to.top + to.height() * n / 14f; c.drawLine(to.left + to.width() * .1f, y, to.right - to.width() * .1f, y, p); }
            c.save(); cam.save(); cam.setLocation(0, 0, -22); cam.rotateY(-165 * t); cam.getMatrix(m); cam.restore(); m.preTranslate(0, -to.height() / 2); m.postTranslate(to.left, to.top + to.height() / 2); c.concat(m); at.set(0, 0, to.width(), to.height()); p.setColor(t > .55f ? Fill.mix(color, 0xFFFFFFFF, .5f) | 0xFF000000 : color); c.drawRoundRect(at, rad, rad, p); if (icon != null && t < .55f) { float s = Math.min(at.width(), at.height()) * .6f; at.set(at.centerX() - s / 2, at.centerY() - s / 2, at.centerX() + s / 2, at.centerY() + s / 2); c.drawBitmap(icon, null, at, p); } c.restore();
        } else if (fx == S.openfx_burn) {
            float cx = r.centerX(), cy = r.centerY(), max = (float) Math.hypot(Math.max(cx, w - cx), Math.max(cy, h - cy)) * 1.15f, q = r.width() * .2f + (max - r.width() * .2f) * t * t; for (int k = 3; k >= 0; k--) { path.reset(); for (int n = 0; n <= 120; n++) { double a = Math.PI * 2 * n / 120; int i = n % 120; float z = (float) (q * (1 + .10 * Math.sin(a * 5 + t * 4) + .06 * Math.sin(a * 13 - t * 9)) + (rnd[i] - .5f) * d * 22 * Math.min(1, q / (90 * d))) + k * d * 7; float x = cx + (float) Math.cos(a) * z, y = cy + (float) Math.sin(a) * z; if (n == 0) path.moveTo(x, y); else path.lineTo(x, y); } path.close(); p.setColor(k == 3 ? 0x552A1005 : k == 2 ? 0xCC3A1206 : k == 1 ? 0xFFFF7A1A : color); c.drawPath(path, p); }
            for (int n = 0; n < 46; n++) { double a = rnd[n] * Math.PI * 2; float z = q * (1 + rnd[n + 50] * .22f), y = cy + (float) Math.sin(a) * z - rnd[n + 100] * d * 60 * t; p.setColor(Fill.fade(rnd[n + 150] > .5f ? 0xFFFFC04A : 0xFFFF6A1A, 1 - t * .6f)); c.drawCircle(cx + (float) Math.cos(a) * z, y, d * (.8f + rnd[n + 120] * 2), p); }
        } else {
            p.setColor(Fill.fade(color, Math.min(1, t * 1.4f))); c.drawRoundRect(to, rad, rad, p); if (icon != null) { int k = 7; float s = r.width() / k, y = r.height() / k; Rect src = new Rect(); for (int i = 0; i < k * k; i++) { int a = i % k, b = i / k; src.set(icon.getWidth() * a / k, icon.getHeight() * b / k, icon.getWidth() * (a + 1) / k, icon.getHeight() * (b + 1) / k); float dx = (a - (k - 1) / 2f + rnd[i] - .5f) * d * 58 * t, dy = (b - (k - 1) / 2f + rnd[i + 60] - .5f) * d * 58 * t + d * 90 * t * t, z = 1 - .5f * t; float x0 = r.left + a * s + dx, y0 = r.top + b * y + dy; p.setColor(0xFF000000); p.setAlpha(Math.round(255 * Math.max(0, 1 - t))); c.save(); c.rotate((rnd[i + 120] - .5f) * 240 * t, x0 + s / 2, y0 + y / 2); at.set(x0, y0, x0 + s * z, y0 + y * z); c.drawBitmap(icon, src, at, p); c.restore(); } p.setAlpha(255); }
        }
    }
}
