package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Строки настроек. Экран собирается из таблицы сам: новая настройка в table/settings.txt сразу появляется здесь и в поиске. */
final class Rows {
    private final Panel p; private final Home h; private final Set<Integer> warned = new HashSet<>(); Rows(Panel p) { this.p = p; h = p.h; }

    // ---------- названия ----------
    String title(int k, boolean whole) { String t = h.getString(Res.TITLE[k]); int g = Res.GROUP[k]; return whole && g != 0 ? h.getString(g) + ": " + t.toLowerCase(java.util.Locale.getDefault()) : t; }
    String num(float v, String u) { String s = Math.abs(v - Math.round(v)) < .001f ? String.valueOf(Math.round(v)) : String.valueOf(Math.round(v * 100) / 100f); return u.equals("%") || u.equals("°") ? s + u : u.isEmpty() ? s : u.equals("ms") ? h.getString(R.string.u_ms, s) : u.equals("fps") ? s : s; }
    String value(Cfg.Scope s, int k) {
        switch (Cfg.KIND[k]) { case 'n': return num(s.n(k), Cfg.UNIT[k]); case 'b': return h.getString(s.on(k) ? R.string.on : R.string.off); case 'e': return h.optionName(k, s.e(k)); case 'a': return actName(s.s(k)); case 'f': return fontName(s.s(k)); case 'p': return h.getString(s.s(k).isEmpty() ? R.string.nothing : R.string.chosen); case 'c': return s.s(k).equals("none") ? h.getString(R.string.nothing) : ""; default: String t = s.s(k); return t.isEmpty() ? h.getString(R.string.nothing) : t.length() > 40 ? t.substring(0, 40) + "…" : t; }
    }
    String fontName(String f) { if (f.isEmpty()) return h.getString(R.string.font_phone); if (!Cfg.plainFont(f)) return h.getString(R.string.font_own); for (int i = 0; i < FONTS.length; i++) if (FONTS[i].equals(f)) return h.getResources().getStringArray(R.array.fonts)[i]; return f; }
    private static final String[] FONTS = {"", "sans-serif-condensed", "serif", "monospace", "casual", "cursive", "sans-serif-smallcaps", "serif-monospace"};
    String actName(String a) {
        int c = a.indexOf(':'); String n = c < 0 ? a : a.substring(0, c), v = c < 0 ? "" : a.substring(c + 1); if (n.equals("app")) { String r = h.apps.real(v); Apps.App x = r == null ? null : h.apps.all.get(r); return x == null ? h.getString(R.string.app_gone) : Apps.name(x, h.model); } if (n.equals("page")) return h.getString(R.string.a_page, v); if (n.equals("style")) return h.getString(R.string.a_style, styleName(v)); if (n.equals("theme")) return h.getString(R.string.a_style, v.replace(Themes.EXT, "")); if (n.equals("mode")) return h.getString(R.string.a_mode, v);
        for (int i = 0; i < Res.ACTS.length; i++) if (Res.ACTS[i].equals(n)) return h.getString(Res.ACT[i]); return a;
    }
    String styleName(String id) { return h.getString(id.equals("soft") ? R.string.style_soft : id.equals("clean") ? R.string.style_clean : id.equals("glass") ? R.string.style_glass : id.equals("newyear") ? R.string.style_newyear : R.string.style_black); }

