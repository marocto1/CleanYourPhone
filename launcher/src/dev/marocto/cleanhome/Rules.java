package dev.marocto.cleanhome;

import java.io.File;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Режимы стола и простые правила. Проверяются, когда стол на экране: фоновой службы нет. */
final class Rules {
    static final String[] WHEN = {"time", "charge", "unplug", "low", "ears", "unears", "wifi", "unwifi"}; private final Home h; Rules(Home h) { this.h = h; }
    static int name(String s) { switch (s) { case "charge": return R.string.w_charge; case "unplug": return R.string.w_unplug; case "low": return R.string.w_low; case "ears": return R.string.w_ears; case "unears": return R.string.w_unears; case "wifi": return R.string.w_wifi; case "unwifi": return R.string.w_unwifi; default: return R.string.w_time; } }
    String say(Map<String, Object> r) { String w = Json.str(r.get("when"), "time"); return w.equals("time") ? h.getString(R.string.w_at, Json.str(r.get("at"), "00:00")) : h.getString(name(w)); }

    void check() {
        if (!h.ready || !h.visible || h.desk == null || h.desk.W == 0 || h.panel.open() || h.desk.drag != null || !h.prefs.getBoolean("welcomed", false)) return; long now = System.currentTimeMillis(), was = h.prefs.getLong("rule_at", now); Phone p = h.phone; String st = "" + b(p.charging) + b(p.battery <= h.cfg.root.n(S.low_from) && !p.charging) + b(p.headphones) + b(p.wifi), old = h.prefs.getString("rule_was", st); if (!st.equals(old) || now - was > 30000 || !h.prefs.contains("rule_at")) h.prefs.edit().putLong("rule_at", now).putString("rule_was", st).apply();
        String run = null; long best = 0; for (Object o : h.model.rules) { Map<String, Object> r = Json.map(o); if (Boolean.FALSE.equals(r.get("on"))) continue; String w = Json.str(r.get("when"), ""), act = Json.str(r.get("do"), "none"); boolean hit = false; switch (w) {
            case "time": { long t = last(Json.str(r.get("at"), ""), now); if (t > was && t <= now && t >= best) { best = t; run = act; } break; } case "charge": hit = up(old, st, 0); break; case "unplug": hit = up(st, old, 0); break; case "low": hit = up(old, st, 1); break; case "ears": hit = up(old, st, 2); break; case "unears": hit = up(st, old, 2); break; case "wifi": hit = up(old, st, 3); break; case "unwifi": hit = up(st, old, 3); break; default: }
            if (hit) run = act; }
        if (run != null) run(run);
    }
    private static char b(boolean v) { return v ? '1' : '0'; } private static boolean up(String a, String b, int n) { return a.length() > n && a.charAt(n) == '0' && b.charAt(n) == '1'; }
    /** Последний раз, когда на часах было это время. */
    private static long last(String s, long now) { try { String[] a = s.split(":"); Calendar c = Calendar.getInstance(); c.setTimeInMillis(now); c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(a[0])); c.set(Calendar.MINUTE, Integer.parseInt(a[1])); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0); if (c.getTimeInMillis() > now) c.add(Calendar.DAY_OF_MONTH, -1); return c.getTimeInMillis(); } catch (RuntimeException e) { return 0; } }
    private void run(String a) { int c = a.indexOf(':'); String n = c < 0 ? a : a.substring(0, c), v = c < 0 ? "" : a.substring(c + 1); switch (n) { case "mode": mode(v); break; case "style": h.themes.style(v, true); break; case "theme": h.themes.use(v); break; case "locker": if (!h.locked()) h.act(a, null); break; default: h.act(a, null); } }

    // ---------- режимы ----------
    private File base() { return new File(h.getFilesDir(), "mode-base.json"); }
    /** Включить режим. Обычный вид откладывается в файл и возвращается, значки при этом остаются там, куда их поставили. */
    void mode(String name) {
        if (name.equals(h.model.mode)) return; Map<String, Object> m = null; for (Object o : h.model.modes) if (name.equals(Json.str(Json.map(o).get("name"), ""))) m = Json.map(o); if (m == null && !name.isEmpty()) { h.toast(R.string.mode_gone); return; } h.before("mode" + name); boolean was = !h.model.mode.isEmpty(); Map<String, Object> b = null; if (was) try { String s = Files.text(base()); if (s != null) b = Json.object(s); } catch (Json.Bad e) { }
        if (was && b != null) { h.themes.put(b, Themes.LOOK); Set<Object> own = new HashSet<>(); for (Object o : Json.list(b.get("hidden"))) own.add(String.valueOf(o)); for (Object q : h.model.modes) if (h.model.mode.equals(Json.str(Json.map(q).get("name"), ""))) for (Object o : Json.list(Json.map(q).get("hidden"))) if (!own.contains(String.valueOf(o))) h.model.hidden.remove(String.valueOf(o)); }
        if (m == null) { h.model.mode = ""; base().delete(); h.replaced(); h.snack(h.getString(R.string.mode_off), null, null); return; } if (!was || b == null) h.themes.write(base(), Json.write(h.model.write()));
        String look = Json.str(m.get("look"), ""); if (look.startsWith("style:") && h.themes.known(look.substring(6))) { Map<String, Object> t = new java.util.LinkedHashMap<>(); t.put("base", look.substring(6)); h.themes.put(t, Themes.LOOK); } else if (look.startsWith("theme:")) h.themes.wear(look.substring(6)); for (Object o : (List<?>) Json.list(m.get("hidden"))) h.model.hidden.add(String.valueOf(o)); h.model.mode = name; h.desk.drawer.forget(); h.replaced(); int pg = (int) Json.num(m.get("page"), 0, 0, 99); if (pg > 0) h.desk.go(Math.min(pg, h.model.shown.size()) - 1, false); h.snack(h.getString(R.string.mode_on, name), h.getString(R.string.undo), () -> h.undo(false));
    }
}
