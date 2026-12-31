package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.text.format.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Свои элементы стола: часы, слова, картинка, фигура, линия, кнопка, кольцо, полоса, музыка, человек, набор. */
final class Elem {
    private static final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG), q = new Paint(Paint.ANTI_ALIAS_FLAG); private static final RectF r = new RectF();

    /** Контур строки без внутренних линий: у переменных шрифтов части цифр наложены друг на друга. */
    private static final java.util.HashMap<String, Path> forms = new java.util.HashMap<>();
    private static Path form(Paint t, String z) {
        String k = z + "|" + t.getTextSize() + "|" + t.getLetterSpacing() + "|" + t.getTextSkewX() + "|" + System.identityHashCode(t.getTypeface()); Path f = forms.get(k); if (f != null) return f; if (forms.size() > 16) forms.clear();
        f = new Path(); t.getTextPath(z, 0, z.length(), 0, 0, f); Path u = new Path(); if (u.op(f, f, Path.Op.UNION)) f = u; forms.put(k, f); return f;
    }

    static boolean taps(Model.Item i) { return i.is("clock") || i.is("music") || i.is("search") || i.is("custom") && any(i) || !i.scope.s(S.el_tap).equals("none") && !i.is("widget") && !i.is("stack"); }
    private static boolean any(Model.Item i) { if (!i.scope.s(S.el_tap).equals("none")) return true; for (Model.Item k : i.kids) if (taps(k)) return true; return false; }
    static boolean alive(Model.Item i) { if (i.kids != null) for (Model.Item k : i.kids) if (alive(k)) return true; return i.is("image") && Anim.moving(i.scope.s(S.el_image)); }
    static boolean glass(Model.Item i) { if (i.kids != null) for (Model.Item k : i.kids) if (glass(k)) return true; return i.is("clock") && i.scope.on(S.clock_glass) || i.is("search") && Look.box(i.scope, S.search_fill).live() || i.is("music") && Look.box(i.scope, S.music_fill).live() || i.is("custom"); }
    static boolean seconds(Model.Item i) { if (i.kids != null) for (Model.Item k : i.kids) if (seconds(k)) return true; return i.is("clock") && i.scope.on(S.clock_seconds) || i.is("text") && i.scope.s(S.el_text).contains("ss}"); }
    static String say(Home h, Model.Item i) {
        if (i.is("clock")) return time(h, i.scope) + ", " + date(i.scope); if (i.is("text") || i.is("button")) return h.phone.fill(i.scope.s(S.el_text)); if (i.is("ring") || i.is("bar")) return h.optionName(S.el_value, i.scope.e(S.el_value)) + " " + Math.round(h.phone.value(i.scope.e(S.el_value)) * 100) + "%";
        if (i.is("music")) return h.phone.title.isEmpty() ? h.getString(R.string.music_none) : h.phone.title + ", " + h.phone.artist; if (i.is("search")) return h.getString(R.string.find_apps); return h.typeName(i);
    }

    static void draw(Canvas c, Board b, Board.Cell e, float a, float sx, float sy) {
        Model.Item i = e.item; Cfg.Scope s = i.scope; float depth = s.n(S.el_depth) / 100, x = e.x, y = e.y, w = e.w, h = e.h; if (depth != 0 && b.h.phone.tilting()) { x += b.h.phone.tx * depth * 40 * Look.dp; y += b.h.phone.ty * depth * 40 * Look.dp; }
        a *= s.n(S.el_alpha) / 100; if (a <= 0) return; float turn = s.n(S.el_turn); c.save(); if (turn != 0) c.rotate(turn, x + w / 2, y + h / 2); if (s.on(S.el_flip) && !i.is("image")) c.scale(-1, 1, x + w / 2, y + h / 2); one(c, b, e, i, a, x, y, w, h, sx, sy); c.restore();
    }
    private static void one(Canvas c, Board b, Board.Cell e, Model.Item i, float a, float x, float y, float w, float h, float sx, float sy) {
        Cfg.Scope s = i.scope; Home o = b.h;
        switch (i.type) {
            case "clock": clock(c, b, s, a, x, y, w, h, sx, sy); break;
            case "text": b.see(x, y, w, h); words(c, o.phone.fill(s.s(S.el_text)), s, a, x, y, w, h); Look.under = 0; break;
            case "image": image(c, o, e, s, a, x, y, w, h); break;
            case "shape": figure(c, s, a, x, y, w, h); break;
            case "line": Look.paint(p, s.c(S.el_fill), a, x, y, x + w, y + h); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(s.n(S.el_thick) * Look.dp); if (w >= h) c.drawLine(x, y + h / 2, x + w, y + h / 2, p); else c.drawLine(x + w / 2, y, x + w / 2, y + h, p); p.setStyle(Paint.Style.FILL); p.setShader(null); break;
            case "button": figure(c, s, a, x, y, w, h); if (!s.s(S.el_image).isEmpty()) image(c, o, e, s, a, x, y, w, h); words(c, o.phone.fill(s.s(S.el_text)), s, a, x + 6 * Look.dp, y, w - 12 * Look.dp, h); break;
            case "ring": { float t = s.n(S.el_thick) * Look.dp, d = Math.min(w, h) - t, v = o.phone.value(s.e(S.el_value)); r.set(x + (w - d) / 2, y + (h - d) / 2, x + (w + d) / 2, y + (h + d) / 2); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(t); p.setStrokeCap(Paint.Cap.ROUND); Look.paint(p, s.c(S.el_back), a, x, y, x + w, y + h); c.drawOval(r, p); Look.paint(p, s.c(S.el_fill), a, r.left, r.top, r.right, r.bottom); if (v > 0) c.drawArc(r, -90, 360 * v, false, p); p.setStyle(Paint.Style.FILL); p.setShader(null); String t2 = s.s(S.el_text); words(c, o.phone.fill(t2.equals("{time}") ? Math.round(v * 100) + "%" : t2), s, a, x + t, y, w - t * 2, h); break; }
            case "bar": { float t = Math.min(s.n(S.el_thick) * Look.dp, h), v = o.phone.value(s.e(S.el_value)), m = y + (h - t) / 2; Look.paint(p, s.c(S.el_back), a, x, m, x + w, m + t); c.drawRoundRect(x, m, x + w, m + t, t / 2, t / 2, p); if (v > 0) { Look.paint(p, s.c(S.el_fill), a, x, m, x + w, m + t); c.drawRoundRect(x, m, x + Math.max(t, w * v), m + t, t / 2, t / 2, p); } p.setShader(null); break; }
            case "music": music(c, b, e, s, a, x, y, w, h, sx, sy); break;
            case "search": o.desk.bar(c, s, x, y, x + w, y + h, sx + x, sy + y, a); break;
            case "custom": figure(c, s, a, x, y, w, h); for (Model.Item k : i.kids) { Board.Cell z = k.cell instanceof Board.Cell ? (Board.Cell) k.cell : null; if (z == null) k.cell = z = new Board.Cell(k); z.x = x + k.x * w; z.y = y + k.y * h; z.w = k.w * w; z.h = k.h * h; draw(c, b, z, a, sx, sy); } break;
            default:
        }
    }
    private static void figure(Canvas c, Cfg.Scope s, float a, float x, float y, float w, float h) {
        Fill f = s.c(S.el_fill); float line = s.n(S.el_line) * Look.dp, sh = Look.shadows ? s.n(S.el_shadow) * Look.dp : 0; if (f.empty() && line == 0) return; Path form = Look.shape(s.e(S.el_shape), w, h, s.n(S.icon_r1) / 100, s.n(S.icon_r2) / 100, s.n(S.icon_r3) / 100, s.n(S.icon_r4) / 100); c.save(); c.translate(x, y); Look.paint(p, f, a, 0, 0, w, h); p.setStyle(Paint.Style.FILL);
        if (sh > 0) p.setShadowLayer(sh, 0, sh * .3f, Fill.fade(0x80000000, a)); if (!f.empty()) c.drawPath(form, p); p.clearShadowLayer(); p.setShader(null); if (line > 0) { stroke(c, form, s, a, line, w, h); } c.restore();
    }
    private static void stroke(Canvas c, Path form, Cfg.Scope s, float a, float line, float w, float h) { Look.paint(q, s.c(S.el_linecolor), a, 0, 0, w, h); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(line * 2); c.save(); c.clipPath(form); c.drawPath(form, q); c.restore(); q.setShader(null); }
    private static void image(Canvas c, Home o, Board.Cell e, Cfg.Scope s, float a, float x, float y, float w, float h) {
        String n = e.hot && !s.s(S.el_pressed).isEmpty() ? s.s(S.el_pressed) : s.s(S.el_image); Bitmap b = Anim.moving(n) ? Anim.frame(o, n, Math.round(Math.max(w, h))) : Pics.get(n, Math.round(Math.max(w, h))); if (b == null) return; boolean fit = s.e(S.el_fit) == S.fit_fit; int sh = s.e(S.el_shape); float line = s.n(S.el_line) * Look.dp, shade = Look.shadows ? s.n(S.el_shadow) * Look.dp : 0;
        if (fit && sh != S.shape_square || fit) { float k = Math.min(w / b.getWidth(), h / b.getHeight()), nw = b.getWidth() * k, nh = b.getHeight() * k; x += (w - nw) / 2; y += (h - nh) / 2; w = nw; h = nh; }
        Path form = sh == S.shape_square && line == 0 ? null : Look.shape(sh, w, h, s.n(S.icon_r1) / 100, s.n(S.icon_r2) / 100, s.n(S.icon_r3) / 100, s.n(S.icon_r4) / 100); c.save(); c.translate(x, y); p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000); p.setShader(Look.cover(b, w, h, false, s.on(S.el_flip))); p.setAlpha(Math.round(255 * a));
        if (shade > 0) { if (b.hasAlpha() && form == null) { Bitmap m = e.kit instanceof Object[] && ((Object[]) e.kit)[0] == b && ((Object[]) e.kit)[2].equals(shade) ? (Bitmap) ((Object[]) e.kit)[1] : null; if (m == null) { m = Pics.blur(tone(Pics.scale(b, Math.round(w / 4), Math.round(h / 4))), Math.max(1, Math.round(shade / 6))); e.kit = new Object[]{b, m, shade}; } q.setAlpha(Math.round(130 * a)); q.setStyle(Paint.Style.FILL); r.set(0, shade * .35f, w, h + shade * .35f); c.drawBitmap(m, null, r, q); q.setAlpha(255); } else { q.setStyle(Paint.Style.FILL); q.setColor(0xFF000000); q.setShadowLayer(shade, 0, shade * .3f, Fill.fade(0x80000000, a)); if (form != null) c.drawPath(form, q); else c.drawRect(0, 0, w, h, q); q.clearShadowLayer(); } }
        Fill t = s.c(S.el_tint); int al = t.a >>> 24; if (form != null) c.drawPath(form, p); else c.drawRect(0, 0, w, h, p); if (al > 0) { p.setColorFilter(new PorterDuffColorFilter(t.a | 0xFF000000, PorterDuff.Mode.SRC_IN)); p.setAlpha(Math.round(al * a)); if (form != null) c.drawPath(form, p); else c.drawRect(0, 0, w, h, p); p.setColorFilter(null); } p.setShader(null); p.setAlpha(255); if (line > 0) stroke(c, form, s, a, line, w, h); c.restore();
    }
    private static Bitmap tone(Bitmap b) { int[] a = new int[b.getWidth() * b.getHeight()]; b.getPixels(a, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight()); for (int i = 0; i < a.length; i++) a[i] &= 0xFF000000; b.setPixels(a, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight()); return b; }
    static void words(Canvas c, String text, Cfg.Scope s, float a, float x, float y, float w, float h) {
        if (text.isEmpty()) return; Look.Txt t = Look.txt(s, S.etext_font); List<String> l = wrap(t, t.fix(text), w); float step = t.p.getTextSize() * s.n(S.etext_leading) / 100, total = step * (l.size() - 1) + t.cap; int al = s.e(S.etext_align); float base = y + (h - total) / 2 + t.cap; for (String z : l) { float lw = t.width(z); t.draw(c, z, al == S.align_left ? x : al == S.align_right ? x + w - lw : x + (w - lw) / 2, base, a); base += step; }
    }
    static List<String> wrap(Look.Txt t, String s, float w) { List<String> l = new ArrayList<>(); for (String part : s.split("\n", -1)) { String cur = ""; for (String z : part.split(" ")) { String n = cur.isEmpty() ? z : cur + " " + z; if (cur.isEmpty() || t.width(n) <= w) cur = n; else { l.add(cur); cur = z; } } l.add(cur); } return l; }

    // ---------- часы ----------
    static String time(Home h, Cfg.Scope s) {
        int f = s.e(S.clock_format); Date d = new Date(); if (f == S.clockformat_words) return Words.time(d); if (f == S.clockformat_own) return format(s.s(S.clock_pattern), d); boolean h24 = f == S.clockformat_h24 || f == S.clockformat_auto && DateFormat.is24HourFormat(h); String hh = s.on(S.clock_zero) ? h24 ? "HH" : "hh" : h24 ? "H" : "h"; return format(hh + ":mm" + (s.on(S.clock_seconds) ? ":ss" : ""), d);
    }
    static String format(String pat, Date d) { try { return new SimpleDateFormat(pat, Locale.getDefault()).format(d); } catch (RuntimeException e) { return "?"; } }
    static String date(Cfg.Scope s) { String pat = s.s(S.date_pattern); if (pat.isEmpty()) pat = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"); String t = format(pat, new Date()); return t.isEmpty() ? t : t.substring(0, 1).toUpperCase(Locale.getDefault()) + t.substring(1); }
    private static void clock(Canvas c, Board b, Cfg.Scope s, float a, float x, float y, float w, float h, float sx, float sy) {
        Look.Txt t = Look.txt(s, S.clock_font), dt = s.on(S.date_show) ? Look.txt(s, S.date_font) : null; String now = t.fix(time(b.h, s)); List<String> l = new ArrayList<>(); if (s.on(S.clock_stack)) for (String z : now.split("[: ]")) l.add(z); else if (s.e(S.clock_format) == S.clockformat_words) l.addAll(wrap(t, now, w - s.n(S.clock_side) * Look.dp * 2)); else l.add(now);
        float side = s.n(S.clock_side) * Look.dp, step = t.p.getTextSize() * s.n(S.clock_leading) / 100 * .86f, wide = 1; for (String z : l) wide = Math.max(wide, t.width(z)); float gap = s.n(S.date_gap) * Look.dp, dh = dt == null ? 0 : dt.cap + gap + dt.down, total = t.cap + step * (l.size() - 1) + dh, k = Math.min(1, Math.min((w - side * 2) / wide, h / Math.max(1, total)));
        int al = s.e(S.clock_align), va = s.e(S.clock_valign); float top = va == S.valign_top ? y + 4 * Look.dp : va == S.valign_bottom ? y + h - total * k : y + (h - total * k) / 2; boolean above = s.on(S.date_above) && dt != null; float ax = al == S.align_left ? x + side : al == S.align_right ? x + w - side : x + w / 2; c.save(); c.translate(ax, top); c.scale(k, k);
        b.see(ax + (al == S.align_left ? 0 : al == S.align_right ? -wide : -wide / 2) * k, top + (above ? dh * k : 0), wide * k, (total - dh) * k); float base = (above ? dh : 0) + t.cap; boolean gl = s.on(S.clock_glass) && Glass.ready(); Fill ink = t.fill; float thick = .28f; if (gl && !ink.grad && !t.mine && Look.under != 0) { int f = Look.readable(ink.a, Look.under, 1.9); if (f != ink.a) { ink = new Fill(f, f, 90, false); thick = .72f; } } for (String z : l) { float lw = t.width(z), px = al == S.align_left ? 0 : al == S.align_right ? -lw : -lw / 2; if (gl) { Path form = form(t.p, z); c.save(); c.translate(px, base); Glass.draw(c, null, form, lw, t.cap, new float[4], sx + ax + px * k, sy + top + base * k, ink, thick, true, a, true); c.restore(); } else t.draw(c, z, px, base, a); base += step; }
        if (dt != null) { String d = dt.cut(dt.fix(date(s)), (w - side * 2) / k); float lw = dt.width(d); b.see(ax + (al == S.align_left ? 0 : al == S.align_right ? -lw : -lw / 2) * k, top + (above ? 0 : (total - dh) * k), lw * k, dh * k); dt.draw(c, d, al == S.align_left ? 2 * Look.dp : al == S.align_right ? -lw : -lw / 2, above ? dt.cap : base - step + gap + dt.cap, a); } Look.under = 0; c.restore();
    }

    // ---------- музыка и люди ----------
    static int part(Board.Cell e, float x) { float k = (x - e.x) / e.w; return e.w > e.h * 1.6f ? k > .84f ? 2 : k > .70f ? 1 : k > .56f ? 0 : 3 : k < .33f ? 0 : k > .66f ? 2 : 1; }
    private static void music(Canvas c, Board b, Board.Cell e, Cfg.Scope s, float a, float x, float y, float w, float h, float sx, float sy) {
        Phone f = b.h.phone; Look.Box box = Look.box(s, S.music_fill); box.draw(c, x, y, x + w, y + h, sx + x, sy + y, a); int ink = s.col(S.color_text); float in = 12 * Look.dp; boolean wide = w > h * 1.6f; Bitmap art = f.art; if (art != null && s.on(S.music_colors)) { Look.paint(p, new Fill(f.c1, Fill.mix(f.c1, 0xFF000000, .5f), 30, true), a * .9f, x, y, x + w, y + h); float rr = Math.min(box.r[0], h / 2); c.drawRoundRect(x, y, x + w, y + h, rr, rr, p); p.setShader(null); ink = Fill.light(f.c1) > .4 ? 0xFF101012 : 0xFFFFFFFF; }
        float side = wide ? h - in * 2 : Math.min(w - in * 2, h * .5f), ax = wide ? x + in : x + (w - side) / 2; if (side > 0) { c.save(); c.translate(ax, y + in); Path form = Look.shape(S.shape_round, side, side, 0, 0, 0, 0); p.setStyle(Paint.Style.FILL); if (art != null) { p.setColor(0xFF000000); p.setShader(Look.cover(art, side, side, false, false)); p.setAlpha(Math.round(255 * a)); } else p.setColor(Fill.fade(ink, .12f * a)); c.drawPath(form, p); p.setShader(null); p.setAlpha(255); if (art == null) { q.setStyle(Paint.Style.FILL); q.setColor(Fill.fade(ink, .6f * a)); c.drawCircle(side * .4f, side * .66f, side * .1f, q); c.drawRect(side * .47f, side * .3f, side * .5f, side * .66f, q); c.drawRect(side * .47f, side * .3f, side * .66f, side * .36f, q); } c.restore(); }
        q.setStyle(Paint.Style.FILL); float tx = wide ? ax + side + in : x + in, tw = wide ? x + w * .56f - tx : w - in * 2, size = Math.max(11 * Look.dp, Math.min(16 * Look.dp, h * .2f)); android.text.TextPaint t = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG); t.setTextSize(size); t.setTypeface(Look.font("", 600, false)); t.setColor(Fill.fade(ink, a)); String title = f.title.isEmpty() ? b.h.getString(f.canNotes() ? R.string.music_none : R.string.music_ask) : f.title;
        float ty = wide ? y + h / 2 - (f.artist.isEmpty() ? -size * .35f : 2 * Look.dp) : y + in + side + size * 1.4f; if (tw > 0) c.drawText(android.text.TextUtils.ellipsize(title, t, tw, android.text.TextUtils.TruncateAt.END).toString(), tx, ty, t); t.setTypeface(Look.font("", 400, false)); t.setTextSize(size * .86f); t.setColor(Fill.fade(ink, .72f * a)); if (tw > 0) c.drawText(android.text.TextUtils.ellipsize(f.artist, t, tw, android.text.TextUtils.TruncateAt.END).toString(), tx, ty + size * 1.25f, t);
        float d = wide ? h * .16f : h * .07f, cy = wide ? y + h / 2 : y + h - in - d; for (int n = 0; n < 3; n++) { float cx = wide ? x + w * (.63f + .14f * n) : x + w * (.2f + .3f * n); q.setColor(Fill.fade(ink, a)); glyph(c, q, n == 0 ? "prev" : n == 2 ? "next" : f.playing ? "pause" : "play", cx, cy, d); }
    }
    static void glyph(Canvas c, Paint q, String n, float x, float y, float d) {
        Path f = new Path(); switch (n) { case "play": f.moveTo(x - d * .7f, y - d); f.lineTo(x + d, y); f.lineTo(x - d * .7f, y + d); f.close(); break; case "pause": f.addRect(x - d * .8f, y - d, x - d * .2f, y + d, Path.Direction.CW); f.addRect(x + d * .2f, y - d, x + d * .8f, y + d, Path.Direction.CW); break;
            case "next": f.moveTo(x - d, y - d * .8f); f.lineTo(x + d * .5f, y); f.lineTo(x - d, y + d * .8f); f.close(); f.addRect(x + d * .55f, y - d * .8f, x + d * .85f, y + d * .8f, Path.Direction.CW); break; default: f.moveTo(x + d, y - d * .8f); f.lineTo(x - d * .5f, y); f.lineTo(x + d, y + d * .8f); f.close(); f.addRect(x - d * .85f, y - d * .8f, x - d * .55f, y + d * .8f, Path.Direction.CW); } c.drawPath(f, q);
    }
    static void contact(Canvas c, Board b, Board.Cell e, float a, float x, float y, float size) {
        Cfg.Scope s = e.item.scope; Path form = Look.icon(s, size); String im = s.s(S.icon_image), nm = s.s(S.icon_name); Bitmap ph = im.isEmpty() ? null : Pics.get(im, Math.round(size)); c.save(); c.translate(x, y); p.setStyle(Paint.Style.FILL); if (ph != null) { p.setColor(0xFF000000); p.setShader(Look.cover(ph, size, size, false, false)); p.setAlpha(Math.round(255 * a)); c.drawPath(form, p); p.setShader(null); p.setAlpha(255); }
        else { p.setColor(Fill.fade(Fill.hsv((nm.hashCode() & 0xFFFF) % 360, .45f, .55f), a)); c.drawPath(form, p); q.setStyle(Paint.Style.FILL); q.setColor(Fill.fade(0xFFFFFFFF, a)); q.setTextAlign(Paint.Align.CENTER); q.setTypeface(Look.font("", 500, false)); q.setTextSize(size * .45f); c.drawText(nm.isEmpty() ? "?" : nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase(), size / 2, size * .66f, q); q.setTextAlign(Paint.Align.LEFT); } c.restore();
    }
}
