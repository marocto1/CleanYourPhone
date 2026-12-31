package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import java.util.Random;

/** Источник фона: один и тот же для стола и для системных живых обоев. */
final class Scene {
    // ---------- неподвижная часть: запекается один раз в фоне ----------
    static final class Want {
        final int kind, art, c1, c2, c3, fit; final Fill fill, tint; final String image; final float dim, blur, sat, scroll; final int w, h; final boolean low; final String key;
        Want(Cfg.Scope s, int w, int h, boolean dark, float blurK, int quality) {
            kind = s.e(S.wall_kind); art = s.e(S.wall_art); c1 = s.col(S.wall_c1); c2 = s.col(S.wall_c2); c3 = s.col(S.wall_c3); fit = s.e(S.wall_fit); fill = s.c(S.wall_fill); tint = s.c(S.wall_tint); String n = s.s(S.wall_night), fr = s.s(S.wall_frames); image = kind == S.wallkind_picture ? dark && !n.isEmpty() ? n : s.s(S.wall_image) : kind == S.wallkind_video ? s.s(S.wall_video) : kind == S.wallkind_frames ? fr.split(",")[0].trim() : "";
            dim = s.n(S.wall_dim) / 100; blur = s.n(S.wall_blur) * Look.dp * blurK; sat = s.n(S.wall_sat) / 100; scroll = s.n(S.wall_scroll) / 100; this.w = Math.round(w * (1 + (kind == S.wallkind_color || kind == S.wallkind_system ? 0 : scroll * .4f + (s.n(S.wall_drift) > 0 ? .06f : 0)))); this.h = h; low = quality == S.quality_low; int q = quality;
            key = kind + "|" + art + "|" + c1 + "|" + c2 + "|" + c3 + "|" + fit + "|" + fill.a + "," + fill.b + "," + fill.angle + "|" + tint.a + "," + tint.b + "," + tint.angle + "|" + image + "|" + dim + "|" + blur + "|" + sat + "|" + this.w + "x" + h + "|" + q + "|" + Look.files;
        }
    }
    static final class Base { Bitmap pic, clear, soft; int[] colors; boolean dark, low; /* тёмный ли верх и низ */ }

    static Base bake(Want o) {
        Base r = new Base(); if (o.kind == S.wallkind_system) return r; float k = o.low ? .6f : 1; int w = Math.max(1, Math.round(o.w * k)), h = Math.max(1, Math.round(o.h * k)); Bitmap b = Bitmap.createBitmap(w, h, o.low && o.kind != S.wallkind_art && o.kind != S.wallkind_color ? Bitmap.Config.RGB_565 : Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG | Paint.ANTI_ALIAS_FLAG); c.drawColor(0xFF000000);
        if (o.kind == S.wallkind_color) { Look.paint(p, o.fill, 1, 0, 0, w, h); c.drawRect(0, 0, w, h, p); }
        else if (o.kind == S.wallkind_art) art(c, o, w, h, Look.dp * k);
        else { Bitmap src = o.kind == S.wallkind_video && !Anim.moving(o.image) ? Video.poster(o.image) : Pics.load(Home.file(o.image), Math.max(w, h)); if (src == null) { Look.paint(p, new Fill(o.c1, o.c2, 60, true), 1, 0, 0, w, h); c.drawRect(0, 0, w, h, p); } else { if (o.fit == S.fit_fit) { Bitmap back = Pics.blur(Pics.scale(src, 40, 80), 4); p.setShader(Look.cover(back, w, h, false, false)); c.drawRect(0, 0, w, h, p); float q = Math.min((float) w / src.getWidth(), (float) h / src.getHeight()); c.save(); c.translate((w - src.getWidth() * q) / 2, (h - src.getHeight() * q) / 2); c.scale(q, q); p.setShader(null); c.drawBitmap(src, 0, 0, p); c.restore(); } else { p.setShader(Look.cover(src, w, h, false, false)); c.drawRect(0, 0, w, h, p); } } }
        p.setShader(null);
        if (o.blur > 0) { int s = Math.max(2, Math.min(12, Math.round(o.blur * k / 3))); Bitmap m = Pics.blur(Pics.scale(b, w / s, h / s), Math.max(1, Math.round(o.blur * k / s / 2))); c.drawBitmap(m, null, new RectF(0, 0, w, h), p); }
        if (o.sat != 1) { ColorMatrix m = new ColorMatrix(); m.setSaturation(o.sat); p.setColorFilter(new ColorMatrixColorFilter(m)); Bitmap copy = b.copy(b.getConfig(), false); c.drawBitmap(copy, 0, 0, p); p.setColorFilter(null); }
        if (!o.tint.empty()) { Look.paint(p, o.tint, 1, 0, 0, w, h); c.drawRect(0, 0, w, h, p); p.setShader(null); } if (o.dim > 0) c.drawColor(Fill.fade(0xFF000000, o.dim));
        r.colors = Pics.colors(b); finish(r, b, o.w, h); r.pic = b; if (Build.VERSION.SDK_INT >= 28 && !o.low) { Bitmap hw = b.copy(Bitmap.Config.HARDWARE, false); if (hw != null) r.pic = hw; } return r;
    }
    /** Копии для стекла: видимая середина фона в четверть и в шестнадцатую экрана. */
    static void finish(Base r, Bitmap b, int w, int h) { int cw = Math.max(8, w / 4), ch = Math.max(8, h / 4); r.clear = Pics.scale(b, cw, ch); r.soft = Pics.blur(Pics.scale(r.clear, Math.max(4, w / 14), Math.max(4, h / 14)), Math.max(1, Math.round(Look.dp * 13 / 14))); r.dark = Fill.light(r.soft.getPixel(r.soft.getWidth() / 2, 0)) < .32; r.low = Fill.light(r.soft.getPixel(r.soft.getWidth() / 2, r.soft.getHeight() - 1)) < .32; }

