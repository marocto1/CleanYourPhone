package dev.marocto.cleanhome;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** «Сделать тему с ИИ»: вопросы простыми словами, потом готовый текст для любого ИИ. Сам лаунчер в интернет не ходит. */
final class Ask {
    static final class Opt { String id, set, pic; int say; } static final class Q { int at, say; String id, mode, topic, keys, when; boolean many; final List<Opt> opts = new ArrayList<>(); }
    private static final List<Q> ALL = new ArrayList<>(); private final Home h; private final Panel p; private Map<String, Object> st;
    Ask(Home h) { this.h = h; p = h.panel; read(); try { st = Json.object(h.prefs.getString("ask", "{}")); } catch (Json.Bad e) { st = new LinkedHashMap<>(); } if (!(st.get("answers") instanceof Map)) st.put("answers", new LinkedHashMap<String, Object>()); }
    private void read() {
        if (!ALL.isEmpty()) return; try { String s = new String(Files.bytes(h.getAssets().open("questions.txt"), 1 << 20), "UTF-8"); int n = 0; for (String l : s.split("\r?\n")) { if (l.isEmpty()) continue; String[] c = l.split("\t", -1); Q q = new Q(); q.at = n; q.say = Res.ASK[n]; q.id = c[0]; q.mode = c[1]; q.topic = c[2]; q.keys = c[3]; q.many = c[4].equals("m"); q.when = c[5]; for (int i = 6; i < c.length; i++) { String[] o = c[i].split("~", -1); if (o.length < 3) continue; Opt x = new Opt(); x.id = o[0]; x.set = o[1]; x.pic = o[2]; x.say = Res.ASKOPT[n][i - 6]; q.opts.add(x); } ALL.add(q); n++; } } catch (IOException e) { }
    }
    private Ui u() { return p.ui; } private String t(int id) { return h.getString(id); } private Map<String, Object> all() { return Json.map(st.get("answers")); } private Map<String, Object> answer(Q q) { return Json.map(all().get(q.id)); }
    /** Ответ сохраняется сразу: закрыл лаунчер, вернулся и продолжил. */
    private void save() { h.prefs.edit().putString("ask", Json.write(st)).apply(); }
    private String mode() { return Json.str(st.get("mode"), "normal"); } private void put(String k, Object v) { st.put(k, v); save(); }
    private static boolean has(Map<String, Object> a, String id) { return Json.list(a.get("pick")).contains(id); }

    // ---------- какие вопросы показывать ----------
    private boolean fits(Q q) {
        String m = mode(); if (q.mode.equals("normal") && m.equals("fast") || q.mode.equals("deep") && !m.equals("deep")) return false; if (m.equals("deep") && q.mode.equals("deep") && st.get("topics") instanceof List && !Json.list(st.get("topics")).contains(q.topic)) return false;
        for (String w : q.when.split(",")) { w = w.trim(); if (w.isEmpty()) continue; boolean not = w.contains("!="); String[] a = w.split("!?="); Map<String, Object> x = Json.map(all().get(a[0])); boolean hit = false; for (String o : a[1].split("/")) hit |= has(x, o); if (not == hit) return false; } return true;
    }
    private List<Q> line() { List<Q> l = new ArrayList<>(); for (Q q : ALL) if (fits(q)) l.add(q); return l; }
    private boolean done(Q q) { return !answer(q).isEmpty(); }

