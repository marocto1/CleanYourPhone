package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import java.io.File;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Чем рисует лаунчер: фигуры, буквы, подложки. Готовится при изменении настроек, не в кадре. */
final class Look {
    static float dp = 1; static boolean shadows = true; static int files;
    private static final Map<String, Typeface> FONTS = new HashMap<>();

    static void forget() { FONTS.clear(); files++; }
    static Fill plain(int c) { return new Fill(c, c, 0, false); }

    // ---------- фигуры ----------
    private interface Polar { double r(double t); }
    private static Path polar(float w, float h, Polar f) {
        Path p = new Path(); int n = 144;
        for (int i = 0; i < n; i++) { double t = i * 2 * Math.PI / n, r = f.r(t); float x = (float) (w / 2 * (1 + r * Math.cos(t))), y = (float) (h / 2 * (1 + r * Math.sin(t))); if (i == 0) p.moveTo(x, y); else p.lineTo(x, y); }
        p.close(); return p;
    }
    private static Path rounded(float w, float h, float a, float b, float c, float d) { Path p = new Path(); p.addRoundRect(new RectF(0, 0, w, h), new float[]{a, a, b, b, c, c, d, d}, Path.Direction.CW); return p; }
    private static Path system;
    static Path shape(int kind, float w, float h, float r1, float r2, float r3, float r4) {
        float m = Math.min(w, h);
        switch (kind) {
            case S.shape_system:
                if (Build.VERSION.SDK_INT >= 26) { if (system == null) system = new Path(new AdaptiveIconDrawable(null, null).getIconMask()); Path p = new Path(system); RectF b = new RectF(); p.computeBounds(b, true); Matrix x = new Matrix(); x.setRectToRect(b, new RectF(0, 0, w, h), Matrix.ScaleToFit.FILL); p.transform(x); return p; }
            case S.shape_circle: { Path p = new Path(); p.addOval(new RectF(0, 0, w, h), Path.Direction.CW); return p; }
            case S.shape_squircle: return polar(w, h, t -> Math.pow(Math.pow(Math.abs(Math.cos(t)), 4.6) + Math.pow(Math.abs(Math.sin(t)), 4.6), -1 / 4.6));
            case S.shape_round: return rounded(w, h, m * .24f, m * .24f, m * .24f, m * .24f);
            case S.shape_square: { Path p = new Path(); p.addRect(0, 0, w, h, Path.Direction.CW); return p; }
            case S.shape_petal: return rounded(w, h, m / 2, m * .12f, m / 2, m * .12f);
            case S.shape_drop: return rounded(w, h, m / 2, m / 2, m * .1f, m / 2);
            case S.shape_hexagon: return polar(w, h, t -> { double a = ((t + Math.PI / 6) % (Math.PI / 3)) - Math.PI / 6, r = Math.cos(Math.PI / 6) / Math.cos(a); return r * (1 - .045 * Math.pow(Math.abs(a) / (Math.PI / 6), 6)); });
            case S.shape_star: return polar(w, h, t -> .88 + .12 * Math.cos(8 * t));
            case S.shape_clover: return polar(w, h, t -> .84 + .16 * Math.cos(4 * t + Math.PI));
            case S.shape_diamond: return polar(w, h, t -> Math.pow(Math.pow(Math.abs(Math.cos(t)), 1.18) + Math.pow(Math.abs(Math.sin(t)), 1.18), -1 / 1.18));
            default: return rounded(w, h, m * r1, m * r2, m * r3, m * r4);
        }
    }
    static Path icon(Cfg.Scope s, float w) { return shape(s.e(S.icon_shape), w, w, s.n(S.icon_r1) / 100, s.n(S.icon_r2) / 100, s.n(S.icon_r3) / 100, s.n(S.icon_r4) / 100); }

    // ---------- цвет ----------
    static void paint(Paint p, Fill f, float alpha, float l, float t, float r, float b) {
        if (!f.grad) { p.setShader(null); p.setColor(Fill.fade(f.a, alpha)); return; }
        double a = Math.toRadians(f.angle); float cx = (l + r) / 2, cy = (t + b) / 2, k = (float) (Math.abs(Math.cos(a)) * (r - l) + Math.abs(Math.sin(a)) * (b - t)) / 2, x = (float) Math.cos(a) * k, y = (float) Math.sin(a) * k;
        p.setColor(0xFF000000); p.setShader(new LinearGradient(cx - x, cy - y, cx + x, cy + y, Fill.fade(f.a, alpha), Fill.fade(f.b, alpha), Shader.TileMode.CLAMP));
    }

