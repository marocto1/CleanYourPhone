package dev.marocto.cleanhome;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Чтение и запись JSON. Своё, потому что файл темы чужой: глубина и размер ограничены, мусор не роняет стол. */
final class Json {
    static final class Bad extends Exception { Bad(String m) { super(m); } }
    private final String s; private int i, count;
    private Json(String s) { this.s = s; }

    @SuppressWarnings("unchecked") static Map<String, Object> object(String s) throws Bad {
        Json j = new Json(s); Object o = j.value(0); j.space();
        if (j.i < s.length()) throw j.bad("лишнее после конца");
        if (!(o instanceof Map)) throw new Bad("нужен объект { }");
        return (Map<String, Object>) o;
    }
    private Bad bad(String m) {
        int line = 1; for (int n = 0; n < i && n < s.length(); n++) if (s.charAt(n) == '\n') line++;
        return new Bad(line + ": " + m);
    }
    private void space() { while (i < s.length() && (s.charAt(i) <= ' ' || s.charAt(i) == '\uFEFF')) i++; }
    private Object value(int depth) throws Bad {
        if (depth > 32) throw bad("слишком глубоко");
        if (++count > 200000) throw bad("слишком много данных");
        space(); if (i >= s.length()) throw bad("обрыв");
        char c = s.charAt(i);
        if (c == '{') {
            Map<String, Object> m = new LinkedHashMap<>(); i++; space();
            if (peek('}')) return m;
            while (true) {
                space(); if (i >= s.length() || s.charAt(i) != '"') throw bad("нужно имя в кавычках");
                String k = string(); space(); if (!peek(':')) throw bad("нужно двоеточие"); m.put(k, value(depth + 1)); space();
                if (peek(',')) { space(); if (peek('}')) return m; continue; }
                if (peek('}')) return m;
                throw bad("нужна запятая или }");
            }
        }
        if (c == '[') {
            List<Object> l = new ArrayList<>(); i++; space();
            if (peek(']')) return l;
            while (true) {
                l.add(value(depth + 1)); space();
                if (peek(',')) { space(); if (peek(']')) return l; continue; }
                if (peek(']')) return l;
                throw bad("нужна запятая или ]");
            }
        }
        if (c == '"') return string();
        int st = i; while (i < s.length() && "+-.0123456789aeflnrstuE".indexOf(s.charAt(i)) >= 0) i++;
        String w = s.substring(st, i);
        if (w.equals("true")) return Boolean.TRUE; if (w.equals("false")) return Boolean.FALSE; if (w.equals("null")) return null;
        try { double d = Double.parseDouble(w); if (Double.isNaN(d) || Double.isInfinite(d)) throw new NumberFormatException(); return d; }
        catch (NumberFormatException e) { throw bad("непонятное значение"); }
    }
    private boolean peek(char c) { if (i < s.length() && s.charAt(i) == c) { i++; return true; } return false; }
    private String string() throws Bad {
        StringBuilder b = new StringBuilder(); i++;
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            if (i >= s.length()) break;
            c = s.charAt(i++);
            switch (c) {
                case 'n': b.append('\n'); break; case 't': b.append('\t'); break; case 'r': case 'b': case 'f': break;
                case 'u': try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; } catch (RuntimeException e) { throw bad("плохой код буквы"); } break;
                default: b.append(c);
            }
        }
        throw bad("не закрыта кавычка");
    }

    static String write(Object o) { StringBuilder b = new StringBuilder(); write(b, o, 0); return b.toString(); }
    private static void write(StringBuilder b, Object o, int in) {
        if (o instanceof Map) {
            Map<?, ?> m = (Map<?, ?>) o; if (m.isEmpty()) { b.append("{}"); return; }
            boolean flat = in > 2; b.append('{'); boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) b.append(flat ? ", " : ","); first = false; if (!flat) line(b, in + 1);
                quote(b, String.valueOf(e.getKey())); b.append(": "); write(b, e.getValue(), in + 1);
            }
            if (!flat) line(b, in); b.append('}');
        } else if (o instanceof List) {
            List<?> l = (List<?>) o; b.append('['); boolean deep = !l.isEmpty() && l.get(0) instanceof Map;
            for (int n = 0; n < l.size(); n++) { if (n > 0) b.append(deep ? "," : ", "); if (deep) line(b, in + 1); write(b, l.get(n), in + 1); }
            if (deep) line(b, in); b.append(']');
        } else if (o instanceof Number) {
            double d = ((Number) o).doubleValue();
            if (d == Math.rint(d) && Math.abs(d) < 1e15) b.append((long) d); else b.append((float) d);
        } else if (o instanceof Boolean || o == null) b.append(o);
        else quote(b, o.toString());
    }
    private static void line(StringBuilder b, int in) { b.append('\n'); for (int n = 0; n < in; n++) b.append(' '); }
    private static void quote(StringBuilder b, String s) {
        b.append('"');
        for (int n = 0; n < s.length(); n++) {
            char c = s.charAt(n);
            if (c == '"' || c == '\\') b.append('\\').append(c); else if (c == '\n') b.append("\\n");
            else if (c < ' ') b.append(String.format("\\u%04x", (int) c)); else b.append(c);
        }
        b.append('"');
    }

    // ---------- безопасное чтение полей ----------
    @SuppressWarnings("unchecked") static Map<String, Object> map(Object o) { return o instanceof Map ? (Map<String, Object>) o : new LinkedHashMap<String, Object>(); }
    @SuppressWarnings("unchecked") static List<Object> list(Object o) { return o instanceof List ? (List<Object>) o : new ArrayList<Object>(); }
    static String str(Object o, String d) { return o instanceof String ? (String) o : d; }
    static float num(Object o, float d, float min, float max) { return o instanceof Number ? Math.max(min, Math.min(max, ((Number) o).floatValue())) : d; }
    static boolean flag(Object o, boolean d) { return o instanceof Boolean ? (Boolean) o : o instanceof Number ? ((Number) o).doubleValue() != 0 : d; }
}
