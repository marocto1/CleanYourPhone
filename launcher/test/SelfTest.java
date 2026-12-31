package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Picture;
import android.os.SystemClock;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Проверка на самом телефоне. В обычную сборку не входит: только build.py --test.
 *   keys 0 100   каждая настройка меняет картинку, а сброс возвращает прежнюю
 *   mix 60 7     случайные сочетания, в том числе крайние: стол рисуется и не падает
 *   looks        четыре стиля на пяти уровнях, светлые и тёмные
 *   bad          битые и злые темы: отказ, прежний вид цел
 *   pages        каждый экран настроек, выбор цвета, шрифта, действия и каждый вопрос: открыть и нарисовать целиком
 *   only K1 K2   спорные настройки ещё раз: снимок сначала должен дважды совпасть сам с собой, картинки до и после сохраняются
 *   view СТИЛЬ УРОВЕНЬ [list|panel|folder|menu]   показать на экране и оставить: для настоящего снимка. Вернуть стол: own
 *   flat ...     то же без шейдера стекла: чтобы его ошибка не закрывала остальные
 *   bg ИМЯ ...   то же самое в фоне: ответ ложится в test/ИМЯ.txt, связь с компьютером не нужна
 */
public final class SelfTest {
    private interface Job<T> { T on(Home h) throws Exception; }
    private static final int DESK = 0, LIST = 1, FOLDER = 2, MENU = 3, PANEL = 4; private static final String[] SCENE = {"стол", "список", "папка", "меню", "панель"};
    private static int scene;

    private static <T> T ui(Job<T> j) throws Exception { final Home h = Home.it; FutureTask<T> f = new FutureTask<>(() -> j.on(h)); Home.ui.post(f); try { return f.get(20, TimeUnit.SECONDS); } catch (java.util.concurrent.ExecutionException e) { throw e.getCause() instanceof Exception ? (Exception) e.getCause() : new Exception(e.getCause()); } }
    /** Ждём, пока стол перестанет двигаться, а фон и значки будут готовы. */
    private static void rest() throws Exception { int calm = 0; for (int n = 0; n < 160 && calm < 2; n++) { SystemClock.sleep(18); boolean ok = ui(h -> !h.back.busy() && !h.icons.busy() && !h.desk.isLayoutRequested() && h.desk.pos.v == h.desk.pos.to && h.desk.open.v == h.desk.open.to && h.desk.fold.v == h.desk.fold.to); calm = ok ? calm + 1 : 0; } }
    private static void go(int s) throws Exception {
        scene = s; ui(h -> { h.menu.close(); h.closeAll(); h.desk.closeAllNow(); h.desk.pos.jump(0);
            if (s == LIST) { h.desk.list(true); h.desk.open.jump(1); } if (s == FOLDER) { Board b = h.desk.pages.get(0); for (Board.Cell c : b.cells) if (c.item.is("folder")) { h.desk.openFolder(c.item, b, c); h.desk.fold.jump(1); break; } }
            if (s == MENU) for (Board.Cell c : h.desk.pages.get(0).cells) if (c.item.is("app")) { h.menu.show(h.desk.pages.get(0), c); break; } if (s == PANEL) h.panel.main(); h.desk.apply(); h.desk.wake(); return null; }); if (s >= MENU) SystemClock.sleep(260); rest();
    }
    /** Настоящая отрисовка видеочипом, в треть размера. */
    private static Bitmap shot() throws Exception { return ui(h -> { int w = h.root.getWidth() / 3, hh = h.root.getHeight() / 3; Picture p = new Picture(); Canvas c = p.beginRecording(w, hh); c.drawColor(0xFF102030); c.scale(1 / 3f, 1 / 3f); Glass.shader = false; try { h.root.draw(c); } finally { h.gfx.calm(); } p.endRecording(); Bitmap b = Bitmap.createBitmap(p, w, hh, Bitmap.Config.HARDWARE); return b.copy(Bitmap.Config.ARGB_8888, false); }); }
    private static int hash() throws Exception { Bitmap b = shot(); int[] p = new int[b.getWidth() * b.getHeight()]; b.getPixels(p, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight()); return Arrays.hashCode(p); }
    private static void save(String name) throws Exception { File d = new File(Home.it.getExternalFilesDir(null), "test"); d.mkdirs(); try (FileOutputStream o = new FileOutputStream(new File(d, name + ".png"))) { shot().compress(Bitmap.CompressFormat.PNG, 100, o); } }