    // ---------- начало ----------
    void start() { h.tips.did("ai"); if (h.locked()) { h.lockHint(); return; } if (p.open() && p.top().what.equals("ask")) return; p.push(t(R.string.ai_title), false, "ask", this::first, this::save); }
    private void first(LinearLayout l) {
        l.addView(u().note(t(R.string.ai_why))); EditText e = u().field(Json.str(st.get("wish"), ""), t(R.string.ai_wish), true, s -> put("wish", s)); e.setMinLines(2); l.addView(e, Ui.lp(-1, -2, 12, 4, 12, 12)); int n = all().size();
        if (n > 0) { LinearLayout c = u().card(l); c.addView(u().line(t(R.string.ai_go_on), h.many(R.plurals.answers_n, n), u().more(), () -> { Q q = next(-1); if (q == null) sum(); else ask(q); })); c.addView(u().line(t(R.string.ai_sum), null, u().more(), this::sum)); c.addView(u().line(t(R.string.ai_again), null, new Ui.Glyph(h, Ui.Glyph.RESET, u().ink), () -> { st.put("answers", new LinkedHashMap<String, Object>()); st.remove("topics"); save(); p.refresh(); })); }
        l.addView(u().head(t(R.string.ai_how))); mode(l, "fast", R.string.ai_fast, R.string.ai_fast_why); mode(l, "normal", R.string.ai_normal, R.string.ai_normal_why); mode(l, "deep", R.string.ai_deep, R.string.ai_deep_why); Map<String, Object> sets = sets(); if (!sets.isEmpty()) { l.addView(u().head(t(R.string.ai_sets))); LinearLayout c = u().card(l); for (String k : new ArrayList<>(sets.keySet())) c.addView(u().line(k, null, u().icon(Ui.Glyph.TRASH, R.string.delete, () -> { Map<String, Object> m = sets(); m.remove(k); h.prefs.edit().putString("asksets", Json.write(m)).apply(); p.refresh(); }), () -> { Map<String, Object> m = Json.map(sets().get(k)); st = Themes.copy(m); if (!(st.get("answers") instanceof Map)) st.put("answers", new LinkedHashMap<String, Object>()); save(); sum(); })); }
        l.addView(u().link(t(R.string.ai_no_ask), this::sum), Ui.lp(-1, -2, 12, 4, 12, 8));
    }
    private Map<String, Object> sets() { try { return Json.object(h.prefs.getString("asksets", "{}")); } catch (Json.Bad e) { return new LinkedHashMap<>(); } }
    private void mode(LinearLayout l, String id, int name, int why) {
        int n = 0; String was = mode(); st.put("mode", id); Object tp = st.remove("topics"); for (Q q : ALL) if (fits(q)) n++; if (tp != null) st.put("topics", tp); st.put("mode", was); LinearLayout c = u().col(); c.setBackground(u().tap(Ui.round(u().card, u().r), u().r)); Ui.pad(c, 18, 16, 18, 16); LinearLayout r = u().row(); r.addView(u().text(t(name), 18, u().ink, 600), new LinearLayout.LayoutParams(0, -2, 1)); r.addView(u().text(id.equals("deep") ? "40+" : String.valueOf(n), 18, u().accent, 600)); c.addView(r); TextView w = u().text(t(why), 14.5f, u().soft, 400); w.setPadding(0, Ui.dp(4), 0, 0); c.addView(w); Ui.role(c, "android.widget.Button"); c.setOnClickListener(v -> { put("mode", id); if (id.equals("deep")) topics(); else { Q q = next(-1); if (q == null) sum(); else ask(q); } }); l.addView(Ui.press(c), Ui.lp(-1, -2, 12, 0, 12, 10));
    }
    /** В подробном режиме сначала темы: неважное пропускаем целиком. */
    private void topics() {
        Set<Object> on = new LinkedHashSet<>(st.get("topics") instanceof List ? Json.list(st.get("topics")) : java.util.Arrays.<Object>asList(Res.TOPICS)); p.push(t(R.string.ai_topics), false, "ask", l -> { l.addView(u().note(t(R.string.ai_topics_why))); LinearLayout c = u().card(l); for (int i = 0; i < Res.TOPICS.length; i++) { final String id = Res.TOPICS[i]; if (id.equals("main")) continue; c.addView(u().toggle(t(Res.TOPIC[i]), null, on.contains(id), b -> { if (b) on.add(id); else on.remove(id); })); } l.addView(u().button(t(R.string.next), true, () -> { on.add("main"); put("topics", new ArrayList<>(on)); Q q = next(-1); if (q == null) sum(); else ask(q); }), Ui.lp(-1, -2, 12, 4, 12, 8)); }, null);
    }
    /** Следующий вопрос без ответа, а после последнего итог. */
    private Q next(int at) { for (Q q : line()) if (q.at > at && !done(q)) return q; return null; }
    private void go(Q q) { Q n = next(q.at); if (n == null) sum(); else ask(n); }

