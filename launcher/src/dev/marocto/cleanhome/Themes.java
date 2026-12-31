package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Вид стола на диске: сохранение, готовые стили, файлы .cleantheme, возврат назад. Тема это данные, код в ней не выполняется. */
final class Themes {
    static final String[] STYLES = {"black", "soft", "clean", "glass"}; static final String CODE = "CLEANHOME1:", EXT = ".cleantheme"; static final long MAX_ZIP = 250L << 20, MAX_ALL = 500L << 20; static final int MAX_FILES = 600, MAX_JSON = 6 << 20;
    static final class Bad extends Exception { final int why; Bad(int why) { this.why = why; } }
    /** Прочитанная, но ещё не поставленная тема. */
    static final class Pack { Map<String, Object> t; File dir; final List<String> notes = new ArrayList<>(); Bitmap preview; int files; String name = ""; }

    private final Home h; private final File state, bak, copies, dir; private final ExecutorService disk = Executors.newSingleThreadExecutor(); private final Map<String, Map<String, Object>> styles = new HashMap<>(); private String lastSaved = ""; Map<String, Object> newer;
    Themes(Home h) { this.h = h; File f = h.getFilesDir(); state = new File(f, "state.json"); bak = new File(f, "state.bak"); copies = new File(f, "copies"); dir = new File(f, "themes"); copies.mkdirs(); dir.mkdirs(); }
    File state() { return state; } File folder() { return dir; }

    // ---------- сохранение ----------
    private static Map<String, Object> read(File f) { String s = Files.text(f); if (s == null) return null; try { return Json.object(s); } catch (Json.Bad e) { return null; } }
    void start(boolean broken) {
        Map<String, Object> m = null; if (!broken) { m = read(state); if (m == null) m = read(bak); } else keep("fell", Files.text(state)); if (m != null) { int f = (int) Json.num(m.get("format"), 1, 0, 1e6f); if (f != Model.FORMAT) keep("format" + f, Files.text(state)); }
        if (m == null) { m = new LinkedHashMap<>(); m.put("base", "black"); } load(m); if (broken) { h.model.readLayout(style("black")); } sweep();
    }
    /** Отмена, прежний вид и копия не снимают замок со скрытых приложений и не показывают их. */
    private void load(Map<String, Object> m) { boolean shut = h.panel != null && h.panel.shut(); Set<String> hid = shut ? new HashSet<>(h.model.hidden) : null; h.model.read(m); if (!known(h.cfg.base)) h.cfg.base = "black"; h.cfg.readStyle(style(h.cfg.base)); if (shut) { h.cfg.set(h.cfg.root, S.hidden_lock, 1f); h.model.hidden.addAll(hid); } }
    boolean known(String id) { return !style(id).isEmpty(); }
    Map<String, Object> style(String id) { Map<String, Object> m = styles.get(id); if (m != null) return m; m = new LinkedHashMap<>(); if (id.matches("[a-z]{2,20}")) try { m = Json.object(new String(Files.bytes(h.getAssets().open("styles/" + id + ".json"), MAX_JSON), "UTF-8")); } catch (IOException | Json.Bad e) { } styles.put(id, m); return m; }
    void save() { final String s = Json.write(h.model.write()); if (s.equals(lastSaved)) return; lastSaved = s; disk.execute(() -> write(s)); }
    void flush() { try { disk.submit(() -> { }).get(3, TimeUnit.SECONDS); } catch (Exception e) { } }
    /** Сначала новый файл целиком, потом замена: выключение телефона посреди записи вид не портит. */
    private void write(String s) { File t = new File(state.getPath() + ".new"); try (FileOutputStream o = new FileOutputStream(t)) { o.write(s.getBytes("UTF-8")); o.getFD().sync(); } catch (IOException e) { return; } if (state.exists()) { bak.delete(); state.renameTo(bak); } t.renameTo(state); }
    /** Прежний вид, к которому можно вернуться и после перезапуска. */
    void keep(String why, String s) { if (s == null || s.isEmpty()) return; try (OutputStream o = new FileOutputStream(new File(copies, System.currentTimeMillis() + "-" + why + ".json"))) { o.write(s.getBytes("UTF-8")); } catch (IOException e) { } List<File> l = kept(); for (int n = 10; n < l.size(); n++) l.get(n).delete(); }
    List<File> kept() { File[] l = copies.listFiles(); List<File> r = new ArrayList<>(l == null ? Collections.<File>emptyList() : Arrays.asList(l)); Collections.sort(r, (a, b) -> b.getName().compareTo(a.getName())); return r; }
    void back(File f) { Map<String, Object> m = read(f); if (m == null) { h.toast(R.string.theme_bad); return; } h.before("back"); load(m); h.replaced(); undoSnack(R.string.returned); }
    void restore(String s) { try { load(Json.object(s)); h.replaced(); } catch (Json.Bad e) { h.toast(R.string.theme_bad); } }
    private void undoSnack(int id) { h.snack(h.getString(id), h.getString(R.string.undo), () -> h.undo(false)); }
    /** Убрать картинки, на которые больше ничто не ссылается. */
    private void sweep() { disk.execute(() -> { StringBuilder b = new StringBuilder(); for (File f : new File[]{state, bak}) { String s = Files.text(f); if (s != null) b.append(s); } for (File f : kept()) { String s = Files.text(f); if (s != null) b.append(s); } File[] ms = h.getFilesDir().listFiles((d, n) -> n.startsWith("mode-") || n.equals("easy.json")); if (ms != null) for (File f : ms) { String s = Files.text(f); if (s != null) b.append(s); } String all = b.toString(); long old = System.currentTimeMillis() - 86400000L; File[] ds = Home.media().listFiles(); if (ds != null) for (File d : ds) { File[] l = d.listFiles(); if (l != null) for (File f : l) if (f.isFile() && f.lastModified() < old && !all.contains(d.getName() + "/" + f.getName())) f.delete(); } }); }

