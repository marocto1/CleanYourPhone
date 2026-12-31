package dev.marocto.cleanhome;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Что лежит на столе. Без классов Android: проверяется на компьютере (test/ModelTest.java). */
final class Model {
    static final int FORMAT = 1, MAX_PAGES = 40, MAX_ITEMS = 400;
    static final String[] TYPES = {"app", "folder", "widget", "stack", "clock", "text", "image", "shape", "line", "button", "ring", "bar", "music", "contact", "custom", "search"};

    static final class Item {
        String type, app = ""; float x, y, w = 1, h = 1; boolean free, deco; int widget = -1; String provider = "";
        final Cfg.Scope scope; Cfg.Scope inner; List<Item> kids; Page page, on; Item parent;
        /** Где элемент стоит на самом деле при нынешней сетке: x,y,w,h хозяина не портим. */
        float ex, ey, ew = 1, eh = 1;
        Object cell;
        Item(String type, Cfg.Scope scope) { this.type = type; this.scope = scope; }
        boolean is(String t) { return type.equals(t); }
        boolean icon() { return type.equals("app") || type.equals("folder") || type.equals("contact"); }
    }
    static final class Page { final Cfg.Scope scope; final List<Item> items = new ArrayList<>(); boolean auto; int cols = 4, rows = 6; Object board; Page(Cfg.Scope s) { scope = s; } }

    final Cfg cfg; final List<Page> pages = new ArrayList<>(); Page dock;
    final Map<String, Cfg.Layer> apps = new LinkedHashMap<>(); final Set<String> hidden = new LinkedHashSet<>();
    List<Object> groups = new ArrayList<>(), modes = new ArrayList<>(), rules = new ArrayList<>(); Map<String, Object> about = new LinkedHashMap<>(); String mode = "";
    /** Страницы на экране: свои и временные для того, что не влезло. */
    final List<Page> shown = new ArrayList<>();

    Model(Cfg c) { cfg = c; dock = new Page(c.dock); pages.add(page()); }
    Page page() { return new Page(cfg.new Scope('P', cfg.root)); }
    Item item(String type, Page p) {
        Item i = new Item(type, cfg.new Scope('I', p.scope)); i.page = p;
        if (type.equals("folder")) i.inner = cfg.new Scope('F', p.scope);
        if (type.equals("folder") || type.equals("stack") || type.equals("custom")) i.kids = new ArrayList<>();
        return i;
    }
    Item app(String key, Page p) { Item i = item("app", p); i.app = key; i.scope.app = appLayer(key); return i; }
    Cfg.Layer appLayer(String key) { Cfg.Layer l = apps.get(key); if (l == null) apps.put(key, l = new Cfg.Layer()); return l; }

    void adopt(Item i, Page p, Item parent) {
        i.page = p; i.parent = parent; Cfg.Scope up = parent != null && parent.inner != null ? parent.inner : parent != null ? parent.scope : p.scope;
        i.scope.up = up; if (i.inner != null) i.inner.up = p.scope; if (i.kids != null) for (Item k : i.kids) adopt(k, p, i);
    }

    // ---------- раскладка ----------
    private static boolean[][] grid(int cols, int rows) { return new boolean[rows * 2][cols * 2]; }
    private static boolean fits(boolean[][] g, float x, float y, float w, float h) {
        int x0 = Math.round(x * 2), y0 = Math.round(y * 2), x1 = Math.round((x + w) * 2), y1 = Math.round((y + h) * 2);
        if (x0 < 0 || y0 < 0 || y1 > g.length || x1 > g[0].length) return false;
        for (int j = y0; j < y1; j++) for (int i = x0; i < x1; i++) if (g[j][i]) return false;
        return true;
    }
    private static void mark(boolean[][] g, float x, float y, float w, float h) {
        for (int j = Math.max(0, Math.round(y * 2)); j < Math.min(g.length, Math.round((y + h) * 2)); j++) for (int i = Math.max(0, Math.round(x * 2)); i < Math.min(g[0].length, Math.round((x + w) * 2)); i++) g[j][i] = true;
    }
    /** Ближайшее свободное место к точке, null если мест нет. */
    private static float[] near(boolean[][] g, float x, float y, float w, float h, float step) {
        float best = Float.MAX_VALUE; float[] r = null;
        for (float j = 0; j + h <= g.length / 2f; j += step) for (float i = 0; i + w <= g[0].length / 2f; i += step) {
            float d = (i - x) * (i - x) + (j - y) * (j - y) * 1.01f;
            if (d < best && fits(g, i, j, w, h)) { best = d; r = new float[]{i, j}; }
        }
        return r;
    }
    boolean solid(Item i) { return !i.free && !(cfg.root.on(S.widget_over) && !i.icon()); }

