package dev.marocto.cleanhome;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.MediaStore;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Установленные приложения всех профилей, их роли, поиск и счёт запусков. */
final class Apps {
    static final class App { String key, label, norm; ComponentName cn; UserHandle user; LauncherActivityInfo info; int kind; long fresh; boolean work, system; }
    static final String[] ROLES = {"phone", "messages", "browser", "camera", "gallery", "music", "maps", "calendar", "clock", "settings", "mail", "store", "contacts", "calculator", "files"};
    volatile Map<String, App> all = new HashMap<>(); List<App> list = new ArrayList<>(); final Map<String, String> roles = new LinkedHashMap<>();
    private final Context ctx; final LauncherApps service; private final UserManager users; private final SharedPreferences used; private boolean loading, again;

    /** Служба берётся от приложения, а не от экрана: система держит её и после отписки, и старый экран оставался в памяти. */
    Apps(Context c) { ctx = c; service = (LauncherApps) c.getApplicationContext().getSystemService(Context.LAUNCHER_APPS_SERVICE); users = (UserManager) c.getSystemService(Context.USER_SERVICE); used = c.getSharedPreferences("used", 0); }

    void load(final Runnable done) {
        if (loading) { again = true; return; } loading = true;
        new Thread(() -> {
            final Map<String, App> m = new HashMap<>(); final List<App> l = new ArrayList<>(); UserHandle me = android.os.Process.myUserHandle();
            for (UserHandle u : users.getUserProfiles()) try {
                for (LauncherActivityInfo i : service.getActivityList(null, u)) {
                    if (i.getComponentName().getPackageName().equals(ctx.getPackageName())) continue;
                    App a = new App(); a.cn = i.getComponentName(); a.user = u; a.info = i; a.work = !u.equals(me); a.key = a.cn.flattenToShortString() + (a.work ? "#" + users.getSerialNumberForUser(u) : ""); a.label = String.valueOf(i.getLabel()).replace('\n', ' ').trim(); a.norm = norm(a.label);
                    a.kind = Build.VERSION.SDK_INT >= 26 ? i.getApplicationInfo().category : (i.getApplicationInfo().flags & ApplicationInfo.FLAG_IS_GAME) != 0 ? 0 : -1; a.fresh = i.getFirstInstallTime(); a.system = (i.getApplicationInfo().flags & ApplicationInfo.FLAG_SYSTEM) != 0; m.put(a.key, a); l.add(a);
                }
            } catch (RuntimeException e) { } // профиль закрыт
            final Map<String, String> r = roles(l);
            Home.ui.post(() -> { loading = false; if (!l.isEmpty()) { all = m; list = l; roles.clear(); roles.putAll(r); done.run(); } if (again) { again = false; load(done); } });
        }, "apps").start();
    }
    /** Эти программы не отвечают на общий вызов системы, поэтому заводские узнаём по имени пакета. */
    private static final String[] KNOWN = {"files com.sec.android.app.myfiles com.google.android.apps.nbu.files com.google.android.documentsui com.android.documentsui com.mi.android.globalFileexplorer com.android.fileexplorer com.coloros.filemanager com.huawei.filemanager com.huawei.hidisk com.asus.filemanager",
        "clock com.sec.android.app.clockpackage com.google.android.deskclock com.android.deskclock com.oneplus.deskclock com.coloros.alarmclock com.huawei.deskclock", "music com.sec.android.app.music com.google.android.apps.youtube.music", "calculator com.sec.android.app.popupcalculator com.google.android.calculator com.android.calculator2 com.miui.calculator"};
    private Map<String, String> roles(List<App> l) {
        Map<String, String> r = new LinkedHashMap<>(); PackageManager pm = ctx.getPackageManager();
        Intent[] w = {new Intent(Intent.ACTION_DIAL), new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")), new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            cat(Intent.CATEGORY_APP_GALLERY), cat(Intent.CATEGORY_APP_MUSIC), cat(Intent.CATEGORY_APP_MAPS), cat(Intent.CATEGORY_APP_CALENDAR), new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS), new Intent(android.provider.Settings.ACTION_SETTINGS), cat(Intent.CATEGORY_APP_EMAIL), cat(Intent.CATEGORY_APP_MARKET), cat(Intent.CATEGORY_APP_CONTACTS), cat(Intent.CATEGORY_APP_CALCULATOR), cat("android.intent.category.APP_FILES")};
        for (int n = 0; n < w.length; n++) {
            ResolveInfo x = pm.resolveActivity(w[n], PackageManager.MATCH_DEFAULT_ONLY); String p = x == null || x.activityInfo == null ? null : x.activityInfo.packageName; App hit = null;
            if (p == null || p.equals("android")) for (ResolveInfo o : pm.queryIntentActivities(w[n], 0)) { for (App a : l) if (!a.work && a.system && a.cn.getPackageName().equals(o.activityInfo.packageName)) p = o.activityInfo.packageName; }
            if (p != null) for (App a : l) if (!a.work && a.cn.getPackageName().equals(p) && (hit == null || a.cn.getClassName().equals(x == null ? "" : x.activityInfo.name))) hit = a;
            if (hit == null) known: for (String k : KNOWN) { String[] q = k.split(" "); if (q[0].equals(ROLES[n])) for (int i = 1; i < q.length; i++) for (App a : l) if (!a.work && a.cn.getPackageName().equals(q[i])) { hit = a; break known; } }
            if (hit != null) r.put(ROLES[n], hit.key);
        }
        return r;
    }
    private static Intent cat(String c) { return new Intent(Intent.ACTION_MAIN).addCategory(c); }

    /** "@phone", "pkg/cls" или просто "pkg" из чужой темы → ключ приложения на этом телефоне. */
    String real(String key) {
        if (key.startsWith("@")) return roles.get(key.substring(1)); if (all.containsKey(key)) return key; if (key.contains("/")) { int s = key.indexOf('/'); key = key.substring(0, s); }
        for (App a : list) if (!a.work && a.cn.getPackageName().equals(key)) return a.key; return null;
    }
    String role(String key) { for (Map.Entry<String, String> e : roles.entrySet()) if (e.getValue().equals(key)) return "@" + e.getKey(); return null; }

    void count(String key) { int n = used.getInt("n:" + key, 0); used.edit().putInt("n:" + key, n + 1).putLong("t:" + key, System.currentTimeMillis()).apply(); }
    int times(App a) { return used.getInt("n:" + a.key, 0); } long last(App a) { return used.getLong("t:" + a.key, 0); }

    List<App> sorted(int how, java.util.Set<String> hidden, Model m) {
        final Collator c = Collator.getInstance(); List<App> l = new ArrayList<>(); for (App a : list) if (!hidden.contains(a.key)) l.add(a); final Map<App, String> names = new HashMap<>(); for (App a : l) names.put(a, name(a, m));
        Collections.sort(l, (a, b) -> { int d = how == S.sort_often ? Integer.compare(times(b), times(a)) : how == S.sort_recent ? Long.compare(last(b), last(a)) : how == S.sort_fresh ? Long.compare(b.fresh, a.fresh) : 0; return d != 0 ? d : c.compare(names.get(a), names.get(b)); }); return l;
    }
    static String name(App a, Model m) { Cfg.Layer l = m.apps.get(a.key); Object o = l == null ? null : l.get(S.icon_name); return o instanceof String && !((String) o).isEmpty() ? (String) o : a.label; }

    // ---------- поиск: опечатки, чужая раскладка, буквы четырёх языков ----------
    static String norm(String s) {
        s = java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD); StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) { char c = s.charAt(i); int t = Character.getType(c); if (t == Character.NON_SPACING_MARK || "‘’ʻʼ'`".indexOf(c) >= 0) continue; b.append(c == 'ґ' ? 'г' : c == 'є' ? 'е' : c == 'і' || c == 'ї' ? 'и' : c == 'ў' ? 'у' : c == 'қ' ? 'к' : c == 'ғ' ? 'г' : c == 'ҳ' ? 'х' : c); }
        return b.toString();
    }
    private static final String RU = "йцукенгшщзхъфывапролджэячсмитьбю.ё", EN = "qwertyuiop[]asdfghjkl;'zxcvbnm,./`", UA = "йцукенгшщзхїфівапролджєячсмитьбю.ё";
    static String swap(String s) { StringBuilder b = new StringBuilder(); for (char c : s.toLowerCase(Locale.ROOT).toCharArray()) { int e = EN.indexOf(c), r = RU.indexOf(c), u = UA.indexOf(c); b.append(e >= 0 ? RU.charAt(e) : r >= 0 ? EN.charAt(r) : u >= 0 ? EN.charAt(u) : c); } return b.toString(); }
    private static final String[] CYR = "а б в г д е ж з и й к л м н о п р с т у ф х ц ч ш щ ъ ы ь э ю я".split(" "), LAT = "a b v g d e zh z i y k l m n o p r s t u f kh ts ch sh sch _ y _ e yu ya".split(" ");
    static String latin(String s) { StringBuilder b = new StringBuilder(); for (char c : s.toCharArray()) { int k = -1; for (int i = 0; i < CYR.length; i++) if (CYR[i].charAt(0) == c) k = i; b.append(k < 0 ? String.valueOf(c) : LAT[k].equals("_") ? "" : LAT[k]); } return b.toString(); }

    /** 0 нет, больше лучше. */
    static int score(String name, String q, boolean typos, boolean layout) {
        int r = one(name, q, typos); if (r > 0) return r + 10; String lq = latin(q), ln = latin(name); r = one(ln, lq, typos); if (r > 0) return r + 5;
        if (layout) { String s = norm(swap(q)); r = one(name, s, false); if (r > 0) return r; r = one(ln, latin(s), false); if (r > 0) return r; } return 0;
    }
    private static int one(String n, String q, boolean typos) {
        if (q.isEmpty()) return 0; if (n.startsWith(q)) return 90; String[] w = n.split("[^\\p{L}\\p{N}]+"); StringBuilder first = new StringBuilder(); for (String x : w) { if (x.startsWith(q)) return 80; if (!x.isEmpty()) first.append(x.charAt(0)); }
        if (q.length() > 1 && first.toString().startsWith(q)) return 70; if (n.contains(q)) return 60; if (!typos || q.length() < 3) return 0;
        int max = q.length() < 6 ? 1 : 2; for (String x : w) if (x.length() >= q.length() - max && x.length() > 0 && away(x.length() > q.length() ? x.substring(0, q.length()) : x, q) <= max && x.charAt(0) == q.charAt(0)) return 30; return 0;
    }
    /** Сколько букв надо исправить; перестановка соседних считается за одну. */
    static int away(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1]; for (int i = 0; i <= a.length(); i++) d[i][0] = i; for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) for (int j = 1; j <= b.length(); j++) { d[i][j] = Math.min(Math.min(d[i - 1][j], d[i][j - 1]) + 1, d[i - 1][j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1)); if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1); }
        return d[a.length()][b.length()];
    }
    List<App> find(String text, Model m) {
        final String q = norm(text.trim()); final Map<App, Integer> s = new HashMap<>(); List<App> l = new ArrayList<>(); boolean ty = m.cfg.root.on(S.search_fuzzy), la = m.cfg.root.on(S.search_layout);
        for (App a : sorted(S.sort_name, m.hidden, m)) { String nm = name(a, m); int v = Math.max(score(nm == a.label ? a.norm : norm(nm), q, ty, la), nm == a.label ? 0 : score(a.norm, q, ty, la) - 1); if (v > 0) { s.put(a, v * 1000 + Math.min(999, times(a))); l.add(a); } }
        Collections.sort(l, (a, b) -> s.get(b) - s.get(a)); return l;
    }
}
