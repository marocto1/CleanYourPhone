package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.os.Build;

/** Снимок стола: только сам стол, без других приложений. Нужен для картинки темы и для помощника на компьютере. */
final class Mini {
    static Bitmap now(Home h, int width) {
        int w = Math.max(1, h.desk.W), hh = Math.max(1, h.desk.H); float k = (float) width / w; int bw = width, bh = Math.max(1, Math.round(hh * k)); Glass.shader = false;
        try {
            if (Build.VERSION.SDK_INT >= 28) { Picture p = new Picture(); draw(h, p.beginRecording(bw, bh), k); p.endRecording(); Bitmap b = Bitmap.createBitmap(p, bw, bh, Bitmap.Config.HARDWARE), r = b == null ? null : b.copy(Bitmap.Config.ARGB_8888, false); if (r != null) return r; }
            Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); draw(h, new Canvas(b), k); return b;
        } catch (RuntimeException e) { android.util.Log.w(Home.LOG, "mini", e); return null; } finally { h.gfx.calm(); }
    }
    private static void draw(Home h, Canvas c, float k) { c.scale(k, k); c.drawColor(h.back.system ? h.cfg.wall[0] | 0xFF000000 : 0xFF000000); h.back.draw(c); h.desk.draw(c); if (h.back.over.getVisibility() == android.view.View.VISIBLE) h.back.over.draw(c); }
}
