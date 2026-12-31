package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Movie;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import java.io.File;
import java.io.RandomAccessFile;
import java.util.HashMap;
import java.util.Map;

/** GIF и движущийся WebP. С Android 9 их раскрывает система, раньше GIF играет Movie, а WebP стоит на первом кадре. */
final class Anim {
    private static final class One { Drawable d; Movie m; Bitmap b; long start = SystemClock.uptimeMillis(); int seen; }
    private static final Map<String, One> open = new HashMap<>(); private static final Map<String, Boolean> kinds = new HashMap<>();

    static boolean moving(String n) {
        if (n == null || n.isEmpty()) return false; Boolean b = kinds.get(n); if (b != null) return b; boolean r = false; File f = Home.file(n);
        try (RandomAccessFile a = new RandomAccessFile(f, "r")) { byte[] h = new byte[32]; int k = a.read(h); String s = new String(h, 0, Math.max(0, k), "ISO-8859-1"); r = s.startsWith("GIF8") && gif(a) || s.startsWith("RIFF") && s.contains("WEBPVP8X") && (h[20] & 2) != 0 && Build.VERSION.SDK_INT >= 28; } catch (Exception e) { } kinds.put(n, r); return r;
    }
    private static boolean gif(RandomAccessFile a) throws Exception { a.seek(0); byte[] all = new byte[(int) Math.min(a.length(), 4 << 20)]; a.readFully(all); int n = 0; for (int i = 0; i + 3 < all.length; i++) if (all[i] == 0x21 && (all[i + 1] & 255) == 0xF9 && all[i + 2] == 4) if (++n > 1) return true; return false; }
    static void forget() { stop(); open.clear(); kinds.clear(); }
    static void stop() { if (Build.VERSION.SDK_INT >= 28) for (One o : open.values()) if (o.d instanceof AnimatedImageDrawable) ((AnimatedImageDrawable) o.d).stop(); }

    static Drawable drawable(String n, int side) {
        One o = open.get(n); if (o == null) { o = new One(); open.put(n, o); File f = Home.file(n);
            try { if (Build.VERSION.SDK_INT >= 28) o.d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(f), (dec, info, src) -> { int w = info.getSize().getWidth(), h = info.getSize().getHeight(); if ((long) w * h > Pics.MAX_PIXELS) throw new IllegalArgumentException(); int s = 1; while (Math.max(w, h) / (s * 2) >= side) s *= 2; dec.setTargetSampleSize(s); }); else o.m = Movie.decodeFile(f.getPath()); } catch (Throwable t) { } }
        if (Build.VERSION.SDK_INT >= 28 && o.d instanceof AnimatedImageDrawable && !((AnimatedImageDrawable) o.d).isRunning()) ((AnimatedImageDrawable) o.d).start(); return o.d;
    }
    /** Нынешний кадр картинкой: так на него ложатся тон, обрезка и тень. */
    static Bitmap frame(Home h, String n, int side) {
        side = Math.min(side, 720); Drawable d = drawable(n, side); One o = open.get(n);
        if (d != null) { int w = d.getIntrinsicWidth(), hh = d.getIntrinsicHeight(); if (w <= 0) return null; float k = Math.min(1, (float) side / Math.max(w, hh)); if (o.b == null) o.b = Bitmap.createBitmap(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(hh * k)), Bitmap.Config.ARGB_8888); o.b.eraseColor(0); d.setBounds(0, 0, o.b.getWidth(), o.b.getHeight()); d.draw(new Canvas(o.b)); return o.b; }
        if (o.m != null && o.m.width() > 0) { if (o.b == null) o.b = Bitmap.createBitmap(o.m.width(), o.m.height(), Bitmap.Config.ARGB_8888); o.b.eraseColor(0); int len = Math.max(100, o.m.duration()); o.m.setTime((int) ((SystemClock.uptimeMillis() - o.start) % len)); o.m.draw(new Canvas(o.b), 0, 0); return o.b; } return Pics.get(n, side);
    }
}
