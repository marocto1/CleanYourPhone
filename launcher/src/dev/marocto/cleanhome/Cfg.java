package dev.marocto.cleanhome;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Значения всех настроек. Цепочка: значок → папка → страница, док или список → весь лаунчер → стиль → таблица. */
public final class Cfg implements Fill.Names {
    static final String[] KEY = new String[S.COUNT], DEF = new String[S.COUNT], UNIT = new String[S.COUNT], SCOPES = new String[S.COUNT], FLAGS = new String[S.COUNT], COND = new String[S.COUNT];
    static final char[] KIND = new char[S.COUNT]; static final float[] MIN = new float[S.COUNT], MAX = new float[S.COUNT], STEP = new float[S.COUNT];
    static final int[] SECTION = new int[S.COUNT], ENUM = new int[S.COUNT]; static final Object[] BASE = new Object[S.COUNT];
    static final Map<String, Integer> INDEX = new HashMap<>();
    static {
        int n = 0;
        for (String part : S.TABLE) for (String l : part.split("\n")) {
            String[] c = l.split("\t", -1);
            KEY[n] = c[0]; KIND[n] = c[1].charAt(0); MIN[n] = Float.parseFloat(c[2]); MAX[n] = Float.parseFloat(c[3]); STEP[n] = Float.parseFloat(c[4]); UNIT[n] = c[5];
            ENUM[n] = -1; for (int e = 0; e < S.ENUMS.length; e++) if (S.ENUMS[e][0].equals(c[6])) ENUM[n] = e;
            DEF[n] = c[7]; SCOPES[n] = c[8]; FLAGS[n] = c[9]; COND[n] = c[10]; SECTION[n] = Integer.parseInt(c[11]);
            INDEX.put(KEY[n], n); n++;
        }
        for (int i = 0; i < S.COUNT; i++) BASE[i] = KIND[i] == 'n' || KIND[i] == 'b' ? (Object) Float.valueOf(DEF[i]) : KIND[i] == 'e' ? (Object) (float) option(i, DEF[i]) : DEF[i];
    }
    static int index(String key) { Integer i = INDEX.get(key); return i == null ? -1 : i; }
    static int option(int k, String id) { String[] o = S.ENUMS[ENUM[k]]; for (int i = 1; i < o.length; i++) if (o[i].equals(id)) return i - 1; return -1; }
    static boolean number(int k) { return KIND[k] == 'n' || KIND[k] == 'b' || KIND[k] == 'e'; }

    /** Чужое значение: мусор отбрасываем, числа обрезаем по границам, путь не выпускаем из папки темы. */
    static Object clean(int k, Object o) {
        switch (KIND[k]) {
            case 'n': return o instanceof Number && !Double.isNaN(((Number) o).doubleValue()) ? (Object) Math.max(MIN[k], Math.min(MAX[k], ((Number) o).floatValue())) : null;
            case 'b': return o instanceof Boolean ? (Object) ((Boolean) o ? 1f : 0f) : o instanceof Number ? (Object) (((Number) o).doubleValue() != 0 ? 1f : 0f) : null;
            case 'e': { int i = o instanceof String ? option(k, (String) o) : -1; return i < 0 ? null : (Object) (float) i; }
            case 'c': return o instanceof String && Fill.valid((String) o) ? o : null;
            case 'p': case 'f': return o instanceof String && (((String) o).isEmpty() || KIND[k] == 'f' && plainFont((String) o) || safePath((String) o)) ? o : null;
            default: return o instanceof String && ((String) o).length() <= 4000 ? o : null;
        }
    }
    static boolean plainFont(String s) { return s.matches("[a-z][a-z0-9 -]{0,40}"); }
    static boolean safePath(String s) {
        if (s.length() > 160 || s.startsWith("/") || s.contains("\\") || s.contains(":") || s.contains("//")) return false;
        for (String p : s.split("/")) if (p.equals("..") || p.equals(".") || p.isEmpty()) return false;
        return s.matches("(images|video|fonts|icons|sounds)/[\\p{L}\\p{N} ._()-]+(/[\\p{L}\\p{N} ._()-]+)?");
    }
    /** Как значение пишется в theme.json. */
    static Object plain(int k, Object v) {
        if (KIND[k] == 'b') return ((Float) v) != 0; if (KIND[k] == 'e') return S.ENUMS[ENUM[k]][1 + ((Float) v).intValue()]; return v;
    }