    // ---------- один вопрос ----------
    private void ask(Q q) { one(q, () -> go(q)); }
    private void one(Q q, Ui.Go on) {
        List<Q> l0 = line(); int left = 0; for (Q x : l0) if (!done(x) && x != q) left++; final int n = left; p.push(n == 0 ? t(R.string.ai_last) : h.many(R.plurals.left_n, n), false, "ask", l -> {
            View bar = new View(h) { @Override protected void onDraw(Canvas c) { Paint a = new Paint(Paint.ANTI_ALIAS_FLAG); float r = getHeight() / 2f; a.setColor(u().line); c.drawRoundRect(0, 0, getWidth(), getHeight(), r, r, a); a.setColor(u().accent); c.drawRoundRect(0, 0, Math.max(getHeight(), getWidth() * (l0.size() - n) / (float) Math.max(1, l0.size())), getHeight(), r, r, a); } }; l.addView(bar, Ui.lp(-1, Ui.dp(5), 22, 6, 22, 0)); TextView t = u().text(t(q.say), 22, u().ink, 600); Ui.pad(t, 22, 18, 22, 16); l.addView(t); Map<String, Object> a = answer(q); List<Object> pick = new ArrayList<>(Json.list(a.get("pick"))); String own = Json.str(a.get("own"), "");
            if (!q.opts.isEmpty()) { LinearLayout c = u().card(l); for (Opt o : q.opts) { View right = pick.contains(o.id) ? new Ui.Glyph(h, Ui.Glyph.CHECK, u().accent) : null; LinearLayout r = u().line(t(o.say), null, right, () -> { if (q.many) { if (!pick.remove(o.id)) pick.add(o.id); set(q, pick, own); p.refresh(); } else { pick.clear(); pick.add(o.id); set(q, pick, ""); on.on(); } }); if (!o.pic.isEmpty()) { LinearLayout.LayoutParams x = new LinearLayout.LayoutParams(Ui.dp(52), Ui.dp(52)); x.setMarginEnd(Ui.dp(14)); r.addView(new Pic(o.pic), 0, x); } r.setSelected(pick.contains(o.id)); c.addView(r); } }
            if (q.id.equals("pics")) { LinearLayout c = u().card(l); for (Object f : Json.list(st.get("pics"))) { LinearLayout r = u().line(String.valueOf(f).replace("images/", ""), null, u().icon(Ui.Glyph.TRASH, R.string.delete, () -> { List<Object> z = new ArrayList<>(Json.list(st.get("pics"))); z.remove(f); put("pics", z); p.refresh(); }), null); r.addView(p.rows.thumb(String.valueOf(f)), 0); c.addView(r); } c.addView(p.lead(Ui.Glyph.PLUS, t(R.string.ai_add_pic), null, () -> h.files.pick("images", f -> { List<Object> z = new ArrayList<>(Json.list(st.get("pics"))); z.add(f); put("pics", z); p.refresh(); }))); }
            LinearLayout c = u().card(l); c.addView(p.lead(Ui.Glyph.EDIT, t(R.string.ai_own), own.isEmpty() ? null : own, () -> Ui.type(h, t(q.say), null, own, t(R.string.ai_own_hint), true, s -> { if (s.trim().isEmpty()) return; set(q, q.many ? pick : new ArrayList<>(), s.trim()); if (q.many) p.refresh(); else on.on(); }))); c.addView(p.lead(Ui.Glyph.SPARK, t(R.string.ai_auto), null, () -> { Map<String, Object> m = new LinkedHashMap<>(); m.put("auto", true); all().put(q.id, m); save(); on.on(); }));
            if (q.many && (!pick.isEmpty() || !own.isEmpty()) || q.id.equals("pics")) l.addView(u().button(t(R.string.next), true, () -> { if (answer(q).isEmpty()) skip(q); on.on(); }), Ui.lp(-1, -2, 12, 0, 12, 4)); u().grid(l, 2, u().link(t(R.string.skip), () -> { skip(q); on.on(); }), u().link(t(R.string.ai_enough), this::sum));
        }, null);
    }
    private void set(Q q, List<Object> pick, String own) { Map<String, Object> m = new LinkedHashMap<>(); if (!pick.isEmpty()) m.put("pick", new ArrayList<>(pick)); if (!own.isEmpty()) m.put("own", own); if (m.isEmpty()) all().remove(q.id); else all().put(q.id, m); save(); }
    private void skip(Q q) { Map<String, Object> m = new LinkedHashMap<>(); m.put("skip", true); all().put(q.id, m); save(); }

