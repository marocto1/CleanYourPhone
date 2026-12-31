package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeProvider;
import java.util.ArrayList;
import java.util.List;

/** Одна страница, док, папка или список: рисует значки и элементы сама, виджеты держит как дочерние View. Сдвиг страниц не перерисовывает её. */
final class Board extends ViewGroup {
    static final class Cell {
        final Model.Item item; float x, y, w, h, size, ix, iy, lx, ly; Icons.Ic ic; String key, image; String[] label; String said = ""; boolean below = true;
        final Spring dx = new Spring(0), dy = new Spring(0), k = new Spring(1), a = new Spring(1); boolean placed, hot; int note; Look.Txt txt; Object kit; View view;
        Cell(Model.Item i) { item = i; }
        boolean still() { return dx.v == dx.to && dy.v == dy.to && k.v == k.to && a.v == a.to && dx.vel == 0 && dy.vel == 0; }
    }
    final Home h; Model.Page page; Cfg.Scope scope; final List<Cell> cells = new ArrayList<>(); final RectF area = new RectF(); int cols = 4, rows = 6; float cw, ch, gx, gy, shift; boolean list, lines, moving, alive, glass, fixed, over, folder;
    float ghostX = -1, ghostY, ghostW, ghostH; Cell into; Look.Box back; final RectF backAt = new RectF(); int first = 0;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), g = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF r = new RectF(); private final Rect src = new Rect();

    Board(Home h) { super(h); this.h = h; setWillNotDraw(false); setClipChildren(false); setClipToPadding(false); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES); }
    @Override public boolean hasOverlappingRendering() { return false; }

    // ---------- раскладка ----------
    boolean mine(Model.Item i) { if (i.icon() || list || folder) return !fixed && (i.on == page || list || folder); boolean scr = !i.is("widget") && !i.is("stack") && i.scope.e(S.el_anchor) == S.anchor_screen; return fixed ? scr && (i.scope.e(S.el_layer) == S.layer_over) == over : i.on == page && !scr; }
    void arrange(List<Model.Item> items, boolean animate) {
        cells.clear(); glass = back != null && back.live(); alive = false; cw = (area.width() - gx * (cols - 1)) / cols; ch = (area.height() - gy * (rows - 1)) / rows;
        figure(items); for (Model.Item i : items) { if (!mine(i) || i.ew <= 0) continue; Cell c = i.cell instanceof Cell ? (Cell) i.cell : null; if (c == null) i.cell = c = new Cell(i); cells.add(c); place(c, animate && c.placed); c.placed = true; }
        for (int n = getChildCount() - 1; n >= 0; n--) { View v = getChildAt(n); boolean keep = false; for (Cell c : cells) keep |= c.view == v; if (!keep) removeViewAt(n); }
        for (Cell c : cells) if (c.item.is("widget") || c.item.is("stack")) { View v = h.widgets.view(c.item, Math.round(c.w), Math.round(c.h)); if (c.view != v && c.view != null && c.view.getParent() == this) removeView(c.view); c.view = v; if (v != null && v.getParent() != this) { if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v); addView(v); } }
        requestLayout(); invalidate(); if (node != null) sendAccessibilityEvent(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED);
    }
    /** Значки не сеткой, а фигурой: круг, дуга, спираль или линия, проведённая пальцем. Порядок значков прежний. */
    private float[][] fig; private int figAt;
    private void figure(List<Model.Item> items) {
        fig = null; figAt = 0; if (list || folder || fixed || page == null || scope == null || scope.level != 'P' || scope.e(S.fig_kind) == S.fig_none) return; int n = 0; for (Model.Item i : items) if (mine(i) && i.ew > 0 && i.icon() && !i.free) n++; if (n == 0) return;
        float d = Look.dp, cx = area.centerX(), cy = area.centerY(), R = Math.min(area.width(), area.height()) / 2 * scope.n(S.fig_size) / 100, rx = R - 34 * d; int kind = scope.e(S.fig_kind); double t = Math.toRadians(scope.n(S.fig_turn)); fig = new float[n][3]; float[][] line = kind == S.fig_drawn ? path(scope.s(S.fig_path)) : null;
        for (int i = 0; i < n; i++) {
            double q = n == 1 ? 0 : (double) i / (n - 1); if (kind == S.fig_drawn && line != null) { float[] a = along(line, (float) q); double x = (a[0] - .5) * area.width() * scope.n(S.fig_size) / 100, y = (a[1] - .5) * area.height() * scope.n(S.fig_size) / 100, w = t + Math.PI / 2; fig[i][0] = (float) (cx + x * Math.cos(w) - y * Math.sin(w)); fig[i][1] = (float) (cy + x * Math.sin(w) + y * Math.cos(w)); continue; }
            double a, r = rx; if (kind == S.fig_arc) a = t - Math.PI / 2 + Math.PI * q; else if (kind == S.fig_spiral) { double k = Math.sqrt((i + .6) / n); r = rx * k; a = t + k * Math.PI * 2 * Math.max(1, Math.sqrt(n) / 2.1); } else a = t + Math.PI * 2 * i / n; fig[i][0] = (float) (cx + Math.cos(a) * r); fig[i][1] = (float) (cy + Math.sin(a) * r);
        }
        for (int i = 0; i < n; i++) { float near = 1e9f; for (int j = 0; j < n; j++) if (j != i) near = Math.min(near, (float) Math.hypot(fig[i][0] - fig[j][0], fig[i][1] - fig[j][1])); fig[i][2] = Math.max(30 * d, Math.min(near, Math.max(cw, scope.n(S.icon_size) * d + 12 * d))); }
    }
    /** Линия хранится долями места: «0.1,0.2;0.4,0.5». */
    static float[][] path(String s) { String[] p = s.split(";"); if (p.length < 2) return null; float[][] r = new float[p.length][2]; try { for (int i = 0; i < p.length; i++) { String[] q = p[i].split(","); r[i][0] = Fill.clamp(Float.parseFloat(q[0]), 0, 1); r[i][1] = Fill.clamp(Float.parseFloat(q[1]), 0, 1); } } catch (RuntimeException e) { return null; } return r; }
    static float[] along(float[][] l, float q) { float all = 0; for (int i = 1; i < l.length; i++) all += Math.hypot(l[i][0] - l[i - 1][0], l[i][1] - l[i - 1][1]); float want = all * q; for (int i = 1; i < l.length; i++) { float d = (float) Math.hypot(l[i][0] - l[i - 1][0], l[i][1] - l[i - 1][1]); if (want <= d || i == l.length - 1) { float k = d == 0 ? 0 : Math.min(1, want / d); return new float[]{l[i - 1][0] + (l[i][0] - l[i - 1][0]) * k, l[i - 1][1] + (l[i][1] - l[i - 1][1]) * k}; } want -= d; } return l[0]; }
    private void place(Cell c, boolean animate) {
        Model.Item i = c.item; float ox = c.x, oy = c.y; Cfg.Scope s = i.scope;
        if (i.free) { c.x = i.ex * getW(); c.y = i.ey * getH(); c.w = i.ew * getW(); c.h = i.eh * getH(); } else { c.x = area.left + i.ex * (cw + gx); c.y = area.top + i.ey * (ch + gy); c.w = i.ew * cw + (i.ew - 1) * gx; c.h = i.eh * ch + (i.eh - 1) * gy; }
        if (fig != null && i.icon() && !i.free && figAt < fig.length) { float[] f = fig[figAt++]; c.w = c.h = f[2]; c.x = f[0] - f[2] / 2; c.y = f[1] - f[2] / 2; }
        if (animate && (ox != c.x || oy != c.y)) { c.dx.v += ox - c.x; c.dy.v += oy - c.y; moving = true; h.desk.wake(); }
        if (i.icon()) icon(c, s); else { c.said = Elem.say(h, i); alive |= Elem.alive(i); glass |= Elem.glass(i); }
        if (i.icon() && (s.n(S.live_sway) > 0 || s.n(S.live_glow) > 0)) alive = true;
    }
    private float getW() { return h.desk.W; } private float getH() { return h.desk.H; }

    private void icon(Cell c, Cfg.Scope s) {
        boolean show = s.on(S.label_show); int pos = lines ? S.labelpos_right : s.e(S.label_pos), rowsOf = Math.round(s.n(S.label_lines)); c.txt = show ? Look.txt(s, S.label_font) : null; float gap = s.n(S.label_gap) * Look.dp, th = show ? c.txt.line() * rowsOf : 0, want = s.n(S.icon_size) * Look.dp;
        boolean side = show && pos == S.labelpos_right; float extra = show && !side ? th + gap : 0; c.size = Math.max(8 * Look.dp, Math.min(want, Math.min(side ? c.h : c.w * .98f, c.h - (extra > c.h * .6f ? 0 : extra)))); if (extra > c.h * .6f) { show = side; extra = side ? extra : 0; c.txt = side ? c.txt : null; }
        String nm = h.nameOf(c.item); c.said = nm; float top = c.y + (c.h - c.size - extra) / 2; c.iy = pos == S.labelpos_above && show && !side ? top + extra : top; c.ix = side ? c.x + (lines ? 4 * Look.dp : 0) : c.x + (c.w - c.size) / 2; c.below = !side;
        if (show) { float lw = side ? c.w - c.size - gap - 8 * Look.dp : c.w - 4 * Look.dp; c.label = split(c.txt, c.txt.fix(nm), lw, rowsOf); c.lx = side ? c.ix + c.size + gap : c.x + c.w / 2; c.ly = side ? c.y + c.h / 2 - c.txt.line() * c.label.length / 2 + c.txt.up : pos == S.labelpos_above ? top + c.txt.up : c.iy + c.size + gap + c.txt.up; } else c.label = null;
        if (c.item.is("app")) { int tick = h.phone.tick(h.apps.role(c.item.app)); c.image = s.s(S.icon_image); c.key = Icons.key(s, c.item.app, Math.round(c.size), c.image, tick); c.ic = h.icons.get(c.key, s, c.item.app, Math.round(c.size), c.image); }
        else if (c.item.is("folder")) for (Model.Item k : c.item.kids) kid(k, c);
        c.note = c.item.is("folder") ? h.phone.notes(c.item.kids) : h.phone.notes(c.item);
    }
    private void kid(Model.Item k, Cell f) { if (!k.is("app")) return; Cell c = k.cell instanceof Cell ? (Cell) k.cell : null; if (c == null) k.cell = c = new Cell(k); int sz = Math.round(Math.min(k.scope.n(S.icon_size) * Look.dp, 160 * Look.dp)); c.image = k.scope.s(S.icon_image); c.key = Icons.key(k.scope, k.app, sz, c.image, h.phone.tick(h.apps.role(k.app))); c.ic = h.icons.get(c.key, k.scope, k.app, sz, c.image); }
    private static String[] split(Look.Txt t, String s, float w, int n) {
        if (n == 1 || t.width(s) <= w || !s.contains(" ")) return new String[]{t.cut(s, w)}; List<String> l = new ArrayList<>(); String cur = "";
        for (String x : s.split(" ")) { String next = cur.isEmpty() ? x : cur + " " + x; if (t.width(next) <= w || cur.isEmpty() || l.size() == n - 1) cur = next; else { l.add(cur); cur = x; } } l.add(cur); for (int i = 0; i < l.size(); i++) l.set(i, t.cut(l.get(i), w)); return l.toArray(new String[0]);
    }
    /** Новый значок дорисовался в фоне. */
    boolean refresh() { boolean ch = false; for (Cell c : cells) { if (c.key != null && c.ic == null) { c.ic = h.icons.peek(c.key); ch |= c.ic != null; } if (c.item.kids != null) for (Model.Item k : c.item.kids) if (k.cell instanceof Cell) { Cell x = (Cell) k.cell; if (x.key != null && x.ic == null) { x.ic = h.icons.peek(x.key); ch |= x.ic != null; } } } if (ch) invalidate(); return ch; }
    @Override protected void onLayout(boolean ch, int l, int t, int rr, int b) { for (Cell c : cells) if (c.view != null) { int pad = Math.round(c.item.scope.n(S.widget_pad) * Look.dp); c.view.layout(Math.round(c.x) + pad, Math.round(c.y) + pad, Math.round(c.x + c.w) - pad, Math.round(c.y + c.h) - pad); } }
    @Override protected void onMeasure(int w, int hh) { setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(hh)); for (Cell c : cells) if (c.view != null) { int pad = Math.round(c.item.scope.n(S.widget_pad) * Look.dp); c.view.measure(MeasureSpec.makeMeasureSpec(Math.max(1, Math.round(c.x + c.w) - Math.round(c.x) - pad * 2), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(1, Math.round(c.y + c.h) - Math.round(c.y) - pad * 2), MeasureSpec.EXACTLY)); } }

    // ---------- движение ----------
    boolean step(float dt) {
        if (!moving) return false; boolean m = false; Cfg.Scope s = h.cfg.root; float t = h.time(S.drag_time), b = s.n(S.drag_bounce) / 100;
        for (Cell c : cells) { m |= c.dx.step(dt, t, b, .3f) | c.dy.step(dt, t, b, .3f) | c.k.step(dt, Math.min(t, .22f), 0, .002f) | c.a.step(dt, t, 0, .004f); if (c.view != null) { c.view.setTranslationX(c.dx.v); c.view.setTranslationY(c.dy.v); c.view.setScaleX(c.k.v); c.view.setScaleY(c.k.v); } }
        moving = m; invalidate(); return m;
    }
    void press(Cell c, boolean on) { if (c == null) return; float to = on ? 1 - h.cfg.root.n(S.move_press) / 100 : 1; if (h.calm()) to = 1; if (c.k.to != to) { c.k.to = to; moving = true; h.desk.wake(); } c.hot = on; if (!c.item.scope.s(S.icon_press).isEmpty() || !c.item.scope.s(S.el_pressed).isEmpty()) invalidate(); }

    // ---------- рисование ----------
    @Override protected void onDraw(Canvas c) {
        if (back != null) { float sx = getX(), sy = getY(); back.draw(c, backAt.left, backAt.top, backAt.right, backAt.bottom, sx + backAt.left, sy + backAt.top, 1); }
        if (ghostX >= 0) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(scope.col(S.grid_linecolor)); float rr = Math.min(ghostW, ghostH) * .22f; c.drawRoundRect(ghostX, ghostY, ghostX + ghostW, ghostY + ghostH, rr, rr, p); }
        if (h.desk != null && h.desk.drag != null && !list && !folder && !fixed && h.cfg.root.on(S.grid_lines) && !h.cfg.root.on(S.grid_free)) grid(c);
        boolean clip = shift != 0; if (clip) { c.save(); c.clipRect(0, 0, getWidth(), getHeight()); c.translate(-shift, 0); }
        for (Cell e : cells) if (!e.item.icon() && layer(e) == S.layer_under) draw(c, e);
        for (Cell e : cells) if (e.item.icon() || layer(e) == S.layer_middle) draw(c, e);
        if (clip) c.restore();
    }
    private int layer(Cell e) { return e.item.is("widget") || e.item.is("stack") ? S.layer_middle : e.item.scope.e(S.el_layer); }
    @Override protected void dispatchDraw(Canvas c) { super.dispatchDraw(c); for (Cell e : cells) if (!e.item.icon() && layer(e) == S.layer_over) draw(c, e); if (node != null && node.focus >= 0 && node.focus < cells.size()) { Cell e = cells.get(node.focus); g.setStyle(Paint.Style.STROKE); g.setStrokeWidth(3 * Look.dp); g.setColor(0xFF3E91FF); c.drawRect(e.x, e.y, e.x + e.w, e.y + e.h, g); } }
    private void grid(Canvas c) { g.setShader(null); g.setStyle(Paint.Style.FILL); g.setColor(scope.col(S.grid_linecolor)); for (int y = 0; y <= rows; y++) for (int x = 0; x <= cols; x++) c.drawCircle(area.left + x * (cw + gx) - gx / 2, area.top + y * (ch + gy) - gy / 2, 1.5f * Look.dp, g); }

    void draw(Canvas c, Cell e) {
        if (h.desk.drag != null && h.desk.drag.cell == e && h.desk.drag.on) return; float a = e.a.v; if (a <= .004f || e.view != null) return;
        c.save(); c.translate(e.dx.v, e.dy.v); if (e.k.v != 1) c.scale(e.k.v, e.k.v, e.x + e.w / 2, e.item.icon() ? e.iy + e.size / 2 : e.y + e.h / 2);
        if (e.item.icon()) icon(c, e, a, e.ix, e.iy, e.size, true); else Elem.draw(c, this, e, a, getX() - shift + e.dx.v, getY() + e.dy.v);
        c.restore();
    }
    /** Запомнить фон под буквами. У списка, папки и дока с подложкой фон свой, там цвета уже подобраны. */
    void see(float x, float y, float w, float h) { Look.under = 0; if (!list && !folder && (back == null || back.empty())) Look.over((page != null ? 0 : getX()) - shift + x, getY() + y, w, h); }
    void icon(Canvas c, Cell e, float a, float x, float y, float size, boolean label) {
        Cfg.Scope s = e.item.scope; float al = a * s.n(S.icon_alpha) / 100, sway = s.n(S.live_sway), glow = s.n(S.live_glow), t = h.desk.clock; int seed = e.item.app.hashCode() & 1023;
        c.save(); if (sway > 0 && !h.calm()) c.rotate((float) Math.sin(t * 2.1 + seed) * sway * .09f, x + size / 2, y);
        if (glow > 0) { float k = h.calm() ? 1 : .75f + .25f * (float) Math.sin(t * 1.7 + seed), rr = size * (.62f + .3f * glow / 100); int gc = s.col(S.live_glowcolor); g.setStyle(Paint.Style.FILL); g.setShader(new RadialGradient(x + size / 2, y + size / 2, rr, new int[]{Fill.fade(gc, k * al * glow / 100), Fill.fade(gc, k * al * glow / 170), 0}, new float[]{.45f, .7f, 1}, Shader.TileMode.CLAMP)); c.drawCircle(x + size / 2, y + size / 2, rr, g); g.setShader(null); }
        if (e.item.is("folder")) folder(c, e, al, x, y, size); else if (e.item.is("contact")) Elem.contact(c, this, e, al, x, y, size);
        else { Icons.Ic i = e.ic; if (e.hot && !s.s(S.icon_press).isEmpty()) { String k = Icons.key(s, e.item.app, Math.round(e.size), s.s(S.icon_press), 0); Icons.Ic q = h.icons.get(k, s, e.item.app, Math.round(e.size), s.s(S.icon_press)); if (q != null) i = q; } pic(c, i, x, y, size, al); }
        if (into == e) { g.setStyle(Paint.Style.STROKE); g.setStrokeWidth(2.5f * Look.dp); g.setColor(s.col(S.color_accent)); c.drawCircle(x + size / 2, y + size / 2, size * .62f, g); }
        c.restore();
        if (label && e.label != null) see(e.below ? e.x : e.lx, e.ly - e.txt.up, e.below ? e.w : e.x + e.w - e.lx, e.txt.line() * e.label.length); if (label && e.label != null) for (int n = 0; n < e.label.length; n++) { float w = e.txt.width(e.label[n]); e.txt.draw(c, e.label[n], e.below ? e.lx - w / 2 : e.lx, e.ly + n * e.txt.line(), a); } Look.under = 0;
        if (e.note > 0 && s.e(S.note_kind) != S.note_off) badge(c, e, s, x, y, size, a);
    }
    private void pic(Canvas c, Icons.Ic i, float x, float y, float size, float a) {
        if (i == null) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(Fill.fade(0x22888888, a)); c.drawCircle(x + size / 2, y + size / 2, size / 2, p); return; }
        float k = size / (i.b.getWidth() - i.pad * 2), o = i.pad * k; r.set(x - o, y - o, x + size + o, y + size + o); p.setAlpha(Math.round(255 * a)); p.setShader(null); c.drawBitmap(i.b, null, r, p); p.setAlpha(255);
    }
    private void badge(Canvas c, Cell e, Cfg.Scope s, float x, float y, float size, float a) {
        float d = s.n(S.note_size) * Look.dp; int pos = s.e(S.note_pos); boolean num = s.e(S.note_kind) == S.note_number; float in = size * .1f, cx = pos == S.corner_tr || pos == S.corner_br ? x + size - in : x + in, cy = pos == S.corner_tr || pos == S.corner_tl ? y + in : y + size - in; g.setShader(null); g.setStyle(Paint.Style.FILL);
        if (!num) { g.setColor(Fill.fade(s.col(S.note_color), a)); c.drawCircle(cx, cy, d / 2, g); return; }
        String t = e.note > 99 ? "99+" : String.valueOf(e.note); d = Math.max(d, 14 * Look.dp); g.setTextSize(d * .68f); g.setTypeface(Look.font("", 600, false)); float w = Math.max(d, g.measureText(t) + d * .5f); g.setColor(Fill.fade(s.col(S.note_color), a)); c.drawRoundRect(cx - w / 2, cy - d / 2, cx + w / 2, cy + d / 2, d / 2, d / 2, g); g.setColor(Fill.fade(s.col(S.note_text), a)); g.setTextAlign(Paint.Align.CENTER); c.drawText(t, cx, cy + d * .24f, g);
    }
    private void folder(Canvas c, Cell e, float a, float x, float y, float size) {
        Cfg.Scope s = e.item.inner; int view = s.e(S.folder_view), n = Math.min(Math.round(s.n(S.folder_count)), e.item.kids.size()), sh = s.e(S.folder_shape); String own = e.item.scope.s(S.icon_image);
        if (!own.isEmpty()) { Bitmap b = Pics.get(own, Math.round(size)); if (b != null) { p.setStyle(Paint.Style.FILL); p.setAlpha(Math.round(255 * a)); p.setShader(null); c.save(); c.translate(x, y); p.setShader(Look.cover(b, size, size, b.hasAlpha(), false)); if (b.hasAlpha()) c.drawRect(0, 0, size, size, p); else c.drawPath(Look.shape(sh, size, size, .3f, .3f, .3f, .3f), p); c.restore(); p.setShader(null); p.setAlpha(255); return; } }
        Look.Box b = e.kit instanceof Look.Box && e.key != null && e.key.equals(s.hashCode() + "|" + h.cfg.version + "|" + size) ? (Look.Box) e.kit : null; if (b == null) { b = new Look.Box(s, S.folder_fill); if (sh != S.shape_custom) b.as(Look.shape(sh, size, size, 0, 0, 0, 0)); e.kit = b; e.key = s.hashCode() + "|" + h.cfg.version + "|" + size; }
        if (view == S.folderview_first && !e.item.kids.isEmpty()) { mini(c, e.item.kids.get(0), x, y, size, a); return; }
        b.draw(c, x, y, x + size, y + size, getX() - shift + x + e.dx.v, getY() + y + e.dy.v, a); if (n == 0) return; float in = size * .16f, w = size - in * 2;
        if (view == S.folderview_grid) { int q = (int) Math.ceil(Math.sqrt(n)); float gap = w * .1f / q, k = (w - gap * (q - 1)) / q; for (int i = 0; i < n; i++) mini(c, e.item.kids.get(i), x + in + (i % q) * (k + gap), y + in + (i / q) * (k + gap), k, a); }
        else if (view == S.folderview_line) { float k = Math.min(w * .62f, w / Math.max(1, 1 + (n - 1) * .55f)); for (int i = n - 1; i >= 0; i--) mini(c, e.item.kids.get(i), x + in + (n == 1 ? (w - k) / 2 : i * (w - k) / (n - 1)), y + (size - k) / 2, k, a); }
        else for (int i = n - 1; i >= 0; i--) { float k = w * .74f, q = n == 1 ? 0 : (float) i / (n - 1); c.save(); if (view == S.folderview_fan) { c.rotate((q - .5f) * 46, x + size / 2, y + size * .95f); mini(c, e.item.kids.get(i), x + (size - k) / 2, y + size * .12f, k * .9f, a); } else { float o = q * w * .22f; mini(c, e.item.kids.get(i), x + in + o, y + in + w * .24f - o, k, a * (1 - q * .45f)); } c.restore(); }
    }
    private void mini(Canvas c, Model.Item k, float x, float y, float size, float a) { if (k.is("contact")) { Cell q = k.cell instanceof Cell ? (Cell) k.cell : null; if (q == null) k.cell = q = new Cell(k); Elem.contact(c, this, q, a, x, y, size); } else pic(c, k.cell instanceof Cell ? ((Cell) k.cell).ic : null, x, y, size, a); }

    // ---------- касание ----------
    /** Что под пальцем. any: ещё и украшения без действия (для долгого нажатия). */
    Cell at(float x, float y, boolean any) {
        x += shift;
        for (int pass = 0; pass < 3; pass++) for (int n = cells.size() - 1; n >= 0; n--) {
            Cell c = cells.get(n); boolean icon = c.item.icon() || c.view != null; int l = icon ? 1 : layer(c); if ((pass == 0 && !(!icon && l == S.layer_over)) || (pass == 1 && !(icon || l == S.layer_middle)) || (pass == 2 && !(!icon && l == S.layer_under))) continue;
            if (!icon && !any && !Elem.taps(c.item)) continue; if (!icon && any && l == S.layer_under && c.w * c.h > getW() * getH() * .45f) continue;
            float m = icon ? 0 : Math.max(0, (24 * Look.dp - Math.min(c.w, c.h) / 2)); if (x >= c.x - m && x < c.x + c.w + m && y >= c.y - m && y < c.y + c.h + m) return c;
        }
        return null;
    }
    Cell of(Model.Item i) { for (Cell c : cells) if (c.item == i) return c; return null; }

    // ---------- TalkBack и проверки ----------
    private Nodes node;
    @Override public AccessibilityNodeProvider getAccessibilityNodeProvider() { if (node == null) node = new Nodes(); return node; }
    private final class Nodes extends AccessibilityNodeProvider {
        int focus = -1;
        @Override public AccessibilityNodeInfo createAccessibilityNodeInfo(int id) {
            if (id == View.NO_ID) { AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain(Board.this); Board.this.onInitializeAccessibilityNodeInfo(n); for (int i = 0; i < cells.size(); i++) if (cells.get(i).view == null && !cells.get(i).said.isEmpty()) n.addChild(Board.this, i); return n; }
            if (id < 0 || id >= cells.size()) return null; Cell c = cells.get(id); AccessibilityNodeInfo n = AccessibilityNodeInfo.obtain(Board.this, id); n.setParent(Board.this); n.setPackageName(h.getPackageName()); n.setClassName(c.item.icon() ? "android.widget.Button" : "android.widget.TextView"); n.setText(c.said + (c.note > 0 ? ", " + h.many(R.plurals.notes, c.note) : ""));
            int[] o = new int[2]; getLocationOnScreen(o); Rect b = new Rect(Math.round(c.x - shift), Math.round(c.y), Math.round(c.x - shift + c.w), Math.round(c.y + c.h)); n.setBoundsInParent(b); Rect s = new Rect(b); s.offset(o[0], o[1]); n.setBoundsInScreen(s);
            n.setEnabled(true); n.setVisibleToUser(isShown() && Rect.intersects(s, new Rect(0, 0, h.desk.W, h.desk.H))); boolean tap = c.item.icon() || Elem.taps(c.item); n.setClickable(tap); n.setLongClickable(true); n.setFocusable(true); if (tap) n.addAction(AccessibilityNodeInfo.ACTION_CLICK); n.addAction(AccessibilityNodeInfo.ACTION_LONG_CLICK); n.setAccessibilityFocused(focus == id); n.addAction(focus == id ? AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS : AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS); return n;
        }
        @Override public boolean performAction(int id, int a, Bundle b) {
            if (id == View.NO_ID) return Board.this.performAccessibilityAction(a, b); if (id < 0 || id >= cells.size()) return false; Cell c = cells.get(id);
            if (a == AccessibilityNodeInfo.ACTION_CLICK) { h.desk.tap(Board.this, c); return true; } if (a == AccessibilityNodeInfo.ACTION_LONG_CLICK) { h.menu(Board.this, c); return true; }
            if (a == AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) { focus = id; say(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED); if (list) h.desk.drawer.reveal(c); invalidate(); return true; } if (a == AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) { focus = -1; say(id, AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED); invalidate(); return true; } return false;
        }
        private void say(int id, int type) { AccessibilityEvent e = AccessibilityEvent.obtain(type); e.setPackageName(h.getPackageName()); e.setSource(Board.this, id); if (getParent() != null) getParent().requestSendAccessibilityEvent(Board.this, e); }
    }
    @Override protected boolean dispatchHoverEvent(android.view.MotionEvent e) { if (node != null && e.getAction() != android.view.MotionEvent.ACTION_HOVER_EXIT) { Cell c = at(e.getX(), e.getY(), true); if (c != null && c.view == null) { int i = cells.indexOf(c); if (i != node.focus) node.say(i, AccessibilityEvent.TYPE_VIEW_HOVER_ENTER); return true; } } return super.dispatchHoverEvent(e); }
}