    // ---------- стили ----------
    private static final Set<String> MINE = new HashSet<>(Arrays.asList("gestures", "safe", "gfx", "easy", "sound", "menu"));
    /** Настройки поведения переживают смену вида: жесты, замок, графика, звук. */
    static boolean mine(int k) { String s = S.SECTIONS[Cfg.SECTION[k]]; return MINE.contains(s) && !Cfg.KEY[k].startsWith("menu.") && !Cfg.KEY[k].startsWith("mtext.") || k == S.move_off || k == S.move_vibe || k == S.set_text || k == S.search_keyboard || k == S.search_open || k == S.note_skip; }
    private Cfg.Layer mineOnly() { Cfg.Layer l = new Cfg.Layer(); for (int k = 0; k < S.COUNT; k++) if (mine(k) && h.cfg.user.get(k) != null) l.put(k, h.cfg.user.get(k)); return l; }
    void style(String id, boolean say) { if (!known(id)) { h.toast(R.string.theme_bad); return; } h.before("style"); Cfg.Layer m = mineOnly(); Cfg c = h.cfg; c.base = id; c.user.copy(m); c.userLight.clear(); c.levels.clear(); c.dock.own.clear(); c.list.own.clear(); c.folder.own.clear(); h.model.about.clear(); for (Model.Page p : h.model.pages) for (int k = 0; k < S.COUNT; k++) if (p.scope.own.get(k) != null && Cfg.KIND[k] != 'n') p.scope.own.put(k, null); c.readStyle(style(id)); h.replaced(); if (say) undoSnack(R.string.style_on); }
    /** Первый запуск: раскладка стиля с настоящими приложениями этого телефона. */
    void firstDesk() { Map<String, Object> m = copy(style(h.cfg.base)); resolve(m, null); h.model.readLayout(m); h.model.layout(); h.model.commit(); }
    @SuppressWarnings("unchecked") static Map<String, Object> copy(Map<String, Object> m) { try { return Json.object(Json.write(m)); } catch (Json.Bad e) { return new LinkedHashMap<>(); } }

    /** Роли и чужие имена приложений → приложения этого телефона. Чего нет, пропускаем. */
    void resolve(Map<String, Object> m, List<String> notes) {
        if (notes == null) { for (Object p : Json.list(m.get("pages"))) shift(Json.map(p), "items"); shift(m, "dockitems"); } int[] miss = {0}; for (Object p : Json.list(m.get("pages"))) items(Json.map(p), "items", miss); items(m, "dockitems", miss); Map<String, Object> ic = Json.map(m.get("icons")), out = new LinkedHashMap<>(); for (Map.Entry<String, Object> e : ic.entrySet()) { String k = h.apps.real(e.getKey()); if (k != null) out.put(k, e.getValue()); else if (e.getKey().matches("@[a-z_]{2,20}")) out.put(e.getKey(), e.getValue()); } if (!ic.isEmpty()) m.put("icons", out); // программы пока нет: значок подождёт её
        List<Object> hid = new ArrayList<>(); for (Object o : Json.list(m.get("hidden"))) if (o instanceof String) { String k = h.apps.real((String) o); if (k != null) hid.add(k); } if (m.containsKey("hidden")) m.put("hidden", hid); if (miss[0] > 0 && notes != null) notes.add(h.getString(R.string.n_apps, miss[0]));
    }
    /** Свои стили: программы нет на телефоне, значит следующие значки сдвигаются на её место. Чужие темы не трогаем: там место выбрал автор. */
    private void shift(Map<String, Object> m, String key) {
        List<Map<String, Object>> have = new ArrayList<>(); List<Map<String, Object>> all = new ArrayList<>(); for (Object o : Json.list(m.get(key))) { Map<String, Object> i = Json.map(o); if (!Json.str(i.get("type"), "app").equals("app") || !(i.get("x") instanceof Number) || !(i.get("y") instanceof Number)) continue; all.add(i); }
        java.util.Collections.sort(all, (a, b) -> { int y = Float.compare(((Number) a.get("y")).floatValue(), ((Number) b.get("y")).floatValue()); return y != 0 ? y : Float.compare(((Number) a.get("x")).floatValue(), ((Number) b.get("x")).floatValue()); });
        List<Object[]> at = new ArrayList<>(); for (Map<String, Object> i : all) { at.add(new Object[]{i.get("x"), i.get("y")}); if (h.apps.real(Json.str(i.get("app"), "")) != null) have.add(i); }
        if (have.size() < all.size()) for (int n = 0; n < have.size(); n++) { have.get(n).put("x", at.get(n)[0]); have.get(n).put("y", at.get(n)[1]); }
    }
    private void items(Map<String, Object> m, String key, int[] miss) { List<Object> out = new ArrayList<>(); for (Object o : Json.list(m.get(key))) { Map<String, Object> i = Json.map(o); if (Json.str(i.get("type"), "app").equals("app")) { String k = h.apps.real(Json.str(i.get("app"), "")); if (k == null) { miss[0]++; continue; } i.put("app", k); } if (i.containsKey("items")) { items(i, "items", miss); if (Json.list(i.get("items")).isEmpty() && !"custom".equals(i.get("type"))) continue; } out.add(i); } if (m.containsKey(key)) m.put(key, out); }