    void layout() {
        shown.clear(); boolean gaps = cfg.root.on(S.grid_gaps); List<Item> left = new ArrayList<>();
        for (Page p : pages) { p.cols = Math.round(p.scope.n(S.grid_cols)); p.rows = Math.round(p.scope.n(S.grid_rows)); place(p, gaps, left); shown.add(p); }
        while (!left.isEmpty() && shown.size() < MAX_PAGES * 2) {
            Page p = page(); p.auto = true; p.cols = Math.round(cfg.root.n(S.grid_cols)); p.rows = Math.round(cfg.root.n(S.grid_rows));
            p.items.addAll(left); left = new ArrayList<>(); for (Item i : p.items) { i.x = 0; i.y = 0; } place(p, false, left); p.items.removeAll(left); shown.add(p);
        }
        dock.cols = Math.round(cfg.root.n(S.dock_count)) * Math.round(cfg.root.n(S.dock_pages)); dock.rows = Math.round(cfg.root.n(S.dock_rows)); left = new ArrayList<>(); place(dock, true, left);
        for (Item i : left) { i.ew = 0; } // в док не влезло: не показываем, но и не теряем
    }
    private void place(Page p, boolean gaps, List<Item> left) {
        boolean[][] g = grid(p.cols, p.rows); List<Item> wait = new ArrayList<>(); boolean half = cfg.root.on(S.grid_half);
        for (Item i : p.items) {
            i.on = p; if (i.free) { i.ex = i.x; i.ey = i.y; i.ew = i.w; i.eh = i.h; continue; }
            float m = half ? .5f : 1; float w = Math.max(m, Math.min(half ? i.w : (float) Math.ceil(i.w - .01f), p.cols)), h = Math.max(m, Math.min(half ? i.h : (float) Math.ceil(i.h - .01f), p.rows)), x = half ? i.x : Math.round(i.x), y = half ? i.y : Math.round(i.y);
            i.ew = w; i.eh = h; i.ex = x; i.ey = y;
            if (!solid(i)) { i.ex = Math.max(0, Math.min(p.cols - w, x)); i.ey = Math.max(0, Math.min(p.rows - h, y)); continue; }
            if ((gaps || !i.icon()) && fits(g, x, y, w, h)) mark(g, x, y, w, h); else wait.add(i);
        }
        if (!gaps) java.util.Collections.sort(wait, (a, b) -> a.y != b.y ? Float.compare(a.y, b.y) : Float.compare(a.x, b.x));
        for (Item i : wait) { float[] at = near(g, gaps ? i.ex : 0, gaps ? i.ey : 0, i.ew, i.eh, half ? .5f : 1); if (!gaps) at = first(g, i.ew, i.eh); if (at == null) { left.add(i); i.on = null; } else { i.ex = at[0]; i.ey = at[1]; mark(g, at[0], at[1], i.ew, i.eh); } }
    }
    private static float[] first(boolean[][] g, float w, float h) { for (int j = 0; j + h <= g.length / 2f; j++) for (int i = 0; i + w <= g[0].length / 2f; i++) if (fits(g, i, j, w, h)) return new float[]{i, j}; return null; }