    // ---------- буквы ----------
    static Typeface font(String name, int weight, boolean italic) {
        String key = name + "|" + weight + "|" + italic; Typeface t = FONTS.get(key); if (t != null) return t;
        try {
            Typeface base;
            if (name.startsWith("fonts/")) { File f = Home.file(name); base = f.length() > 0 ? Typeface.createFromFile(f) : Typeface.DEFAULT; }
            else base = Typeface.create(name.isEmpty() ? "sans-serif" : name, Typeface.NORMAL);
            if (Build.VERSION.SDK_INT >= 28) t = Typeface.create(base, weight, italic);
            else if (name.isEmpty() && weight != 400) t = Typeface.create(weight <= 200 ? "sans-serif-thin" : weight == 300 ? "sans-serif-light" : weight == 500 ? "sans-serif-medium" : weight >= 800 ? "sans-serif-black" : "sans-serif", (weight == 600 || weight == 700 ? Typeface.BOLD : 0) | (italic ? Typeface.ITALIC : 0));
            else t = Typeface.create(base, (weight >= 600 ? Typeface.BOLD : 0) | (italic ? Typeface.ITALIC : 0));
        } catch (RuntimeException e) { t = Typeface.DEFAULT; }
        FONTS.put(key, t); return t;
    }

    static final class Txt {
        final TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG | Paint.LINEAR_TEXT_FLAG); final Fill fill; final int cas, shColor; final float up, down, cap, sh; final boolean mine;
        Txt(Cfg.Scope s, int b, float scale) {
            int w = Math.round(s.n(b + 2)); boolean it = s.on(b + 3); p.setTypeface(font(s.s(b), w, it)); p.setTextSize(s.n(b + 1) * dp * scale); fill = s.c(b + 4); mine = s.mine(b + 4); p.setLetterSpacing(s.n(b + 5) / 100); cas = s.e(b + 6);
            sh = shadows ? s.n(b + 7) * dp * scale : 0; shColor = s.col(b + 8); if (sh > 0) p.setShadowLayer(sh, 0, sh * .25f, shColor); p.setColor(fill.a);
            p.setFontFeatureSettings("tnum"); Paint.FontMetrics f = p.getFontMetrics(); up = -f.ascent; down = f.descent; cap = up * .76f;
        }
        String fix(String s) { return cas == S.case_upper ? s.toUpperCase(Locale.getDefault()) : cas == S.case_lower ? s.toLowerCase(Locale.getDefault()) : s; }
        float width(String s) { return p.measureText(s); }
        float line() { return up + down; }
        String cut(String s, float w) { return width(s) <= w ? s : TextUtils.ellipsize(s, p, w, TextUtils.TruncateAt.END).toString(); }
        void draw(Canvas c, String s, float x, float base, float alpha) {
            boolean bare = false; if (fill.grad) paint(p, fill, alpha, x, base - up, x + width(s), base + down); else { int f = mine || under == 0 ? fill.a : readable(fill.a, under, sh > 0 ? 1.9 : 3); bare = f != fill.a && sh > 0 && Fill.light(f) < .3; if (bare) p.clearShadowLayer(); p.setColor(Fill.fade(f, alpha)); }
            c.drawText(s, x, base, p); p.setShader(null); if (bare) p.setShadowLayer(sh, 0, sh * .25f, shColor);
        }
    }
    /** Цвет фона под буквами, пока рисуется стол. 0: буквы стоят на своей подложке, следить не за чем. */
    static int under, wallTone;
    static void over(float x, float y, float w, float h) {
        int r = 0, g = 0, b = 0, n = 0; for (int i = 0; i < 3; i++) for (int j = 0; j < 2; j++) { int q = Glass.under(x + w * (.2f + .3f * i), y + h * (.3f + .4f * j)); if (q != 0) { r += q >> 16 & 255; g += q >> 8 & 255; b += q & 255; n++; } }
        under = n == 0 ? wallTone : 0xFF000000 | r / n << 16 | g / n << 8 | b / n;
    }
    /** Тот же цвет, но сдвинутый к белому или чёрному ровно настолько, чтобы его было видно. */
    static int readable(int c, int back, double need) {
        int f = Fill.mix(back, c | 0xFF000000, (c >>> 24) / 255f); if (Fill.contrast(f, back) >= need) return c; int to = Fill.contrast(0xFFFFFFFF, back) >= Math.min(need, Fill.contrast(0xFF101114, back)) ? 0xFFFFFFFF : 0xFF101114; if (Fill.light(f) > Fill.light(back) != Fill.light(to) > Fill.light(back)) return Fill.mix(back, to, .84f); /* белое на светлом: серого мало, нужен тёмный оттенок самого фона */
        for (float k = .1f; k < 1; k += .1f) { int q = Fill.mix(c | 0xFF000000, to, k); if (Fill.contrast(q, back) >= need) return q; } return to;
    }
    /** Стиль букв настройки: девять ключей подряд начиная с b. */
    static Txt txt(Cfg.Scope s, int b) { Object o = s.look(b); return o instanceof Txt ? (Txt) o : s.look(b, new Txt(s, b, 1)); }

    // ---------- подложки ----------
    static final class Box {
        final Fill fill; final float alpha, line, shadow; final int mat, lineColor; final float[] r; final String pic; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), q = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path path, given; private float w = -1, h, kr = -1; private Object glass; private Bitmap img;
        Box(Cfg.Scope s, int b) {
            fill = s.c(b); alpha = s.n(b + 1) / 100; mat = s.e(b + 2); r = new float[]{s.n(b + 3) * dp, s.n(b + 4) * dp, s.n(b + 5) * dp, s.n(b + 6) * dp}; line = s.n(b + 7) * dp; lineColor = s.col(b + 8); shadow = s.n(b + 9) * dp; pic = s.s(b + 10);
        }
        boolean live() { return mat != S.mat_plain; }
        boolean empty() { return mat == S.mat_plain && pic.isEmpty() && (alpha == 0 || fill.empty()) && line == 0; }
        Box as(Path shape) { given = shape; w = -1; return this; }
        /** sx, sy: где левый верхний угол стоит на экране, нужно стеклу. k: доля скругления при раскрытии. */
        void draw(Canvas c, float l, float t, float rr, float b, float sx, float sy, float a) {
            float nw = rr - l, nh = b - t; if (nw <= 0 || nh <= 0 || a <= 0) return;
            if (nw != w || nh != h) {
                w = nw; h = nh; float m = Math.min(w, h) / 2;
                if (given != null) path = given; else { path = new Path(); path.addRoundRect(new RectF(0, 0, w, h), new float[]{Math.min(r[0], m), Math.min(r[0], m), Math.min(r[1], m), Math.min(r[1], m), Math.min(r[2], m), Math.min(r[2], m), Math.min(r[3], m), Math.min(r[3], m)}, Path.Direction.CW); }
            }
            c.save(); c.translate(l, t);
            if (shadow > 0 && shadows && !bare) shade(c, a);
            boolean done = false;
            if (!pic.isEmpty()) { if (img == null || img.isRecycled()) img = Pics.get(pic, Math.round(Math.max(w, h))); if (img != null) { p.setShader(cover(img, w, h, false, false)); p.setAlpha(Math.round(255 * a)); c.drawPath(path, p); p.setAlpha(255); p.setShader(null); done = true; } }
            if (!done && mat != S.mat_plain && Glass.ready()) { glass = Glass.draw(c, glass, path, w, h, r, sx, sy, fill, alpha, mat == S.mat_glass, a, given != null); done = true; }
            if (!done) { boolean pane = mat != S.mat_plain; float al = pane ? Math.max(alpha, .82f) : alpha; paint(p, !pane ? fill : fill.empty() ? plain(Glass.tone) : plain(Fill.mix(Glass.tone, 0xFF000000 | fill.a, Math.min(1, alpha))), al * a, 0, 0, w, h); if ((p.getColor() >>> 24) != 0 || p.getShader() != null) c.drawPath(path, p); p.setShader(null); }
            if (line > 0) { q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(line * 2); q.setColor(Fill.fade(lineColor, a)); c.save(); c.clipPath(path); c.drawPath(path, q); c.restore(); }
            c.restore();
        }
        boolean bare; /** Тень большого листа: рисует её тот, кто под листом, иначе она обрежется его краем. Нужны только верх и бока. */
        void cast(Canvas c, float w, float h, float a) {
            bare = true; if (shadow <= 0 || !shadows || a <= 0) return; float up = Math.max(r[0], r[1]), o = shadow * 2; Path was = path; path = new Path(); path.addRoundRect(new RectF(0, 0, w, h), new float[]{r[0], r[0], r[1], r[1], 0, 0, 0, 0}, Path.Direction.CW); c.save(); c.clipRect(-o, -o, w, up); shade(c, a); c.restore(); path = was;
        }
        private void shade(Canvas c, float a) {
            q.setStyle(Paint.Style.FILL); 
            if (Build.VERSION.SDK_INT >= 28 || !c.isHardwareAccelerated()) { q.setColor(0xFF000000); q.setShadowLayer(shadow, 0, shadow * .35f, Fill.fade(0xFF000000, .32f * a)); c.save(); if (Build.VERSION.SDK_INT >= 26) c.clipOutPath(path); else c.clipPath(path, android.graphics.Region.Op.DIFFERENCE); c.drawPath(path, q); c.restore(); q.clearShadowLayer(); }
            else { q.setStyle(Paint.Style.STROKE); for (int i = 5; i > 0; i--) { q.setStrokeWidth(shadow * 2 * i / 5); q.setColor(Fill.fade(0xFF000000, .05f * a)); c.drawPath(path, q); } }
        }
    }
    static Box box(Cfg.Scope s, int b) { Object o = s.look(b); return o instanceof Box ? (Box) o : s.look(b, new Box(s, b)); }

    /** Картинка заполняет прямоугольник без искажений. */
    static BitmapShader cover(Bitmap b, float w, float h, boolean fit, boolean flip) {
        BitmapShader s = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); float kx = w / b.getWidth(), ky = h / b.getHeight(), k = fit ? Math.min(kx, ky) : Math.max(kx, ky);
        Matrix m = new Matrix(); m.setScale(flip ? -k : k, k); m.postTranslate(flip ? (w + b.getWidth() * k) / 2 : (w - b.getWidth() * k) / 2, (h - b.getHeight() * k) / 2); s.setLocalMatrix(m); return s;
    }
}
