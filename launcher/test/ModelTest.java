package dev.marocto.cleanhome;

import java.util.*;

/** Проверка ядра на компьютере: 60 000 случайных действий, ни один значок не теряется и не накладывается. */
public class ModelTest {
    static void check(boolean ok, String m) { if (!ok) throw new AssertionError(m); }
    static void solid(Model m) {
        for (Model.Page p : m.shown) { Set<String> used = new HashSet<>(); for (Model.Item i : p.items) if (i.on == p && m.solid(i)) for (float y = i.ey; y < i.ey + i.eh; y += .5f) for (float x = i.ex; x < i.ex + i.ew; x += .5f) {
            check(x >= 0 && y >= 0 && x < p.cols && y < p.rows, "вне сетки " + x + "," + y + " " + p.cols + "x" + p.rows); check(used.add(x + "," + y), "два элемента в одном месте"); } }
    }
    public static void main(String[] a) throws Exception {
        Cfg c = new Cfg(); Model m = new Model(c); Random r = new Random(7); int total = 0;
        for (int n = 0; n < 60; n++) { Model.Page p = m.pages.get(m.pages.size() - 1); if (n % 20 == 0 && n > 0) m.pages.add(p = m.page()); Model.Item i = m.app("app." + n, p); i.x = n % 20 % 4; i.y = n % 20 / 4; p.items.add(i); total++; }
        m.layout(); m.commit(); long t = System.nanoTime(); int undone = 0;
        for (int n = 0; n < 60000; n++) {
            int op = r.nextInt(100);
            if (n % 50 == 0) m.before("t" + n, n * 2000L);
            if (op < 60) { m.commit(); List<Model.Item> all = new ArrayList<>(); m.sweep(i -> { if (i.parent == null || i.parent.is("folder")) all.add(i); return true; }); Model.Item i = all.get(r.nextInt(all.size())); boolean toDock = r.nextInt(12) == 0; Model.Page p = toDock ? m.dock : m.pages.get(r.nextInt(m.pages.size())); if (toDock && p.items.size() >= p.cols * p.rows && i.page != p) continue; if (i.parent != null) i.w = i.h = 1; if (i.page != p || i.parent != null) { float w = i.w, h = i.h; if (toDock) i.w = i.h = 1; if (!m.put(i, p, r.nextInt(p.cols), r.nextInt(p.rows))) { i.w = w; i.h = h; } } else m.put(i, p, r.nextInt(p.cols), r.nextInt(p.rows)); }
            else if (op < 75) { m.commit(); List<Model.Item> all = new ArrayList<>(); m.sweep(i -> { if (i.icon()) all.add(i); return true; }); Model.Item i = all.get(r.nextInt(all.size())), on = all.get(r.nextInt(all.size())); if (i.parent != on && on.parent != i) m.merge(i, on, "Папка"); }
            else if (op < 90) { int k = new int[]{S.grid_cols, S.grid_rows, S.grid_gaps, S.grid_half, S.widget_over}[r.nextInt(5)]; c.set(c.root, k, Cfg.KIND[k] == 'b' ? (float) r.nextInt(2) : (float) (2 + r.nextInt(9))); }
            else if (op < 95) { String s = Json.write(m.write()); m.read(Json.object(s)); check(Json.write(m.write()).equals(s), "запись и чтение расходятся"); }
            else if (op < 98) { String s = m.undo(r.nextInt(3) == 0); if (s != null) { m.read(Json.object(s)); undone++; } }
            m.layout(); solid(m); check(m.count() == total, "потерялся значок на шаге " + n + ": " + m.count() + " из " + total);
        }
        System.out.printf("60000 действий, значков %d, отмен %d, %.1f с%n", m.count(), undone, (System.nanoTime() - t) / 1e9);
        // мусор вместо настроек: значения обрезаются, лишнее пропускается
        Cfg.Layer l = new Cfg.Layer(); l.read(Json.object("{\"grid.cols\":9999,\"icon.size\":\"big\",\"nope\":1,\"icon.shape\":\"zzz\",\"color.accent\":\"red\",\"wall.image\":\"images/../../x.png\",\"dots.show\":0,\"dock.fill\":\"#112233>#445566@30\"}"));
        check(l.get(S.grid_cols).equals(12f) && l.get(S.icon_size) == null && l.get(S.icon_shape) == null && l.get(S.color_accent) == null && l.get(S.wall_image) == null && l.get(S.dots_show).equals(0f) && l.get(S.dock_fill) != null, "мусор прошёл");
        for (String bad : new String[]{"", "{", "[1]", "{\"a\":}", "{\"a\":1}x", "{\"a\":NaN}", new String(new char[5000]).replace("\0", "[")}) try { Json.object(bad); throw new AssertionError("битый JSON принят: " + bad); } catch (Json.Bad e) { }
        for (float b : new float[]{0, .2f, .9f}) { Spring s = new Spring(0); s.to = 100; s.vel = 3000; int k = 0; while (s.step(1 / 90f, .35f, b, .1f) && ++k < 4000) check(!Float.isNaN(s.v) && Math.abs(s.v) < 5000, "пружина улетела"); check(s.v == 100, "пружина не дошла"); }
        System.out.println("мусор, битый JSON и пружины: порядок");
    }
}
