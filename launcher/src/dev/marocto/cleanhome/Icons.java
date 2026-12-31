package dev.marocto.cleanhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.LruCache;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

/** Значки рисуются в фоне один раз, дальше на экран идут готовые картинки. */
final class Icons {
    static final class Ic { final Bitmap b; final int pad; Ic(Bitmap b, int pad) { this.b = b; this.pad = pad; } }
    private final Context ctx; private final Apps apps; private final Runnable ready; private LruCache<String, Ic> cache; private final HashSet<String> waiting = new HashSet<>(), bad = new HashSet<>();
    private final ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 3)), r -> { Thread t = new Thread(r, "icons"); t.setPriority(Thread.MIN_PRIORITY + 1); return t; });

    Icons(Context c, Apps a, int bytes, Runnable ready) { ctx = c; apps = a; this.ready = ready; size(bytes); }
    void size(int bytes) { cache = new LruCache<String, Ic>(bytes) { @Override protected int sizeOf(String k, Ic i) { return i.b.getByteCount(); } }; }
    boolean busy() { return !waiting.isEmpty(); }
    /** Слои значков занимают память вне Java, и система сама её долго не собирает. Убираем разом, когда пачка готова, не в потоке экрана. */
    private int drawn; private void tidy() { if (!pool.isShutdown()) pool.execute(() -> Runtime.getRuntime().gc()); }
    /** Лаунчер не виден и памяти мало: остаётся только недавнее. */
    void trim() { cache.trimToSize(cache.maxSize() / 4); tidy(); }
    void clear() { cache.evictAll(); bad.clear(); } /** Приложения загрузились: значки, которые не вышли раньше, пробуем снова. */ void again() { bad.clear(); } void close() { pool.shutdownNow(); }

    /** Всё, от чего зависит вид значка. Строка собирается при раскладке, в кадре используется готовый значок. */
    static String key(Cfg.Scope s, String app, int size, String image, int tick) {
        StringBuilder b = new StringBuilder(200).append(app).append('|').append(size).append('|').append(image).append('|').append(tick);
        for (int k = S.icon_shape; k <= S.icon_gloss; k++) if (k != S.icon_alpha) { Object v = Cfg.KIND[k] == 'c' ? (Object) (s.c(k).a + "," + s.c(k).b + "," + s.c(k).angle) : s.raw(k); b.append('|').append(v); }
        return b.append('|').append(s.s(S.icon_pack)).append('|').append(s.s(S.icon_packname)).append('|').append(Look.shadows).append(Look.files).toString();
    }
    Ic peek(String key) { return cache.get(key); }
    /** Готовый значок или null: тогда рисуется в фоне и ready позовёт перерисовку. */
    Ic get(final String key, final Cfg.Scope s, final String app, final int size, final String image) {
        Ic i = cache.get(key); if (i != null || bad.contains(key) || !waiting.add(key)) return i;
        final Opt o = new Opt(s, size, image); final Apps.App a = apps.all.get(app); if (a == null && image.isEmpty() && !app.startsWith("*")) { waiting.remove(key); return null; }
        pool.execute(() -> { Ic r = null; try { r = render(o, a, app); } catch (Throwable t) { } final Ic d = r; Home.ui.post(() -> { waiting.remove(key); drawn++; if (d == null) bad.add(key); else { cache.put(key, d); ready.run(); } if (waiting.isEmpty() && drawn >= 6) { drawn = 0; tidy(); } }); });
        return null;
    }

    /** Снимок настроек: фоновый поток не трогает живую таблицу. */
    private static final class Opt {
        final int size, plate, platecolor; final float inset, sat, tintpower, line, shadow, shadowy, turn, gloss; final boolean mono, sys, clock, cal; final Fill fg, bg, tint, lc, sc, pc; final Path shape; final String image, pack, packname;
        Opt(Cfg.Scope s, int size, String image) {
            this.size = size; this.image = image; shape = Look.icon(s, size); sys = s.e(S.icon_shape) == S.shape_system; mono = s.on(S.icon_mono); fg = s.c(S.icon_monofg); bg = s.c(S.icon_monobg); plate = s.e(S.icon_plate); platecolor = s.col(S.icon_platecolor); pc = s.c(S.icon_platecolor); inset = s.n(S.icon_inset) / 100; sat = s.n(S.icon_sat) / 100;
            tint = s.c(S.icon_tint); tintpower = s.n(S.icon_tintpower) / 100; line = s.n(S.icon_line) * Look.dp; lc = s.c(S.icon_linecolor); shadow = Look.shadows ? s.n(S.icon_shadow) * Look.dp : 0; sc = s.c(S.icon_shadowcolor); shadowy = s.n(S.icon_shadowy) * Look.dp; turn = s.n(S.icon_turn); gloss = s.n(S.icon_gloss) / 100; pack = s.s(S.icon_pack); packname = s.s(S.icon_packname); clock = s.on(S.live_clock); cal = s.on(S.live_calendar);
        }
    }
    private Bitmap blank(int s) { return Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); }

    private Ic render(Opt o, Apps.App a, String app) {
        int s = o.size; Bitmap b = blank(s); Canvas c = new Canvas(b); boolean cut = true; Drawable d = null; String pkg = a == null ? "" : a.cn.getPackageName();
        if (!o.image.isEmpty()) { Bitmap p = Pics.load(Home.file(o.image), s); if (p != null) { boolean solid = opaque(p); Paint q = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG); q.setShader(Look.cover(p, s, s, !solid, false)); c.drawRect(0, 0, s, s, q); cut = solid && o.plate != S.plate_never; return finish(o, b, cut, a); } }
        if (!o.pack.isEmpty() && a != null) d = pack(o.pack, o.packname, a.cn);
        if (d != null) { if (o.plate == S.plate_always) { back(c, o.pc, s); int in = Math.round(s * o.inset); d.setBounds(in, in, s - in, s - in); } else { d.setBounds(0, 0, s, s); cut = false; } d.draw(c); return finish(o, o.mono ? gray(b) : b, cut, a); }
        if (a == null && !app.startsWith("*")) return null;
        String role = a == null || a.work ? null : apps.role(a.key);
        if (o.clock && "@clock".equals(role)) { clock(c, s, o); return finish(o, b, true, a); }
        if (o.cal && "@calendar".equals(role)) { calendar(c, s, o); return finish(o, b, true, a); }
        d = a == null ? null : a.info.getIcon(s > 192 ? 640 : s > 144 ? 480 : 0); if (d == null) return null;
        boolean adaptive = Build.VERSION.SDK_INT >= 26 && d instanceof AdaptiveIconDrawable;
        if (adaptive) {
            AdaptiveIconDrawable x = (AdaptiveIconDrawable) d; Drawable mark = o.mono && Build.VERSION.SDK_INT >= 33 ? x.getMonochrome() : null;
            if (o.mono) {
                back(c, o.bg, s);
                if (mark != null) { mark = mark.mutate(); mark.setColorFilter(null); Bitmap m = blank(s); layer(new Canvas(m), mark, s); ink(c, m, o.fg, s); }
                else { Bitmap m = blank(s), g = blank(s); layer(new Canvas(m), x.getForeground(), s); layer(new Canvas(g), x.getBackground(), s); ink(c, stencil(m, g), o.fg, s); }
            } else { layer(c, x.getBackground(), s); layer(c, x.getForeground(), s); }
            return finish(o, b, true, a);
        }
        // Старый значок без слоёв
        Bitmap raw = blank(s); d.setBounds(0, 0, s, s); d.draw(new Canvas(raw)); boolean full = opaque(raw);
        if (o.mono) { back(c, o.bg, s); int in = full ? 0 : Math.round(s * Math.max(.12f, o.inset)); Bitmap m = blank(s); d.setBounds(in, in, s - in, s - in); d.draw(new Canvas(m)); ink(c, stencil(m, null), o.fg, s); }
        else if (o.plate == S.plate_never) { c.drawBitmap(raw, 0, 0, null); cut = full; }
        else if (full && o.plate == S.plate_auto) c.drawBitmap(raw, 0, 0, null);
        else { back(c, o.pc, s); int in = Math.round(s * o.inset); d.setBounds(in, in, s - in, s - in); d.draw(c); }
        return finish(o, b, cut, a);
    }
    private static void back(Canvas c, Fill f, int s) { Paint p = new Paint(); Look.paint(p, f, 1, 0, 0, s, s); c.drawRect(0, 0, s, s, p); }
    /** Слои новых значков в полтора раза больше видимой части. */
    private static void layer(Canvas c, Drawable d, int s) { if (d == null) return; int o = s / 4; d.setBounds(-o, -o, s + o, s + o); d.draw(c); }
    private static void ink(Canvas c, Bitmap mask, Fill f, int s) { Paint p = new Paint(); int n = c.saveLayer(0, 0, s, s, null); c.drawBitmap(mask, 0, 0, null); p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN)); Look.paint(p, f, 1, 0, 0, s, s); c.drawRect(0, 0, s, s, p); c.restoreToCount(n); }
    private static boolean opaque(Bitmap b) { int w = b.getWidth(), h = b.getHeight(); if (!b.hasAlpha()) return true; int[][] at = {{w / 2, 0}, {w / 2, h - 1}, {0, h / 2}, {w - 1, h / 2}, {w / 9, h / 9}, {w - 1 - w / 9, h / 9}, {w / 9, h - 1 - h / 9}, {w - 1 - w / 9, h - 1 - h / 9}}; for (int[] p : at) if ((b.getPixel(p[0], p[1]) >>> 24) < 200) return false; return true; }

    /** Рисунок одним цветом для значков, у которых автор не сделал одноцветный: светлое и тёмное становится густотой краски. */
    private static Bitmap stencil(Bitmap m, Bitmap under) {
        int w = m.getWidth(), h = m.getHeight(); int[] p = new int[w * h], g = under == null ? null : new int[w * h]; m.getPixels(p, 0, w, 0, 0, w, h); if (g != null) under.getPixels(g, 0, w, 0, 0, w, h);
        int solid = 0, vis = 0; for (int c : p) if ((c >>> 24) > 128) solid++; boolean flat = solid > p.length * .82f; double lo = 1, hi = 0; double[] l = new double[p.length]; double bgl = 0; int bn = 0;
        for (int i = 0; i < p.length; i++) { if ((p[i] >>> 24) < 40) continue; l[i] = Fill.light(p[i]); lo = Math.min(lo, l[i]); hi = Math.max(hi, l[i]); vis++; }
        if (flat) for (int i = 0; i < w; i++) for (int y : new int[]{h / 6, h - 1 - h / 6}) { int k = y * w + i; if ((p[k] >>> 24) > 128) { bgl += l[k]; bn++; } } if (bn > 0) bgl /= bn;
        double span = Math.max(.02, hi - lo);
        for (int i = 0; i < p.length; i++) {
            float al = (p[i] >>> 24) / 255f; double v = flat && bn > 0 ? Math.min(1, Math.abs(l[i] - bgl) / Math.max(.08, Math.max(hi - bgl, bgl - lo)) * 1.35) : span < .12 ? 1 : .42 + .58 * (l[i] - lo) / span; p[i] = Math.round((float) (255 * al * v)) << 24 | 0xFFFFFF;
        }
        Bitmap r = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); r.setPixels(p, 0, w, 0, 0, w, h); return r;
    }
    private Bitmap gray(Bitmap b) { Bitmap r = blank(b.getWidth()); Paint p = new Paint(); ColorMatrix m = new ColorMatrix(); m.setSaturation(0); p.setColorFilter(new ColorMatrixColorFilter(m)); new Canvas(r).drawBitmap(b, 0, 0, p); return r; }

    private Ic finish(Opt o, Bitmap b, boolean cut, Apps.App a) {
        int s = o.size, pad = (int) Math.ceil(o.shadow * 2 + Math.abs(o.shadowy) + (o.turn != 0 ? s * .21f : 0) + 1); Bitmap r = blank(s + pad * 2); Canvas c = new Canvas(r); c.translate(pad, pad); if (o.turn != 0) c.rotate(o.turn, s / 2f, s / 2f);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG); Path form = o.shape;
        if (o.shadow > 0) { Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); if (cut) { q.setColor(0xFF000000); q.setShadowLayer(o.shadow, 0, o.shadowy, o.sc.a); c.drawPath(form, q); } else { q.setMaskFilter(new android.graphics.BlurMaskFilter(o.shadow, android.graphics.BlurMaskFilter.Blur.NORMAL)); q.setColor(o.sc.a); c.drawBitmap(b.extractAlpha(), 0, o.shadowy, q); } }
        BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); p.setShader(sh); if (!o.mono && o.sat != 1) { ColorMatrix m = new ColorMatrix(); m.setSaturation(o.sat); p.setColorFilter(new ColorMatrixColorFilter(m)); }
        if (cut) c.drawPath(form, p); else c.drawRect(0, 0, s, s, p);
        if (!o.mono && o.tintpower > 0) { Paint t = new Paint(Paint.ANTI_ALIAS_FLAG); if (cut) { Look.paint(t, o.tint, o.tintpower, 0, 0, s, s); c.drawPath(form, t); } else { t.setAlpha(Math.round(255 * o.tintpower)); t.setColorFilter(new PorterDuffColorFilter(o.tint.a, PorterDuff.Mode.SRC_IN)); c.drawBitmap(b, 0, 0, t); } }
        if (o.gloss > 0) { Paint g = new Paint(Paint.ANTI_ALIAS_FLAG); g.setShader(new LinearGradient(0, 0, 0, s, new int[]{Fill.fade(0xFFFFFFFF, .55f * o.gloss), Fill.fade(0xFFFFFFFF, .08f * o.gloss), 0, Fill.fade(0xFF000000, .18f * o.gloss)}, new float[]{0, .42f, .5f, 1}, Shader.TileMode.CLAMP)); c.save(); if (cut) c.clipPath(form); if (cut) c.drawPath(form, g); g.setStyle(Paint.Style.STROKE); g.setStrokeWidth(Look.dp * 2); g.setShader(new LinearGradient(0, 0, s, s, new int[]{Fill.fade(0xFFFFFFFF, .9f * o.gloss), 0, Fill.fade(0xFFFFFFFF, .5f * o.gloss)}, null, Shader.TileMode.CLAMP)); if (cut) c.drawPath(form, g); c.restore(); }
        if (o.line > 0) { Paint l = new Paint(Paint.ANTI_ALIAS_FLAG); Look.paint(l, o.lc, 1, 0, 0, s, s); l.setStyle(Paint.Style.STROKE); l.setStrokeWidth(o.line * 2); c.save(); c.clipPath(form); c.drawPath(form, l); c.restore(); }
        if (a != null && a.work) { Drawable t = ctx.getPackageManager().getUserBadgedIcon(new BitmapDrawable(ctx.getResources(), r), a.user); Bitmap out = blank(r.getWidth()); t.setBounds(0, 0, out.getWidth(), out.getHeight()); t.draw(new Canvas(out)); r = out; }
        r.setHasMipMap(true); return new Ic(r, pad);
    }

    // ---------- живые значки ----------
    private static void clock(Canvas c, int s, Opt o) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); if (o.mono) back(c, o.bg, s); else c.drawColor(0xFFF4F4F6); int ink = o.mono ? o.fg.a : 0xFF1C1C20; Calendar k = Calendar.getInstance(); float m = s / 2f, r = s * .36f; p.setColor(ink); p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 12; i++) { double a = i * Math.PI / 6; float x = (float) (m + r * Math.sin(a)), y = (float) (m - r * Math.cos(a)); c.drawCircle(x, y, s * (i % 3 == 0 ? .022f : .012f), p); }
        double min = k.get(Calendar.MINUTE) / 60.0, h = (k.get(Calendar.HOUR) + min) / 12; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s * .055f); hand(c, p, m, h, s * .19f); p.setStrokeWidth(s * .036f); hand(c, p, m, min, s * .29f); p.setStyle(Paint.Style.FILL); p.setColor(o.mono ? ink : 0xFFFF5A3C); c.drawCircle(m, m, s * .04f, p);
    }
    private static void hand(Canvas c, Paint p, float m, double turn, float len) { double a = turn * 2 * Math.PI; c.drawLine(m, m, (float) (m + len * Math.sin(a)), (float) (m - len * Math.cos(a)), p); }
    private static void calendar(Canvas c, int s, Opt o) {
        if (o.mono) back(c, o.bg, s); else c.drawColor(0xFFFFFFFF); Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setTextAlign(Paint.Align.CENTER); Calendar k = Calendar.getInstance();
        p.setColor(o.mono ? o.fg.a : 0xFFE5382A); p.setTextSize(s * .15f); p.setTypeface(Look.font("", 600, false)); String w = new java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(k.getTime()); c.drawText(w.toUpperCase(), s / 2f, s * .29f, p);
        p.setColor(o.mono ? o.fg.a : 0xFF17171A); p.setTypeface(Look.font("", 300, false)); p.setTextSize(s * .5f); c.drawText(String.valueOf(k.get(Calendar.DAY_OF_MONTH)), s / 2f, s * .75f, p);
    }

    // ---------- сторонние наборы ----------
    private static final class Pack { Resources res; String pkg; final Map<String, String> map = new HashMap<>(); final List<String> names = new ArrayList<>(); }
    private volatile Pack loaded;
    private synchronized Pack load(String p) {
        Pack k = loaded; if (k != null && k.pkg.equals(p)) return k; k = new Pack(); k.pkg = p;
        try {
            k.res = ctx.getPackageManager().getResourcesForApplication(p); XmlPullParser x; InputStream in = null; int id = k.res.getIdentifier("appfilter", "xml", p);
            if (id != 0) x = k.res.getXml(id); else { in = k.res.getAssets().open("appfilter.xml"); x = XmlPullParserFactory.newInstance().newPullParser(); x.setInput(in, "UTF-8"); }
            HashSet<String> seen = new HashSet<>();
            for (int e = x.getEventType(); e != XmlPullParser.END_DOCUMENT; e = x.next()) {
                if (e != XmlPullParser.START_TAG || !"item".equals(x.getName())) continue; String comp = x.getAttributeValue(null, "component"), dr = x.getAttributeValue(null, "drawable"); if (comp == null || dr == null || !comp.startsWith("ComponentInfo{") || !comp.endsWith("}")) continue;
                ComponentName cn = ComponentName.unflattenFromString(comp.substring(14, comp.length() - 1)); if (cn != null) { k.map.put(cn.flattenToString(), dr); if (seen.add(dr)) k.names.add(dr); }
            }
            if (in != null) in.close();
        } catch (Exception e) { } // битый набор: остаются обычные значки
        return loaded = k;
    }
    private Drawable pack(String p, String own, ComponentName cn) { Pack k = load(p); return draw(k, own.isEmpty() ? k.map.get(cn.flattenToString()) : own); }
    private static Drawable draw(Pack k, String n) { if (n == null || k.res == null) return null; try { int id = k.res.getIdentifier(n, "drawable", k.pkg); return id == 0 ? null : k.res.getDrawable(id, null); } catch (Exception e) { return null; } }
    List<String> names(String p) { return load(p).names; } Drawable show(String p, String n) { return draw(load(p), n); }
    static Map<String, String> packs(Context c) {
        Map<String, String> m = new java.util.TreeMap<>(); PackageManager pm = c.getPackageManager();
        for (String a : new String[]{"com.novalauncher.THEME", "org.adw.launcher.THEMES"}) for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new android.content.Intent(a), 0)) m.put(r.activityInfo.packageName, String.valueOf(r.loadLabel(pm))); return m;
    }
}
