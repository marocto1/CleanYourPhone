package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Build;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Проверка телефона: красивая заставка, которая с каждым шагом тяжелее. Берём последний шаг без рывков. */
final class Probe {
    private final Home h; private FrameLayout box; private Show show; private Ui.Go done; private boolean over; private Cfg.Scope s; private Scene.Base base; private int level, best = -1, bestFps; private final List<Float> gaps = new ArrayList<>(); private long begun, last; private boolean warm;
    Probe(Home h) { this.h = h; }

    /** Каждый уровень рисует то же, что стол на этом уровне: фон, тени, частицы, стекло, линзы. */
    private final class Show extends View {
        private final Scene.Parts[] parts = new Scene.Parts[5]; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private final Object[] kit = new Object[4]; private final Path[] path = new Path[4]; private float t, in; private final float[] r = new float[4]; private final Fill tint = Fill.parse("#FFFFFF", h.cfg, 0);
        Show() { super(h); }
        void go(float dt) { t += dt; in = Math.min(1, in + dt * 2.5f); if (parts[level] != null) parts[level].step(Math.min(dt, .05f)); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), hh = getHeight(), d = Look.dp; c.drawColor(0xFF000000); if (base != null && base.pic != null) { float k = 1.12f, x = (float) Math.sin(t * .5f) * w * .05f, y = (float) Math.cos(t * .4f) * hh * .04f; c.save(); c.translate(-w * (k - 1) / 2 + x, -hh * (k - 1) / 2 + y); c.scale(k, k); c.drawBitmap(base.pic, 0, 0, p); c.restore(); }
            if (level > 0) for (int n = 0; n < 24; n++) { double a = n * .2618 + t * .35; float q = w * (.2f + .055f * (n % 4)), x = w / 2 + (float) Math.cos(a) * q * 1.6f, y = hh * .46f + (float) Math.sin(a) * q * 2.2f, z = d * 23; if (tile[n % 3] != null) c.drawBitmap(tile[n % 3], x - z - d * 14, y - z - d * 14, p); }
            if (parts[level] != null) parts[level].draw(c); int g = level < 2 ? 0 : level == 2 ? 1 : level == 3 ? 2 : 4; for (int n = 0; n < g; n++) { float gw = w * (n == 0 ? .74f : .42f), gh = n == 0 ? d * 150 : d * 96, x = w / 2 - gw / 2 + (float) Math.sin(t * .9f + n * 1.7f) * w * .2f, y = hh * (.32f + .13f * n) + (float) Math.cos(t * .7f + n) * d * 36; Arrays.fill(r, d * 34); if (path[n] == null) { path[n] = new Path(); path[n].addRoundRect(0, 0, gw, gh, r[0], r[0], Path.Direction.CW); } c.save(); c.translate(x, y); if (Glass.ready()) kit[n] = Glass.draw(c, kit[n], path[n], gw, gh, r, x, y, tint, .1f, level > 2, 1, false); c.restore(); }
            if (rest) { if (veil == null) { veil = new Paint(); veil.setShader(new android.graphics.LinearGradient(0, 0, 0, hh * .46f, new int[]{0xD9000000, 0xC0000000, 0}, new float[]{0, .6f, 1}, android.graphics.Shader.TileMode.CLAMP)); } c.drawRect(0, 0, w, hh * .46f, veil); }
        }
    }
    private boolean rest; private Paint veil;

    /** Значок с тенью, нарисованный один раз: так же делает и сам стол. */
    private final Bitmap[] tile = new Bitmap[3];
    private void tiles() { float d = Look.dp, z = d * 23, m = d * 14; for (int n = 0; n < 3; n++) { Bitmap b = Bitmap.createBitmap(Math.round((z + m) * 2), Math.round((z + m) * 2), Bitmap.Config.ARGB_8888); Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); q.setShadowLayer(d * 8, 0, d * 3, 0x60000000); q.setColor(Fill.fade(n == 0 ? 0xFFFFFFFF : n == 1 ? 0xFFFFD0E4 : 0xFFBFD8FF, .85f)); new Canvas(b).drawRoundRect(m, m, m + z * 2, m + z * 2, d * 14, d * 14, q); tile[n] = b; } }
    void show(Ui.Go after) {
        done = after; box = new FrameLayout(h); box.setBackgroundColor(0xFF000000); box.setClickable(true); show = new Show(); box.addView(show, new FrameLayout.LayoutParams(-1, -1)); Ui u = new Ui(h); LinearLayout l = u.col(); l.setGravity(Gravity.CENTER_HORIZONTAL); TextView t = u.text(h.getString(R.string.probe_title), 24, 0xFFFFFFFF, 600), q = u.text(h.getString(R.string.probe_why), 15, 0xCCFFFFFF, 400); t.setGravity(Gravity.CENTER); q.setGravity(Gravity.CENTER); q.setPadding(0, Ui.dp(8), 0, 0); l.addView(t); l.addView(q); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP); p.setMargins(Ui.dp(28), h.desk.inT + Ui.dp(48), Ui.dp(28), 0); box.addView(l, p); l.setTag("text");
        TextView k = u.link(h.getString(R.string.skip), this::skip); k.setTextColor(0xFFFFFFFF); FrameLayout.LayoutParams kp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); kp.bottomMargin = h.desk.inB + Ui.dp(18); box.addView(k, kp); k.setTag("skip"); Ui.Go shut = this::skip; box.setTag(shut); h.dialogs.add(box); h.root.addView(box, new FrameLayout.LayoutParams(-1, -1)); box.setAlpha(0); box.animate().alpha(1).setDuration(260); h.gfx.busy(true); h.gfx.watch(true); boolean[] g = {Glass.on, Glass.shader}; Glass.on = Glass.shader = true;
        Cfg c = new Cfg(); String[][] v = {{"wall.kind", "art"}, {"wall.art", "orbs"}, {"wall.c1", "#0A0E2A"}, {"wall.c2", "#5B3DF5"}, {"wall.c3", "#FF5C8A"}, {"fx.kind", "fireflies"}, {"fx.count", "420"}, {"fx.size", "7"}, {"fx.color", "#FFFFFF"}, {"fx.alpha", "90"}}; Map<String, Object> m = new LinkedHashMap<>(); for (String[] x : v) m.put(x[0], x[1].matches("\\d+") ? (Object) Float.valueOf(x[1]) : x[1]); c.user.read(m); s = c.root; Look.shadows = true; int W = h.desk.W, H = h.desk.H;
        Ui.later(() -> { Scene.Base b = null; Scene.Parts[] ps = new Scene.Parts[5]; try { tiles(); b = Scene.bake(new Scene.Want(s, W, H, true, 1, S.quality_high)); for (int n = 1; n < 5; n++) { ps[n] = Scene.Parts.make(s, W, H, new float[]{0, .12f, .3f, .55f, 1}[n]); if (ps[n] != null) { ps[n].speed = 1; ps[n].alpha = .9f; } } } catch (Throwable e) { } final Scene.Base f = b; Home.ui.post(() -> { if (over) return; base = f; System.arraycopy(ps, 0, show.parts, 0, 5); if (f != null) Glass.background(f.clear, f.soft, W, H); begin(0); Choreographer.getInstance().postFrameCallback(this::frame); }); });
    }
    private void begin(int n) { level = n; begun = System.nanoTime(); warm = true; gaps.clear(); }
    private void frame(long now) {
        if (over || show == null) return; float dt = last == 0 ? 0 : (now - last) / 1e9f; last = now; show.go(dt); if (!warm) gaps.add(dt * 1000); long t = System.nanoTime() - begun; if (warm && t > 380_000_000L) { warm = false; h.gfx.zero(); gaps.clear(); }
        else if (!warm && t > 1_250_000_000L) { boolean ok = good(); if (ok) best = level; android.util.Log.i(Home.LOG, "probe level=" + level + " ok=" + ok + " p90=" + h.gfx.part(.9f) + " late=" + h.gfx.late + "/" + h.gfx.all + " fps=" + fps()); if (ok) bestFps = fps(); else if (level == 0) bestFps = fps(); if (!ok || level == 4) { finish(); return; } begin(level + 1); }
        Choreographer.getInstance().postFrameCallback(this::frame);
    }
    private int fps() { if (gaps.isEmpty()) return 0; float a = 0; for (float g : gaps) a += g; return Math.round(1000 * gaps.size() / a); }
    private boolean good() { List<Float> g = new ArrayList<>(gaps); Collections.sort(g); if (g.size() < 8) return false; float per = 1000 / h.gfx.hz; boolean smooth = g.get(g.size() / 2) < per * 1.35f && g.get(g.size() * 9 / 10) < per * 1.9f; return smooth && (Build.VERSION.SDK_INT < 24 || h.gfx.all < 10 || h.gfx.late < h.gfx.all * .12f); }
    private void finish() {
        int gb = Math.round(h.gfx.ram / 1.074e9f), r = Math.max(0, best); if (gb <= 2) r = Math.min(r, 1); else if (gb <= 3) r = Math.min(r, 2); else if (gb <= 6) r = Math.min(r, 3); /* «Ультра» хозяин включает сам */ rest = true; h.prefs.edit().putInt("level", r).putInt("probe_sdk", Build.VERSION.SDK_INT).putInt("probe_fps", bestFps).apply(); h.gfx.cut = 0; LinearLayout l = box.findViewWithTag("text"); final int q = r; l.animate().alpha(0).setDuration(140).withEndAction(() -> { ((TextView) l.getChildAt(0)).setText(h.getString(R.string.probe_done, h.optionName(S.gfx_level, q + 1), Math.min(Math.round(h.gfx.hz), Math.max(1, bestFps)))); ((TextView) l.getChildAt(1)).setText(h.phone.saving ? R.string.probe_saving : R.string.probe_after); l.animate().alpha(1).setDuration(220); });
        View k = box.findViewWithTag("skip"); Ui.gone(k); Ui u = new Ui(h); TextView b = u.button(h.getString(R.string.done), true, this::shut); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM); p.setMargins(Ui.dp(24), 0, Ui.dp(24), h.desk.inB + Ui.dp(24)); box.addView(b, p); Ui.Go g = this::shut; box.setTag(g); level = Math.min(level, Math.max(0, best)); calm();
    }
    /** Замер кончился: картинка живёт дальше, пока хозяин читает итог. */
    private void calm() { Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() { @Override public void doFrame(long now) { if (over) return; float dt = (now - last) / 1e9f; last = now; show.go(dt); Choreographer.getInstance().postFrameCallback(this); } }); }
    private void skip() { h.prefs.edit().putInt("probe_sdk", Build.VERSION.SDK_INT).apply(); shut(); }
    private void shut() { if (over) return; over = true; final FrameLayout b = box; h.dialogs.remove(b); b.setClickable(false); b.animate().alpha(0).setDuration(200).withEndAction(() -> Ui.gone(b)); h.gfx.busy(false); h.back.again(); h.every(); if (done != null) done.on(); }

    // ---------- что сколько стоит ----------
    private static final String[] COST = {"back", "parts", "glass", "shader", "shadow", "icons"}; private static int costName(String s) { switch (s) { case "back": return R.string.f_back; case "parts": return R.string.f_parts; case "glass": return R.string.f_glass; case "shader": return R.string.f_shader; case "shadow": return R.string.f_shadow; default: return R.string.f_icons; } }
    static Map<String, Float> cost(Home h) { Map<String, Float> m = new LinkedHashMap<>(); List<String[]> l = new ArrayList<>(); for (String x : h.prefs.getString("cost", "").split(";")) { String[] a = x.split(":"); if (a.length == 2) l.add(a); } Collections.sort(l, (a, b) -> Float.compare(Float.parseFloat(b[1]), Float.parseFloat(a[1]))); for (String[] a : l) m.put(h.getString(costName(a[0])), Float.parseFloat(a[1])); return m; }
    private int step; private float all; private final StringBuilder out = new StringBuilder(); private TextView label;
    /** На настоящем столе выключаем эффекты по одному и смотрим, насколько короче стал кадр. */
    void measure() {
        if (Build.VERSION.SDK_INT < 24) { h.toast(R.string.needs_new); return; } Ui u = new Ui(h); label = u.text(h.getString(R.string.measuring), 15, u.ink, 500); label.setBackground(Ui.round(Fill.mix(u.bg, u.ink, .14f), Ui.dp(24))); Ui.pad(label, 20, 14, 20, 14); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP); p.topMargin = h.desk.inT + Ui.dp(20); h.root.addView(label, p); h.gfx.busy(true); h.gfx.watch(true); step = -1; begun = System.nanoTime(); warm = true; Choreographer.getInstance().postFrameCallback(this::tick);
    }
    private void tick(long now) {
        if (!h.visible) { end(); return; } for (Board b : h.desk.pages) b.invalidate(); h.desk.dock.invalidate(); h.back.poke(); long t = System.nanoTime() - begun; if (warm && t > 300_000_000L) { warm = false; h.gfx.zero(); } else if (!warm && t > 1_000_000_000L) { float v = h.gfx.part(.5f); if (step < 0) all = v; else { out.append(COST[step]).append(':').append(Math.max(0, Math.round((all - v) * 10) / 10f)).append(';'); toggle(step, true); } step++; if (step >= COST.length) { end(); return; } toggle(step, false); label.setText(h.getString(R.string.measuring) + " " + h.getString(costName(COST[step]))); begun = System.nanoTime(); warm = true; } Choreographer.getInstance().postFrameCallback(this::tick);
    }
    private void toggle(int n, boolean on) { switch (n) { case 0: h.back.setVisibility(on ? View.VISIBLE : View.INVISIBLE); break; case 1: h.back.mute(!on); break; case 2: Glass.on = on && h.gfx.blur() > 0; h.desk.glass(); break; case 3: Glass.shader = on && h.cfg.root.on(S.gfx_shader); h.desk.glass(); break; case 4: Look.shadows = on && h.cfg.root.on(S.gfx_shadow); h.cfg.version++; h.desk.refresh(); break; default: for (Board b : h.desk.pages) b.setAlpha(on ? 1 : 0); h.desk.dock.setAlpha(on ? 1 : 0); } }
    private void end() { Ui.gone(label); if (step >= 0 && step < COST.length) toggle(step, true); else if (step == COST.length) h.prefs.edit().putString("cost", out.toString()).apply(); h.gfx.busy(false); h.gfx.apply(); h.every(); if (h.visible && step == COST.length) h.panel.push(h.getString(R.string.what_loads), false, h.panel.shelf::loads); }
}