    // ---------- итог ----------
    private String say(Q q) { Map<String, Object> a = answer(q); if (Json.flag(a.get("auto"), false)) return t(R.string.ai_auto_done); if (a.isEmpty() || Json.flag(a.get("skip"), false)) return t(R.string.ai_skipped); StringBuilder b = new StringBuilder(); for (Opt o : q.opts) if (has(a, o.id)) b.append(b.length() > 0 ? ", " : "").append(t(o.say).toLowerCase(java.util.Locale.getDefault())); String own = Json.str(a.get("own"), ""); if (!own.isEmpty()) b.append(b.length() > 0 ? "; " : "").append(own); return b.toString(); }
    private boolean apps, model;
    private void sum() {
        if (p.top().what.equals("asksum")) { p.refresh(); return; } p.push(t(R.string.ai_sum), false, "asksum", l -> { List<Q> qs = new ArrayList<>(); for (Q q : line()) if (done(q)) qs.add(q); if (qs.isEmpty() && Json.str(st.get("wish"), "").isEmpty()) l.addView(u().note(t(R.string.ai_empty))); if (!qs.isEmpty()) { l.addView(u().note(t(R.string.ai_sum_why))); LinearLayout c = u().card(l); for (Q q : qs) c.addView(u().line(t(q.say), say(q), new Ui.Glyph(h, Ui.Glyph.EDIT, u().soft, 20), () -> one(q, p::back))); }
            l.addView(u().head(t(R.string.ai_extra))); LinearLayout d = u().card(l); d.addView(u().toggle(t(R.string.ai_apps), t(R.string.ai_apps_why), apps, b -> apps = b)); d.addView(u().toggle(t(R.string.ai_model), android.os.Build.MODEL, model, b -> model = b)); l.addView(u().button(t(R.string.ai_make), true, this::text), Ui.lp(-1, -2, 12, 4, 12, 4)); if (!mode().equals("deep")) l.addView(u().link(t(R.string.ai_more), () -> { put("mode", "deep"); topics(); }), Ui.lp(-1, -2, 12, 0, 12, 0)); l.addView(u().link(t(R.string.ai_keep), () -> Ui.type(h, t(R.string.ai_keep), null, "", "", false, s -> { if (s.isEmpty()) return; Map<String, Object> m = sets(); m.put(s, Themes.copy(st)); h.prefs.edit().putString("asksets", Json.write(m)).apply(); h.toast(R.string.ai_kept); })), Ui.lp(-1, -2, 12, 0, 12, 8)); }, null);
    }
    /** Весь текст виден и правится до отправки. */
    private void text() {
        String s = build(); p.push(t(R.string.ai_text), false, "ask", l -> { l.addView(u().note(t(R.string.ai_text_why))); final String[] now = {s}; LinearLayout b = u().col(); u().grid(b, 2, u().button(t(R.string.copy), true, () -> h.files.copyText(now[0])), u().button(t(R.string.share), false, () -> { if (now[0].length() < 90000) h.files.share(null, "text/plain", now[0]); else { java.io.File f = h.themes.outFile("theme-request.txt"); h.themes.write(f, now[0]); h.files.share(f, "text/plain", null); } })); l.addView(b); if (!Json.list(st.get("pics")).isEmpty()) l.addView(u().note(h.getString(R.string.ai_pics_note, names()))); EditText e = u().field(s, "", true, v -> now[0] = v); e.setTextSize(13 * u().k); l.addView(e, Ui.lp(-1, -2, 12, 8, 12, 8)); l.addView(u().head(t(R.string.ai_then))); LinearLayout c = u().card(l); c.addView(p.lead(Ui.Glyph.COPY, t(R.string.theme_code), t(R.string.ai_then_code), p.shelf::code)); c.addView(p.lead(Ui.Glyph.FOLDER, t(R.string.theme_file), t(R.string.ai_then_file), () -> h.files.document(h.themes::from))); }, null);
    }
    private String names() { StringBuilder b = new StringBuilder(); for (Object f : Json.list(st.get("pics"))) b.append(b.length() > 0 ? ", " : "").append(f); return b.toString(); }
    private String build() {
        String lang = java.util.Locale.getDefault().getLanguage(), body = null; for (String x : new String[]{lang, "en"}) if (body == null) try { body = new String(Files.bytes(h.getAssets().open("prompt." + x + ".txt"), 1 << 20), "UTF-8"); } catch (IOException e) { } if (body == null) return ""; StringBuilder yes = new StringBuilder(), auto = new StringBuilder(), ban = new StringBuilder(), keys = new StringBuilder(); Set<String> need = new LinkedHashSet<>();
        for (Q q : line()) { Map<String, Object> a = answer(q); if (a.isEmpty()) continue; if (q.id.equals("ban")) { if (!Json.flag(a.get("skip"), false) && !Json.flag(a.get("auto"), false)) ban.append("- ").append(say(q)).append('\n'); continue; } if (Json.flag(a.get("auto"), false) || Json.flag(a.get("skip"), false)) { auto.append("- ").append(t(q.say)).append(q.keys.isEmpty() ? "" : " [" + q.keys + "]").append('\n'); continue; } StringBuilder set = new StringBuilder(); for (Opt o : q.opts) if (has(a, o.id) && !o.set.isEmpty()) set.append(set.length() > 0 ? " " : "").append(o.set); yes.append("- ").append(t(q.say)).append(" → ").append(say(q)); if (!q.keys.isEmpty() || set.length() > 0) yes.append(" [").append(q.keys).append(set.length() > 0 ? " | " + set : "").append(']'); yes.append('\n'); }
        int sec = -1; for (int k = 0; k < S.COUNT; k++) { if (Themes.mine(k)) continue; if (Cfg.SECTION[k] != sec) { sec = Cfg.SECTION[k]; keys.append("# ").append(t(Res.SECTION[sec])).append('\n'); } keys.append(Cfg.KEY[k]).append(" : ").append(kind(k)).append(" = ").append(Cfg.DEF[k]).append(" ; ").append(p.rows.title(k, true)).append('\n'); } StringBuilder act = new StringBuilder(); for (String a : Res.ACTS) act.append(act.length() > 0 ? ", " : "").append(a); String wish = Json.str(st.get("wish"), ""), no = t(R.string.ai_nothing); Map<String, Object> now = h.themes.out(apps); now.remove("pages"); if (apps) now = h.themes.out(true);
        StringBuilder ap = new StringBuilder(); if (apps) for (Apps.App a : h.apps.sorted(S.sort_name, h.model.hidden, h.model)) ap.append(Apps.name(a, h.model)).append(" = ").append(a.cn.getPackageName()).append('\n'); return body.replace("{{WISH}}", wish.isEmpty() ? no : wish).replace("{{ANSWERS}}", yes.length() == 0 ? no : yes.toString().trim()).replace("{{AUTO}}", auto.length() == 0 ? no : auto.toString().trim()).replace("{{BANS}}", ban.length() == 0 ? no : ban.toString().trim()).replace("{{PICTURES}}", Json.list(st.get("pics")).isEmpty() ? no : names()).replace("{{PHONE}}", Json.write(Tool.passport(h, model))).replace("{{ACTIONS}}", act).replace("{{ROLES}}", roles()).replace("{{APPS}}", ap.length() == 0 ? no : ap.toString().trim()).replace("{{CURRENT}}", Json.write(now)).replace("{{KEYS}}", keys.toString().trim());
    }
    private static String roles() { StringBuilder b = new StringBuilder(); for (String r : Apps.ROLES) b.append(b.length() > 0 ? ", " : "").append('@').append(r); return b.toString(); }
    private static String kind(int k) { switch (Cfg.KIND[k]) { case 'n': return trim(Cfg.MIN[k]) + ".." + trim(Cfg.MAX[k]) + (Cfg.UNIT[k].isEmpty() ? "" : " " + Cfg.UNIT[k]); case 'b': return "true/false"; case 'e': { StringBuilder b = new StringBuilder(); String[] e = S.ENUMS[Cfg.ENUM[k]]; for (int i = 1; i < e.length; i++) b.append(i > 1 ? "|" : "").append(e[i]); return b.toString(); } case 'c': return "color"; case 'a': return "action"; case 'f': return "font"; case 'p': return "file"; default: return "text"; } } private static String trim(float v) { return v == Math.round(v) ? String.valueOf(Math.round(v)) : String.valueOf(v); }

