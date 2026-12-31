package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;

/** Матовое и жидкое стекло. На Android 13+ край преломляет фон шейдером, ниже это размытая копия фона и блик по кромке. */
final class Glass {
    /** Средний цвет фона: из него делается подложка, когда размытие выключено. */ static int tone = 0xFF1E2028; static boolean shader = true, on = true; static float tiltX, tiltY = -1; static int version;
    private static Bitmap soft, clear; private static final Matrix softAt = new Matrix(), clearAt = new Matrix();

    static boolean ready() { return on && soft != null; }
    /** Новая копия фона: clear в четверть экрана, soft размыта. at переводит точки картинки в точки экрана. */
    static void background(Bitmap c, Bitmap s, int w, int h) {
        clear = c; soft = s; version++; if (c == null || s == null) return;
        clearAt.setScale((float) w / c.getWidth(), (float) h / c.getHeight()); softAt.setScale((float) w / s.getWidth(), (float) h / s.getHeight());
    }
    static int under(float x, float y) { if (soft == null) return 0; float[] p = {x, y}; Matrix m = new Matrix(); softAt.invert(m); m.mapPoints(p); return soft.getPixel(Math.max(0, Math.min(soft.getWidth() - 1, (int) p[0])), Math.max(0, Math.min(soft.getHeight() - 1, (int) p[1]))); }

    private static final class Kit { RuntimeShader s; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG); BitmapShader b; int v = -1, lens = -1; /* у матового и жидкого вида копии фона свои */ }

    static Object draw(Canvas c, Object kit, Path path, float w, float h, float[] r, float sx, float sy, Fill tint, float dense, boolean liquid, float a, boolean odd) {
        Kit k = kit instanceof Kit ? (Kit) kit : new Kit();
        if (liquid && shader && !odd && Build.VERSION.SDK_INT >= 33 && c.isHardwareAccelerated()) { lens(c, k, w, h, r, sx, sy, tint, dense, a); return k; }
        if (k.b == null || k.v != version) { k.b = new BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); k.v = version; }
        Matrix m = new Matrix(softAt); m.postTranslate(-sx, -sy); k.b.setLocalMatrix(m); k.p.setShader(k.b); k.p.setAlpha(Math.round(255 * a)); c.drawPath(path, k.p);
        Look.paint(k.p, tint, dense * a, 0, 0, w, h); if (dense > 0) c.drawPath(path, k.p); k.p.setShader(null); k.p.setAlpha(255);
        if (liquid) { // кромка: светлая сверху, чуть светлая снизу
            k.rim.setStyle(Paint.Style.STROKE); k.rim.setStrokeWidth(Look.dp * 2); k.rim.setShader(new LinearGradient(0, 0, w * .25f, h, new int[]{Fill.fade(0xB0FFFFFF, a), Fill.fade(0x18FFFFFF, a), Fill.fade(0x60FFFFFF, a)}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
            c.save(); c.clipPath(path); c.drawPath(path, k.rim); c.restore();
        }
        return k;
    }

    // Приём «поле расстояний + дуга окружности» известен по открытым рецептам (см. CREDITS.md), код шейдера свой.
    private static final String LENS =
        "uniform shader soft; uniform shader clear; uniform float2 org; uniform float2 size; uniform float4 rad; uniform float band; uniform float bend; uniform float split;" +
        "uniform float2 lamp; layout(color) uniform half4 tint; uniform float haze; uniform float a; uniform float px;" +
        "float edge(float2 p, float2 h) { float q = p.x > 0.0 ? (p.y > 0.0 ? rad.z : rad.y) : (p.y > 0.0 ? rad.w : rad.x); float2 d = abs(p) - h + q; return min(max(d.x, d.y), 0.0) + length(max(d, float2(0.0))) - q; }" +
        "half3 look(float2 at, float k) { return mix(clear.eval(at).rgb, soft.eval(at).rgb, half(clamp(haze + k, 0.0, 1.0))); }" +
        "half4 main(float2 xy) {" +
        "  float2 h = size * 0.5; float2 p = xy - h; float d = edge(p, h); float cover = clamp(0.5 - d, 0.0, 1.0); if (cover <= 0.0) return half4(0.0);" +
        "  float e = clamp(1.0 + d / band, 0.0, 1.0); float k = 1.0 - sqrt(max(0.0, 1.0 - e * e));" +
        "  float2 n = float2(edge(p + float2(1.0, 0.0), h) - edge(p - float2(1.0, 0.0), h), edge(p + float2(0.0, 1.0), h) - edge(p - float2(0.0, 1.0), h)); float ln = length(n); n = ln > 0.001 ? n / ln : float2(0.0);" +
        "  float2 at = org + xy - n * k * bend; float2 s = n * k * split; float sharp = -0.35 * k;" +
        "  half3 c = half3(look(at - s, sharp).r, look(at, sharp).g, look(at + s, sharp).b);" +
        "  half g = dot(c, half3(0.213, 0.715, 0.072)); c = clamp(mix(half3(g), c, 1.55), 0.0, 1.0);" +
        "  c = mix(c, tint.rgb, tint.a);" +
        "  float face = dot(n, lamp); float rim = smoothstep(2.6 * px, 0.4 * px, -d); float glow = smoothstep(band, 0.0, -d);" +
        "  c += half3(rim * (0.16 + 0.62 * pow(abs(face), 2.0)) + glow * 0.10 * max(face, 0.0)); c -= half3(glow * 0.12 * max(-face, 0.0));" +
        "  float grain = fract(sin(dot(floor(xy), float2(12.9898, 78.233))) * 43758.5453); c += half3((grain - 0.5) / 160.0);" +
        "  float o = cover * a; return half4(clamp(c, 0.0, 1.0) * o, o); }";

    private static void lens(Canvas c, Kit k, float w, float h, float[] r, float sx, float sy, Fill tint, float dense, float a) {
        if (k.s == null) k.s = new RuntimeShader(LENS);
        RuntimeShader s = k.s; float m = Math.min(w, h), px = Look.dp;
        if (k.lens != version) {
            BitmapShader b1 = new BitmapShader(soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP), b2 = new BitmapShader(clear, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); b1.setLocalMatrix(softAt); b2.setLocalMatrix(clearAt); b1.setFilterMode(BitmapShader.FILTER_MODE_LINEAR); b2.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            s.setInputShader("soft", b1); s.setInputShader("clear", b2); k.lens = version;
        }
        float band = Math.max(6 * px, Math.min(24 * px, m * .3f)), len = (float) Math.hypot(tiltX, tiltY); if (len < .01f) len = 1;
        s.setFloatUniform("org", sx, sy); s.setFloatUniform("size", w, h); s.setFloatUniform("rad", Math.min(r[0], m / 2), Math.min(r[1], m / 2), Math.min(r[2], m / 2), Math.min(r[3], m / 2));
        s.setFloatUniform("band", band); s.setFloatUniform("bend", band * 1.25f); s.setFloatUniform("split", px * 2.2f); s.setFloatUniform("lamp", tiltX / len, tiltY / len); int t = Fill.fade(tint.a, dense); s.setColorUniform("tint", t);
        s.setFloatUniform("haze", m < 72 * px ? .62f : .86f); s.setFloatUniform("a", a); s.setFloatUniform("px", px); k.p.setShader(s); c.drawRect(0, 0, w, h, k.p); k.p.setShader(null);
    }
}