    /** Хозяин взялся за раскладку: то, что видно, становится настоящим. */
    void commit() {
        for (Page p : new ArrayList<>(shown)) { if (p.auto && !p.items.isEmpty()) { p.auto = false; pages.add(p); for (Item i : p.items) adopt(i, p, null); } }
        for (Page p : pages) fix(p); fix(dock);
        for (Page p : pages) { java.util.Iterator<Item> it = p.items.iterator(); while (it.hasNext()) { Item i = it.next(); if (i.page != p) it.remove(); } }
    }
    private void fix(Page p) { for (Item i : p.items) if (i.ew > 0) { i.x = i.ex; i.y = i.ey; if (!i.free) { i.w = i.ew; i.h = i.eh; } } }

    private boolean[][] others(Page p, Item skip) { boolean[][] g = grid(p.cols, p.rows); for (Item i : p.items) if (i != skip && solid(i) && i.ew > 0) mark(g, i.x, i.y, i.w, i.h); return g; }
    boolean free(Page p, Item it, float x, float y) { return !solid(it) || fits(others(p, it), x, y, it.w, it.h); }
    float[] nearest(Page p, Item it, float x, float y) { return near(others(p, it), x, y, Math.min(it.w, p.cols), Math.min(it.h, p.rows), cfg.root.on(S.grid_half) ? .5f : 1); }
    /** Раздвинуть соседей под вещь. Меняет только ex/ey, соседи возвращаются через reset(). false: места нет. */
    boolean push(Page p, Item it, float x, float y) {
        if (x < 0 || y < 0 || x + it.w > p.cols || y + it.h > p.rows) return false;
        if (!solid(it)) return true;
        boolean[][] g = grid(p.cols, p.rows); mark(g, x, y, it.w, it.h); List<Item> move = new ArrayList<>();
        for (Item i : p.items) if (i != it && solid(i) && i.ew > 0) { if (i.x < x + it.w && i.x + i.w > x && i.y < y + it.h && i.y + i.h > y) move.add(i); else mark(g, i.x, i.y, i.w, i.h); }
        float[][] to = new float[move.size()][];
        for (int n = 0; n < to.length; n++) { Item i = move.get(n); to[n] = near(g, i.x, i.y, i.w, i.h, cfg.root.on(S.grid_half) ? .5f : 1); if (to[n] == null) return false; mark(g, to[n][0], to[n][1], i.w, i.h); }
        for (int n = 0; n < to.length; n++) { move.get(n).ex = to[n][0]; move.get(n).ey = to[n][1]; }
        return true;
    }
    void reset(Page p) { for (Item i : p.items) if (i.ew > 0) { i.ex = i.x; i.ey = i.y; } }