    private static void art(Canvas c, Want o, int w, int h, float d) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG); Random r = new Random(41);
        switch (o.art) {
            case S.art_orbs: c.drawColor(o.c1); spot(c, p, w * .85f, h * .12f, w * 1.0f, o.c2, .95f); spot(c, p, w * .05f, h * .55f, w * .95f, o.c3, .75f); spot(c, p, w * .95f, h * .95f, w * .9f, o.c2, .8f); spot(c, p, w * .35f, h * .28f, w * .5f, Fill.mix(o.c3, 0xFFFFFFFF, .35f), .5f); break;
            case S.art_hills: { Look.paint(p, new Fill(o.c3, o.c2, 90, true), 1, 0, 0, w, h * .8f); c.drawRect(0, 0, w, h, p); p.setShader(null); spot(c, p, w * .68f, h * .24f, w * .22f, 0xFFFFFFFF, .55f); for (int n = 0; n < 5; n++) { float q = n / 4f; Path f = new Path(); f.moveTo(0, h); for (int x = 0; x <= 60; x++) { double t = x / 60.0; f.lineTo(w * x / 60f, (float) (h * (.46 + .115 * n) + Math.sin(t * (3.2 + n * .9) + n * 1.7) * h * .042 + Math.sin(t * 9 + n * 3) * h * .009)); } f.lineTo(w, h); f.close(); int col = Fill.mix(o.c2, o.c1, .18f + q * .82f); Look.paint(p, new Fill(Fill.mix(col, 0xFFFFFFFF, .07f), col, 90, true), 1, 0, h * .4f, w, h); c.drawPath(f, p); p.setShader(null); } break; }
            case S.art_paper: { Look.paint(p, new Fill(o.c1, Fill.mix(o.c1, o.c2, .5f), 80, true), 1, 0, 0, w, h); c.drawRect(0, 0, w, h, p); p.setShader(null); for (int n = 0; n < 26; n++) spot(c, p, r.nextFloat() * w, r.nextFloat() * h, w * (.08f + r.nextFloat() * .3f), o.c2, .05f + r.nextFloat() * .13f); p.setStrokeWidth(Math.max(1, d * .5f)); for (int n = 0; n < 2600; n++) { float x = r.nextFloat() * w, y = r.nextFloat() * h, a = r.nextFloat() * 6.3f, l = d * (2 + r.nextFloat() * 9); p.setColor(Fill.fade(r.nextBoolean() ? o.c3 : 0xFFFFFFFF, .03f + r.nextFloat() * .07f)); c.drawLine(x, y, x + (float) Math.cos(a) * l, y + (float) Math.sin(a) * l, p); }
                for (int side = 0; side < 4; side++) { boolean ver = side < 2; float x0 = side == 0 ? 0 : side == 1 ? w : 0, y0 = side == 2 ? 0 : side == 3 ? h : 0; float dep = w * .13f; Shader s = ver ? new LinearGradient(x0, 0, side == 0 ? dep : w - dep, 0, Fill.fade(o.c3, .42f), 0, Shader.TileMode.CLAMP) : new LinearGradient(0, y0, 0, side == 2 ? dep : h - dep, Fill.fade(o.c3, .42f), 0, Shader.TileMode.CLAMP); p.setShader(s); p.setColor(0xFF000000); c.drawRect(0, 0, w, h, p); p.setShader(null); } break; }
            case S.art_lines: { Look.paint(p, new Fill(o.c1, Fill.mix(o.c1, o.c2, .35f), 70, true), 1, 0, 0, w, h); c.drawRect(0, 0, w, h, p); p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d * 1.4f); for (int n = 0; n < 34; n++) { Path f = new Path(); for (int x = 0; x <= 70; x++) { double t = x / 70.0; float yy = (float) (h * (.2 + n * .021) + Math.sin(t * 4.2 + n * .11) * h * .10 * Math.sin(t * 2.4 + .4) + Math.cos(t * 7 + n * .07) * h * .02); if (x == 0) f.moveTo(0, yy); else f.lineTo(w * x / 70f, yy); } p.setColor(Fill.fade(Fill.mix(o.c2, o.c3, n / 33f), .28f + .5f * (float) Math.sin(n / 33.0 * Math.PI))); c.drawPath(f, p); } break; }
            default: { Look.paint(p, new Fill(o.c1, Fill.mix(o.c1, o.c2, .7f), 100, true), 1, 0, 0, w, h); c.drawRect(0, 0, w, h, p); p.setShader(null); spot(c, p, w * .8f, h * .2f, w * .9f, o.c2, .7f);
                for (int n = 0; n < 5; n++) { Path f = new Path(); float y = h * (.36f + n * .125f); f.moveTo(0, y + h * .09f); f.cubicTo(w * .28f, y - h * (.13f - n * .012f), w * .56f, y + h * (.18f - n * .01f), w, y - h * .03f); f.lineTo(w, h); f.lineTo(0, h); f.close(); int a = Fill.mix(o.c2, o.c3, n / 4f), b = Fill.mix(o.c1, o.c2, .2f + n * .1f); p.setShader(new LinearGradient(0, y - h * .1f, w * .7f, h * .98f, Fill.fade(a, .92f), Fill.fade(b, .96f), Shader.TileMode.CLAMP)); p.setShadowLayer(d * 26, 0, -d * 7, 0x66000000); p.setColor(0xFF000000); c.drawPath(f, p); p.clearShadowLayer(); p.setShader(null); } }
        }
    }
    private static void spot(Canvas c, Paint p, float x, float y, float r, int col, float a) { p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000); p.setShader(new RadialGradient(x, y, r, new int[]{Fill.fade(col, a), Fill.fade(col, a * .55f), Fill.fade(col, a * .16f), Fill.fade(col, 0)}, new float[]{0, .35f, .7f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(x, y, r, p); p.setShader(null); }

    // ---------- движущаяся часть ----------
    static final class Parts {
        int kind, n, w, h; float size, speed, wind, alpha, tx = -1, ty, time; Fill color; Bitmap sprite; float[] x, y, z, a; private final Random r = new Random(11); private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG); private final RectF at = new RectF(); private Object flow; boolean touch;
        static Parts make(Cfg.Scope s, int w, int h, float share) {
            int k = s.e(S.fx_kind); boolean lights = s.on(S.fx_garland); if (k == S.fx_none && !lights || w == 0 || share <= 0 && !lights) return null; Parts q = new Parts(); if (lights) q.hang(w); if (share <= 0) k = S.fx_none; q.kind = k; q.w = w; q.h = h; q.size = s.n(S.fx_size) * Look.dp; q.speed = s.n(S.fx_speed) / 100; q.wind = s.n(S.fx_wind) / 100; q.alpha = s.n(S.fx_alpha) / 100; q.color = s.c(S.fx_color); q.touch = s.on(S.fx_touch); String im = s.s(S.fx_image); q.n = k == S.fx_none ? 0 : Math.max(1, Math.round(s.n(S.fx_count) * share)); if (k == S.fx_smoke) q.n = Math.min(q.n, 60);
            q.x = new float[q.n]; q.y = new float[q.n]; q.z = new float[q.n]; q.a = new float[q.n]; for (int i = 0; i < q.n; i++) { q.x[i] = q.r.nextFloat() * w; q.y[i] = q.r.nextFloat() * h; q.z[i] = .35f + .65f * q.r.nextFloat(); q.a[i] = q.r.nextFloat() * 6.283f; } if (!im.isEmpty()) q.sprite = Pics.get(im, Math.max(16, Math.round(q.size * 2))); if (q.sprite == null && k != S.fx_flow && k != S.fx_none) q.sprite = q.sprite(k); return q;
        }
        // Гирлянда: провод и лампочки своего рисунка. Готовые картинки, в кадре меняется только яркость.
        private static final int[] BULB = {0xFFFF5A4F, 0xFFFFC94D, 0xFF4FD07A, 0xFF5AB0FF}; private Path wire; private Bitmap[] bulbs; private float[] bx, by, br; private Paint cord;
        private void hang(int w) {
            float d = Look.dp, span = w / 2f, top = 6 * d, sag = 46 * d; int per = 7; wire = new Path(); wire.moveTo(-span * .25f, top); bx = new float[per * 3]; by = new float[per * 3]; br = new float[per * 3]; int m = 0;
            for (int g = 0; g < 3; g++) { float x0 = -span * .25f + g * span * .84f, x1 = x0 + span * .84f, low = sag * (g == 1 ? 1.15f : .9f); wire.quadTo((x0 + x1) / 2, top + low * 2, x1, top); for (int i = 0; i < per; i++) { float t = (i + .5f) / per, q = 1 - t; bx[m] = q * q * x0 + 2 * q * t * (x0 + x1) / 2 + t * t * x1; by[m] = top * (q * q + t * t) + 2 * q * t * (top + low * 2); br[m++] = (float) Math.toDegrees(Math.atan2(low * 2 * (1 - 2 * t), span * .42f)) * .35f; } }
            cord = new Paint(Paint.ANTI_ALIAS_FLAG); cord.setStyle(Paint.Style.STROKE); cord.setStrokeWidth(1.6f * d); cord.setColor(0xFF2E5B3C); bulbs = new Bitmap[BULB.length]; int s = Math.round(44 * d);
            for (int i = 0; i < bulbs.length; i++) { Bitmap b = bulbs[i] = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); float m0 = s / 2f; q.setShader(new RadialGradient(m0, m0, m0, new int[]{Fill.fade(BULB[i], .55f), Fill.fade(BULB[i], .14f), 0}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(m0, m0, m0, q); Path f = new Path(); f.moveTo(m0, m0 + s * .2f); f.cubicTo(m0 - s * .15f, m0 + s * .08f, m0 - s * .11f, m0 - s * .1f, m0, m0 - s * .1f); f.cubicTo(m0 + s * .11f, m0 - s * .1f, m0 + s * .15f, m0 + s * .08f, m0, m0 + s * .2f); q.setShader(new LinearGradient(m0 - s * .1f, 0, m0 + s * .12f, 0, Fill.mix(BULB[i], 0xFFFFFFFF, .55f), BULB[i], Shader.TileMode.CLAMP)); c.drawPath(f, q); q.setShader(null); q.setColor(0xFF24472F); c.drawRoundRect(m0 - s * .05f, m0 - s * .17f, m0 + s * .05f, m0 - s * .08f, s * .02f, s * .02f, q); }
        }
        private void garland(Canvas c) { c.drawPath(wire, cord); int s = bulbs[0].getWidth(); for (int i = 0; i < bx.length; i++) { p.setAlpha(Math.round(255 * (.55f + .45f * (float) Math.sin(time * 1.9f + i * 2.1f)))); c.save(); c.translate(bx[i], by[i]); c.rotate(br[i]); c.drawBitmap(bulbs[i % bulbs.length], -s / 2f, -s * .34f, p); c.restore(); } }
        private Bitmap sprite(int k) {
            int s = Math.max(8, Math.min(256, Math.round(size * (k == S.fx_smoke ? 4 : 2)))); Bitmap b = Bitmap.createBitmap(s, k == S.fx_rain ? s * 4 : s, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); float m = s / 2f; Look.paint(q, color, 1, 0, 0, s, s); int col = color.a;
            switch (k) {
                case S.fx_snow: q.setShader(new RadialGradient(m, m, m, new int[]{col, Fill.fade(col, .85f), 0}, new float[]{0, .45f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(m, m, m, q); break;
                case S.fx_rain: q.setShader(new LinearGradient(0, 0, 0, s * 4, Fill.fade(col, 0), col, Shader.TileMode.CLAMP)); c.drawRoundRect(m - s * .09f, 0, m + s * .09f, s * 4, s * .09f, s * .09f, q); break;
                case S.fx_ash: { Path f = new Path(); Random z = new Random(5); for (int i = 0; i < 9; i++) { double t = i * 2 * Math.PI / 9; float rr = m * (.45f + z.nextFloat() * .5f); float px = m + rr * (float) Math.cos(t), py = m + rr * .7f * (float) Math.sin(t); if (i == 0) f.moveTo(px, py); else f.lineTo(px, py); } f.close(); c.drawPath(f, q); break; }
                case S.fx_sparks: case S.fx_fireflies: q.setShader(new RadialGradient(m, m, m, new int[]{0xFFFFFFFF, col, Fill.fade(col, .35f), 0}, new float[]{0, .18f, .42f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(m, m, m, q); break;
                case S.fx_stars: { q.setShader(new RadialGradient(m, m, m, new int[]{0xFFFFFFFF, col, 0}, new float[]{0, .16f, .6f}, Shader.TileMode.CLAMP)); c.drawCircle(m, m, m, q); Path f = new Path(); f.moveTo(m, 0); f.quadTo(m, m, s, m); f.quadTo(m, m, m, s); f.quadTo(m, m, 0, m); f.quadTo(m, m, m, 0); q.setShader(null); q.setColor(col); c.drawPath(f, q); break; }
                case S.fx_petals: { Path f = new Path(); f.moveTo(m, s * .04f); f.cubicTo(s * 1.0f, s * .2f, s * .92f, s * .82f, m * 1.08f, s * .96f); f.lineTo(m, s * .84f); f.lineTo(m * .92f, s * .96f); f.cubicTo(s * .08f, s * .82f, 0, s * .2f, m, s * .04f); if (!color.grad) q.setShader(new LinearGradient(0, 0, 0, s, Fill.mix(col, 0xFFFFFFFF, .45f), col, Shader.TileMode.CLAMP)); c.drawPath(f, q); break; }
                case S.fx_feathers: feather(c, s, col); break;
                case S.fx_smoke: q.setShader(new RadialGradient(m, m, m, new int[]{Fill.fade(col, .34f), Fill.fade(col, .16f), 0}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(m, m, m, q); break;
                case S.fx_bubbles: q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(Math.max(1, s * .05f)); q.setColor(Fill.fade(col, .8f)); c.drawCircle(m, m, m * .9f, q); q.setStyle(Paint.Style.FILL); q.setShader(new RadialGradient(m, m, m * .9f, new int[]{0, Fill.fade(col, .05f), Fill.fade(col, .3f)}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(m, m, m * .9f, q); q.setShader(null); q.setColor(Fill.fade(0xFFFFFFFF, .85f)); c.drawCircle(m * .62f, m * .56f, m * .13f, q); break;
            }
            return b;
        }
        /** Перо своего рисунка: стержень, бородки, разрывы. */
        static void feather(Canvas c, float s, int col) {
            Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); q.setStyle(Paint.Style.STROKE); q.setStrokeCap(Paint.Cap.ROUND); q.setColor(col); Random z = new Random(3); int n = Math.max(18, Math.round(s / 2.2f));
            for (int i = 0; i < n; i++) { float t = i / (n - 1f), px = s * (.18f + .62f * t + .05f * (float) Math.sin(t * 3)), py = s * (.86f - .74f * t), l = s * .24f * (float) Math.pow(Math.sin(Math.PI * Math.min(1, t * .86f + .13f)), .75) * (z.nextInt(11) == 0 ? .55f : 1); q.setStrokeWidth(Math.max(1, s * .022f)); q.setColor(Fill.fade(col, .72f + .28f * z.nextFloat())); for (int side = -1; side <= 1; side += 2) { Path f = new Path(); f.moveTo(px, py); f.quadTo(px + side * l * .5f + l * .1f, py - l * (side < 0 ? .62f : .1f), px + side * l * .72f + l * .36f, py - l * (side < 0 ? 1.0f : .42f)); c.drawPath(f, q); } }
            q.setColor(Fill.mix(col, 0xFFFFFFFF, .35f)); q.setStrokeWidth(Math.max(1, s * .02f)); Path f = new Path(); f.moveTo(s * .08f, s * .97f); f.cubicTo(s * .3f, s * .72f, s * .6f, s * .4f, s * .82f, s * .1f); c.drawPath(f, q);
        }
        void step(float dt) {
            time += dt; if (kind == S.fx_flow) return; float v = speed * dt * Look.dp, m = size * 2;
            for (int i = 0; i < n; i++) {
                float k = z[i], sw = (float) Math.sin(time * (.6f + k * .7f) + a[i]);
                switch (kind) {
                    case S.fx_snow: x[i] += (sw * 16 + wind * 70) * k * v; y[i] += 46 * k * v; break;
                    case S.fx_rain: x[i] += wind * 260 * k * v; y[i] += 900 * k * v; break;
                    case S.fx_ash: x[i] += (sw * 26 + wind * 60) * k * v; y[i] += 30 * k * v; a[i] += dt * k * speed; break;
                    case S.fx_petals: x[i] += (sw * 34 + wind * 80) * k * v; y[i] += 44 * k * v; a[i] += dt * k * .9f * speed; break;
                    case S.fx_feathers: x[i] += ((float) Math.sin(time * .9f * speed + a[i]) * 42 + wind * 40) * k * v; y[i] += (20 + 10 * Math.abs(sw)) * k * v; break;
                    case S.fx_sparks: x[i] += (sw * 30 + wind * 60) * k * v; y[i] -= 74 * k * v; break;
                    case S.fx_smoke: x[i] += (sw * 10 + wind * 40) * k * v; y[i] -= 18 * k * v; break;
                    case S.fx_bubbles: x[i] += (sw * 14 + wind * 30) * k * v; y[i] -= 36 * k * v; break;
                    case S.fx_fireflies: x[i] += ((float) Math.sin(time * .5f + a[i] * 3) * 26 + wind * 10) * k * v; y[i] += (float) Math.cos(time * .43f + a[i] * 5) * 22 * k * v; break;
                    default: x[i] += wind * 6 * k * v; break;
                }
                if (tx >= 0) { float dx = x[i] - tx, dy = y[i] - ty, d2 = dx * dx + dy * dy, rr = 90 * Look.dp; if (d2 < rr * rr && d2 > 1) { float f = (1 - (float) Math.sqrt(d2) / rr) * 420 * dt * Look.dp / (float) Math.sqrt(d2); x[i] += dx * f; y[i] += dy * f; } }
                float pad = kind == S.fx_rain ? size * 8 : m; if (y[i] > h + pad) { y[i] = -pad; x[i] = r.nextFloat() * w; } else if (y[i] < -pad) { y[i] = h + pad; x[i] = r.nextFloat() * w; } if (x[i] > w + pad) x[i] = -pad; else if (x[i] < -pad) x[i] = w + pad;
            }
        }
        void draw(Canvas c) {
            if (wire != null) garland(c); if (kind == S.fx_flow) { flow(c); return; } if (sprite == null) return; float ar = (float) sprite.getHeight() / sprite.getWidth();
            for (int i = 0; i < n; i++) {
                float k = z[i], s = size * k * (kind == S.fx_smoke ? 4 : kind == S.fx_sparks || kind == S.fx_fireflies || kind == S.fx_stars ? 1.6f : 1), al = alpha * (.45f + .55f * k); if (kind == S.fx_stars || kind == S.fx_fireflies || kind == S.fx_sparks) al *= .35f + .65f * Math.abs((float) Math.sin(time * speed * (kind == S.fx_sparks ? 5 : 1.1f) + a[i] * 7)); if (kind == S.fx_smoke) al *= (float) Math.sin(Math.PI * Math.max(0, Math.min(1, y[i] / h))); p.setAlpha(Math.round(255 * Math.min(1, al)));
                float rot = kind == S.fx_ash || kind == S.fx_petals ? a[i] * 57.3f : kind == S.fx_feathers ? (float) Math.sin(time * .9f * speed + a[i]) * 38 - 20 : kind == S.fx_rain ? -wind * 16 : 0; at.set(x[i] - s / 2, y[i] - s * ar / 2, x[i] + s / 2, y[i] + s * ar / 2); if (rot != 0) { c.save(); c.rotate(rot, x[i], y[i]); if (kind == S.fx_petals) c.scale(.45f + .55f * Math.abs((float) Math.sin(time * speed + a[i])), 1, x[i], y[i]); c.drawBitmap(sprite, null, at, p); c.restore(); } else c.drawBitmap(sprite, null, at, p);
            }
        }
        private static final String FLOW = "uniform float2 size; uniform float t; uniform float a; uniform half4 c1; uniform half4 c2; half4 main(float2 xy) { float2 p = xy / size.x; float v = 0.0; float2 q = p * 2.2; for (int i = 0; i < 3; i++) { q += float2(sin(q.y * 1.7 + t * 0.31 + float(i)), cos(q.x * 1.5 - t * 0.27)) * 0.55; v += sin(q.x + q.y + t * 0.2) * 0.5 + 0.5; } v = v / 3.0; half3 c = mix(c1.rgb, c2.rgb, half(smoothstep(0.15, 0.9, v))); float o = a * smoothstep(0.1, 0.75, v); return half4(c * half(o), half(o)); }";
        private void flow(Canvas c) {
            int c1 = color.a, c2 = color.grad ? color.b : Fill.hsv(Fill.hsv(color.a)[0] + 70, Math.max(.45f, Fill.hsv(color.a)[1]), Fill.hsv(color.a)[2]);
            if (Build.VERSION.SDK_INT >= 33 && Glass.shader && c.isHardwareAccelerated()) { android.graphics.RuntimeShader s = flow instanceof android.graphics.RuntimeShader ? (android.graphics.RuntimeShader) flow : new android.graphics.RuntimeShader(FLOW); flow = s; s.setFloatUniform("size", w, h); s.setFloatUniform("t", time * speed); s.setFloatUniform("a", alpha); s.setColorUniform("c1", c1); s.setColorUniform("c2", c2); p.setAlpha(255); p.setShader(s); c.drawRect(0, 0, w, h, p); p.setShader(null); return; }
            for (int i = 0; i < 4; i++) { float t = time * speed * .25f + i * 1.9f, px = w * (.5f + .45f * (float) Math.sin(t * 1.3f + i)), py = h * (.5f + .45f * (float) Math.cos(t + i * 2)), rr = w * .8f; p.setColor(0xFF000000); p.setShader(new RadialGradient(px, py, rr, Fill.fade(i % 2 == 0 ? c1 : c2, alpha * .7f), Fill.fade(i % 2 == 0 ? c1 : c2, 0), Shader.TileMode.CLAMP)); c.drawCircle(px, py, rr, p); } p.setShader(null);
        }
    }
}