    // ---------- чтение чужой темы ----------
    Pack open(InputStream in) throws Bad {
        java.io.PushbackInputStream i = new java.io.PushbackInputStream(in, 4); byte[] b = new byte[2]; try { int n = i.read(b); if (n < 2) throw new Bad(R.string.theme_bad); i.unread(b, 0, n); if (b[0] == 'P' && b[1] == 'K') return zip(i); return text(new String(Files.bytes(i, MAX_JSON), "UTF-8")); } catch (IOException e) { throw new Bad("big".equals(e.getMessage()) ? R.string.theme_big : R.string.theme_bad); }
    }
    /** Код темы или просто ответ ИИ, где внутри есть { … }. */
    Pack text(String s) throws Bad {
        s = s.trim(); int c = s.indexOf(CODE); if (c >= 0) { try { String q = s.substring(c + CODE.length()).replaceAll("[^A-Za-z0-9_=-]", ""); s = new String(Files.bytes(new InflaterInputStream(new ByteArrayInputStream(Base64.decode(q, Base64.URL_SAFE))), MAX_JSON), "UTF-8"); } catch (IOException | RuntimeException e) { throw new Bad(R.string.code_bad); } } int a = s.indexOf('{'), z = s.lastIndexOf('}'); if (a < 0 || z < a) throw new Bad(R.string.code_bad); Pack p = new Pack(); try { p.t = Json.object(s.substring(a, z + 1)); } catch (Json.Bad e) { throw new Bad(R.string.theme_json); } look(p); return p;
    }
    private Pack zip(InputStream in) throws Bad {
        Pack p = new Pack(); p.dir = new File(h.getCacheDir(), "in" + System.nanoTime()); p.dir.mkdirs(); long all = 0; int n = 0; try (ZipInputStream z = new ZipInputStream(in)) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                String name = e.getName(); if (e.isDirectory()) { if (name.contains("..") || name.startsWith("/")) throw new Bad(R.string.theme_path); continue; } if (++n > MAX_FILES) throw new Bad(R.string.theme_big); if (name.contains("..") || name.startsWith("/") || name.contains("\\") || name.contains(":")) throw new Bad(R.string.theme_path);
                if (name.equals("theme.json")) { p.t = Json.object(new String(all(z, MAX_JSON), "UTF-8")); continue; } if (name.matches("preview\\.(webp|png|jpg)")) { byte[] b = all(z, 12 << 20); BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeByteArray(b, 0, b.length, o); if ((long) o.outWidth * o.outHeight < 20_000_000L) { o.inJustDecodeBounds = false; o.inSampleSize = Math.max(1, o.outHeight / 900); p.preview = BitmapFactory.decodeByteArray(b, 0, b.length, o); } continue; }
                if (name.matches("wallpaper\\.[a-z0-9]{2,5}")) name = "images/" + name; if (!Cfg.safePath(name)) { p.notes.add(h.getString(R.string.n_skip, name.length() > 60 ? name.substring(0, 60) : name)); continue; }
                File f = new File(p.dir, name); if (!f.getCanonicalPath().startsWith(p.dir.getCanonicalPath() + File.separator)) throw new Bad(R.string.theme_path); f.getParentFile().mkdirs(); try (OutputStream o = new FileOutputStream(f)) { byte[] b = new byte[65536]; for (int q; (q = z.read(b)) > 0; ) { all += q; if (all > MAX_ALL) throw new Bad(R.string.theme_big); o.write(b, 0, q); } } p.files++;
            }
        } catch (Json.Bad e) { Files.wipe(p.dir); throw new Bad(R.string.theme_json); } catch (IOException | IllegalArgumentException e) { Files.wipe(p.dir); throw new Bad("big".equals(e.getMessage()) ? R.string.theme_big : R.string.theme_bad); } catch (Bad e) { Files.wipe(p.dir); throw e; }
        if (p.t == null) { Files.wipe(p.dir); throw new Bad(R.string.theme_none); } files(p); look(p); return p;
    }
    private static byte[] all(ZipInputStream z, long max) throws IOException { java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); Files.copy(z, o, max); return o.toByteArray(); }
    /** Каждый файл должен быть тем, чем назвался, и посильным для телефона. */
    private void files(Pack p) {
        File[] ds = p.dir.listFiles(); if (ds == null) return; for (File d : ds) { List<File> l = new ArrayList<>(); list(d, l); for (File f : l) { String k = Files.kind(f), want = Files.folder(k), at = d.getName(), n = path(p.dir, f); if (at.equals("icons")) at = "images"; boolean ok = want.equals(at) || at.equals("video") && (k.equals("gif") || k.equals("webp") || want.equals("images")) || at.equals("images") && want.equals("video") && f.getName().startsWith("wallpaper"); if (ok && want.equals("images")) { BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true; BitmapFactory.decodeFile(f.getPath(), o); long px = (long) o.outWidth * o.outHeight; if (px <= 0 || px > Pics.MAX_PIXELS) ok = false; } if (ok && want.equals("video")) { int[] v = Video.check(f.getPath()); if (v == null || v[2] == 0) ok = false; } if (!ok) { f.delete(); p.files--; p.notes.add(h.getString(R.string.n_file, n)); } } }
    }
    private static void list(File d, List<File> to) { File[] l = d.listFiles(); if (l != null) for (File f : l) if (f.isDirectory()) list(f, to); else to.add(f); } private static String path(File root, File f) { return f.getPath().substring(root.getPath().length() + 1).replace(File.separatorChar, '/'); }
    /** Что в теме незнакомого или лишнего: говорим прямо, а не ставим молча. */
    private void look(Pack p) {
        if (Json.num(p.t.get("format"), 1, 0, 1e6f) > Model.FORMAT) p.notes.add(h.getString(R.string.n_newer)); Map<String, Object> ab = Json.map(p.t.get("about")); p.name = Json.str(ab.get("name"), h.getString(R.string.theme)); if (p.name.length() > 60) p.name = p.name.substring(0, 60); int[] bad = {0, 0}; String[] first = {""};
        check(Json.map(p.t.get("settings")), bad, first); for (String g : new String[]{"light", "dock", "list", "folder"}) check(Json.map(p.t.get(g)), bad, first); for (Object l : Json.map(p.t.get("levels")).values()) check(Json.map(l), bad, first); for (Object q : Json.list(p.t.get("pages"))) { check(Json.map(Json.map(q).get("settings")), bad, first); checkItems(Json.map(q).get("items"), bad, first); }
        if (bad[0] > 0) p.notes.add(h.getString(R.string.n_keys, bad[0], first[0])); if (!known(Json.str(p.t.get("base"), "black"))) p.t.put("base", "black"); int miss = 0; for (String f : refs(p.t)) if (!(p.dir != null && new File(p.dir, f).isFile()) && !Home.file(f).isFile()) miss++; if (miss > 0) p.notes.add(h.getString(R.string.n_miss, miss));
        Map<String, Object> s = Json.map(p.t.get("settings")); if ("video".equals(s.get("wall.kind")) && !h.gfx.video()) p.notes.add(h.getString(R.string.n_video)); if (h.gfx.level < 2 && (s.toString().contains("glass") || s.toString().contains("frost"))) p.notes.add(h.getString(R.string.n_glass)); if (h.gfx.level < 1 && s.containsKey("fx.kind") && !"none".equals(s.get("fx.kind"))) p.notes.add(h.getString(R.string.n_parts));
    }
    private void checkItems(Object l, int[] bad, String[] first) { for (Object i : Json.list(l)) { check(Json.map(Json.map(i).get("settings")), bad, first); check(Json.map(Json.map(i).get("inside")), bad, first); checkItems(Json.map(i).get("items"), bad, first); } }
    private static void check(Map<String, Object> m, int[] bad, String[] first) { for (Map.Entry<String, Object> e : m.entrySet()) { int k = Cfg.index(e.getKey()); Object v = k < 0 ? null : Cfg.clean(k, e.getValue()); boolean cut = v instanceof Float && Cfg.KIND[k] == 'n' && Math.abs((Float) v - ((Number) e.getValue()).floatValue()) > .001f; if (v == null || cut) { bad[0]++; if (first[0].isEmpty()) first[0] = e.getKey(); } } }
    /** Все файлы, на которые ссылается тема. */
    static Set<String> refs(Object o) { Set<String> s = new LinkedHashSet<>(); refs(o, s); return s; } private static void refs(Object o, Set<String> s) { if (o instanceof String) { for (String x : ((String) o).split(",")) if (Cfg.safePath(x.trim())) s.add(x.trim()); } else if (o instanceof Map) for (Object v : ((Map<?, ?>) o).values()) refs(v, s); else if (o instanceof List) for (Object v : (List<?>) o) refs(v, s); }
    private static Object swap(Object o, Map<String, String> m) { if (o instanceof String) { String s = (String) o; if (m.containsKey(s)) return m.get(s); if (s.indexOf(',') > 0) { StringBuilder b = new StringBuilder(); for (String x : s.split(",")) { if (b.length() > 0) b.append(','); String y = m.get(x.trim()); b.append(y == null ? x : y); } return b.toString(); } return s; } if (o instanceof Map) { Map<String, Object> r = new LinkedHashMap<>(); for (Map.Entry<String, Object> e : Json.map(o).entrySet()) r.put(e.getKey(), swap(e.getValue(), m)); return r; } if (o instanceof List) { List<Object> r = new ArrayList<>(); for (Object v : (List<?>) o) r.add(swap(v, m)); return r; } return o; }

    // ---------- установка ----------
    static final int COLORS = 1, ICONS = 2, PICTURES = 4, LAYOUT = 8, REST = 16, LOOK = COLORS | ICONS | PICTURES | REST;
    static int part(int k) { String s = S.SECTIONS[Cfg.SECTION[k]]; if (s.equals("grid") || k == S.dock_count || k == S.dock_rows || k == S.dock_pages) return LAYOUT; if (Cfg.KIND[k] == 'p' || s.equals("wall")) return PICTURES; if (s.equals("icons") || s.equals("labels")) return ICONS; return Cfg.KIND[k] == 'c' || s.equals("color") ? COLORS : REST; }
    void install(Pack p, int parts) {
        Map<String, String> moved = new HashMap<>(); if (p.dir != null) { List<File> l = new ArrayList<>(); list(p.dir, l); for (File f : l) { String n = path(p.dir, f), to = n; File t = Home.file(to); if (t.exists() && !Files.hash(t).equals(Files.hash(f))) { int dot = n.lastIndexOf('.'); to = n.substring(0, dot) + "-" + Files.hash(f) + n.substring(dot); moved.put(n, to); t = Home.file(to); } t.getParentFile().mkdirs(); if (!t.exists()) { if (!f.renameTo(t)) try (InputStream i = new FileInputStream(f); OutputStream o = new FileOutputStream(t)) { Files.copy(i, o, MAX_ALL); } catch (IOException e) { } } t.setLastModified(System.currentTimeMillis()); } Files.wipe(p.dir); }
        Map<String, Object> t = Json.map(moved.isEmpty() ? p.t : swap(p.t, moved)); resolve(t, null); keep("theme", Json.write(h.model.write())); h.before("theme" + System.nanoTime()); Pics.clear(); Look.forget(); Anim.forget(); put(t, parts); h.replaced(); undoSnack(R.string.theme_on);
    }
    void put(Map<String, Object> t, int parts) {
        Cfg c = h.cfg; Model m = h.model; boolean full = (parts & LOOK) == LOOK; if (full) { Cfg.Layer my = mineOnly(); c.base = Json.str(t.get("base"), "black"); c.read(t); for (int k = 0; k < S.COUNT; k++) if (mine(k)) { if (my.get(k) != null) c.user.put(k, my.get(k)); else if (S.SECTIONS[Cfg.SECTION[k]].equals("safe") || S.SECTIONS[Cfg.SECTION[k]].equals("easy") || S.SECTIONS[Cfg.SECTION[k]].equals("gfx")) c.user.put(k, null); } if ((parts & LAYOUT) == 0) strip(c.user, LAYOUT); c.readStyle(style(c.base)); }
        else { Cfg q = new Cfg(); q.readStyle(style(Json.str(t.get("base"), "black"))); q.read(t); q.setLevel(2); for (int k = 0; k < S.COUNT; k++) if ((parts & part(k)) != 0 && !mine(k)) { Object v = q.user.get(k); if (v == null) v = q.style.get(k); if (v != null) c.user.put(k, v); Object l = q.userLight.get(k); if (l != null) c.userLight.put(k, l); for (Cfg.Scope[] pair : new Cfg.Scope[][]{{q.dock, c.dock}, {q.list, c.list}, {q.folder, c.folder}}) { Object o = pair[0].own.get(k); if (o != null) pair[1].own.put(k, o); } } c.setLevel(c.level); }
        if ((parts & ICONS) != 0) { if (full) for (Cfg.Layer l : m.apps.values()) l.clear(); m.readIcons(Json.map(t.get("icons"))); } m.about = Json.map(t.get("about"));
        if ((parts & LAYOUT) != 0 && t.containsKey("pages")) { m.readLayout(t); if (t.containsKey("hidden")) { m.hidden.clear(); for (Object o : Json.list(t.get("hidden"))) m.hidden.add((String) o); } if (t.containsKey("groups")) m.groups = Json.list(t.get("groups")); }
        else if ((parts & PICTURES) != 0) deco(t, full);
    }
    private static void strip(Cfg.Layer l, int part) { for (int k = 0; k < S.COUNT; k++) if (part(k) == part) l.put(k, null); }
    /** Украшения темы ложатся на стол, значки хозяина остаются на своих местах. */
    private void deco(Map<String, Object> t, boolean full) {
        Model m = h.model; for (Model.Page p : m.pages) { java.util.Iterator<Model.Item> it = p.items.iterator(); while (it.hasNext()) if (it.next().deco) it.remove(); if (full) for (int k = 0; k < S.COUNT; k++) if (part(k) != LAYOUT) p.scope.own.put(k, null); } List<Object> ps = Json.list(t.get("pages")); int[] n = {0};
        for (int i = 0; i < ps.size() && i < m.pages.size(); i++) { Model.Page p = m.pages.get(i); Map<String, Object> pm = Json.map(ps.get(i)); Cfg.Layer l = new Cfg.Layer(); l.read(Json.map(pm.get("settings"))); for (int k = 0; k < S.COUNT; k++) if (l.get(k) != null && part(k) != LAYOUT) p.scope.own.put(k, l.get(k)); List<Model.Item> add = new ArrayList<>(); for (Object o : Json.list(pm.get("items"))) { Map<String, Object> im = Json.map(o); if (!Json.flag(im.get("deco"), false) || !Json.flag(im.get("free"), false)) continue; Model.Item x = m.read(im, p, null, 0, n); if (x != null) add.add(x); } p.items.addAll(0, add); }
        for (Object o : ps) for (Object q : Json.list(Json.map(o).get("items"))) { Map<String, Object> im = Json.map(q); if (!"clock".equals(im.get("type"))) continue; for (Model.Page p : m.pages) for (Model.Item i : p.items) if (i.is("clock")) { i.scope.own.clear(); i.scope.own.read(Json.map(im.get("settings"))); } return; }
    }

    // ---------- из файла, по ссылке из другого приложения, из буфера ----------
    void from(Uri u) { h.toast(R.string.reading); new Thread(() -> { Pack p = null; int why = R.string.theme_bad; try (InputStream i = h.getContentResolver().openInputStream(u)) { p = open(i); } catch (Bad e) { why = e.why; } catch (Exception e) { } final Pack q = p; final int w = why; Home.ui.post(() -> { if (q == null) fail(w); else h.panel.preview(q); }); }, "theme").start(); }
    void fail(int why) { Ui.say(h, h.getString(R.string.theme_no), h.getString(why)); }
    /** Только вид из сохранённой темы, без раскладки: так переключаются режимы. */
    void wear(String name) { File f = new File(dir, new File(name).getName()); try (InputStream i = new FileInputStream(f)) { install(open(i), LOOK); } catch (Bad | IOException e) { h.toast(R.string.theme_bad); } }
    void write(File f, String s) { try (OutputStream o = new FileOutputStream(f)) { o.write(s.getBytes("UTF-8")); } catch (IOException e) { h.toast(R.string.save_no); } }
    void use(String name) { File f = new File(dir, new File(name).getName()); try (InputStream i = new FileInputStream(f)) { install(open(i), LOOK | LAYOUT); } catch (Bad | IOException e) { h.toast(R.string.theme_bad); } }
    List<File> mine() { File[] l = dir.listFiles((d, n) -> n.endsWith(EXT)); List<File> r = new ArrayList<>(l == null ? Collections.<File>emptyList() : Arrays.asList(l)); Collections.sort(r, (a, b) -> Long.compare(b.lastModified(), a.lastModified())); return r; }

    // ---------- выгрузка ----------
    /** people: включить имена приложений и раскладку с ними. По умолчанию нет: это личное. */
    Map<String, Object> out(boolean people) {
        Map<String, Object> m = copy(h.model.write()); m.remove("mode"); m.remove("rules"); m.remove("modes"); Map<String, Object> s = Json.map(m.get("settings")); for (int k = 0; k < S.COUNT; k++) if (mine(k)) s.remove(Cfg.KEY[k]);
        if (!people) { Map<String, Object> ic = new LinkedHashMap<>(); for (Map.Entry<String, Object> e : Json.map(m.get("icons")).entrySet()) { String r = e.getKey().startsWith("@") ? e.getKey() : h.apps.role(e.getKey()); Map<String, Object> v = Json.map(e.getValue()); v.remove(Cfg.KEY[S.icon_name]); if (r != null && !v.isEmpty()) ic.put(r, v); } if (ic.isEmpty()) m.remove("icons"); else m.put("icons", ic); m.remove("hidden"); m.remove("groups"); List<Object> ps = new ArrayList<>(); for (Object p : Json.list(m.get("pages"))) { Map<String, Object> q = Json.map(p); List<Object> l = new ArrayList<>(); for (Object o : Json.list(q.get("items"))) { Map<String, Object> i = Json.map(o); String t = Json.str(i.get("type"), "app"); if (t.equals("app") || t.equals("folder") || t.equals("widget") || t.equals("stack") || t.equals("contact")) continue; l.add(i); } q.put("items", l); ps.add(q); } m.put("pages", ps); List<Object> d = new ArrayList<>(); for (Object o : Json.list(m.get("dockitems"))) { Map<String, Object> i = Json.map(o); String r = h.apps.role(Json.str(i.get("app"), "")); if (r != null) { i.put("app", r); d.add(i); } } m.put("dockitems", d); }
        return m;
    }
    void zip(OutputStream to, Map<String, Object> t, Bitmap pic) throws IOException { try (ZipOutputStream z = new ZipOutputStream(to)) { z.putNextEntry(new ZipEntry("theme.json")); z.write(Json.write(t).getBytes("UTF-8")); z.closeEntry(); if (pic != null) { z.putNextEntry(new ZipEntry("preview.webp")); java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); pic.compress(Bitmap.CompressFormat.WEBP, 88, b); z.write(b.toByteArray()); z.closeEntry(); } for (String f : refs(t)) { File x = Home.file(f); if (!x.isFile()) continue; z.putNextEntry(new ZipEntry(f)); try (InputStream i = new FileInputStream(x)) { Files.copy(i, z, MAX_ALL); } z.closeEntry(); } } }
    void keepMine(String name, Ui.Go done) { Map<String, Object> m = copy(h.model.write()); Map<String, Object> ab = Json.map(m.get("about")); ab.put("name", name); m.put("about", ab); Bitmap b = Mini.now(h, 360); disk.execute(() -> { boolean ok; File f = new File(dir, file(name) + EXT); try (OutputStream o = new FileOutputStream(f)) { zip(o, m, b); ok = true; } catch (IOException e) { ok = false; } final boolean k = ok; Home.ui.post(() -> { h.toast(k ? R.string.theme_saved : R.string.save_no); if (k) done.on(); }); }); }
    static String file(String n) { String s = n.replaceAll("[^\\p{L}\\p{N} _-]", "").trim(); return s.isEmpty() ? "theme" : s.length() > 40 ? s.substring(0, 40) : s; }
    File outFile(String name) { File d = new File(h.getCacheDir(), "out"); Files.wipe(d); d.mkdirs(); return new File(d, name); }
    void give(String name, boolean people) { Map<String, Object> m = out(people); Map<String, Object> ab = Json.map(m.get("about")); ab.put("name", name); m.put("about", ab); Bitmap b = Mini.now(h, 540); File f = outFile(file(name) + EXT); new Thread(() -> { try (OutputStream o = new FileOutputStream(f)) { zip(o, m, b); } catch (IOException e) { } Home.ui.post(() -> h.files.share(f, "application/zip", null)); }, "give").start(); }
    String code(boolean people) { try { java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); DeflaterOutputStream d = new DeflaterOutputStream(b, new Deflater(9)); d.write(Json.write(out(people)).getBytes("UTF-8")); d.close(); return CODE + Base64.encodeToString(b.toByteArray(), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING); } catch (IOException e) { return ""; } }

    // ---------- копия всего ----------
    void backup() { save(); flush(); h.files.save("CleanHome.cleanbackup", "application/octet-stream", o -> { try (ZipOutputStream z = new ZipOutputStream(o)) { z.putNextEntry(new ZipEntry("backup.json")); z.write("{\"cleanhome\":1}".getBytes("UTF-8")); z.closeEntry(); File root = h.getFilesDir(); List<File> l = new ArrayList<>(); for (File f : new File[]{Home.media(), dir, copies}) list(f, l); l.add(state); File a = new File(root, "answers.json"); if (a.exists()) l.add(a); for (File f : l) { z.putNextEntry(new ZipEntry(path(root, f))); try (InputStream i = new FileInputStream(f)) { Files.copy(i, z, MAX_ALL); } z.closeEntry(); } } }); }
    void unbackup(Uri u) { new Thread(() -> {
        File t = new File(h.getCacheDir(), "back" + System.nanoTime()); t.mkdirs(); boolean mark = false, ok = false; long all = 0; try (ZipInputStream z = new ZipInputStream(h.getContentResolver().openInputStream(u))) { for (ZipEntry e; (e = z.getNextEntry()) != null; ) { String n = e.getName(); if (n.equals("backup.json")) { mark = true; continue; } boolean good = n.equals("state.json") || n.equals("answers.json") || n.startsWith("media/") && Cfg.safePath(n.substring(6)) || n.matches("themes/[\\p{L}\\p{N} _-]{1,40}\\.cleantheme") || n.matches("copies/[a-z0-9-]{1,60}\\.json"); if (!good) continue; File f = new File(t, n); f.getParentFile().mkdirs(); try (OutputStream o = new FileOutputStream(f)) { byte[] b = new byte[65536]; for (int q; (q = z.read(b)) > 0; ) { all += q; if (all > MAX_ALL * 2) throw new IOException("big"); o.write(b, 0, q); } } } ok = mark && read(new File(t, "state.json")) != null; } catch (Exception e) { }
        if (!ok) { Files.wipe(t); Home.ui.post(() -> h.toast(R.string.backup_bad)); return; } flush(); keep("backup", Files.text(state)); File root = h.getFilesDir(); List<File> l = new ArrayList<>(); list(t, l); for (File f : l) { File to = new File(root, path(t, f)); to.getParentFile().mkdirs(); to.delete(); f.renameTo(to); } Files.wipe(t); Home.ui.post(() -> { Map<String, Object> m = read(state); if (m != null) { resolve(m, null); Look.forget(); Pics.clear(); load(m); h.model.forget(); h.replaced(); h.toast(R.string.backup_ok); } });
    }, "unbackup").start(); }

    // ---------- праздник, случай, фото ----------
    boolean party; private String worn = "";
    /** Картинка из файла темы для списка «Мои темы». */
    static Bitmap preview(File f) { try (ZipInputStream z = new ZipInputStream(new FileInputStream(f))) { for (ZipEntry e; (e = z.getNextEntry()) != null; ) if (e.getName().startsWith("preview.")) { byte[] b = all(z, 12 << 20); BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 2; return BitmapFactory.decodeByteArray(b, 0, b.length, o); } } catch (IOException e) { } return null; }
    void holiday() {
        Cfg c = h.cfg; boolean on = false; if (c.root.on(S.hol_on)) { Calendar d = Calendar.getInstance(); String now = String.format(java.util.Locale.ROOT, "%02d-%02d", d.get(Calendar.MONTH) + 1, d.get(Calendar.DAY_OF_MONTH)), a = c.root.s(S.hol_from), z = c.root.s(S.hol_to); on = a.compareTo(z) <= 0 ? now.compareTo(a) >= 0 && now.compareTo(z) <= 0 : now.compareTo(a) >= 0 || now.compareTo(z) <= 0; } on |= party; String want = on ? c.root.s(S.hol_theme) : ""; if (want.equals(worn)) return; worn = want; Map<String, Object> m = on ? style(c.root.s(S.hol_theme)) : null; c.over.clear(); if (on) { c.over.read(Json.map(m.get("settings"))); } c.version++; h.every();
    }
    static final int[][] PAL = {{0xFF0B1B4D, 0xFF6A3FC4, 0xFFFF8A5C}, {0xFF06231F, 0xFF0E7C66, 0xFFE9D8A6}, {0xFF1B0B2E, 0xFFB5179E, 0xFFFFB3C1}, {0xFF0D1B2A, 0xFF3A86FF, 0xFFBDE0FE}, {0xFF2B1206, 0xFFD9480F, 0xFFFFD8A8}, {0xFF101418, 0xFF5C677D, 0xFFE9ECEF}, {0xFF14213D, 0xFFFCA311, 0xFFE5E5E5}, {0xFF10002B, 0xFF7B2CBF, 0xFF80FFDB}, {0xFF0F2310, 0xFF5B8C3A, 0xFFF1FAC0}, {0xFF2D0A12, 0xFFC9184A, 0xFFFFCCD5}};
    void surprise() {
        Random r = new Random(); h.before("surprise" + System.nanoTime()); Cfg c = h.cfg; String b = STYLES[r.nextInt(4)]; c.base = b; Cfg.Layer my = mineOnly(); c.user.copy(my); c.userLight.clear(); c.levels.clear(); c.dock.own.clear(); c.list.own.clear(); c.folder.own.clear(); c.readStyle(style(b)); int[] p = PAL[r.nextInt(PAL.length)]; String[] sh = {"circle", "squircle", "petal", "drop", "hexagon", "clover", "round", "diamond"}, art = {"waves", "hills", "orbs", "lines"}, fx = {"slide", "depth", "stack", "zoom", "cube", "wave"}, dots = {"dots", "pill", "line"}; Map<String, Object> m = new LinkedHashMap<>();
        m.put("color.theme", "dark"); m.put("color.accent", Fill.hex(p[2])); m.put("color.text", "#FFFFFF"); m.put("color.surface", Fill.hex(Fill.mix(p[0], 0xFF000000, .2f))); m.put("wall.kind", "art"); m.put("wall.art", art[r.nextInt(art.length)]); m.put("wall.c1", Fill.hex(p[0])); m.put("wall.c2", Fill.hex(p[1])); m.put("wall.c3", Fill.hex(p[2])); m.put("icon.shape", sh[r.nextInt(sh.length)]); boolean mono = r.nextInt(3) == 0; m.put("icon.mono", mono); if (mono) { m.put("icon.monobg", Fill.hex(Fill.mix(p[0], p[1], .45f))); m.put("icon.monofg", Fill.hex(p[2])); } m.put("page.fx", fx[r.nextInt(fx.length)]); m.put("dots.kind", dots[r.nextInt(dots.length)]); m.put("clock.weight", b.equals("glass") ? 400 + 100 * r.nextInt(4) : 100 + 100 * r.nextInt(7)); m.put("list.fill", Fill.hex(Fill.mix(p[0], 0xFF000000, .35f))); if (r.nextInt(3) == 0 && h.gfx.level > 0) { m.put("fx.kind", new String[]{"stars", "bubbles", "sparks", "fireflies"}[r.nextInt(4)]); m.put("fx.count", 40); m.put("fx.color", Fill.hex(p[2])); } c.user.read(m); h.replaced(); h.snack(h.getString(R.string.surprise_on), h.getString(R.string.undo), () -> h.undo(false));
    }
    /** Четыре варианта по фото. Затемнение подбирается так, чтобы белый или чёрный текст читался. */
    List<Map<String, Object>> byPhoto(String pic, Bitmap b) {
        int[] c = Pics.colors(b); Bitmap s = Pics.scale(b, 24, 48); double sum = 0; for (int y = 0; y < 48; y++) for (int x = 0; x < 24; x++) sum += Fill.light(s.getPixel(x, y)); double l = sum / (24 * 48); List<Map<String, Object>> r = new ArrayList<>(); float[] v = Fill.hsv(c[0]); int bright = Fill.hsv(v[0], Math.max(.35f, Math.min(.75f, v[1])), 1), deep = Fill.hsv(v[0], Math.min(.6f, v[1]), .16f), pale = Fill.hsv(v[0], Math.min(.12f, v[1]), .97f);
        for (int n = 0; n < 4; n++) { boolean light = n == 1; Map<String, Object> m = new LinkedHashMap<>(); m.put("wall.kind", "picture"); m.put("wall.image", pic); double top = light ? .0 : .16; int dim = light ? 0 : (int) Math.round(Math.max(n == 2 ? 10 : 18, Math.min(70, 100 * (1 - Math.sqrt(top / Math.max(.02, l)))))); m.put("wall.dim", dim); if (light) { m.put("wall.tint", "#FFFFFF/" + Math.round(Math.max(35, Math.min(80, 100 * (.62 - l) / Math.max(.05, 1 - l) + 30)))); } m.put("color.theme", light ? "light" : "dark"); m.put("color.text", light ? "#101114" : "#FFFFFF"); m.put("color.accent", Fill.hex(light ? Fill.hsv(v[0], Math.max(.5f, v[1]), .5f) : n == 3 ? c[2] : bright)); m.put("color.surface", Fill.hex(light ? pale : deep)); m.put("list.fill", light ? Fill.hex(pale) : Fill.hex(deep)); if (n == 2) { m.put("icon.mono", true); m.put("icon.monobg", Fill.hex(deep)); m.put("icon.monofg", Fill.hex(bright)); } else m.put("icon.mono", false); if (n == 3) { m.put("wall.blur", 18); m.put("clock.color", Fill.hex(bright)); } r.add(m); }
        return r;
    }
    /** У светлого вида свои цвета стиля, поэтому цвета с фото кладём и поверх них. */ void paint(Map<String, Object> m) { boolean light = "light".equals(m.get("color.theme")); Cfg.Layer l = new Cfg.Layer(); l.read(m); for (int k = 0; k < S.COUNT; k++) if (l.get(k) != null) { h.cfg.user.put(k, l.get(k)); h.cfg.userLight.put(k, light && Cfg.KIND[k] == 'c' ? l.get(k) : null); } h.cfg.setLevel(h.cfg.level); h.replaced(); }
}