    // ---------- раздел ----------
    /** Самое широкое место, где настройка вообще живёт. */
    Cfg.Scope best(int k) { String s = Cfg.SCOPES[k]; return s.indexOf('L') >= 0 ? h.cfg.root : s.indexOf('P') >= 0 ? h.desk.page().scope : s.indexOf('D') >= 0 ? h.cfg.dock : s.indexOf('F') >= 0 ? h.cfg.folder : s.indexOf('A') >= 0 ? h.cfg.list : h.cfg.root; }
    private static int find(String id) { for (int n = 0; n < S.SECTIONS.length; n++) if (S.SECTIONS[n].equals(id)) return n; return 0; }
    void section(String id, Cfg.Scope s, Model.Item item) { final Cfg.Scope[] at = {s}; int n = find(id); String what = id.equals("list") ? "list" : id.equals("folders") ? "folder" : s == h.cfg.list ? "list" : s == h.cfg.folder ? "folder" : id.equals("wall") ? "wall" : ""; p.push(h.getString(Res.SECTION[n]), true, what, l -> body(l, n, at, item), null); }
    private static boolean has(int sec, char c) { for (int k = 0; k < S.COUNT; k++) if (Cfg.SECTION[k] == sec && Cfg.SCOPES[k].indexOf(c) >= 0) return true; return false; }
    private void body(LinearLayout l, int sec, Cfg.Scope[] at, Model.Item item) {
        List<Cfg.Scope> sc = new ArrayList<>(); List<String> nm = new ArrayList<>(); if (item != null && has(sec, 'I')) { sc.add(item.scope); nm.add(h.getString(R.string.only_this)); } if (has(sec, 'L')) { sc.add(h.cfg.root); nm.add(h.getString(R.string.everywhere)); } if (has(sec, 'P')) { sc.add(h.desk.page().scope); nm.add(h.getString(R.string.this_page)); } if (has(sec, 'D')) { sc.add(h.cfg.dock); nm.add(h.getString(R.string.in_dock)); } if (has(sec, 'A')) { sc.add(h.cfg.list); nm.add(h.getString(R.string.in_list)); } if (has(sec, 'F')) { sc.add(h.cfg.folder); nm.add(h.getString(R.string.in_folders)); }
        int on = sc.indexOf(at[0]); if (on < 0) on = 0; final Cfg.Scope s = sc.isEmpty() ? h.cfg.root : sc.get(on); if (sc.size() > 1) l.addView(p.ui.chips(nm.toArray(new String[0]), on, i -> { at[0] = sc.get(i); p.top().y = 0; p.refresh(); })); keys(l, s, k -> Cfg.SECTION[k] == sec);
        boolean any = false; for (int k = 0; k < S.COUNT; k++) any |= Cfg.SECTION[k] == sec && Cfg.SCOPES[k].indexOf(s.level) >= 0 && h.cfg.changed(s, k); if (any) l.addView(p.ui.link(h.getString(R.string.reset_section), () -> { h.before("resetsec"); for (int k = 0; k < S.COUNT; k++) if (Cfg.SECTION[k] == sec && Cfg.SCOPES[k].indexOf(s.level) >= 0) h.cfg.reset(s, k); h.replaced(); p.refresh(); h.snack(h.getString(R.string.reset_done), h.getString(R.string.undo), () -> h.undo(false)); }), Ui.lp(-1, -2, 12, 4, 12, 8));
    }
    interface Take { boolean on(int k); }
    /** Обычные строки по порядку, наборы «буквы» и «подложка» отдельными страницами. */
    void keys(LinearLayout l, Cfg.Scope s, Take t) {
        LinearLayout c = null; Set<Integer> groups = new HashSet<>(); for (int k = 0; k < S.COUNT; k++) { if (!t.on(k) || Cfg.SCOPES[k].indexOf(s.level) < 0 || !Cfg.shown(s, k)) continue; if (c == null) c = p.ui.card(l); int g = Res.GROUP[k]; if (g == 0) { row(c, s, k, false); continue; } if (!groups.add(g)) continue; int ch = 0; for (int q = 0; q < S.COUNT; q++) if (Res.GROUP[q] == g && h.cfg.changed(s, q)) ch++; c.addView(p.ui.line(h.getString(g), ch > 0 ? h.many(R.plurals.changed_n, ch) : null, p.ui.more(), () -> p.push(h.getString(g), true, p.top().what, x -> group(x, s, g), null))); }
        if (c == null) l.addView(p.ui.note(h.getString(R.string.no_keys)));
    }
    private void group(LinearLayout l, Cfg.Scope s, int g) {
        LinearLayout c = p.ui.card(l); int r = -1; for (int k = 0; k < S.COUNT; k++) { if (Res.GROUP[k] != g || Cfg.SCOPES[k].indexOf(s.level) < 0 || !Cfg.shown(s, k)) continue; String e = Cfg.KEY[k]; if (e.endsWith(".r1")) { r = k; final int a = k; slide(c, h.getString(R.string.corners), s.n(k), Cfg.MIN[k], Cfg.MAX[k], Cfg.STEP[k], Cfg.UNIT[k], v -> { h.before("corners" + a); for (int q = 0; q < 4; q++) h.cfg.set(s, a + q, v); h.after(a); }, null, false, null); c.addView(p.ui.line(h.getString(R.string.corners_each), null, p.ui.more(), () -> p.push(h.getString(R.string.corners_each), true, p.top().what, x -> { LinearLayout y = p.ui.card(x); for (int q = 0; q < 4; q++) row(y, s, a + q, false); }, null))); } if (r >= 0 && k < r + 4) continue; row(c, s, k, false); }
        final int f = first(g); l.addView(p.ui.link(h.getString(R.string.reset_section), () -> { h.before("resetgrp" + f); for (int k = 0; k < S.COUNT; k++) if (Res.GROUP[k] == g && Cfg.SCOPES[k].indexOf(s.level) >= 0) h.cfg.reset(s, k); h.replaced(); p.refresh(); }), Ui.lp(-1, -2, 12, 4, 12, 8));
    }
    private static int first(int g) { for (int k = 0; k < S.COUNT; k++) if (Res.GROUP[k] == g) return k; return 0; }
    private static boolean leads(int k) { for (int q = 0; q < S.COUNT; q++) if (Cfg.COND[q].startsWith(Cfg.KEY[k])) return true; return false; }

