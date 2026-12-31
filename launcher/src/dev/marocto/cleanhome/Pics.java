package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.LruCache;
import java.io.File;

/** Картинки темы: в памяти копия под размер экрана, на диске оригинал без пережатия. */
final class Pics {
    static final long MAX_PIXELS = 100_000_000L; static int limit = 2400;
    private static LruCache<String, Bitmap> cache = make(24 << 20);
    private static LruCache<String, Bitmap> make(int bytes) { return new LruCache<String, Bitmap>(bytes) { @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); } }; }
    static void size(int bytes) { cache = make(bytes); }
    static void clear() { cache.evictAll(); }

    static Bitmap get(String name, int side) {
        if (name == null || name.isEmpty() || side <= 0) return null; side = Math.min(side, limit); int step = 64; while (step < side) step *= 2;
        String key = name + "|" + step; Bitmap b = cache.get(key); if (b != null) return b;
        b = load(Home.file(name), side); if (b != null) cache.put(key, b); return b;
    }
    /** Меньшая сторона не меньше side, если оригинал позволяет. Сначала читаем только размеры: огромную картинку не раскрываем. */
    static Bitmap load(File f, int side) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); long px = (long) o.outWidth * o.outHeight;
            if (o.outWidth <= 0 || px > MAX_PIXELS) return null;
            int s = 1, big = Math.max(o.outWidth, o.outHeight); while (big / (s * 2) >= side) s *= 2;
            o.inJustDecodeBounds = false; o.inSampleSize = s; Bitmap b = BitmapFactory.decodeFile(f.getPath(), o); if (b == null) return null;
            int turn = turn(f); if (turn != 0) { android.graphics.Matrix m = new android.graphics.Matrix(); m.setRotate(turn); b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true); }
            b.setHasMipMap(true); return b;
        } catch (Throwable t) { return null; }
    }
    private static int turn(File f) {
        if (!f.getName().toLowerCase().matches(".*\\.jpe?g")) return 0;
        try { int o = new android.media.ExifInterface(f.getPath()).getAttributeInt("Orientation", 1); return o == 6 ? 90 : o == 3 ? 180 : o == 8 ? 270 : 0; } catch (Exception e) { return 0; }
    }
    static Bitmap scale(Bitmap b, int w, int h) { Bitmap r = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888); new Canvas(r).drawBitmap(b, null, new android.graphics.Rect(0, 0, r.getWidth(), r.getHeight()), new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG)); return r; }

    /** Размытие: три прохода усреднения, по виду почти гауссово. Работает на уменьшенной копии. */
    static Bitmap blur(Bitmap b, int r) {
        if (r < 1) return b; int w = b.getWidth(), h = b.getHeight(); int[] a = new int[w * h], t = new int[w * h]; b.getPixels(a, 0, w, 0, 0, w, h);
        for (int n = 0; n < 3; n++) { pass(a, t, w, h, r); pass(t, a, h, w, r); }
        Bitmap o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); o.setPixels(a, 0, w, 0, 0, w, h); return o;
    }
    private static void pass(int[] in, int[] out, int w, int h, int r) {
        int n = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, ar = 0, ag = 0, ab = 0, aa = 0;
            for (int i = -r; i <= r; i++) { int p = in[row + Math.max(0, Math.min(w - 1, i))]; aa += p >>> 24; ar += (p >> 16) & 255; ag += (p >> 8) & 255; ab += p & 255; }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = (aa / n) << 24 | (ar / n) << 16 | (ag / n) << 8 | ab / n;
                int p = in[row + Math.max(0, x - r)], q = in[row + Math.min(w - 1, x + r + 1)];
                aa += (q >>> 24) - (p >>> 24); ar += ((q >> 16) & 255) - ((p >> 16) & 255); ag += ((q >> 8) & 255) - ((p >> 8) & 255); ab += (q & 255) - (p & 255);
            }
        }
    }
    /** Три главных цвета картинки: по ним красится тема. */
    static int[] colors(Bitmap b) {
        Bitmap s = scale(b, 48, 48); int[] px = new int[48 * 48]; s.getPixels(px, 0, 48, 0, 0, 48, 48); float[][] bin = new float[24][4];
        for (int c : px) { if ((c >>> 24) < 128) continue; float[] h = Fill.hsv(c); int k = h[1] < .15f || h[2] < .12f ? -1 : (int) (h[0] / 30) % 12 + (h[2] > .55f ? 12 : 0); if (k < 0) continue; float w = h[1] * h[2]; bin[k][0] += w; bin[k][1] += ((c >> 16) & 255) * w; bin[k][2] += ((c >> 8) & 255) * w; bin[k][3] += (c & 255) * w; }
        int[] r = new int[3]; int avg = Fill.mix(px[0], px[px.length - 1], .5f) | 0xFF000000;
        for (int n = 0; n < 3; n++) { int best = 0; for (int k = 1; k < 24; k++) if (bin[k][0] > bin[best][0]) best = k; float w = bin[best][0]; r[n] = w < 4 ? (n == 0 ? avg : r[n - 1]) : 0xFF000000 | (int) (bin[best][1] / w) << 16 | (int) (bin[best][2] / w) << 8 | (int) (bin[best][3] / w); for (int k = 0; k < 24; k++) if (k % 12 == best % 12) bin[k][0] = 0; }
        return r;
    }
}