    /** Слой значений: только то, что изменено. */
    public static final class Layer {
        Object[] v;
        Object get(int k) { return v == null ? null : v[k]; }
        void put(int k, Object o) { if (v == null) { if (o == null) return; v = new Object[S.COUNT]; } v[k] = o; }
        boolean empty() { if (v != null) for (Object o : v) if (o != null) return false; return true; }
        void clear() { v = null; }
        void read(Map<String, Object> m) { for (Map.Entry<String, Object> e : m.entrySet()) { int k = index(e.getKey()); if (k >= 0) put(k, clean(k, e.getValue())); } }
        Map<String, Object> write() { Map<String, Object> m = new LinkedHashMap<>(); if (v != null) for (int k = 0; k < v.length; k++) if (v[k] != null) m.put(KEY[k], plain(k, v[k])); return m; }
        void copy(Layer o) { v = o.v == null ? null : o.v.clone(); }
    }

    /** Место в цепочке: весь лаунчер, страница, док, папка, список или один элемент. */
    public final class Scope {
        final char level; Scope up; final Layer style = new Layer(); Layer own = new Layer(), app; private Fill[] fills; private int seen = -1; private final Map<Integer, Object> looks = new HashMap<>();
        Scope(char level, Scope up) { this.level = level; this.up = up; }
        Object raw(int k) {
            if (level == 'L') return Cfg.this.raw(k);
            if (SCOPES[k].indexOf(level) >= 0) {
                Object o = own.get(k); if (o == null && app != null) o = app.get(k);
                if (o == null && level == 'F' && this != folder) { o = folder.own.get(k); if (o == null) o = folder.style.get(k); }
                if (o == null) o = style.get(k);
                if (o != null) return o;
            }
            return up.raw(k);
        }
        /** Цвет выбран руками именно здесь: такой не поправляем, даже если он сливается с фоном. */
        boolean mine(int k) { Object o = null; for (Scope q = this; q != null && o == null; q = q.up) o = q.level == 'L' ? (!dark && userLight.get(k) != null ? userLight : user).get(k) : q.own.get(k); return o instanceof String && ((String) o).startsWith("#"); }
        public float n(int k) { return (Float) raw(k); }
        public boolean on(int k) { return (Float) raw(k) != 0; }
        public int e(int k) { return ((Float) raw(k)).intValue(); }
        public String s(int k) { return (String) raw(k); }
        private void fresh() { if (seen != version) { seen = version; fills = null; looks.clear(); } }
        public Fill c(int k) {
            fresh(); if (fills == null) fills = new Fill[S.COUNT];
            if (fills[k] == null) fills[k] = Fill.parse(s(k), names(this), 0);
            return fills[k];
        }
        public int col(int k) { return c(k).a; }
        Object look(int k) { fresh(); return looks.get(k); }
        <T> T look(int k, T v) { looks.put(k, v); return v; }
    }
    private Fill.Names names(final Scope s) {
        return new Fill.Names() { @Override public int color(String n, int depth) {
            if (depth > 4) return 0xFFFFFFFF;
            int k = n.equals("accent") ? S.color_accent : n.equals("text") ? S.color_text : n.equals("surface") ? S.color_surface : -1;
            if (k >= 0) return Fill.parse(s.s(k), this, depth + 1).a;
            return Cfg.this.color(n, depth);
        } };
    }
    @Override public int color(String n, int depth) { return n.equals("wall2") ? wall[1] : n.equals("wall3") ? wall[2] : wall[0]; }

    /** Слои по силе: светлая тема, правки владельца, добавки уровня графики, стиль. */
    final Layer user = new Layer(), userLight = new Layer(), style = new Layer(), styleLight = new Layer(), over = new Layer(), gfx = new Layer();
    final Map<String, Layer> levels = new LinkedHashMap<>(), styleLevels = new LinkedHashMap<>();
    private final Layer extra = new Layer(), styleExtra = new Layer();
    String base = "black"; boolean dark = true; int level = 2; int[] wall = {0xFF6C9BFF, 0xFFB48CFF, 0xFFFF9F7A}; int version;
    public final Scope root = new Scope('L', null), dock = new Scope('D', root), list = new Scope('A', root), folder = new Scope('F', root);