    // ---------- строка ----------
    private void put(Cfg.Scope s, int k, Object v, boolean done) {
        if (k == S.hidden_lock && p.shut()) { p.later(); p.knock(() -> put(s, k, v, done)); return; }
        boolean up = Cfg.heavy(k) && h.gfx.level <= 1 && !warned.contains(k) && (Cfg.KIND[k] == 'b' ? (Float) v != 0 : Cfg.KIND[k] == 'n' ? (Float) v > s.n(k) && !Cfg.KEY[k].startsWith("gfx.") : Cfg.KIND[k] == 'p' && !((String) v).isEmpty()); if (up) { warned.add(k); h.snack(h.getString(R.string.heavy_warn), h.getString(R.string.undo), () -> h.undo(false)); }
        h.before("set " + Cfg.KEY[k] + System.identityHashCode(s)); h.set(s, k, v); if (done) p.later();
        if (done && Cfg.KEY[k].startsWith("fx.") && h.gfx.saver() && warned.add(S.fx_kind)) h.toast(R.string.saving_now);
    }
    void row(LinearLayout c, Cfg.Scope s, int k, boolean whole) {
        String t = title(k, whole); boolean ch = h.cfg.changed(s, k); String sub = Cfg.heavy(k) && h.gfx.level <= 1 ? h.getString(R.string.heavy) : null; Ui u = p.ui; Ui.Go back = !ch ? null : () -> { Ui.Go g = () -> { h.before("reset " + Cfg.KEY[k]); h.reset(s, k); p.later(); }; if (k == S.hidden_lock) p.knock(g); else g.on(); };
        switch (Cfg.KIND[k]) {
            case 'b': c.addView(mark(u.toggle(t, sub, s.on(k), b -> put(s, k, b ? 1f : 0f, true)), back)); break;
            case 'n': slide(c, t, s.n(k), Cfg.MIN[k], Cfg.MAX[k], Cfg.STEP[k], Cfg.UNIT[k], v -> put(s, k, v, false), back, leads(k), sub); break;
            case 'e': { LinearLayout q = u.line(t, sub, null, null); q.setMinimumHeight(Ui.dp(44)); c.addView(mark(q, back)); int n = S.ENUMS[Cfg.ENUM[k]].length - 1; String[] o = new String[n]; for (int i = 0; i < n; i++) o[i] = h.optionName(k, i); c.addView(u.chips(o, s.e(k), i -> { put(s, k, (float) i, true); if (Cfg.KIND[k] == 'e' && Cfg.KEY[k].startsWith("sound.")) h.sound.play(k); })); break; }
            case 'c': c.addView(mark(u.line(t, sub, new Swatch(h, u, s.c(k)), () -> color(s, k)), back)); break;
            case 'a': c.addView(mark(u.line(t, actName(s.s(k)), u.more(), () -> action(t, s.s(k), v -> put(s, k, v, true))), back)); break;
            case 'f': c.addView(mark(u.line(t, fontName(s.s(k)), u.more(), () -> p.push(t, true, p.top().what, l -> fonts(l, s, k), null)), back)); break;
            case 'p': c.addView(mark(u.line(t, sub != null ? sub : value(s, k), thumb(s.s(k)), () -> file(s, k)), back)); break;
            default: c.addView(mark(u.line(t, special(s, k), u.more(), () -> text(s, k, t)), back));
        }
    }
    /** У изменённой настройки точка слева и кнопка возврата справа. */
    private View mark(LinearLayout l, Ui.Go back) {
        if (back == null) return l; LinearLayout w = (LinearLayout) l.getChildAt(0); TextView t = (TextView) w.getChildAt(0); android.graphics.drawable.GradientDrawable d = Ui.round(p.ui.accent, Ui.dp(3)); d.setSize(Ui.dp(6), Ui.dp(6)); d.setBounds(0, 0, Ui.dp(6), Ui.dp(6)); t.setCompoundDrawablesRelative(d, null, null, null); t.setCompoundDrawablePadding(Ui.dp(8)); View b = p.ui.icon(Ui.Glyph.RESET, R.string.reset_one, back); b.setAlpha(.7f); l.addView(b, 1); return l;
    }
    interface Set1 { void on(float v); }
    void slide(LinearLayout c, String t, float v, float min, float max, float step, String unit, Set1 set, Ui.Go back, boolean leads, String sub) {
        Ui u = p.ui; TextView val = u.text(num(v, unit), 15, u.ink, 500); val.setGravity(Gravity.CENTER); val.setMinWidth(Ui.dp(52)); val.setMinHeight(Ui.dp(40)); Ui.pad(val, 10, 4, 10, 4); val.setBackground(u.tap(Ui.round(Fill.mix(u.card, u.ink, .08f), Ui.dp(14)), Ui.dp(14))); val.setLayoutParams(new LinearLayout.LayoutParams(-2, -2)); final Ui.Slide[] s = new Ui.Slide[1];
        LinearLayout l = u.line(t, sub, val, null); l.setPadding(l.getPaddingLeft(), Ui.dp(8), l.getPaddingRight(), 0); c.addView(mark(l, back)); s[0] = new Ui.Slide(u, v, min, max, step, unit, (x, done) -> { val.setText(num(x, unit)); set.on(x); if (done && (leads || back == null)) p.later(); }); s[0].setContentDescription(t); c.addView(s[0], Ui.lp(-1, Ui.dp(44), 6, 0, 6, 4));
        val.setOnClickListener(x -> Ui.type(h, t, h.getString(R.string.from_to, num(min, unit), num(max, unit)), num(s[0].v, ""), "", false, q -> { try { float f = Float.parseFloat(q.replace(',', '.').replaceAll("[^0-9.-]", "")); f = Math.max(min, Math.min(max, f)); set.on(f); p.later(); } catch (NumberFormatException e) { h.toast(R.string.need_number); } })); Ui.role(val, "android.widget.Button"); val.setContentDescription(t + ", " + num(v, unit));
    }
    /** Образец цвета на клетчатой подложке: прозрачность видна сразу. */
    static final class Swatch extends View {
        private final Fill f; private final Ui u; private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF r = new RectF(); Swatch(Home h, Ui u, Fill f) { super(h); this.f = f; this.u = u; setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(46), Ui.dp(32))); }
        @Override protected void onDraw(Canvas c) { float w = getWidth(), hh = getHeight(), a = hh / 2; r.set(1, 1, w - 1, hh - 1); android.graphics.Path m = new android.graphics.Path(); m.addRoundRect(r, a, a, android.graphics.Path.Direction.CW); c.save(); c.clipPath(m); check(c, q, w, hh, Ui.dp(6)); Look.paint(q, f, 1, 0, 0, w, hh); q.setStyle(Paint.Style.FILL); c.drawRect(0, 0, w, hh, q); q.setShader(null); c.restore(); q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(Look.dp); q.setColor(Fill.mix(u.card, u.ink, .3f)); c.drawRoundRect(r, a, a, q); q.setStyle(Paint.Style.FILL); if (f.empty()) { q.setColor(u.bad); q.setStrokeWidth(2 * Look.dp); c.drawLine(w * .3f, hh * .75f, w * .7f, hh * .25f, q); } }
    }
    static void check(Canvas c, Paint q, float w, float hh, float s) { q.setShader(null); q.setStyle(Paint.Style.FILL); q.setColor(0xFFFFFFFF); c.drawRect(0, 0, w, hh, q); q.setColor(0xFFCBCBD0); for (int y = 0; y * s < hh; y++) for (int x = y % 2; x * s < w; x += 2) c.drawRect(x * s, y * s, x * s + s, y * s + s, q); }
    View thumb(String f) { if (f.isEmpty() || !f.startsWith("images") && !f.startsWith("icons")) return p.ui.more(); ImageView v = new ImageView(h); v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40))); v.setScaleType(ImageView.ScaleType.CENTER_CROP); v.setBackground(Ui.round(Fill.mix(p.ui.card, p.ui.ink, .08f), Ui.dp(10))); v.setClipToOutline(true); Ui.later(() -> { Bitmap b = Pics.load(Home.file(f), Ui.dp(40)); Home.ui.post(() -> v.setImageBitmap(b)); }); return v; }

    // ---------- цвет ----------
    private static final String[] LINKS = {"accent", "text", "surface", "wall1", "wall2", "wall3"};
    private static final int[] PALETTE = {0xFFFFFFFF, 0xFFE5E5EA, 0xFF9A9AA2, 0xFF55555C, 0xFF232326, 0xFF000000, 0xFFE53935, 0xFFFF7043, 0xFFFFB300, 0xFFFDD835, 0xFF7CB342, 0xFF2E9E6B, 0xFF26A69A, 0xFF29B6F6, 0xFF0381FE, 0xFF3F51B5, 0xFF7E57C2, 0xFFAB47BC, 0xFFEC407A, 0xFFF8BBD0, 0xFFD7CCC8, 0xFF8D6E63, 0xFFC9B27C, 0xFFE9D8A6};
    void color(Cfg.Scope s, int k) { final int[] side = {0}; p.push(title(k, true), true, p.top().what, l -> color(l, s, k, side), null); }
    private void color(LinearLayout l, Cfg.Scope s, int k, int[] side) {
        Ui u = p.ui; String raw = s.s(k); int at = raw.indexOf('@'); float ang = 90; if (at >= 0) { try { ang = Float.parseFloat(raw.substring(at + 1)); } catch (NumberFormatException e) { } raw = raw.substring(0, at); } String[] two = raw.split(">"); final boolean grad = two.length > 1; if (!grad) side[0] = 0; final int me = side[0]; final String[] part = {two[0].trim(), grad ? two[1].trim() : ""}; final float angle = ang; String cur = part[me]; int sl = cur.indexOf('/'); final String name = sl < 0 ? cur : cur.substring(0, sl); float al = sl < 0 ? 100 : parse(cur.substring(sl + 1)); if (name.length() == 9) { al = al * Integer.parseInt(name.substring(1, 3), 16) / 255; } if (name.equals("none")) al = 0; Fill f = s.c(k); final int c = (me == 0 ? f.a : f.b) | 0xFF000000; final float alpha = al;
        class Make { void set(String nm, float a, boolean done) { String v = nm + (a < 99.5f && !nm.equals("none") ? "/" + Math.round(a) : ""); part[me] = v; put(s, k, grad ? part[0] + ">" + part[1] + "@" + Math.round(angle) : v, done); } } final Make m = new Make();
        LinearLayout c0 = u.card(l); Swatch big = new Swatch(h, u, f); c0.addView(big, Ui.lp(-1, Ui.dp(44), 16, 12, 16, 8)); c0.addView(u.chips(new String[]{h.getString(R.string.one_color), h.getString(R.string.two_colors)}, grad ? 1 : 0, i -> { if (i == 1 && !grad) { String b = part[0].equals("none") ? "accent" : part[0]; put(s, k, b + ">" + (b.startsWith("accent") ? "surface" : "accent") + "@60", true); side[0] = 1; } else if (i == 0 && grad) put(s, k, part[0], true); }));
        if (grad) { c0.addView(u.chips(new String[]{h.getString(R.string.first_color), h.getString(R.string.second_color)}, me, i -> { side[0] = i; p.refresh(); })); slide(c0, h.getString(R.string.angle), angle, 0, 360, 5, "°", v -> put(s, k, part[0] + ">" + part[1] + "@" + Math.round(v), false), null, false, null); }
        LinearLayout c1 = u.card(l); final Square sq = new Square(h, c, (col, done) -> { m.set(Fill.hex(col), alpha < 1 ? 100 : alpha, done); big.invalidate(); }); c1.addView(sq, Ui.lp(-1, Ui.dp(212), 14, 12, 14, 4)); slide(c1, h.getString(R.string.see_through), alpha, 0, 100, 1, "%", v -> m.set(name.equals("none") ? Fill.hex(c) : name.length() == 9 ? "#" + name.substring(3) : name, v, false), null, true, null);
        EditText e = u.field(name.startsWith("#") ? name : Fill.hex(c), "#0381FE", false, null); e.setOnEditorActionListener((v, a, x) -> { String q = e.getText().toString().trim(); if (!q.startsWith("#")) q = "#" + q; if (Fill.valid(q)) { e.clearFocus(); m.set(q, alpha < 1 ? 100 : alpha, true); } else h.toast(R.string.bad_color); return true; }); e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI); LinearLayout hx = u.line(h.getString(R.string.color_code), null, null, null); hx.addView(e, new LinearLayout.LayoutParams(Ui.dp(150), -2)); c1.addView(hx);
        l.addView(u.head(h.getString(R.string.follow_color))); String[] nm = h.getResources().getStringArray(R.array.links); LinearLayout c2 = u.card(l); for (int i = 0; i < LINKS.length; i++) { if (k == S.color_accent && i == 0 || k == S.color_text && i == 1 || k == S.color_surface && i == 2) continue; final String id = LINKS[i]; Fill w = Look.plain(Fill.parse(id, new Fill.Names() { @Override public int color(String n, int d) { return n.equals("accent") ? s.col(S.color_accent) : n.equals("text") ? s.col(S.color_text) : n.equals("surface") ? s.col(S.color_surface) : h.cfg.color(n, d); } }, 0).a); LinearLayout q = u.line(nm[i], null, new Swatch(h, u, w), () -> m.set(id, alpha < 1 ? 100 : alpha, true)); if (name.equals(id)) q.addView(new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent), 1); c2.addView(q); } c2.addView(u.line(h.getString(R.string.no_color), null, new Swatch(h, u, Fill.NONE), () -> m.set("none", 100, true)));
        l.addView(u.head(h.getString(R.string.ready_colors))); LinearLayout c3 = u.card(l); Ui.pad(c3, 10, 10, 10, 10); for (int i = 0; i < PALETTE.length; i += 6) { LinearLayout r = u.row(); for (int j = 0; j < 6; j++) { final int col = PALETTE[i + j]; View v = new View(h); v.setBackground(u.tap(Ui.ring(col, Ui.dp(22), Fill.mix(u.card, u.ink, .25f), 1), Ui.dp(22))); v.setContentDescription(Fill.hex(col)); v.setOnClickListener(x -> m.set(Fill.hex(col), alpha < 1 ? 100 : alpha, true)); Ui.role(v, "android.widget.Button"); LinearLayout.LayoutParams q = new LinearLayout.LayoutParams(0, Ui.dp(44), 1); q.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4)); r.addView(Ui.press(v), q); } c3.addView(r); }
        l.addView(u.link(h.getString(R.string.color_photo), () -> h.files.pick("images", pic -> Ui.later(() -> { Bitmap b = Pics.load(Home.file(pic), 200); if (b == null) return; int[] q = Pics.colors(b); Home.ui.post(() -> fromPhoto(q, m::set, alpha)); }))), Ui.lp(-1, -2, 12, 4, 12, 8));
    }
    private interface Paint1 { void set(String s, float a, boolean done); }
    private void fromPhoto(int[] q, Paint1 m, float a) { Ui u = new Ui(h); LinearLayout r = u.row(); final View[] w = new View[1]; for (int c : q) { View v = new View(h); v.setBackground(Ui.ring(c, Ui.dp(30), u.line, 1)); v.setContentDescription(Fill.hex(c)); v.setOnClickListener(x -> { m.set(Fill.hex(c), a < 1 ? 100 : a, true); ((Ui.Go) w[0].getTag()).on(); }); LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, Ui.dp(60), 1); p1.setMargins(Ui.dp(6), 0, Ui.dp(6), 0); r.addView(Ui.press(v), p1); } w[0] = Ui.ask(h, h.getString(R.string.color_photo), null, r, h.getString(R.string.done), false, () -> { }, null); }
    private static float parse(String s) { try { return Float.parseFloat(s); } catch (NumberFormatException e) { return 100; } }
    interface Col { void on(int c, boolean done); }
    /** Квадрат «насыщенность и яркость» и полоса оттенка под ним. */
    static final class Square extends View {
        private float hue, sat, val; private final Col out; private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG); private int zone; private final Home h;
        Square(Home h, int c, Col o) { super(h); this.h = h; float[] v = Fill.hsv(c); hue = v[0]; sat = v[1]; val = v[2]; out = o; setContentDescription(h.getString(R.string.color_field)); setLayerType(LAYER_TYPE_HARDWARE, null); }
        private float top() { return getHeight() - Ui.dp(46); }
        @Override public boolean onTouchEvent(MotionEvent e) { int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN) { zone = e.getY() < top() + Ui.dp(6) ? 0 : 1; getParent().requestDisallowInterceptTouchEvent(true); } float x = Fill.clamp(e.getX() / getWidth(), 0, 1); if (zone == 0) { sat = x; val = 1 - Fill.clamp(e.getY() / top(), 0, 1); } else hue = x * 359.9f; invalidate(); if (a != MotionEvent.ACTION_CANCEL) out.on(Fill.hsv(hue, sat, val), a == MotionEvent.ACTION_UP); return true; }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), b = top(), r = Ui.dp(16); q.setStyle(Paint.Style.FILL); q.setColor(0xFF000000); q.setShader(new LinearGradient(0, 0, w, 0, 0xFFFFFFFF, Fill.hsv(hue, 1, 1), Shader.TileMode.CLAMP)); c.drawRoundRect(0, 0, w, b, r, r, q); q.setShader(new LinearGradient(0, 0, 0, b, 0, 0xFF000000, Shader.TileMode.CLAMP)); c.drawRoundRect(0, 0, w, b, r, r, q); int[] hs = new int[7]; for (int i = 0; i < 7; i++) hs[i] = Fill.hsv(i * 60 % 360, 1, 1); float y = getHeight() - Ui.dp(24); q.setShader(new LinearGradient(0, 0, w, 0, hs, null, Shader.TileMode.CLAMP)); c.drawRoundRect(0, y - Ui.dp(9), w, y + Ui.dp(9), Ui.dp(9), Ui.dp(9), q); q.setShader(null);
            knob(c, Fill.clamp(sat * w, Ui.dp(12), w - Ui.dp(12)), Fill.clamp((1 - val) * b, Ui.dp(12), b - Ui.dp(12)), Fill.hsv(hue, sat, val)); knob(c, Fill.clamp(hue / 360 * w, Ui.dp(12), w - Ui.dp(12)), y, Fill.hsv(hue, 1, 1));
        }
        private void knob(Canvas c, float x, float y, int col) { t.setStyle(Paint.Style.FILL); t.setColor(0x55000000); c.drawCircle(x, y + 1.5f * Look.dp, Ui.dp(13), t); t.setColor(0xFFFFFFFF); c.drawCircle(x, y, Ui.dp(12), t); t.setColor(col); c.drawCircle(x, y, Ui.dp(9), t); }
    }

    // ---------- шрифты и файлы ----------
    private void fonts(LinearLayout l, Cfg.Scope s, int k) {
        Ui u = p.ui; LinearLayout c = u.card(l); String now = s.s(k); String[] nm = h.getResources().getStringArray(R.array.fonts); for (int i = 0; i < FONTS.length; i++) font(c, s, k, FONTS[i], nm[i], now); java.io.File[] f = new java.io.File(Home.media(), "fonts").listFiles(); if (f != null) for (java.io.File x : f) font(c, s, k, "fonts/" + x.getName(), h.getString(R.string.font_own) + " " + x.getName().substring(0, Math.min(6, x.getName().length())), now); l.addView(u.button(h.getString(R.string.font_add), false, () -> h.files.pick("fonts", v -> { Look.forget(); put(s, k, v, true); })), Ui.lp(-1, -2, 12, 4, 12, 4)); l.addView(u.note(h.getString(R.string.font_why)));
    }
    private void font(LinearLayout c, Cfg.Scope s, int k, String id, String nm, String now) { LinearLayout q = p.ui.line(nm, h.getString(R.string.font_try), now.equals(id) ? new Ui.Glyph(h, Ui.Glyph.CHECK, p.ui.accent) : null, () -> put(s, k, id, true)); TextView t = (TextView) ((LinearLayout) q.getChildAt(0)).getChildAt(1); t.setTypeface(Look.font(id, 400, false)); t.setTextSize(20 * p.ui.k); t.setTextColor(p.ui.ink); c.addView(q); }
    private void file(Cfg.Scope s, int k) {
        String what = Cfg.KEY[k].startsWith("sound.") ? "sounds" : k == S.wall_video ? "video" : "images"; Ui.Go pick = () -> h.files.pick(what, v -> { put(s, k, v, true); p.refresh(); }); if (s.s(k).isEmpty()) { pick.on(); return; }
        p.push(title(k, true), true, p.top().what, l -> { Ui u = p.ui; LinearLayout c = u.card(l); c.addView(u.line(h.getString(R.string.pick_other), null, new Ui.Glyph(h, Ui.Glyph.IMAGE, u.ink), pick)); if (what.equals("images")) c.addView(u.line(h.getString(R.string.touch_up), h.getString(R.string.touch_up_why), new Ui.Glyph(h, Ui.Glyph.EDIT, u.ink), () -> new Eraser(h, s.s(k), v -> { put(s, k, v, true); p.refresh(); }).show())); c.addView(u.line(h.getString(R.string.take_away), null, new Ui.Glyph(h, Ui.Glyph.TRASH, u.ink), () -> { put(s, k, "", true); p.back(); })); }, null);
    }

    // ---------- действие ----------
    void action(String title, String now, Ui.Str done) {
        p.push(title, false, l -> { Ui u = p.ui; Ui.Str pick = v -> { done.on(v); p.back(); }; LinearLayout a = u.card(l); a.addView(u.line(h.getString(R.string.open_app), now.startsWith("app:") ? actName(now) : null, u.more(), () -> app(h.getString(R.string.open_app), v -> { p.back(); pick.on("app:" + v); }))); LinearLayout c = u.card(l); for (int i = 0; i < Res.ACTS.length; i++) { final String id = Res.ACTS[i]; c.addView(u.line(h.getString(Res.ACT[i]), null, now.equals(id) ? new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent) : null, () -> pick.on(id))); }
            LinearLayout b = u.card(l); for (int i = 1; i <= h.model.pages.size(); i++) { final int n = i; b.addView(u.line(h.getString(R.string.a_page, String.valueOf(i)), null, now.equals("page:" + i) ? new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent) : null, () -> pick.on("page:" + n))); } for (String id : Themes.STYLES) b.addView(u.line(h.getString(R.string.a_style, styleName(id)), null, now.equals("style:" + id) ? new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent) : null, () -> pick.on("style:" + id))); for (Object o : h.model.modes) { final String n = Json.str(Json.map(o).get("name"), ""); if (!n.isEmpty()) b.addView(u.line(h.getString(R.string.a_mode, n), null, now.equals("mode:" + n) ? new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent) : null, () -> pick.on("mode:" + n))); } });
    }
    /** Выбор одного приложения. */
    void app(String title, Ui.Str done) { p.push(title, false, l -> list(l, null, done)); }
    /** Галочки: несколько приложений сразу. */
    void apps(String title, Set<String> on, Ui.Go done) { p.push(title, false, l -> list(l, on, null), done); }
    private void list(LinearLayout l, Set<String> on, Ui.Str done) {
        Ui u = p.ui; LinearLayout[] c = new LinearLayout[1]; List<Apps.App> all = h.apps.sorted(S.sort_name, p.shut() ? h.model.hidden : new HashSet<>(), h.model); List<LinearLayout> rows = new ArrayList<>(); EditText e = u.field("", h.getString(R.string.find_apps), false, s -> { String q = Apps.norm(s); for (int i = 0; i < rows.size(); i++) rows.get(i).setVisibility(q.isEmpty() || Apps.norm(Apps.name(all.get(i), h.model)).contains(q) ? View.VISIBLE : View.GONE); }); l.addView(e, Ui.lp(-1, -2, 12, 6, 12, 10)); c[0] = u.card(l);
        for (Apps.App a : all) { LinearLayout q; if (on == null) q = u.line(Apps.name(a, h.model), null, null, () -> done.on(a.key)); else q = u.toggle(Apps.name(a, h.model), null, on.contains(a.key), b -> { if (b) on.add(a.key); else on.remove(a.key); }); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36)); lp.setMarginEnd(Ui.dp(14)); q.addView(u.app(a.key, 36), 0, lp); rows.add(q); c[0].addView(q); }
    }

    // ---------- текстовые настройки с особым выбором ----------
    private String special(Cfg.Scope s, int k) { String v = s.s(k); if (k == S.icon_pack) { String n = v.isEmpty() ? null : Icons.packs(h).get(v); return n == null ? h.getString(R.string.nothing) : n; } if (k == S.menu_items) { StringBuilder b = new StringBuilder(); for (String x : v.split(",")) { int id = Menu.name(x.trim()); if (id != 0) b.append(b.length() > 0 ? ", " : "").append(h.getString(id)); } return b.toString(); } if (k == S.note_skip) { int n = v.trim().isEmpty() ? 0 : v.split(",").length; return n == 0 ? h.getString(R.string.nothing) : h.many(R.plurals.apps_n, n); } if (k == S.wall_frames) { int n = v.trim().isEmpty() ? 0 : v.split(",").length; return n == 0 ? h.getString(R.string.nothing) : h.many(R.plurals.pics_n, n); } if (k == S.hol_theme) return styleName(v); if (k == S.fig_path) return h.getString(v.isEmpty() ? R.string.nothing : R.string.chosen); return value(s, k); }
    private void text(Cfg.Scope s, int k, String t) {
        Ui.Str set = v -> put(s, k, v, true); String now = s.s(k);
        if (k == S.icon_pack) { p.push(t, true, l -> { Ui u = p.ui; Map<String, String> m = Icons.packs(h); LinearLayout c = u.card(l); c.addView(u.line(h.getString(R.string.pack_none), null, s.s(k).isEmpty() ? new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent) : null, () -> { h.icons.clear(); set.on(""); })); for (Map.Entry<String, String> e : m.entrySet()) c.addView(u.line(e.getValue(), null, e.getKey().equals(s.s(k)) ? new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent) : null, () -> { h.icons.clear(); set.on(e.getKey()); })); if (m.isEmpty()) l.addView(u.note(h.getString(R.string.pack_empty))); }); return; }
        if (k == S.icon_packname) { packIcon(s, k, t); return; } if (k == S.menu_items) { p.push(t, false, l -> order(l, s, k, Menu.ALL)); return; }
        if (k == S.note_skip) { Set<String> on = new HashSet<>(); for (Apps.App a : h.apps.all.values()) for (String x : now.split(",")) if (x.trim().equals(a.cn.getPackageName())) on.add(a.key); apps(t, on, () -> { Set<String> pk = new java.util.TreeSet<>(); for (String x : on) { Apps.App a = h.apps.all.get(x); if (a != null) pk.add(a.cn.getPackageName()); } set.on(android.text.TextUtils.join(",", pk)); }); return; }
        if (k == S.wall_frames) { p.push(t, true, "wall", l -> { Ui u = p.ui; LinearLayout c = u.card(l); String v = s.s(k); final List<String> f = new ArrayList<>(); for (String x : v.split(",")) if (!x.trim().isEmpty()) f.add(x.trim()); for (int i = 0; i < f.size(); i++) { final int n = i; LinearLayout q = u.line(h.getString(R.string.frame_n, i + 1), null, u.icon(Ui.Glyph.TRASH, R.string.take_away, () -> { f.remove(n); set.on(android.text.TextUtils.join(",", f)); }), null); View th = thumb(f.get(i)); ((LinearLayout.LayoutParams) th.getLayoutParams()).setMarginEnd(Ui.dp(14)); q.addView(th, 0); c.addView(q); } if (f.isEmpty()) c.addView(u.note(h.getString(R.string.frames_why))); l.addView(u.button(h.getString(R.string.frame_add), true, () -> h.files.pick("images", x -> { f.add(x); set.on(android.text.TextUtils.join(",", f)); p.refresh(); })), Ui.lp(-1, -2, 12, 4, 12, 4)); }, null); return; }
        if (k == S.hol_theme) { p.push(t, true, l -> { LinearLayout c = p.ui.card(l); for (String id : new String[]{"newyear", "black", "soft", "clean", "glass"}) c.addView(p.ui.line(styleName(id), null, s.s(k).equals(id) ? new Ui.Glyph(h, Ui.Glyph.CHECK, p.ui.accent) : null, () -> set.on(id))); }); return; }
        if (k == S.fig_path) { p.push(t, false, l -> { Line d = new Line(h, p.ui, s.s(k)); l.addView(p.ui.note(h.getString(R.string.draw_line))); l.addView(d, Ui.lp(-1, Math.round(h.desk.H * .52f), 12, 0, 12, 12)); l.addView(p.ui.button(h.getString(R.string.done), true, () -> { set.on(d.path()); p.back(); }), Ui.lp(-1, -2, 12, 0, 12, 8)); }); return; }
        String why = k == S.clock_pattern ? h.getString(R.string.why_time) : k == S.date_pattern ? h.getString(R.string.why_date) : k == S.el_text ? h.getString(R.string.why_text) : k == S.hol_from || k == S.hol_to ? h.getString(R.string.why_day) : null;
        Ui.type(h, t, why, now, Cfg.DEF[k], k == S.el_text, v -> { if ((k == S.clock_pattern || k == S.date_pattern) && !v.isEmpty()) try { new java.text.SimpleDateFormat(v); } catch (IllegalArgumentException e) { h.toast(R.string.bad_pattern); return; } if ((k == S.hol_from || k == S.hol_to) && !v.matches("(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])")) { h.toast(R.string.bad_day); return; } set.on(v); });
    }
    /** Список с галочками, порядок меняется стрелками. */
    private void order(LinearLayout l, Cfg.Scope s, int k, String[] all) {
        List<String> on = new ArrayList<>(); for (String x : s.s(k).split(",")) if (Menu.name(x.trim()) != 0) on.add(x.trim()); Ui u = p.ui; LinearLayout c = u.card(l); Ui.Go set = () -> put(s, k, android.text.TextUtils.join(",", on), true);
        for (int i = 0; i < on.size(); i++) { final int n = i; final String id = on.get(i); LinearLayout q = u.line(h.getString(Menu.name(id)), null, null, null); if (i > 0) q.addView(u.icon(Ui.Glyph.UP, R.string.higher, () -> { on.remove(n); on.add(n - 1, id); set.on(); })); if (i < on.size() - 1) q.addView(u.icon(Ui.Glyph.DOWN, R.string.lower, () -> { on.remove(n); on.add(n + 1, id); set.on(); })); if (!id.equals("edit")) q.addView(u.icon(Ui.Glyph.CLOSE, R.string.take_away, () -> { on.remove(n); set.on(); })); c.addView(q); }
        LinearLayout d = null; for (String x : all) if (!on.contains(x)) { if (d == null) d = u.card(l); d.addView(u.line(h.getString(Menu.name(x)), null, new Ui.Glyph(h, Ui.Glyph.PLUS, u.ink), () -> { on.add(x); set.on(); })); }
    }
    private void packIcon(Cfg.Scope s, int k, String t) {
        String pk = s.s(S.icon_pack); if (pk.isEmpty()) { h.toast(R.string.pack_first); return; } p.push(t, false, l -> { Ui u = p.ui; LinearLayout g = u.col(); final List<String> names = new ArrayList<>(); EditText e = u.field("", h.getString(R.string.find), false, q -> { if (!names.isEmpty()) cells(g, pk, names, q, s, k); }); l.addView(e, Ui.lp(-1, -2, 12, 6, 12, 10)); l.addView(g); Ui.later(() -> { List<String> n = h.icons.names(pk); Home.ui.post(() -> { names.addAll(n); cells(g, pk, names, "", s, k); }); }); });
    }
    private void cells(LinearLayout g, String pk, List<String> names, String q, Cfg.Scope s, int k) {
        g.removeAllViews(); int n = 0; LinearLayout r = null; for (String x : names) { if (!q.isEmpty() && !x.contains(q.toLowerCase(java.util.Locale.ROOT).trim().replace(' ', '_'))) continue; if (n >= 200) break; if (n++ % 5 == 0) { r = p.ui.row(); g.addView(r, Ui.lp(-1, Ui.dp(68), 10, 0, 10, 0)); } ImageView v = new ImageView(h); Ui.pad(v, 8, 8, 8, 8); v.setContentDescription(x.replace('_', ' ')); v.setBackground(p.ui.tap(null, Ui.dp(16))); v.setOnClickListener(z -> { put(s, k, x, true); p.back(); }); r.addView(v, new LinearLayout.LayoutParams(0, -1, 1)); Ui.later(() -> { android.graphics.drawable.Drawable d = h.icons.show(pk, x); Home.ui.post(() -> v.setImageDrawable(d)); }); } if (r != null) while (r.getChildCount() < 5) r.addView(new View(h), new LinearLayout.LayoutParams(0, -1, 1)); if (n == 0) g.addView(p.ui.note(h.getString(R.string.find_none, q)));
    }
    /** Поле, где линию для значков рисуют пальцем. */
    static final class Line extends View {
        private final List<float[]> pt = new ArrayList<>(); private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); private final Ui u; Line(Home h, Ui u, String s) { super(h); this.u = u; float[][] l = Board.path(s); if (l != null) for (float[] f : l) pt.add(f); setBackground(Ui.round(u.card, u.r)); setContentDescription(h.getString(R.string.draw_line)); }
        @Override public boolean onTouchEvent(MotionEvent e) { int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN) { pt.clear(); getParent().requestDisallowInterceptTouchEvent(true); } float x = Fill.clamp(e.getX() / getWidth(), 0, 1), y = Fill.clamp(e.getY() / getHeight(), 0, 1); float[] l = pt.isEmpty() ? null : pt.get(pt.size() - 1); if (l == null || Math.hypot(l[0] - x, l[1] - y) > .02 && pt.size() < 200) pt.add(new float[]{x, y}); invalidate(); return true; }
        @Override protected void onDraw(Canvas c) { q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(5 * Look.dp); q.setStrokeCap(Paint.Cap.ROUND); q.setColor(u.accent); for (int i = 1; i < pt.size(); i++) c.drawLine(pt.get(i - 1)[0] * getWidth(), pt.get(i - 1)[1] * getHeight(), pt.get(i)[0] * getWidth(), pt.get(i)[1] * getHeight(), q); if (pt.size() > 1) { q.setStyle(Paint.Style.FILL); float[][] l = pt.toArray(new float[0][]); for (int i = 0; i < 8; i++) { float[] f = Board.along(l, i / 7f); q.setColor(u.ink); c.drawCircle(f[0] * getWidth(), f[1] * getHeight(), 9 * Look.dp, q); } } }
        String path() { StringBuilder b = new StringBuilder(); if (pt.size() > 1) for (float[] f : pt) b.append(b.length() > 0 ? ";" : "").append(Math.round(f[0] * 1000) / 1000f).append(',').append(Math.round(f[1] * 1000) / 1000f); return b.toString(); }
    }
}