    // ---------- перенос ----------
    void detach(Item i) {
        if (i.parent != null) { Item f = i.parent; f.kids.remove(i); i.parent = null; if (f.is("folder")) tidy(f); }
        else if (i.page != null) i.page.items.remove(i);
    }
    /** Папка из одного значка превращается обратно в значок. */
    void tidy(Item f) {
        if (f.kids.size() > 1 || f.page == null) return; List<Item> l = f.parent != null ? f.parent.kids : f.page.items; int at = l.indexOf(f); if (at < 0) return;
        if (f.kids.isEmpty()) { l.remove(at); return; }
        Item k = f.kids.get(0); f.kids.clear(); k.x = f.x; k.y = f.y; k.w = f.w; k.h = f.h; k.ex = f.ex; k.ey = f.ey; k.ew = f.ew; k.eh = f.eh; k.free = f.free; l.set(at, k); adopt(k, f.page, f.parent);
    }
    /** Поставить на страницу. Возвращает false и ничего не меняет, если места нет. */
    boolean put(Item i, Page p, float x, float y) {
        reset(p);
        if (!i.free) {
            i.w = Math.min(i.w, p.cols); i.h = Math.min(i.h, p.rows); x = Math.max(0, Math.min(p.cols - i.w, x)); y = Math.max(0, Math.min(p.rows - i.h, y));
            if (!push(p, i, x, y)) { reset(p); float[] at = nearest(p, i, x, y); if (at == null) return false; x = at[0]; y = at[1]; }
        }
        if (i.page != p || i.parent != null || !p.items.contains(i)) { detach(i); p.items.add(i); if (p.auto) { p.auto = false; if (!pages.contains(p)) pages.add(p); } adopt(i, p, null); }
        i.on = p; i.x = i.ex = x; i.y = i.ey = y; i.ew = i.w; i.eh = i.h; fix(p); return true;
    }
    /** Значок на значок: папка. Возвращает папку. */
    Item merge(Item i, Item on, String name) {
        if (on == i || on.parent != null) return null; if (!on.is("folder") && !on.is("app") && !on.is("contact")) return null;
        reset(on.page); detach(i); Item f = on;
        if (!on.is("folder")) {
            f = item("folder", on.page); f.x = on.x; f.y = on.y; f.w = on.w; f.h = on.h; f.ex = on.ex; f.ey = on.ey; f.free = on.free; f.scope.own.put(S.icon_name, name);
            int at = on.page.items.indexOf(on); on.page.items.set(at, f); on.free = false; f.kids.add(on); on.w = on.h = 1; adopt(on, on.page, f);
        }
        List<Item> in = i.is("folder") ? new ArrayList<>(i.kids) : java.util.Collections.singletonList(i);
        for (Item k : in) { k.free = false; k.w = k.h = 1; f.kids.add(k); adopt(k, f.page, f); }
        return f;
    }
    // ---------- правка одной вещи ----------
    Item copy(Item i) { Item c = read(write(i), i.page, null, 0, new int[1]); if (c == null) return i; c.widget = -1; return c; }
    boolean touched(Item i) { for (int k = 0; k < S.COUNT; k++) if (k != S.icon_name && !content(k) && i.scope.own.get(k) != null) return true; return i.inner != null && !i.inner.own.empty(); }
    /** Содержимое (текст, картинка, имя) при сбросе вида остаётся. */
    private static boolean content(int k) { return k == S.el_text || k == S.el_image || k == S.el_tap || k == S.icon_name || k == S.el_value; }
    void plain(Item i) { for (int k = 0; k < S.COUNT; k++) if (!content(k)) i.scope.own.put(k, null); if (i.inner != null) i.inner.own.clear(); }
    /** Снять с сетки или вернуть на неё, не сдвигая на экране. at: где вещь стоит сейчас. */
    void loose(Item i, boolean free, float W, float H, float[] at) { if (at == null || i.free == free) return; if (free) { i.free = true; i.x = at[0] / W; i.y = at[1] / H; i.w = at[2] / W; i.h = at[3] / H; } else { Page p = i.page; i.free = false; i.w = Math.max(1, Math.min(p.cols, Math.round(i.w * p.cols))); i.h = Math.max(1, Math.min(p.rows, Math.round(i.h * p.rows))); float x = Math.round(i.x * p.cols), y = Math.round(i.y * p.rows); if (!put(i, p, x, y)) { i.free = true; loose(i, true, W, H, at); } } i.ex = i.x; i.ey = i.y; i.ew = i.w; i.eh = i.h; }
    void clean() { for (int n = pages.size() - 1; n >= 0 && pages.size() > 1; n--) if (pages.get(n).items.isEmpty() && pages.get(n).auto) pages.remove(n); }

