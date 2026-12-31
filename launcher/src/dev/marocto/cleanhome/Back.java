package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.FrameLayout;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Фон под столом. Картинка, видео и частицы лежат в разных слоях: кадр фона не трогает значки. */
final class Back extends FrameLayout {
    /** Неподвижная картинка одной страницы. */
    private final class Pic extends View {
        final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG); final RectF r = new RectF(); Bitmap b, last; String key = "", gif = ""; String[] frames; float frame, scroll; int dim;
        Pic() { super(Back.this.getContext()); }
        @Override public boolean hasOverlappingRendering() { return false; }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(); if (!gif.isEmpty()) { Drawable d = Anim.drawable(gif, (int) hh); if (d != null) { float k = Math.max(w / d.getIntrinsicWidth(), hh / d.getIntrinsicHeight()); int dw = Math.round(d.getIntrinsicWidth() * k), dh = Math.round(d.getIntrinsicHeight() * k); d.setBounds((int) (w - dw) / 2, (int) (hh - dh) / 2, (int) (w + dw) / 2, (int) (hh + dh) / 2); d.draw(c); if (dim != 0) c.drawColor(dim); return; } }
            Bitmap x = last != null ? last : b; if (frames != null && frames.length > 1) { Bitmap f = Pics.get(frames[(int) frame % frames.length].trim(), (int) hh); if (f != null) { p.setShader(Look.cover(f, w, hh, false, false)); c.drawRect(0, 0, w, hh, p); p.setShader(null); if (dim != 0) c.drawColor(dim); return; } } if (x == null) return; if (last != null) { r.set(0, 0, w, hh); c.drawBitmap(x, null, r, p); if (dim != 0) c.drawColor(dim); return; } r.set(0, 0, Math.max(w, scroll), hh); c.drawBitmap(x, null, r, p);
        }
    }
    private final class PartsView extends View { int dim; PartsView() { super(Back.this.getContext()); } @Override protected void onDraw(Canvas c) { if (dim != 0) c.drawColor(dim); if (parts != null && (this == over) == h.cfg.root.on(S.fx_over)) parts.draw(c); } @Override public boolean hasOverlappingRendering() { return false; } }

    private final Home h; private final Map<String, Pic> pics = new HashMap<>(); private final Set<String> baking = new HashSet<>(); private final ExecutorService pool = Executors.newSingleThreadExecutor(); final Video video; Scene.Parts parts; final View over; private final PartsView under; private String partsKey = ""; private Pic now, next; boolean dark = true, low = true, system, live, failed; private float driftT, since; private long lastGlass; private String glassKey = "";
    Back(Home h) {
        super(h); this.h = h; under = new PartsView(); over = new PartsView();
        video = new Video(h, new Video.Out() { @Override public void shown() { } @Override public void failed() { failed = true; h.toast(R.string.video_bad); } @Override public void frame() { long t = android.os.SystemClock.uptimeMillis(); if (Glass.shader && t - lastGlass > (h.gfx.reflect() ? 120 : t - touched > 1000 ? 700 : 1500)) { lastGlass = t; Bitmap b = video.view.getBitmap(Math.max(8, getWidth() / 6), Math.max(8, getHeight() / 6)); if (b != null) { Glass.background(b, Pics.blur(Pics.scale(b, getWidth() / 14, getHeight() / 14), 2), getWidth(), getHeight()); h.desk.glass(); } } } });
        addView(video.view, new LayoutParams(-1, -1)); addView(under, new LayoutParams(-1, -1)); video.view.setVisibility(GONE);
    }
    boolean busy() { return !baking.isEmpty(); }
    void close() { pool.shutdownNow(); video.stop(false); }

    // ---------- что показать ----------
    void refresh() {
        int w = h.desk.W, hh = h.desk.H; if (w == 0) return; Set<String> keep = new HashSet<>(); system = false; boolean vid = false;
        for (Model.Page p : h.model.shown) { Pic x = pic(p.scope, w, hh); keep.add(x.key); if (p.scope.e(S.wall_kind) == S.wallkind_system) system = true; }
        for (String k : new HashSet<>(pics.keySet())) if (!keep.contains(k)) { removeView(pics.get(k)); pics.remove(k); }
        if (now != null && !pics.containsValue(now)) now = null; if (next != null && !pics.containsValue(next)) next = null; h.wallpaper(system); at(h.desk.pos.v); parts();
    }
    private Pic pic(Cfg.Scope s, int w, int hh) {
        Scene.Want o = new Scene.Want(s, w, hh, h.cfg.dark, h.gfx.blur(), h.gfx.image()); Pic x = pics.get(o.key); if (x != null) { extra(x, s, o); return x; } x = new Pic(); x.key = o.key; x.setAlpha(0); extra(x, s, o); pics.put(o.key, x); addView(x, indexOfChild(video.view), new LayoutParams(-1, -1)); final Pic f = x;
        if (o.kind == S.wallkind_system) { x.dim = 0; return x; } if (baking.add(o.key)) pool.execute(() -> { Scene.Base b; try { b = Scene.bake(o); } catch (Throwable t) { b = new Scene.Base(); } final Scene.Base r = b; Home.ui.post(() -> { baking.remove(o.key); if (pics.get(o.key) != f) return; f.b = r.pic; f.scroll = o.w; f.setTag(r); f.invalidate(); glassKey = ""; at(h.desk.pos.v); }); }); return x;
    }
    private void extra(Pic x, Cfg.Scope s, Scene.Want o) {
        int k = s.e(S.wall_kind); x.gif = (k == S.wallkind_picture || k == S.wallkind_video) && Anim.moving(o.image) && h.gfx.moving() ? o.image : ""; x.frames = k == S.wallkind_frames && h.gfx.moving() ? s.s(S.wall_frames).split(",") : null; if (x.frames != null && x.frames.length < 2) x.frames = null; x.scroll = o.w; Fill t = s.c(S.wall_tint); int a = Math.round(255 * s.n(S.wall_dim) / 100); x.dim = !x.gif.isEmpty() || x.frames != null || k == S.wallkind_video ? Fill.fade(0xFF000000, a / 255f) : 0; x.setTag(R.id.scope, s); if (k == S.wallkind_system) { x.setBackgroundColor(Fill.fade(0xFF000000, a / 255f)); }
    }

    /** Позиция страниц: соседние фоны проявляются, картинка едет чуть медленнее значков. */
    void at(float pos) {
        int n = h.model.shown.size(); if (n == 0 || getWidth() == 0) return; int a = Math.max(0, Math.min(n - 1, (int) Math.floor(pos))), b = Math.min(n - 1, a + 1); float f = Math.max(0, Math.min(1, pos - a)); int w = h.desk.W, hh = h.desk.H; Pic x = pic(h.model.shown.get(a).scope, w, hh), y = pic(h.model.shown.get(b).scope, w, hh);
        for (Pic q : pics.values()) { float al = q == x ? 1 : q == y ? f : 0; if (q.getAlpha() != al) q.setAlpha(al); q.setVisibility(al > 0 ? VISIBLE : INVISIBLE); } if (x != y && indexOfChild(x) > indexOfChild(y)) { y.bringToFront(); video.view.bringToFront(); under.bringToFront(); }
        float k = n < 2 ? 0 : Math.max(0, Math.min(1, pos / (n - 1))); for (Pic q : new Pic[]{x, y}) if (q.gif.isEmpty()) q.setTranslationX(-(Math.max(0, q.scroll - w)) * k + drift()); Pic main = f > .5f ? y : x; if (main != now) { now = main; media(); parts(); } glass();
    }
    private float drift() { float d = h.cfg.root.n(S.wall_drift) / 100; return d == 0 || h.calm() ? 0 : (float) Math.sin(driftT * .16) * d * h.desk.W * .03f; }
    private void glass() {
        if (now == null) return; Object t = now.getTag(); if (!(t instanceof Scene.Base)) { if (system && !glassKey.equals("system")) { glassKey = "system"; Glass.background(null, null, 1, 1); h.desk.glass(); } return; } Scene.Base b = (Scene.Base) t; if (glassKey.equals(now.key)) return; glassKey = now.key; if (b.soft == null) return;
        Glass.background(b.clear, b.soft, Math.round(Math.max(h.desk.W, now.scroll)), h.desk.H); dark = b.dark; low = b.low; Glass.tone = Fill.mix(dark ? 0xFF16181F : 0xFFF1F2F6, 0xFF000000 | b.colors[0], .3f); h.walls(b.colors); for (Board q : h.desk.pages) q.invalidate(); h.desk.glass(); h.bars();
    }
    /** Стекло показывало чужую картинку (проверка телефона): вернуть свою. */
    void again() { glassKey = ""; at(h.desk.pos.v); }
    /** Для замера: перерисовать всё и выключить частицы. */
    void poke() { under.invalidate(); if (now != null) now.invalidate(); }
    private Scene.Parts muted; void mute(boolean on) { if (on) { muted = parts; parts = null; } else { parts = muted; muted = null; } under.invalidate(); over.invalidate(); }
    Cfg.Scope scope() { return now == null ? h.cfg.root : (Cfg.Scope) now.getTag(R.id.scope); }

    // ---------- видео ----------
    /** Можно ли сейчас крутить живой фон. */
    boolean allowed() { return h.visible && h.gfx.moving() && !(h.cfg.root.on(S.wall_save) && (h.phone.saving || h.phone.hot)) && (h.phone.charging || h.phone.battery > h.cfg.root.n(S.wall_low)); }
    void media() {
        Cfg.Scope s = scope(); boolean v = now != null && s.e(S.wall_kind) == S.wallkind_video && !s.s(S.wall_video).isEmpty() && !Anim.moving(s.s(S.wall_video)); if (v && allowed() && h.gfx.video() && !failed) { if (video.view.getVisibility() != VISIBLE) video.view.setVisibility(VISIBLE); android.graphics.Paint p = new Paint(); float sat = s.n(S.wall_sat) / 100; if (sat != 1) { android.graphics.ColorMatrix m = new android.graphics.ColorMatrix(); m.setSaturation(sat); p.setColorFilter(new android.graphics.ColorMatrixColorFilter(m)); } video.view.setLayerPaint(p); if (android.os.Build.VERSION.SDK_INT >= 31) { float bl = s.n(S.wall_blur) * Look.dp * h.gfx.blur(); video.view.setRenderEffect(bl > 0 ? android.graphics.RenderEffect.createBlurEffect(bl / 2, bl / 2, android.graphics.Shader.TileMode.CLAMP) : null); } under.dim = now.dim; video.play(s.s(S.wall_video), s.e(S.wall_loop), s.n(S.wall_speed) / 100, s.e(S.wall_fit) == S.fit_fit, h.cfg.root.on(S.wall_sound)); }
        else { under.dim = 0; if (video.on() || video.playing()) freeze(); if (!v) video.view.setVisibility(GONE); }
    }
    private void freeze() { Bitmap b = video.stop(snap == null); if (snap != null) { b = snap; snap = null; } if (b != null && now != null) { now.last = b; now.invalidate(); } }
    /** Кадр снимается, пока окно ещё на экране: после ухода система отдаёт пустую картинку. */
    private Bitmap snap; void leaving() { snap = video.shot(); } void staying() { snap = null; }
    void pause() { if (video.on()) freeze(); Anim.stop(); live = false; }
    void resume() { failed = false; media(); parts(); }

    // ---------- частицы и кадры ----------
    void parts() {
        Cfg.Scope s = scope(); float share = allowed() ? h.gfx.parts() : 0; String k = s.e(S.fx_kind) + "|" + s.on(S.fx_garland) + "|" + s.n(S.fx_count) * share + "|" + s.n(S.fx_size) + "|" + s.s(S.fx_color) + "|" + s.col(S.fx_color) + "|" + s.s(S.fx_image) + "|" + s.on(S.fx_touch) + "|" + h.desk.W + "|" + Look.files; if (!k.equals(partsKey)) { partsKey = k; parts = Scene.Parts.make(s, h.desk.W, h.desk.H, share); } if (parts != null) { parts.speed = s.n(S.fx_speed) / 100; parts.wind = s.n(S.fx_wind) / 100; parts.alpha = s.n(S.fx_alpha) / 100; }
        boolean top = h.cfg.root.on(S.fx_over); under.setVisibility(parts != null && !top || under.dim != 0 ? VISIBLE : INVISIBLE); over.setVisibility(parts != null && top ? VISIBLE : GONE); under.invalidate(); over.invalidate(); live = parts != null || now != null && (!now.gif.isEmpty() || now.frames != null) && allowed() || h.cfg.root.n(S.wall_drift) > 0 && allowed() && !h.calm(); if (live) h.desk.wake();
    }
    private long touched; void touch(float x, float y) { touched = android.os.SystemClock.uptimeMillis(); if (parts != null && parts.touch) { parts.tx = x; parts.ty = y; } }
    /** true: фон живой и просит следующий кадр. Чаще, чем нужно глазу, частицы не рисуются. */
    boolean step(float dt) {
        if (!live) return false; since += dt; float fps = h.gfx.partsFps(); if (android.os.SystemClock.uptimeMillis() - touched > 4000) fps = Math.min(fps, 30); /* стол никто не трогает: медленному движению хватает 30 кадров */ if (since + .002f < 1f / fps) return true; float d = since; since = 0; if (parts != null && !h.calm()) { parts.step(Math.min(d, .1f)); (h.cfg.root.on(S.fx_over) ? over : under).invalidate(); }
        if (now != null) { if (!now.gif.isEmpty()) now.invalidate(); if (now.frames != null) { int a = (int) now.frame; now.frame += d * 1000 / scope().n(S.wall_frametime); if ((int) now.frame != a) now.invalidate(); } } if (h.cfg.root.n(S.wall_drift) > 0) { driftT += d; if (now != null) at(h.desk.pos.v); } return true;
    }
    void tilt(float x, float y) { float k = h.cfg.root.n(S.tilt_power) / 100 * 14 * Look.dp; if (now != null) { now.setScaleX(1 + 2 * k / Math.max(1, getWidth())); now.setScaleY(1 + 2 * k / Math.max(1, getHeight())); now.setTranslationY(y * k); } under.setTranslationX(-x * k * .8f); under.setTranslationY(-y * k * .8f); }
}