    private Object raw(int k) {
        Object o = over.get(k); if (o != null) return o;
        if (!dark && KIND[k] == 'c') { o = userLight.get(k); if (o == null) o = styleLight.get(k); if (o != null) return o; }
        o = extra.get(k); if (o == null) o = user.get(k); if (o == null) o = styleExtra.get(k); if (o == null) o = style.get(k); if (o == null) o = gfx.get(k);
        return o != null ? o : BASE[k];
    }
    static final String[] LEVELS = {"min", "low", "mid", "high", "ultra"};
    /** Тема написана для «Средне»: слабым достаются добавки low и min, сильным high и ultra. */
    void setLevel(int l) { level = l; blend(extra, levels); blend(styleExtra, styleLevels); version++; }
    private void blend(Layer to, Map<String, Layer> from) {
        to.clear(); int[] order = level < 2 ? (level == 1 ? new int[]{1} : new int[]{1, 0}) : level == 2 ? new int[0] : level == 3 ? new int[]{3} : new int[]{3, 4};
        for (int i : order) { Layer l = from.get(LEVELS[i]); if (l != null && l.v != null) for (int k = 0; k < S.COUNT; k++) if (l.v[k] != null) to.put(k, l.v[k]); }
    }
    void setDark(boolean d) { if (d != dark) { dark = d; version++; } }

    /** Правка владельца сильнее добавок уровня: их значение для этого ключа убираем. */
    void set(Scope s, int k, Object v) {
        if (s.level == 'L') { (!dark && KIND[k] == 'c' ? userLight : user).put(k, v); for (Layer l : levels.values()) l.put(k, null); extra.put(k, null); }
        else s.own.put(k, v);
        version++;
    }
    boolean changed(Scope s, int k) { return s.level == 'L' ? user.get(k) != null || userLight.get(k) != null : s.own.get(k) != null; }
    void reset(Scope s, int k) { if (s.level == 'L') { user.put(k, null); userLight.put(k, null); for (Layer l : levels.values()) l.put(k, null); extra.put(k, null); } else s.own.put(k, null); version++; }

    /** Показывать ли настройку: зависимость вида ключ=значение, ключ!=значение, ключ>число. */
    static boolean shown(Scope s, int k) {
        String c = COND[k]; if (c.isEmpty()) return true;
        int ne = c.indexOf("!="), eq = c.indexOf('='), gt = c.indexOf('>'); int at = ne >= 0 ? ne : eq >= 0 ? eq : gt;
        int o = index(c.substring(0, at)); String v = c.substring(at + (ne >= 0 ? 2 : 1));
        if (gt >= 0 && eq < 0) return s.n(o) > Float.parseFloat(v);
        boolean same = KIND[o] == 'e' ? s.e(o) == option(o, v) : s.n(o) == Float.parseFloat(v);
        return same == (ne < 0);
    }
    static boolean heavy(int k) { return FLAGS[k].indexOf('h') >= 0; }
    static boolean simple(int k) { return FLAGS[k].indexOf('s') >= 0; }

    // ---------- чтение и запись ----------
    static void levelsRead(Map<String, Layer> to, Object o) { to.clear(); for (Map.Entry<String, Object> e : Json.map(o).entrySet()) for (String l : LEVELS) if (l.equals(e.getKey())) { Layer y = new Layer(); y.read(Json.map(e.getValue())); to.put(l, y); } }
    void readStyle(Map<String, Object> m) { style.clear(); styleLight.clear(); style.read(Json.map(m.get("settings"))); styleLight.read(Json.map(m.get("light")));
        dock.style.clear(); list.style.clear(); folder.style.clear(); dock.style.read(Json.map(m.get("dock"))); list.style.read(Json.map(m.get("list"))); folder.style.read(Json.map(m.get("folder"))); levelsRead(styleLevels, m.get("levels")); setLevel(level); }
    void read(Map<String, Object> m) {
        user.clear(); userLight.clear(); dock.own.clear(); list.own.clear(); folder.own.clear();
        user.read(Json.map(m.get("settings"))); userLight.read(Json.map(m.get("light"))); dock.own.read(Json.map(m.get("dock"))); list.own.read(Json.map(m.get("list"))); folder.own.read(Json.map(m.get("folder")));
        levelsRead(levels, m.get("levels")); setLevel(level);
    }
    void write(Map<String, Object> m) {
        m.put("base", base); m.put("settings", user.write());
        if (!userLight.empty()) m.put("light", userLight.write());
        if (!dock.own.empty()) m.put("dock", dock.own.write()); if (!list.own.empty()) m.put("list", list.own.write()); if (!folder.own.empty()) m.put("folder", folder.own.write());
        Map<String, Object> lv = new LinkedHashMap<>(); for (Map.Entry<String, Layer> e : levels.entrySet()) if (!e.getValue().empty()) lv.put(e.getKey(), e.getValue().write());
        if (!lv.isEmpty()) m.put("levels", lv);
    }
}