    interface Visit { boolean keep(Item i); }
    /** Обойти всё и выкинуть ненужное: приложение удалили. */
    boolean sweep(Visit v) { boolean ch = false; for (Page p : all()) ch |= sweep(p.items, v); return ch; }
    private boolean sweep(List<Item> l, Visit v) {
        boolean ch = false;
        for (Item i : new ArrayList<>(l)) { if (i.kids != null && sweep(i.kids, v)) { ch = true; if (i.is("folder")) tidy(i); if (i.is("stack") && i.kids.isEmpty()) l.remove(i); } if (l.contains(i) && !v.keep(i)) { l.remove(i); ch = true; } }
        return ch;
    }
    List<Page> all() { List<Page> l = new ArrayList<>(pages); l.add(dock); return l; }
    int count() { int[] n = {0}; sweep(i -> { if (i.is("app")) n[0]++; return true; }); return n[0]; }

    // ---------- чтение и запись ----------
    Map<String, Object> write(Item i) {
        Map<String, Object> m = new LinkedHashMap<>(); m.put("type", i.type); if (!i.app.isEmpty()) m.put("app", i.app);
        if (i.parent == null || i.parent.is("custom")) { m.put("x", i.x); m.put("y", i.y); if (i.w != 1 || i.free) m.put("w", i.w); if (i.h != 1 || i.free) m.put("h", i.h); }
        if (i.free) m.put("free", true); if (i.deco) m.put("deco", true); if (i.widget >= 0) m.put("widget", i.widget); if (!i.provider.isEmpty()) m.put("provider", i.provider);
        if (!i.scope.own.empty()) m.put("settings", i.scope.own.write()); if (i.inner != null && !i.inner.own.empty()) m.put("inside", i.inner.own.write());
        if (i.kids != null) { List<Object> l = new ArrayList<>(); for (Item k : i.kids) l.add(write(k)); m.put("items", l); }
        return m;
    }
    Item read(Map<String, Object> m, Page p, Item parent, int depth, int[] count) {
        String t = Json.str(m.get("type"), "app"); boolean ok = false; for (String s : TYPES) ok |= s.equals(t);
        if (!ok || depth > 2 || ++count[0] > MAX_ITEMS * 4) return null;
        if (parent != null && (parent.is("folder") ? !(t.equals("app") || t.equals("contact")) : parent.is("stack") ? !(t.equals("widget") || t.equals("clock") || t.equals("music") || t.equals("custom")) : t.equals("folder") || t.equals("stack") || t.equals("widget") || t.equals("custom") || t.equals("app"))) return null;
        Item i = item(t, p); i.app = Json.str(m.get("app"), ""); if (t.equals("app")) { if (i.app.isEmpty() || i.app.length() > 300) return null; i.scope.app = appLayer(i.app); }
        i.free = Json.flag(m.get("free"), false) || parent != null && parent.is("custom"); i.deco = Json.flag(m.get("deco"), false); float hi = i.free ? 3 : 40;
        i.x = Json.num(m.get("x"), 0, i.free ? -1 : 0, hi); i.y = Json.num(m.get("y"), 0, i.free ? -1 : 0, hi); i.w = Json.num(m.get("w"), i.free ? .3f : 1, i.free ? .01f : .5f, hi); i.h = Json.num(m.get("h"), i.free ? .2f : 1, i.free ? .001f : .5f, hi);
        i.widget = (int) Json.num(m.get("widget"), -1, -1, 1e9f); if (m.get("widget") instanceof Number) i.widget = ((Number) m.get("widget")).intValue(); i.provider = Json.str(m.get("provider"), "");
        i.scope.own.read(Json.map(m.get("settings"))); if (i.inner != null) i.inner.own.read(Json.map(m.get("inside")));
        adopt(i, p, parent);
        if (i.kids != null) { for (Object k : Json.list(m.get("items"))) { Item c = read(Json.map(k), p, i, depth + 1, count); if (c != null) i.kids.add(c); } if (i.kids.isEmpty() && !t.equals("custom")) return null; }
        return i;
    }
    List<Object> writeItems(List<Item> l) { List<Object> r = new ArrayList<>(); for (Item i : l) r.add(write(i)); return r; }
    void readItems(Page p, Object o, int[] count) { for (Object m : Json.list(o)) { if (p.items.size() >= MAX_ITEMS) break; Item i = read(Json.map(m), p, null, 0, count); if (i != null) p.items.add(i); } }