    // ---------- картинки к вариантам ----------
    private final class Pic extends View {
        private final String k, v; private final Paint q = new Paint(Paint.ANTI_ALIAS_FLAG); private final RectF r = new RectF(); Pic(String s) { super(h); int c = s.indexOf(':'); k = c < 0 ? s : s.substring(0, c); v = c < 0 ? "" : s.substring(c + 1); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        private void icon(Canvas c, float x, float y, float s, int col, int kind) { Path a = Look.shape(kind, s, s, .3f, .3f, .3f, .3f); c.save(); c.translate(x, y); q.setColor(col); c.drawPath(a, q); c.restore(); }
        private void txt(Canvas c, String s, float x, float y, float size, int w, String f, int col) { q.setTypeface(Look.font(f, w, false)); q.setTextSize(size); q.setTextAlign(Paint.Align.CENTER); q.setColor(col); c.drawText(s, x, y, q); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), d = Look.dp; int ink = u().ink, ac = u().accent, sc = Fill.mix(u().card, ink, .12f), md = Fill.mix(u().card, ink, .45f); q.setStyle(Paint.Style.FILL);
            switch (k) {
                case "shape": icon(c, d * 5, d * 5, w - d * 10, ac, Math.max(0, Cfg.option(S.icon_shape, v))); return; case "font": txt(c, "Аа", w / 2, w * .66f, d * 24, 500, v, ink); return;
                case "color": { String[] a = v.split(","); for (int n = 0; n < a.length; n++) { q.setColor(Fill.parse(a[n], h.cfg, 0).a); r.set(d * 4, d * 4, w - d * 4, w - d * 4); if (a.length == 1) c.drawOval(r, q); else c.drawArc(r, -90 + 360f * n / a.length, 360f / a.length, true, q); } q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(d); q.setColor(u().line); r.set(d * 4, d * 4, w - d * 4, w - d * 4); c.drawOval(r, q); return; } default: }
            float l = w * .22f, t = d * 1, rr = w - l, b = w - d; int bg = v.equals("dark") ? 0xFF111114 : v.equals("light") ? 0xFFF4F4F6 : sc; q.setColor(bg); c.drawRoundRect(l, t, rr, b, d * 6, d * 6, q); float pw = rr - l, ph = b - t; int fg = bg == 0xFFF4F4F6 ? 0xFF333338 : bg == 0xFF111114 ? 0xFFE8E8EC : md;
            switch (k) {
                case "theme": if (v.equals("auto")) { c.save(); c.clipRect(l + pw / 2, t, rr, b); q.setColor(0xFF111114); c.drawRoundRect(l, t, rr, b, d * 6, d * 6, q); c.restore(); } grid(c, l, t, pw, ph, 3, 3, fg); break;
                case "busy": grid(c, l, t, pw, ph, 3, v.equals("few") ? 1 : v.equals("mid") ? 3 : 6, fg); break; case "cols": { int n = 4; try { n = Math.max(1, Math.min(8, Integer.parseInt(v.trim()))); } catch (NumberFormatException e) { } grid(c, l, t, pw, ph, n, n, fg); break; }
                case "icons": { int[] cl = v.equals("color") ? new int[]{0xFF34A853, 0xFFEA4335, 0xFF4285F4, 0xFFFBBC05} : v.equals("mono") ? new int[]{fg, fg, fg, fg} : new int[]{ac, ac, ac, ac}; for (int n = 0; n < 4; n++) { float s = pw * .3f, x = l + pw * .14f + (n % 2) * pw * .42f, y = t + ph * .26f + (n / 2) * ph * .27f; if (v.equals("draw")) { q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(d * 1.5f); } icon(c, x, y, s, cl[n], S.shape_circle); q.setStyle(Paint.Style.FILL); } break; }
                case "clock": if (!v.equals("none")) txt(c, "10", l + pw / 2, t + ph * (v.equals("mid") ? .56f : .32f), d * (v.equals("small") ? 9 : 17), v.equals("bold") ? 800 : v.equals("thin") ? 200 : 500, "", ac); if (v.equals("stack")) txt(c, "09", l + pw / 2, t + ph * .56f, d * 17, 500, "", ac); if (!v.equals("stack") && !v.equals("mid")) grid(c, l, t + ph * .55f, pw, ph * .45f, 3, 2, fg); break;
                case "dock": grid(c, l, t, pw, ph * .7f, 3, 2, fg); if (!v.equals("none")) { if (!v.equals("bare")) { q.setColor(v.equals("glass") ? Fill.fade(ac, .35f) : fg); c.drawRoundRect(l + d * 2, b - d * 11, rr - d * 2, b - d * 2, d * 4, d * 4, q); } for (int n = 0; n < 3; n++) { q.setColor(v.equals("solid") ? bg : ac); c.drawCircle(l + pw * (.25f + .25f * n), b - d * 6.5f, d * 2.4f, q); } } break;
                case "wall": if (v.equals("photo")) { q.setColor(0xFF7FB2E5); c.drawRoundRect(l, t, rr, b, d * 6, d * 6, q); q.setColor(0xFF3F7F4F); Path a = new Path(); a.moveTo(l, b - d * 4); a.lineTo(l + pw * .4f, t + ph * .5f); a.lineTo(rr, b - d * 4); a.close(); c.drawPath(a, q); q.setColor(0xFFFFE08A); c.drawCircle(l + pw * .7f, t + ph * .25f, d * 4, q); } else if (v.equals("pattern")) { q.setColor(ac); for (int y = 0; y < 5; y++) for (int x = 0; x < 3; x++) c.drawCircle(l + pw * (.2f + .3f * x), t + ph * (.14f + .18f * y), d * 1.8f, q); } else if (v.equals("draw")) { q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(d * 2); q.setColor(ac); r.set(l + pw * .2f, t + ph * .2f, rr - pw * .2f, t + ph * .55f); c.drawArc(r, 20, 290, false, q); c.drawLine(l + pw * .3f, t + ph * .8f, rr - pw * .2f, t + ph * .68f, q); q.setStyle(Paint.Style.FILL); } else { q.setColor(ac); c.drawRoundRect(l, t, rr, b, d * 6, d * 6, q); } break;
                case "list": if (v.equals("rows")) for (int n = 0; n < 5; n++) { q.setColor(ac); c.drawCircle(l + pw * .2f, t + ph * (.15f + .175f * n), d * 2.4f, q); q.setColor(fg); c.drawRoundRect(l + pw * .36f, t + ph * (.13f + .175f * n), rr - pw * .14f, t + ph * (.17f + .175f * n), d, d, q); } else grid(c, l, t, pw, ph, 3, 5, fg); break;
                case "folder": { q.setColor(fg); float s = pw * .62f, x = l + pw * .19f, y = t + ph * .3f; if (v.equals("book")) { c.drawRoundRect(x, y, x + s, y + s * 1.25f, d * 2, d * 2, q); q.setColor(ac); c.drawRect(x + s * .14f, y, x + s * .22f, y + s * 1.25f, q); } else { icon(c, x, y, s, fg, S.shape_squircle); for (int n = 0; n < (v.equals("one") ? 1 : 4); n++) { q.setColor(ac); if (v.equals("one")) c.drawCircle(x + s / 2, y + s / 2, s * .28f, q); else c.drawCircle(x + s * (.32f + .36f * (n % 2)), y + s * (.32f + .36f * (n / 2)), s * .12f, q); } } break; }
                case "hand": q.setColor(ac); c.drawCircle(v.equals("left") ? l + pw * .22f : v.equals("right") ? rr - pw * .22f : l + pw / 2, b - ph * .2f, d * 4, q); break; default: grid(c, l, t, pw, ph, 3, 3, fg);
            }
        }
        private void grid(Canvas c, float l, float t, float w, float hh, int cols, int rows, int col) { q.setStyle(Paint.Style.FILL); q.setColor(col); float g = w / (cols + .6f), s = g * .62f; for (int y = 0; y < rows; y++) for (int x = 0; x < cols; x++) { float a = l + g * (.3f + x) + g / 2, b = t + hh - g * (rows - y) - g * .1f + g / 2; if (b - s / 2 > t) c.drawCircle(a, b, s / 2, q); } }
    }
}
