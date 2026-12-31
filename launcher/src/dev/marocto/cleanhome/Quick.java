package dev.marocto.cleanhome;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Быстрая раскладка: частое на стол, остальное по папкам. И простой режим для тех, кому нужно крупно. */
final class Quick {
    private static Map<String, List<Apps.App>> kinds(Home h, Set<String> skip) { Map<String, List<Apps.App>> m = new TreeMap<>(java.text.Collator.getInstance()); for (Apps.App a : h.apps.sorted(S.sort_name, h.model.hidden, h.model)) { if (skip.contains(a.key)) continue; String n = h.getString(a.work ? R.string.work : a.kind >= 0 && a.kind < 9 ? Drawer.kindName(a.kind) : a.system ? R.string.k_phone : R.string.k_other); List<Apps.App> l = m.get(n); if (l == null) m.put(n, l = new ArrayList<>()); l.add(a); } return m; }
    static List<Object> groups(Home h) { List<Object> r = new ArrayList<>(); for (Map.Entry<String, List<Apps.App>> e : kinds(h, new HashSet<>()).entrySet()) { Map<String, Object> g = new LinkedHashMap<>(); List<Object> l = new ArrayList<>(); for (Apps.App a : e.getValue()) l.add(a.key); g.put("name", e.getKey()); g.put("apps", l); r.add(g); } return r; }
    /** Частые: по счётчику самого лаунчера, а пока он пуст, телефон, сообщения, браузер и камера. Право следить за приложениями не нужно. */
    private static List<String> often(Home h, int n) { List<Apps.App> l = new ArrayList<>(h.apps.sorted(S.sort_name, h.model.hidden, h.model)); Collections.sort(l, (a, b) -> h.apps.times(b) - h.apps.times(a)); List<String> r = new ArrayList<>(); for (Apps.App a : l) if (h.apps.times(a) >= 3 && r.size() < n) r.add(a.key); for (String s : Apps.ROLES) { String k = h.apps.roles.get(s); if (k != null && !r.contains(k) && r.size() < n) r.add(k); } return r; }
    static void start(Home h) {
        h.before("quick" + System.nanoTime()); Model m = h.model; m.commit(); Model.Page p = h.desk.page(); int cols = Math.round(p.scope.n(S.grid_cols)), rows = Math.round(p.scope.n(S.grid_rows)), home = Math.max(0, Math.min(m.pages.size() - 1, Math.round(h.cfg.root.n(S.page_home)) - 1)); p = m.pages.get(home); Set<String> used = new HashSet<>(); for (Model.Item i : m.dock.items) if (i.is("app")) used.add(i.app); else for (Model.Item k : i.kids) used.add(k.app);
        for (Model.Page q : m.pages) for (Model.Item i : new ArrayList<>(q.items)) if (i.is("app") || i.is("folder")) q.items.remove(i); for (Model.Page q : new ArrayList<>(m.pages)) if (q != p && q.items.isEmpty()) m.pages.remove(q); Map<String, List<Apps.App>> f; List<String> top = new ArrayList<>(); for (String k : often(h, cols * 2 + used.size())) if (!used.contains(k) && top.size() < cols * 2) top.add(k); used.addAll(top); f = kinds(h, used); p.cols = cols; p.rows = rows; int y0 = Math.max(0, rows - 2); for (int n = 0; n < top.size(); n++) lay(h, m.app(top.get(n), p), p, n % cols, y0 + n / cols);
        int n = 0; Model.Page q = p; for (Map.Entry<String, List<Apps.App>> e : f.entrySet()) { Model.Item i; if (e.getValue().size() == 1) i = m.app(e.getValue().get(0).key, q); else { i = m.item("folder", q); i.scope.own.put(S.icon_name, e.getKey()); for (Apps.App a : e.getValue()) { Model.Item k = m.app(a.key, q); i.kids.add(k); m.adopt(k, q, i); } } q = lay(h, i, q, n % cols, Math.max(0, y0 - 1 - n / cols)); n++; }
        h.replaced();
    }
    private static Model.Page lay(Home h, Model.Item i, Model.Page p, float x, float y) { float[] at = h.model.nearest(p, i, x, y); if (at == null) { Model.Page q = null; for (Model.Page z : h.model.pages) { z.cols = Math.round(z.scope.n(S.grid_cols)); z.rows = Math.round(z.scope.n(S.grid_rows)); if (at == null && z != p && (at = h.model.nearest(z, i, 0, 0)) != null) q = z; } if (q == null) { q = h.model.page(); q.cols = p.cols; q.rows = p.rows; h.model.pages.add(q); at = new float[]{0, 0}; } p = q; } h.model.adopt(i, p, null); h.model.put(i, p, at[0], at[1]); return p; }

    /** Простой режим: прежний стол лежит в файле и возвращается целиком. */
    static void easy(Home h, boolean on) {
        File f = new File(h.getFilesDir(), "easy.json"); Cfg c = h.cfg; if (!on) { String s = Files.text(f); h.before("easyoff"); if (s != null) { h.themes.restore(s); f.delete(); } c.set(c.root, S.easy_on, 0f); c.set(c.root, S.lock_on, 0f); h.every(); return; }
        h.themes.write(f, Json.write(h.model.write())); h.before("easy" + System.nanoTime()); Model m = h.model; m.commit(); Cfg.Scope r = c.root; Object[][] v = {{S.easy_on, 1f}, {S.grid_cols, 3f}, {S.grid_rows, 5f}, {S.icon_size, 78f}, {S.label_show, 1f}, {S.label_size, 17f}, {S.label_weight, 600f}, {S.label_lines, 2f}, {S.set_text, 130f}, {S.dock_show, 0f}, {S.clock_size, 76f}, {S.clock_weight, 500f}, {S.date_size, 22f}, {S.move_hold, 700f}, {S.easy_call, 0f}}; for (Object[] x : v) c.set(r, (Integer) x[0], x[1]);
        c.set(r, S.list_cols, 3f); c.list.own.put(S.icon_size, 72f); c.list.own.put(S.label_size, 16f); c.list.own.put(S.label_show, 1f); Model.Page p = m.page(); p.cols = 3; p.rows = 5; Model.Item clock = m.item("clock", p); clock.w = 3; clock.h = 2; clock.x = clock.y = 0; m.pages.clear(); m.pages.add(p); m.put(clock, p, 0, 0); c.set(r, S.page_home, 1f); int n = 0; for (String s : new String[]{"phone", "contacts", "messages", "camera", "gallery", "browser", "clock", "store", "settings"}) { String k = h.apps.roles.get(s); if (k == null) continue; Model.Item i = m.app(k, p); if (n < 9 && m.put(i, p, n % 3, 2 + n / 3)) n++; } c.set(r, S.lock_on, 1f); h.replaced();
    }
}