    Map<String, Object> write() {
        Map<String, Object> m = new LinkedHashMap<>(); m.put("format", FORMAT); if (!about.isEmpty()) m.put("about", about); cfg.write(m);
        List<Object> ps = new ArrayList<>(); for (Page p : pages) { Map<String, Object> o = new LinkedHashMap<>(); if (!p.scope.own.empty()) o.put("settings", p.scope.own.write()); if (p.auto) o.put("auto", true); o.put("items", writeItems(p.items)); ps.add(o); } m.put("pages", ps);
        m.put("dockitems", writeItems(dock.items)); Map<String, Object> ic = new LinkedHashMap<>(); for (Map.Entry<String, Cfg.Layer> e : apps.entrySet()) if (!e.getValue().empty()) ic.put(e.getKey(), e.getValue().write()); if (!ic.isEmpty()) m.put("icons", ic);
        if (!hidden.isEmpty()) m.put("hidden", new ArrayList<Object>(hidden)); if (!groups.isEmpty()) m.put("groups", groups); if (!modes.isEmpty()) m.put("modes", modes); if (!rules.isEmpty()) m.put("rules", rules); if (!mode.isEmpty()) m.put("mode", mode);
        return m;
    }
    void readIcons(Map<String, Object> m) { for (Map.Entry<String, Object> e : m.entrySet()) if (e.getKey().length() < 300) { Cfg.Layer l = appLayer(e.getKey()); l.clear(); l.read(Json.map(e.getValue())); } }
    void readLayout(Map<String, Object> m) {
        pages.clear(); int[] n = {0};
        for (Object o : Json.list(m.get("pages"))) { if (pages.size() >= MAX_PAGES) break; Map<String, Object> pm = Json.map(o); Page p = page(); p.scope.own.read(Json.map(pm.get("settings"))); p.auto = Json.flag(pm.get("auto"), false); readItems(p, pm.get("items"), n); pages.add(p); }
        if (pages.isEmpty()) pages.add(page()); dock.items.clear(); readItems(dock, m.get("dockitems"), n);
    }
    void read(Map<String, Object> m) {
        apps.clear(); cfg.base = Json.str(m.get("base"), "black"); cfg.read(m); readIcons(Json.map(m.get("icons"))); readLayout(m);
        hidden.clear(); for (Object o : Json.list(m.get("hidden"))) if (o instanceof String) hidden.add((String) o);
        groups = Json.list(m.get("groups")); modes = Json.list(m.get("modes")); rules = Json.list(m.get("rules")); about = Json.map(m.get("about")); mode = Json.str(m.get("mode"), "");
    }

    // ---------- отмена ----------
    private final ArrayDeque<String> back = new ArrayDeque<>(), ahead = new ArrayDeque<>(); private String last = ""; private long when;
    /** Запомнить вид ДО правки. Подряд идущие правки одного и того же склеиваются в один шаг. */
    void before(String what, long now) {
        if (what.equals(last) && now - when < 1500 && !back.isEmpty()) { when = now; return; }
        last = what; when = now; String s = Json.write(write()); if (!s.equals(back.peek())) { back.push(s); while (back.size() > 40) back.removeLast(); } ahead.clear();
    }
    boolean canUndo() { return !back.isEmpty(); } boolean canRedo() { return !ahead.isEmpty(); }
    boolean undoable() { return !back.isEmpty(); }
    String undo(boolean redo) {
        ArrayDeque<String> a = redo ? ahead : back, b = redo ? back : ahead; if (a.isEmpty()) return null; last = "";
        String now = Json.write(write()), s = a.pop(); while (s.equals(now) && !a.isEmpty()) s = a.pop(); b.push(now); return s;
    }
    void forget() { back.clear(); ahead.clear(); last = ""; }
}