    // ---------- пробный стол ----------
    private static final String TABLE = "{\"format\":1,\"base\":\"black\",\"settings\":{\"color.theme\":\"dark\",\"gfx.level\":\"high\",\"wall.kind\":\"art\",\"label.show\":true,\"dock.fill\":\"#336699\",\"dock.alpha\":70,\"search.show\":\"top\",\"grid.cols\":4,\"grid.rows\":7,\"page.home\":1,\"move.speed\":400,\"pages.bounce\":0,\"list.bounce\":0,\"folder.bounce\":0,\"icon.mono\":false,\"menu.fill\":\"#334455\",\"note.kind\":\"off\",\"lock.on\":false,\"tilt.power\":0},\"list\":{\"label.show\":true},\"folder\":{\"label.show\":true},"
        + "\"pages\":[{\"items\":[{\"type\":\"clock\",\"x\":0,\"y\":0,\"w\":4,\"h\":2},{\"type\":\"app\",\"app\":\"@settings\",\"x\":0,\"y\":2},{\"type\":\"app\",\"app\":\"@clock\",\"x\":1,\"y\":2},{\"type\":\"folder\",\"x\":2,\"y\":2,\"items\":[{\"type\":\"app\",\"app\":\"@camera\"},{\"type\":\"app\",\"app\":\"@gallery\"},{\"type\":\"app\",\"app\":\"@browser\"},{\"type\":\"app\",\"app\":\"@calendar\"},{\"type\":\"app\",\"app\":\"@phone\"}]},{\"type\":\"search\",\"x\":0,\"y\":3,\"w\":4,\"h\":1},"
        + "{\"type\":\"text\",\"x\":0,\"y\":4,\"w\":2,\"h\":1,\"settings\":{\"el.text\":\"Проба Text 12\"}},{\"type\":\"shape\",\"x\":2,\"y\":4,\"settings\":{\"el.fill\":\"#CC4422\"}},{\"type\":\"image\",\"x\":3,\"y\":4,\"settings\":{\"el.image\":\"images/selftest.png\"}},{\"type\":\"ring\",\"x\":0,\"y\":5,\"settings\":{\"el.value\":\"charge\"}},{\"type\":\"bar\",\"x\":1,\"y\":5,\"settings\":{\"el.value\":\"charge\"}},{\"type\":\"line\",\"x\":2,\"y\":5},{\"type\":\"button\",\"x\":3,\"y\":5,\"settings\":{\"el.text\":\"OK\"}},{\"type\":\"music\",\"x\":0,\"y\":6,\"w\":4,\"h\":1}]},{\"items\":[{\"type\":\"app\",\"app\":\"@settings\",\"x\":1,\"y\":1}]}],\"dockitems\":[{\"type\":\"app\",\"app\":\"@phone\",\"x\":0,\"y\":0},{\"type\":\"app\",\"app\":\"@messages\",\"x\":1,\"y\":0},{\"type\":\"app\",\"app\":\"@browser\",\"x\":2,\"y\":0},{\"type\":\"app\",\"app\":\"@camera\",\"x\":3,\"y\":0}]}";
    private static void table() throws Exception { ui(h -> { Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b); c.drawColor(0xFF22AA88); Paint p = new Paint(); p.setColor(0xFFFFDD00); c.drawCircle(30, 40, 22, p); File f = Home.file("images/selftest.png"); try (FileOutputStream o = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } Map<String, Object> m = Json.object(TABLE); if (flat) Json.map(m.get("settings")).put("gfx.shader", false); h.themes.resolve(m, null); h.themes.restore(Json.write(m)); return null; }); rest(); }

    private static File out(String name) { File d = new File(Home.it.getExternalFilesDir(null), "test"); d.mkdirs(); return new File(d, name + ".txt"); }
    private static void write(File f, String s) { try (FileOutputStream o = new FileOutputStream(f)) { o.write(s.getBytes("UTF-8")); } catch (java.io.IOException e) { } }
    private static volatile boolean busy; private static boolean flat;

    public static String run(String arg) throws Exception {
        final String[] w = arg.trim().split("\\s+");
        if (w[0].equals("probe")) { ui(h -> { h.closeAll(); new Probe(h).show(null); return null; }); return "проверка пошла"; }
        if (w[0].equals("level")) return ui(h -> { h.prefs.edit().putInt("level", Integer.parseInt(w[1])).commit(); h.gfx.cut = 0; h.gfx.apply(); h.back.again(); h.every(); return "уровень " + h.gfx.level + ", снято " + h.gfx.cut; });
        if (w[0].equals("gfx")) return ui(h -> "уровень " + h.gfx.level + ", снято " + h.gfx.cut + ", плохих " + h.gfx.slow + ", опоздало " + h.gfx.late + "/" + h.gfx.all + ", p90 " + h.gfx.part(.9f));
        if (w[0].equals("load")) { final int ms = Integer.parseInt(w[1]); final long till = SystemClock.uptimeMillis() + Integer.parseInt(w[2]) * 1000L; ui(h -> { android.view.Choreographer.getInstance().postFrameCallback(new android.view.Choreographer.FrameCallback() { @Override public void doFrame(long n) { long t = SystemClock.uptimeMillis(); while (SystemClock.uptimeMillis() - t < ms) { } h.desk.invalidate(); if (t < till) android.view.Choreographer.getInstance().postFrameCallback(this); } }); return null; }); return "нагрузка " + ms + " мс"; }
        if (w[0].equals("saver")) return ui(h -> { h.phone.saving = w[1].equals("on"); h.gfx.calm(); h.back.resume(); h.phone.sensors(); return "экономия для лаунчера: " + h.phone.saving; });
        if (w[0].equals("ask")) return ui(h -> { // три режима вопросов до готового текста; ответы хозяина возвращаются на место
            String keep = h.prefs.getString("ask", null); StringBuilder r = new StringBuilder(); try { for (String m : new String[]{"fast", "normal", "deep"}) { h.prefs.edit().putString("ask", "{}").commit(); Ask a = new Ask(h); own(Ask.class, "put", String.class, Object.class).invoke(a, "mode", m); Random rnd = new Random(7); int n = 0; boolean more = true;
                while (more && n < 300) { more = false; for (Object o : (List<?>) own(Ask.class, "line").invoke(a)) { Ask.Q q = (Ask.Q) o; if ((Boolean) own(Ask.class, "done", Ask.Q.class).invoke(a, q)) continue; List<Object> pick = new ArrayList<>(); String text = ""; if (q.opts.isEmpty()) text = "без розового"; else pick.add(q.opts.get(rnd.nextInt(q.opts.size())).id); own(Ask.class, "set", Ask.Q.class, List.class, String.class).invoke(a, q, pick, text); n++; more = true; break; } }
                h.prefs.edit().commit(); int saved = Json.map(Json.object(h.prefs.getString("ask", "{}")).get("answers")).size(); String t = (String) own(Ask.class, "build").invoke(a); r.append(m).append(": вопросов ").append(n).append(", сохранено ").append(saved).append(", текст ").append(t.length()).append(" букв, незаполненных мест ").append(t.contains("{{") ? 1 : 0).append("; "); if (m.equals("normal")) write(out("prompt"), t); } } finally { if (keep == null) h.prefs.edit().remove("ask").commit(); else h.prefs.edit().putString("ask", keep).commit(); } return r.toString(); });
        if (w[0].equals("photo")) { ui(h -> { h.closeAll(); h.panel.push("photo", true, l -> { }); h.panel.shelf.photo(w[1]); return null; }); return "фото"; }
        if (w[0].equals("lang")) { ui(h -> { h.language(w.length > 1 ? w[1] : ""); return null; }); return "язык"; }
        if (w[0].equals("gc")) { for (int i = 0; i < 3; i++) { Runtime.getRuntime().gc(); Thread.sleep(400); } return "gc"; }
        if (w[0].equals("heap")) { java.io.File f = new java.io.File(out("x").getParentFile(), "heap.hprof"); android.os.Debug.dumpHprofData(f.getPath()); return f.length() / 1024 + " КБ"; }
        if (w[0].equals("full")) { ui(h -> { h.prefs.edit().putBoolean("full", w[1].equals("true")).commit(); return null; }); return w[1]; }
        if (w[0].equals("prefs")) return ui(h -> String.valueOf(h.prefs.getAll()));
        if (w[0].equals("open")) { ui(h -> { h.closeAll(); for (String id : S.SECTIONS) if (id.equals(w[1])) { h.panel.rows.section(id, h.cfg.root, null); return null; } final java.lang.reflect.Method m = own(Shelf.class, w[1], android.widget.LinearLayout.class); h.panel.push(w[1], w.length > 2, l -> { try { m.invoke(h.panel.shelf, l); } catch (Exception e) { throw new IllegalStateException(e); } }); return null; }); return w[1]; }
        if (arg.trim().startsWith("bg ")) {
            final String[] q = arg.trim().split("\\s+", 3); if (busy) return "уже идёт"; busy = true; final File f = out(q[1]); write(f, "ИДЁТ");
            new Thread(() -> { String r; try { r = run(q[2]); } catch (Throwable e) { r = "сломалось: " + where(e); } write(f, "ГОТОВО " + q[2] + "\n" + r); busy = false; }, "selftest").start(); return "пошло";
        }
        flat = arg.trim().startsWith("flat "); String[] a = (flat ? arg.trim().substring(5) : arg.trim()).trim().split("\\s+"); if (Home.it == null) return "лаунчер не открыт"; final String was = ui(h -> { h.closeAll(); return Json.write(h.model.write()); }); long t = SystemClock.uptimeMillis(); String r; final boolean keep = a[0].equals("view") || a[0].equals("own");
        try { Desk.still = true; switch (a[0]) { case "keys": r = keys(Integer.parseInt(a[1]), Integer.parseInt(a[2])); break; case "mix": r = mix(Integer.parseInt(a[1]), Long.parseLong(a[2])); break; case "looks": r = looks(); break; case "bad": r = bad(); break; case "pages": r = pages(); break; case "only": r = only(a); break; case "view": { ui(h -> { Map<String, Object> m = Themes.copy(h.themes.style(a[1])); m.put("base", a[1]); Map<String, Object> q = new LinkedHashMap<>(); q.put("gfx.level", a[2]); if (a.length > 4) q.put("color.theme", a[4]); m.put("settings", q); for (String x : new String[]{"light", "dock", "list", "folder", "levels"}) m.remove(x); h.themes.resolve(m, null); h.themes.restore(Json.write(m)); return null; }); go(a.length > 3 ? a[3].equals("list") ? LIST : a[3].equals("panel") ? PANEL : a[3].equals("folder") ? FOLDER : a[3].equals("menu") ? MENU : DESK : DESK); return "показан " + a[1] + " " + a[2]; }
            case "own": { final String own = new String(Files.bytes(new java.io.FileInputStream(out("own")), 1 << 24), "UTF-8"); ui(h -> { h.themes.restore(own); h.save(true); return null; }); return "стол хозяина вернулся"; } default: r = "keys A B | mix N SEED | looks | bad | pages"; } }
        finally { Desk.still = false; if (!keep) ui(h -> { h.closeAll(); h.desk.closeAllNow(); h.themes.restore(was); h.save(true); Home.file("images/selftest.png").delete(); return null; }); }
        return r + "\nвремя " + (SystemClock.uptimeMillis() - t) / 1000 + " с";
    }

    // ---------- каждый экран ----------
    private interface Act { void on(Home h) throws Exception; }
    private static String where(Throwable e) { while (e instanceof java.lang.reflect.InvocationTargetException && e.getCause() != null) e = e.getCause(); String at = ""; for (StackTraceElement x : e.getStackTrace()) if (x.getClassName().startsWith("dev.marocto") && !x.getClassName().contains("SelfTest")) { at = " @ " + x.getFileName() + ":" + x.getLineNumber(); break; } return e.getClass().getSimpleName() + ": " + e.getMessage() + at; }
    private static void views(android.view.View v, List<android.view.View> l) { l.add(v); if (v instanceof android.view.ViewGroup) { android.view.ViewGroup g = (android.view.ViewGroup) v; for (int i = 0; i < g.getChildCount(); i++) views(g.getChildAt(i), l); } }
    private static int seen; private static final Set<String> cut = new LinkedHashSet<>(), wrong = new LinkedHashSet<>();
    /** Открыть, разложить и нарисовать за один заход, пока экран не показан: ошибка попадёт в отчёт, а не уронит лаунчер. */
    private static void look(String name, Act a) {
        seen++; try { ui(h -> { try {
            a.on(h); int w = h.root.getWidth(), hh = h.root.getHeight(); h.root.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(hh, android.view.View.MeasureSpec.EXACTLY)); h.root.layout(0, 0, w, hh);
            List<android.view.View> l = new ArrayList<>(); views(h.top, l); if (l.size() < 4) wrong.add(name + ": пустой экран");
            for (android.view.View v : l) {
                if (v instanceof android.widget.ScrollView && ((android.widget.ScrollView) v).getChildCount() > 0) { android.view.View c = ((android.widget.ScrollView) v).getChildAt(0); Picture p = new Picture(); c.draw(p.beginRecording(Math.max(1, c.getWidth()), Math.max(1, c.getHeight()))); p.endRecording(); }
                if (v instanceof android.widget.TextView && v.isShown()) { android.widget.TextView t = (android.widget.TextView) v; android.text.Layout y = t.getLayout(); if (y != null && y.getLineCount() > 0 && y.getEllipsisCount(y.getLineCount() - 1) > 0) cut.add(name + ": " + t.getText()); }
            }
        } catch (Throwable e) { wrong.add(name + ": " + where(e)); } finally { try { for (int i = 0; i < h.top.getChildCount(); i++) { List<android.view.View> in = new ArrayList<>(); views(h.top.getChildAt(i), in); for (android.view.View v : in) if (v instanceof android.widget.ScrollView) { h.top.getChildAt(i).setVisibility(android.view.View.GONE); break; } } h.closeAll(); } catch (Throwable e) { wrong.add(name + ", закрытие: " + where(e)); } } return null; }); } catch (Throwable e) { wrong.add(name + ": " + where(e)); }
    }
    private static java.lang.reflect.Method own(Class<?> c, String n, Class<?>... p) throws Exception { java.lang.reflect.Method m = c.getDeclaredMethod(n, p); m.setAccessible(true); return m; }
    private static String pages() throws Exception {
        seen = 0; cut.clear(); wrong.clear(); table(); go(DESK); final Class<?> L = android.widget.LinearLayout.class; final boolean full = ui(h -> h.panel.all());
        for (final boolean f : new boolean[]{false, true}) { ui(h -> { h.prefs.edit().putBoolean("full", f).commit(); return null; }); look("главная, полный=" + f, h -> h.panel.main()); } ui(h -> { h.prefs.edit().putBoolean("full", full).commit(); return null; });
        for (java.lang.reflect.Method m : Shelf.class.getDeclaredMethods()) { if (m.getParameterTypes().length != 1 || m.getParameterTypes()[0] != L || m.getReturnType() != void.class || m.isSynthetic() || m.getName().contains("$")) continue; m.setAccessible(true); final Throwable[] bad = {null}; look("экран " + m.getName(), h -> { h.panel.push("Проба", false, l -> { try { m.invoke(h.panel.shelf, l); } catch (Exception e) { bad[0] = e; } }); if (bad[0] != null) throw new Exception(bad[0].getCause() == null ? bad[0] : bad[0].getCause()); }); }
        for (final String id : S.SECTIONS) { look("раздел " + id, h -> h.panel.rows.section(id, id.equals("elem") ? h.model.pages.get(0).items.get(0).scope : h.cfg.root, null)); }
        int items = ui(h -> h.model.pages.get(0).items.size()); for (int i = 0; i < items; i++) { final int n = i; look("вещь " + ui(h -> h.model.pages.get(0).items.get(n).type), h -> h.panel.edit("item", h.model.pages.get(0).items.get(n))); }
        for (int k = 0; k < S.COUNT; k++) { final int q = k; if (Cfg.KIND[k] == 'c') for (final String v : new String[]{null, "#80112233>accent/40@45"}) look("цвет " + Cfg.KEY[k] + (v == null ? "" : ", переход"), h -> { Cfg.Scope s = place(h, q) == null ? h.model.pages.get(0).items.get(0).scope : place(h, q); Object old = s == h.cfg.root ? h.cfg.user.get(q) : s.own.get(q); if (v != null) h.cfg.set(s, q, v); try { h.panel.push("Проба", false, l -> { }); h.panel.rows.color(s, q); } finally { if (v != null) h.cfg.set(s, q, old); } });
            if (Cfg.KIND[k] == 'f') look("шрифт " + Cfg.KEY[k], h -> h.panel.push("Проба", false, l -> { try { own(Rows.class, "fonts", L, Cfg.Scope.class, int.class).invoke(h.panel.rows, l, place(h, q) == null ? h.cfg.root : place(h, q), q); } catch (Exception e) { throw new IllegalStateException(where(e)); } })); }
        look("выбор действия", h -> h.panel.rows.action("Проба", "", v -> { })); look("выбор приложения", h -> h.panel.rows.app("Проба", v -> { })); look("выбор приложений", h -> h.panel.rows.apps("Проба", new HashSet<>(), () -> { }));
        look("вопросы: начало", h -> new Ask(h).start()); java.lang.reflect.Field all = Ask.class.getDeclaredField("ALL"); all.setAccessible(true); for (final Object q : new ArrayList<Object>((List<?>) all.get(null))) look("вопрос " + field(q, "id"), h -> { Ask a = new Ask(h); try { own(Ask.class, "ask", q.getClass()).invoke(a, q); } catch (java.lang.reflect.InvocationTargetException e) { throw new Exception(e.getCause()); } });
        for (final String m : new String[]{"topics", "sum", "text"}) look("вопросы: " + m, h -> { Ask k = new Ask(h); k.start(); own(Ask.class, m).invoke(k); });
        StringBuilder b = new StringBuilder("экранов: " + seen + "\nс ошибкой: " + wrong.size() + "\n"); for (String x : wrong) b.append("  ").append(x).append('\n'); b.append("обрезанный текст: ").append(cut.size()).append('\n'); for (String x : cut) b.append("  ").append(x).append('\n'); return b.toString();
    }
    private static Object field(Object o, String n) { try { java.lang.reflect.Field f = o.getClass().getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (Exception e) { return "?"; } }

    // ---------- каждая настройка ----------
    private static List<Object> values(int k, Cfg.Scope s) {
        List<Object> l = new ArrayList<>(); switch (Cfg.KIND[k]) {
            case 'b': l.add(s.n(k) == 0 ? 1f : 0f); break; case 'n': l.add(Cfg.MAX[k]); l.add(Cfg.MIN[k]); l.add((Cfg.MIN[k] + Cfg.MAX[k]) / 2); break; case 'e': for (int i = 0; i < S.ENUMS[Cfg.ENUM[k]].length - 1; i++) if (i != s.e(k)) l.add((float) i); break;
            case 'c': l.add("#FF00FF"); l.add("#00FF66"); break; case 'f': l.add("serif"); l.add("monospace"); break; case 'p': l.add("images/selftest.png"); break; case 'a': break; default: l.add(k == S.date_pattern ? "yyyy" : k == S.menu_items ? "remove" : "Проба"); l.add("info,edit"); }
        return l;
    }
    private static Cfg.Scope place(Home h, int k) { String s = Cfg.SCOPES[k]; return s.indexOf('L') >= 0 ? h.cfg.root : s.indexOf('F') >= 0 ? h.cfg.folder : s.indexOf('D') >= 0 ? h.cfg.dock : s.indexOf('A') >= 0 ? h.cfg.list : null; }
    private static void put(int k, Object v) throws Exception { ui(h -> { Cfg.Scope p = place(h, k); if (p != null) h.cfg.set(p, k, v); else for (Model.Item i : h.model.pages.get(0).items) if (Cfg.shown(i.scope, k) || i.is("text") || i.is("shape") || i.is("image") || i.is("button")) h.cfg.set(i.scope, k, v); h.every(); return null; }); rest(); }
    /** Условие вида «fx.kind!=none»: чтобы настройка была видна, сначала выполняем его. */
    private static void need(int k, Set<Integer> done) throws Exception {
        String c = Cfg.COND[k]; if (c.isEmpty()) return; for (String one : c.split("&")) { String[] p = one.split("!=|=|>"); int q = Cfg.index(p[0]); if (q < 0 || !done.add(q)) continue; need(q, done); final Object v; if (one.contains("!=")) { final int not = Cfg.KIND[q] == 'e' ? Cfg.option(q, p[1]) : 0; Object now = ui(h -> place(h, q) == null ? null : place(h, q).raw(q)); if (Cfg.KIND[q] == 'e') { if (now instanceof Float && ((Float) now).intValue() != not) continue; v = (float) (not == 0 ? 1 : 0); } else v = Cfg.KIND[q] == 'p' ? "images/selftest.png" : Cfg.KIND[q] == 'c' ? "#FF00FF" : (Object) 1f; } else if (one.contains(">")) v = Math.min(Cfg.MAX[q], Math.max(Float.parseFloat(p[1]) + 1, Cfg.MAX[q] * .4f)); else { String w = p[1].split("/")[0]; v = Cfg.KIND[q] == 'e' ? (Object) (float) Cfg.option(q, w) : Cfg.KIND[q] == 'b' ? (Object) Float.parseFloat(w) : w; } put(q, v); }
    }
    private static int first(int k) { String n = Cfg.KEY[k]; return n.startsWith("list.") || n.startsWith("stext.") ? LIST : n.startsWith("fopen.") || n.startsWith("ftitle.") ? FOLDER : n.startsWith("menu.") || n.startsWith("mtext.") ? MENU : n.startsWith("set.") ? PANEL : DESK; }
    /** Снимок, который не меняется сам по себе: иначе чужое движение сойдёт за действие настройки. */
    private static int calm() throws Exception { int a = hash(); for (int i = 0; i < 8; i++) { SystemClock.sleep(60); int b = hash(); if (a == b) return a; a = b; } throw new Exception("картинка не успокаивается"); }
    private static String only(String[] a) throws Exception {
        StringBuilder o = new StringBuilder(); for (int i = 1; i < a.length; i++) { final int k = Cfg.index(a[i]); if (k < 0) { o.append(a[i]).append(": нет такой\n"); continue; } write(out("key"), k + " " + a[i]); table(); go(DESK); String seen = "", err = ""; try {
            need(k, new HashSet<>()); if (k == S.icon_tint) put(S.icon_tintpower, 80f); List<Object> vs = ui(h -> values(k, place(h, k) == null ? h.cfg.root : place(h, k))); final Object old = ui(h -> { Cfg.Scope p = place(h, k); return p == null ? null : p == h.cfg.root ? h.cfg.user.get(k) : p.own.get(k); });
            for (int sc : new int[]{DESK, LIST, FOLDER, MENU, PANEL}) { go(sc); int base = calm(); if (first(k) == sc) save("only-" + a[i] + "-a"); for (Object v : vs) { put(k, v); if (sc >= MENU) go(sc); if (calm() != base) { seen += " " + sc + "=" + v; save("only-" + a[i] + "-b"); put(k, old); if (sc >= MENU) go(sc); if (calm() != base) seen += "(не вернулось)"; break; } } put(k, old); }
        } catch (Exception e) { err = " ошибка " + where(e); } o.append(a[i]).append(seen.isEmpty() ? ": не видно" : ": видно" + seen).append(err).append('\n'); }
        return o.toString();
    }
    private static String keys(int from, int to) throws Exception {
        StringBuilder dead = new StringBuilder(), slow = new StringBuilder(), stuck = new StringBuilder(); int good = 0, dn = 0; table(); go(DESK);
        for (int k = from; k < Math.min(to, S.COUNT); k++) {
            if (Cfg.KIND[k] == 'a' || k == S.wall_video || k == S.gfx_level || flat && k == S.gfx_shader) { dead.append(Cfg.KEY[k]).append(' '); dn++; continue; } write(out("key"), k + " " + Cfg.KEY[k]); Set<Integer> done = new HashSet<>(); String err = null; boolean ok = false, back = true; try {
                need(k, done); final int kk = k; List<Object> vs = ui(h -> values(kk, place(h, kk) == null ? h.cfg.root : place(h, kk))); Object old = ui(h -> place(h, kk) == null ? null : place(h, kk).own.get(kk) != null || place(h, kk) != h.cfg.root ? place(h, kk).own.get(kk) : h.cfg.user.get(kk));
                int[] order = {first(k), DESK, LIST, FOLDER, MENU}; for (int n = 0; n < order.length && !ok; n++) { if (n > 0 && order[n] == order[0]) continue; if (scene != order[n]) go(order[n]); int base = hash(); for (Object v : vs) { put(k, v); if (scene >= MENU) go(scene); if (hash() != base) { ok = true; break; } } put(k, old); if (scene >= MENU) go(scene); if (ok) { int b = hash(); if (b != base) { rest(); back = hash() == base; } } }
            } catch (Exception e) { err = String.valueOf(e); }
            if (err != null) slow.append(Cfg.KEY[k]).append(": ").append(err).append('\n'); else if (ok) { good++; if (!back) stuck.append(Cfg.KEY[k]).append(' '); } else { dead.append(Cfg.KEY[k]).append(' '); dn++; } if (!done.isEmpty()) { int s = scene; table(); go(s); }
        }
        return "видно на картинке: " + good + "\nне видно (" + dn + "): " + dead + "\nсброс не вернул картинку: " + stuck + "\nошибки: " + slow;
    }

    // ---------- случайные сочетания ----------
    private static Object any(int k, Random r) { switch (Cfg.KIND[k]) { case 'n': { int q = r.nextInt(5); return q == 0 ? Cfg.MIN[k] : q == 1 ? Cfg.MAX[k] : (Object) (Cfg.MIN[k] + (Cfg.MAX[k] - Cfg.MIN[k]) * r.nextFloat()); } case 'b': return (float) r.nextInt(2); case 'e': return (float) r.nextInt(S.ENUMS[Cfg.ENUM[k]].length - 1); case 'c': return new String[]{"none", "accent/30", "text", "surface", String.format("#%06X", r.nextInt(0x1000000)), "#FF0000>#0000FF@30"}[r.nextInt(6)]; case 'f': return new String[]{"", "serif", "monospace", "nofont"}[r.nextInt(4)]; case 'p': return new String[]{"", "images/selftest.png", "images/none.png"}[r.nextInt(3)]; default: return null; } }
    private static String mix(int n, long seed) throws Exception {
        Random r = new Random(seed); StringBuilder bad = new StringBuilder(); int ok = 0; long worst = 0; table(); for (int i = 0; i < n; i++) {
            final Map<Integer, Object> set = new LinkedHashMap<>(); int m = 10 + r.nextInt(60); for (int j = 0; j < m; j++) { int k = r.nextInt(S.COUNT); if (k == S.lock_on || k == S.bars_status || k == S.bars_nav || k == S.gfx_level || flat && k == S.gfx_shader) continue; Object v = any(k, r); if (v != null) set.put(k, v); }
            try { ui(h -> { for (Map.Entry<Integer, Object> e : set.entrySet()) { Cfg.Scope p = place(h, e.getKey()); if (p != null) h.cfg.set(p, e.getKey(), e.getValue()); else for (Model.Item q : h.model.pages.get(0).items) h.cfg.set(q.scope, e.getKey(), e.getValue()); } h.every(); return null; }); go(r.nextInt(4)); long t = SystemClock.uptimeMillis(); shot(); worst = Math.max(worst, SystemClock.uptimeMillis() - t); ok++; } catch (Exception e) { StringBuilder s = new StringBuilder(); for (Map.Entry<Integer, Object> q : set.entrySet()) s.append(Cfg.KEY[q.getKey()]).append('=').append(q.getValue()).append(' '); android.util.Log.e(Home.LOG, "mix " + s, e); bad.append(i).append(": ").append(e).append('\n'); }
            table();
        }
        return "сочетаний без ошибок: " + ok + " из " + n + ", самая долгая отрисовка " + worst + " мс\n" + bad;
    }

    // ---------- стили на всех уровнях ----------
    private static String looks() throws Exception {
        StringBuilder s = new StringBuilder(); for (String id : Themes.STYLES) for (String lv : new String[]{"min", "low", "mid", "high", "ultra"}) for (String th : new String[]{"dark", "light"}) {
            if (th.equals("light") && !lv.equals("mid")) continue; try { ui(h -> { Map<String, Object> m = Themes.copy(h.themes.style(id)); m.put("base", id); Map<String, Object> q = new LinkedHashMap<>(); q.put("gfx.level", lv); q.put("color.theme", th); if (flat) q.put("gfx.shader", false); if (id.equals("soft") || id.equals("clean")) q.put("wall.kind", "art"); m.put("settings", q); m.remove("light"); m.remove("dock"); m.remove("list"); m.remove("folder"); m.remove("levels"); h.themes.resolve(m, null); h.themes.restore(Json.write(m)); return null; }); for (int g : new int[]{DESK, LIST}) { go(g); if (lv.equals("mid") || g == DESK) save(id + "-" + lv + "-" + th + "-" + g); } s.append(id).append(' ').append(lv).append(' ').append(th).append(" ок\n"); } catch (Exception e) { s.append(id).append(' ').append(lv).append(' ').append(e).append('\n'); } }
        return s.toString();
    }

    // ---------- битые темы ----------
    private static byte[] zip(Object... p) throws Exception { ByteArrayOutputStream b = new ByteArrayOutputStream(); try (ZipOutputStream z = new ZipOutputStream(b)) { for (int i = 0; i < p.length; i += 2) { z.putNextEntry(new ZipEntry((String) p[i])); z.write(p[i + 1] instanceof byte[] ? (byte[]) p[i + 1] : ((String) p[i + 1]).getBytes("UTF-8")); z.closeEntry(); } } return b.toByteArray(); }
    private static String bad() throws Exception {
        table(); final String before = ui(h -> Json.write(h.model.write())); StringBuilder s = new StringBuilder(); String good = "{\"format\":1,\"settings\":{\"color.accent\":\"#123456\"}}"; byte[] junk = new byte[4096]; new Random(3).nextBytes(junk); StringBuilder deep = new StringBuilder(); for (int i = 0; i < 9000; i++) deep.append("{\"a\":"); byte[] cut = Arrays.copyOf(zip("theme.json", good, "images/a.png", junk), 60);
        LinkedHashMap<String, byte[]> no = new LinkedHashMap<>(); no.put("пустой файл", new byte[0]); no.put("мусор", junk); no.put("обрезанный архив", cut); no.put("архив без theme.json", zip("images/a.png", junk)); no.put("выход из папки ../", zip("theme.json", good, "../../x.png", junk)); no.put("путь от корня", zip("theme.json", good, "/data/x.png", junk)); no.put("обратная черта", zip("theme.json", good, "images\\..\\x.png", junk)); no.put("битый JSON", zip("theme.json", "{\"a\":")); no.put("вложенность 9000", deep.toString().getBytes("UTF-8")); no.put("список вместо темы", "[1,2]".getBytes("UTF-8")); no.put("одни нули в JSON", zip("theme.json", new String(new char[7 << 20]).replace('\0', ' ')));
        int pass = 0; for (Map.Entry<String, byte[]> e : no.entrySet()) { String r; try { Themes.Pack p = Home.it.themes.open(new ByteArrayInputStream(e.getValue())); r = "ПРИНЯТА " + p.notes; } catch (Themes.Bad b) { r = "отказ: " + Home.words().getString(b.why); pass++; } catch (Throwable t) { r = "ПАДЕНИЕ " + t; } s.append(e.getKey()).append(" → ").append(r).append('\n'); }
        boolean same = ui(h -> Json.write(h.model.write())).equals(before); s.insert(0, "отказов " + pass + " из " + no.size() + ", прежний вид цел: " + same + "\n");
        // поддельные файлы внутри хорошей темы: файл выбрасывается, тема ставится
        Themes.Pack p = Home.it.themes.open(new ByteArrayInputStream(zip("theme.json", "{\"format\":1,\"settings\":{\"color.accent\":\"#123456\",\"grid.cols\":9999,\"nope\":1,\"icon.size\":\"x\"}}", "images/fake.png", junk, "run.exe", junk, "fonts/f.ttf", junk))); s.append("поддельные файлы: осталось ").append(p.files).append(", замечания: ").append(p.notes).append('\n');
        // 400 тем со случайно испорченными значениями
        Random r = new Random(5); int ok = 0; String[] junkv = {"null", "-1", "1e308", "\"\"", "[]", "{}", "true", "\"../../x\"", "\"#GG\"", "[[[]]]", "99999999999999999999"}; StringBuilder fell = new StringBuilder(); for (int i = 0; i < 400; i++) { String q = TABLE; for (int j = 0; j < 6; j++) { int c = q.indexOf(':', r.nextInt(q.length() - 1)); if (c < 0) continue; int z = c + 1; while (z < q.length() && ",}]".indexOf(q.charAt(z)) < 0) z++; if (z < q.length()) q = q.substring(0, c + 1) + junkv[r.nextInt(junkv.length)] + q.substring(z); } final String w = q; try { final Themes.Pack k; try { k = Home.it.themes.open(new ByteArrayInputStream(w.getBytes("UTF-8"))); } catch (Themes.Bad b) { ok++; continue; } ui(h -> { Map<String, Object> m = k.t; h.themes.resolve(m, null); h.themes.put(m, 31); h.model.layout(); h.desk.arrange(false); return null; }); if (i % 40 == 0) shot(); ok++; } catch (Throwable t) { if (fell.length() < 1500) { fell.append(where(t)).append(" ← ").append(w, 0, Math.min(160, w.length())).append('\n'); android.util.Log.e(Home.LOG, "bad " + w, t); } } }
        return s.append("испорченных тем без падений: ").append(ok).append(" из 400\n").append(fell).toString();
    }
}
