package dev.marocto.cleanhome;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.ActivityOptions;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.app.SearchManager;
import android.app.WallpaperManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.io.File;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Рабочий стол. Держит всё вместе: настройки, стол, фон, меню и действия. */
public final class Home extends Activity {
    static final Handler ui = new Handler(Looper.getMainLooper()); static Home it; private static File media; private static Resources res; static final String LOG = "CleanHome";
    final Cfg cfg = new Cfg(); final Model model = new Model(cfg); SharedPreferences prefs; Apps apps; Icons icons; Phone phone; Widgets widgets; Gfx gfx; Sound sound; Rules rules; Tips tips; Themes themes; Back back; Desk desk; Menu menu; Panel panel; Frame frame;
    FrameLayout root, stage, top; private View dimmer, shader; final List<View> dialogs = new ArrayList<>(); boolean visible, ready, fresh; private Counter counter;

    /** Файл картинки, видео, шрифта или звука. Все темы берут их из одной папки. */
    static File file(String name) { return new File(media, name.isEmpty() ? "none" : name); } static File media() { return media; } static Resources words() { return res; }

    /** Живые обои работают и без открытого стола: им нужны те же папки и размеры. */
    static void prepare(Context c) { if (media == null) media = new File(c.getFilesDir(), "media"); if (res == null) res = c.getResources(); if (Look.dp <= 0) Look.dp = c.getResources().getDisplayMetrics().density; }

    // ---------- язык ----------
    static Context speak(Context c) { String l = c.getSharedPreferences("home", 0).getString("lang", ""); Locale q; if (l.isEmpty()) { q = Resources.getSystem().getConfiguration().locale; String s = q.getLanguage(); if (!s.equals("ru") && !s.equals("uz") && !s.equals("uk")) q = s.equals("en") ? q : Locale.ENGLISH; } else q = new Locale(l); if (q.getLanguage().equals("uz")) q = new Locale.Builder().setLanguage("uz").setScript("Latn").setRegion("UZ").build(); Locale.setDefault(q); Configuration f = new Configuration(); f.fontScale = 0; f.setLocale(q); return c.createConfigurationContext(f); }
    @Override protected void attachBaseContext(Context c) { super.attachBaseContext(speak(c)); }
    void language(String l) { save(true); prefs.edit().putString("lang", l).commit(); getSharedPreferences("home", 0).edit().putBoolean("back", true).commit(); recreate(); }

    // ---------- жизнь ----------
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); it = this; res = getResources(); Look.dp = res.getDisplayMetrics().density; prefs = getSharedPreferences("home", 0); media = new File(getFilesDir(), "media"); for (String d : new String[]{"images", "video", "fonts", "icons", "sounds"}) new File(media, d).mkdirs();
        themes = new Themes(this); fresh = !themes.state().exists();
        // Несколько падений подряд при запуске: возвращаемся к заводскому виду, прежний остаётся в «Темах».
        int fails = prefs.getInt("boot", 0) + 1; boolean broken = fails > 3; prefs.edit().putInt("boot", broken ? 1 : fails).commit(); themes.start(broken);
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE); int heap = am.getMemoryClass() << 20; apps = new Apps(this); icons = new Icons(getApplicationContext(), apps, heap / 6, () -> desk.icons()); Pics.size(heap / 5); gfx = new Gfx(this); phone = new Phone(this); widgets = new Widgets(this); sound = new Sound(this); rules = new Rules(this); tips = new Tips(this);
        Window w = getWindow(); w.setBackgroundDrawable(new ColorDrawable(0)); w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS); w.setStatusBarColor(0); w.setNavigationBarColor(0); if (Build.VERSION.SDK_INT >= 29) { w.setNavigationBarContrastEnforced(false); w.setStatusBarContrastEnforced(false); } if (Build.VERSION.SDK_INT >= 28) { WindowManager.LayoutParams p = w.getAttributes(); p.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30 ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; w.setAttributes(p); } if (Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(false);
        root = new FrameLayout(this); stage = new FrameLayout(this); top = new FrameLayout(this); back = null; desk = new Desk(this); back = new Back(this); dimmer = new View(this); dimmer.setBackgroundColor(0xFF000000); dimmer.setAlpha(0); shader = new View(this); shader.setBackgroundColor(0xFF000000); shader.setAlpha(0); shader.setVisibility(View.GONE); dimmer.setVisibility(View.GONE); frame = new Frame(this);
        for (View v : new View[]{back, dimmer, desk, back.over, frame, shader}) stage.addView(v, new FrameLayout.LayoutParams(-1, -1)); back.over.setClickable(false); root.addView(stage, new FrameLayout.LayoutParams(-1, -1)); root.addView(top, new FrameLayout.LayoutParams(-1, -1)); setContentView(root); if (Build.VERSION.SDK_INT >= 29) { w.setNavigationBarContrastEnforced(false); w.setStatusBarContrastEnforced(false); } menu = new Menu(this); panel = new Panel(this);
        root.setOnApplyWindowInsetsListener((v, in) -> { insets(in); return in; }); bars(); dark(); gfx.apply(); sound.refresh(); model.layout();
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::goBack); apps.service.registerCallback(changes, ui); apps.load(this::loaded); ui.postDelayed(() -> prefs.edit().putInt("boot", 0).apply(), 5000); if (broken) toast(R.string.fell);
    }
    private final LauncherApps.Callback changes = new LauncherApps.Callback() {
        private void on() { ui.removeCallbacks(again); ui.postDelayed(again, 350); }
        @Override public void onPackageRemoved(String p, UserHandle u) { gonePkg.add(p); on(); } @Override public void onPackageAdded(String p, UserHandle u) { on(); } @Override public void onPackageChanged(String p, UserHandle u) { iconsOld = true; on(); } @Override public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { on(); } @Override public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { on(); }
    };
    private final Set<String> gonePkg = new HashSet<>(); private boolean iconsOld; private final Runnable again = () -> { if (iconsOld) { icons.clear(); iconsOld = false; } apps.load(this::loaded); };
    /** Список приложений готов. Значок убираем, только если приложение удалили: недоступная карта памяти или закрытый рабочий профиль стол не чистят. */
    private void loaded() {
        if (isFinishing()) return; icons.again(); boolean first = !ready; ready = true; if (fresh && first) { fresh = false; themes.firstDesk(); themes.save(); }
        if (!gonePkg.isEmpty()) { PackageManager pm = getPackageManager(); for (String p : new ArrayList<>(gonePkg)) { boolean here = false; try { pm.getApplicationInfo(p, 0); here = true; } catch (PackageManager.NameNotFoundException e) { } if (here) gonePkg.remove(p); } if (!gonePkg.isEmpty() && model.sweep(i -> !i.is("app") || !gonePkg.contains(i.app.split("/")[0]) || apps.all.containsKey(i.app))) save(false); gonePkg.clear(); }
        for (String k : new ArrayList<>(model.apps.keySet())) if (k.startsWith("@")) { String r = apps.real(k); if (r != null) { Cfg.Layer l = model.apps.remove(k), t = model.appLayer(r); if (t.empty()) t.read(l.write()); cfg.version++; } }
        model.sweep(i -> { if (i.is("app") && !apps.all.containsKey(i.app)) { String r = apps.real(i.app); if (r != null) { i.app = r; i.scope.app = model.appLayer(r); } } return true; }); desk.drawer.forget(); relayout(false); if (first) { if (!prefs.getBoolean("welcomed", false)) new Welcome(this).show(); else if (!asked(getIntent())) { tips.next(); if (prefs.getInt("probe_sdk", Build.VERSION.SDK_INT) != Build.VERSION.SDK_INT) snack(getString(R.string.probe_new), getString(R.string.measure), () -> new Probe(this).show(null)); } } if (panel.open()) panel.refresh();
    }
    @Override protected void onStart() { super.onStart(); visible = true; it = this; widgets.start(); phone.start(); dark(); gfx.watch(cfg.root.e(S.gfx_level) == S.level_auto || cfg.root.on(S.gfx_counter)); back.resume(); minute(); beat(); desk.notes(); desk.wake(); rules.check(); themes.holiday(); count(); if (ready) tips.next(); }
    @Override protected void onStop() { visible = false; back.pause(); phone.stop(); widgets.stop(); gfx.watch(false); ui.removeCallbacks(tick); desk.closeAllNow(); menu.close(); Open.stop(this); save(false); super.onStop(); }
    @Override protected void onPause() { if (back != null) back.leaving(); save(false); super.onPause(); } @Override protected void onResume() { super.onResume(); if (back != null) back.staying(); }
    @Override protected void onDestroy() { try { apps.service.unregisterCallback(changes); } catch (RuntimeException e) { } icons.close(); back.close(); widgets.stop(); gfx.close(); ui.removeCallbacks(tick); if (it == this) it = null; super.onDestroy(); }
    /** Файл темы из другого приложения или вход в настройки. Сначала показ, без согласия ничего не ставится. */
    private boolean asked(Intent i) {
        if (i == null) return false; String a = i.getAction(); if (Intent.ACTION_APPLICATION_PREFERENCES.equals(a)) { panel.main(); return true; } android.net.Uri u = Intent.ACTION_VIEW.equals(a) ? i.getData() : null; if (Intent.ACTION_SEND.equals(a)) try { android.os.Parcelable p = i.getParcelableExtra(Intent.EXTRA_STREAM); if (p instanceof android.net.Uri) u = (android.net.Uri) p; } catch (RuntimeException e) { }
        if (u == null) return false; String s = u.getScheme(); if (!"content".equals(s) || String.valueOf(u.getAuthority()).startsWith(getPackageName())) { toast(R.string.theme_bad); return true; } themes.from(u); return true;
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if (ready && prefs.getBoolean("welcomed", false) && asked(i)) return; boolean busy = panel.open() || menu.open() || !dialogs.isEmpty(); closeAll(); if (!busy || desk.open.to > 0 || desk.fold.to > 0) desk.home(); }
    void closeAll() { for (View v : new ArrayList<>(dialogs)) ((Ui.Go) v.getTag()).on(); menu.close(); panel.close(); frame.stop(); }
    @Override public void onBackPressed() { goBack(); }
    private void goBack() { if (!dialogs.isEmpty()) { ((Ui.Go) dialogs.get(dialogs.size() - 1).getTag()).on(); return; } if (menu.open()) { menu.close(); return; } if (panel.open()) { panel.back(); return; } if (frame.on()) { frame.stop(); return; } desk.back(); }
    @Override public void onConfigurationChanged(Configuration f) { super.onConfigurationChanged(f); dark(); gfx.display(); relayout(false); }
    @Override public void onTrimMemory(int l) { super.onTrimMemory(l); if (icons == null) return; if (l >= TRIM_MEMORY_BACKGROUND || l == TRIM_MEMORY_RUNNING_CRITICAL) { Pics.clear(); icons.trim(); } }
    @Override protected void onActivityResult(int code, int r, Intent d) { super.onActivityResult(code, r, d); if (code == Widgets.BIND || code == Widgets.SETUP) widgets.result(code, r); else files.result(code, r, d); } final Files files = new Files(this);
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] g) { boolean ok = g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED; if (asked != null) { Ui.Yes y = asked; asked = null; y.on(ok); } }
    private Ui.Yes asked; void allow(String perm, Ui.Yes y) { if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED) { y.on(true); return; } asked = y; requestPermissions(new String[]{perm}, 9); }

    // ---------- края экрана ----------
    int keyboard; private void insets(WindowInsets in) {
        int t, b, l, r, k; if (Build.VERSION.SDK_INT >= 30) { android.graphics.Insets s = in.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()); t = cfg.root.on(S.bars_status) ? s.top : in.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout()).top; b = cfg.root.on(S.bars_nav) ? s.bottom : 0; l = s.left; r = s.right; k = in.isVisible(WindowInsets.Type.ime()) ? in.getInsets(WindowInsets.Type.ime()).bottom : 0; } else { t = in.getStableInsetTop(); b = in.getStableInsetBottom(); l = in.getSystemWindowInsetLeft(); r = in.getSystemWindowInsetRight(); k = in.getSystemWindowInsetBottom() > b + 60 * Look.dp ? in.getSystemWindowInsetBottom() : 0; if (!cfg.root.on(S.bars_status)) t = 0; if (!cfg.root.on(S.bars_nav)) b = 0; }
        if (k != keyboard) { keyboard = k; desk.drawer.keyboard(k); panel.keyboard(k); for (View v : dialogs) Ui.above(this, v); } if (t != desk.inT || b != desk.inB || l != desk.inL || r != desk.inR) { desk.inT = t; desk.inB = b; desk.inL = l; desk.inR = r; relayout(false); }
    }
    private int barsNow = -1; void bars() {
        if (desk == null) return; Cfg.Scope s = cfg.root; int e = (desk.pages.isEmpty() ? s : desk.board().scope).e(S.bars_icons); boolean light, low; int desktop = 0; if (e != S.baricons_auto) light = e == S.baricons_light; else if (panel != null && panel.full()) light = Fill.light(panel.ui.bg) < .4; else if (desk.open.v > .6f) { Fill f = s.c(S.list_fill); light = s.n(S.list_alpha) > 55 ? Fill.light(f.a) < .4 : back == null || back.dark; } else { desktop = 1; light = back == null || back.dark || back.scope().e(S.wall_kind) == S.wallkind_system && !wallLight; } low = desktop == 0 || back == null || back.scope().e(S.wall_kind) == S.wallkind_system ? light : back.low; /* низ фона бывает тёмным при светлом верхе */ if (desktop == 1) { Fill a = s.c(S.bars_statusfill), b = s.c(S.bars_navfill); if ((a.a >>> 24) > 150) light = Fill.light(a.a) < .4; if ((b.a >>> 24) > 150) low = Fill.light(b.a) < .4; } boolean st = s.on(S.bars_status), nv = s.on(S.bars_nav); int now = (light ? 1 : 0) | (st ? 2 : 0) | (nv ? 4 : 0) | (low ? 8 : 0); if (now == barsNow) return; barsNow = now; View v = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= 30) { WindowInsetsController c = v.getWindowInsetsController(); if (c == null) { barsNow = -1; v.post(this::bars); return; } int m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; c.setSystemBarsAppearance((light ? 0 : WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS) | (low ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS), m); c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE); if (st) c.show(WindowInsets.Type.statusBars()); else c.hide(WindowInsets.Type.statusBars()); if (nv) c.show(WindowInsets.Type.navigationBars()); else c.hide(WindowInsets.Type.navigationBars()); }
        else v.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | (light || Build.VERSION.SDK_INT < 23 ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) | (low || Build.VERSION.SDK_INT < 26 ? 0 : View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) | (st ? 0 : View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY) | (nv ? 0 : View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY)); v.requestApplyInsets();
    }
    void dim(float v) { dimmer.setVisibility(v > 0 ? View.VISIBLE : View.GONE); dimmer.setAlpha(v); } void shade(float v) { shader.setVisibility(v > 0 ? View.VISIBLE : View.GONE); shader.setAlpha(v); }
    private boolean wallFlag, wallLight; void wallpaper(boolean on) {
        if (on == wallFlag) return; wallFlag = on; Window w = getWindow(); if (on) w.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER); else w.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER); w.setFormat(on ? PixelFormat.TRANSLUCENT : PixelFormat.OPAQUE); if (on) system();
    }
    /** Цвета системных обоев: сами обои Android приложению не отдаёт. */
    private void system() { if (Build.VERSION.SDK_INT < 27) return; WallpaperManager m = WallpaperManager.getInstance(this); android.app.WallpaperColors c = null; try { c = m.getWallpaperColors(WallpaperManager.FLAG_SYSTEM); } catch (RuntimeException e) { } if (c == null) return; int a = c.getPrimaryColor().toArgb(); Look.wallTone = 0xFF000000 | a; wallLight = Build.VERSION.SDK_INT >= 31 ? (c.getColorHints() & android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0 : Fill.light(a) > .45; walls(new int[]{a, c.getSecondaryColor() == null ? a : c.getSecondaryColor().toArgb(), c.getTertiaryColor() == null ? a : c.getTertiaryColor().toArgb()}); bars(); }
    void walls(int[] c) { if (c == null || c[0] == cfg.wall[0] && c[1] == cfg.wall[1] && c[2] == cfg.wall[2]) return; cfg.wall = c; cfg.version++; dark(); ui.post(() -> relayout(false)); }

    // ---------- имена и мелочи ----------
    @Override public SharedPreferences getSharedPreferences(String n, int m) { return super.getSharedPreferences(n, m); }
    String nameOf(Model.Item i) { String s = i.scope.s(S.icon_name); if (!s.isEmpty()) return s; if (i.is("app")) { Apps.App a = apps.all.get(i.app); return a == null ? "…" : a.label; } return i.is("folder") ? getString(R.string.folder) : typeName(i); }
    static int typeId(String t) { switch (t) { case "app": return R.string.i_app; case "folder": return R.string.folder; case "widget": return R.string.i_widget; case "stack": return R.string.i_stack; case "clock": return R.string.i_clock; case "text": return R.string.i_text; case "image": return R.string.i_image; case "shape": return R.string.i_shape; case "line": return R.string.i_line; case "button": return R.string.i_button; case "ring": return R.string.i_ring; case "bar": return R.string.i_bar; case "music": return R.string.i_music; case "contact": return R.string.i_contact; case "search": return R.string.i_search; default: return R.string.i_custom; } }
    String typeName(Model.Item i) { return getString(typeId(i.type)); } String many(int id, int n) { return res.getQuantityString(id, n, n); } String optionName(int k, int i) { return getString(Res.OPTION[Cfg.ENUM[k]][i + 1]); }
    String folderName(Model.Item a, Model.Item b) { Apps.App x = a.is("app") ? apps.all.get(a.app) : null, y = b.is("app") ? apps.all.get(b.app) : null; return x != null && y != null && x.kind == y.kind && x.kind >= 0 && x.kind < 9 ? getString(Drawer.kindName(x.kind)) : ""; }
    boolean calm() { return cfg.root.on(S.move_off) || Build.VERSION.SDK_INT >= 26 ? cfg.root.on(S.move_off) || !android.animation.ValueAnimator.areAnimatorsEnabled() : Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1) == 0; } float time(int k) { return calm() ? .001f : cfg.root.n(k) / 1000 * 100 / cfg.root.n(S.move_speed); }
    void buzz(boolean strong) { float v = cfg.root.n(S.move_vibe) / 100; if (v <= 0 || !visible) return; Vibrator m = (Vibrator) getSystemService(VIBRATOR_SERVICE); if (Build.VERSION.SDK_INT >= 26 && m != null && m.hasAmplitudeControl() && checkSelfPermission(android.Manifest.permission.VIBRATE) == PackageManager.PERMISSION_GRANTED) { try { m.vibrate(VibrationEffect.createOneShot(strong ? 18 : 9, Math.max(1, Math.round(255 * v * (strong ? 1 : .55f))))); return; } catch (RuntimeException e) { } } root.performHapticFeedback(strong ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.VIRTUAL_KEY); }
    void toast(int id) { snack(getString(id), null, null); } private View snack; void snack(String s, String act, Ui.Go g) {
        Ui.gone(snack); Ui u = new Ui(this); android.widget.LinearLayout l = u.row(); l.setBackground(Ui.round(Fill.mix(u.bg, u.ink, .14f), Ui.dp(24))); Ui.pad(l, 20, 4, act == null ? 20 : 6, 4); l.setMinimumHeight(Ui.dp(48)); android.widget.TextView t = u.text(s, 14.5f, u.ink, 500); Ui.pad(t, 0, 8, 0, 8); l.addView(t, new android.widget.LinearLayout.LayoutParams(-2, -2, 1)); if (act != null) l.addView(u.link(act, () -> { Ui.gone(l); g.on(); })); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL); p.setMargins(Ui.dp(20), 0, Ui.dp(20), Math.max(desk.inB, keyboard) + Ui.dp(22)); root.addView(l, p); snack = l; l.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); l.setAlpha(0); if (!calm()) l.setTranslationY(Ui.dp(16)); l.animate().alpha(1).translationY(0).setDuration(240).setInterpolator(Ui.OUT); l.postDelayed(() -> l.animate().alpha(0).setDuration(160).withEndAction(() -> Ui.gone(l)), act == null ? 3000 : 6000);
    }

    // ---------- изменения ----------
    /** Зовётся ДО правки: отсюда берётся «Отменить». */
    void before(String what) { model.before(what, System.currentTimeMillis()); }
    /** Правка закончена: пересобрать стол и сохранить. */
    void changed() { cfg.version++; relayout(true); save(false); }
    void relayout(boolean move) { if (desk.W == 0) return; model.layout(); desk.arrange(move); back.refresh(); bars(); desk.low(); phone.sensors(); beat(); }
    private int soonKey = -1; private boolean soon; /** Настройку крутят ползунком: пересборка не чаще кадра. */
    void set(Cfg.Scope s, int k, Object v) { if (k == S.easy_on) { easy(v instanceof Float && (Float) v != 0); return; } cfg.set(s, k, v); after(k); } void reset(Cfg.Scope s, int k) { if (k == S.easy_on) { easy(false); return; } cfg.reset(s, k); after(k); }
    /** Простой режим перекладывает стол целиком, одной записи в настройках ему мало. */
    private void easy(boolean on) { if (on != cfg.root.on(S.easy_on)) Quick.easy(this, on); }
    void after(int k) { soonKey = k; if (soon) return; soon = true; root.postOnAnimation(() -> { soon = false; every(); }); }
    /** Всё, что зависит от настроек, приводится к новым значениям. */
    void every() { if (desk.W == 0) return; dark(); gfx.apply(); gfx.watch(visible && (cfg.root.e(S.gfx_level) == S.level_auto || cfg.root.on(S.gfx_counter))); count(); sound.refresh(); barsNow = -1; root.requestApplyInsets(); relayout(false); back.media(); if (panel.open()) panel.repaint(); save(false); }
    private final Runnable saver = () -> themes.save(); void save(boolean now) { ui.removeCallbacks(saver); if (now) saver.run(); else ui.postDelayed(saver, 700); }
    void undo(boolean redo) { if (locked()) { lockHint(); return; } String s = model.undo(redo); if (s == null) { toast(redo ? R.string.redo_none : R.string.undo_none); return; } themes.restore(s); }
    /** Модель прочитана заново: темы, отмена, загрузка. */
    void replaced() { widgets.forget(); desk.drawer.forget(); cfg.version++; desk.pos.to = Math.min(desk.pos.to, Math.max(0, model.pages.size() - 1)); every(); }

    void dark() { int t = cfg.root.e(S.color_theme); boolean d = true; if (t == S.theme_light) d = false; else if (t == S.theme_system) d = (Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_NO; else if (t == S.theme_time) { int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY), a = Math.round(cfg.root.n(S.color_from)), z = Math.round(cfg.root.n(S.color_to)); d = a <= z ? h >= a && h < z : h >= a || h < z; } else if (t == S.theme_wall) d = Fill.light(cfg.wall[0]) < .45; if (d != cfg.dark) { cfg.setDark(d); if (desk != null && desk.W > 0) ui.post(() -> { relayout(false); if (panel.open()) panel.repaint(); }); } }
    void minute() { boolean d = cfg.dark; dark(); if (desk.W > 0 && d == cfg.dark) { if (cfg.root.on(S.live_clock) || cfg.root.on(S.live_calendar)) desk.tick(); desk.refresh(); } rules.check(); }
    private final Runnable tick = this::beat; /** Секунды и кольца: раз в секунду, только если они есть на видимой странице. */ private void beat() { ui.removeCallbacks(tick); if (!visible || desk.W == 0) return; boolean sec = false; for (Board b : new Board[]{desk.pages.isEmpty() ? desk.under : desk.board(), desk.under, desk.over}) for (Board.Cell c : b.cells) sec |= Elem.seconds(c.item); if (sec) { desk.refresh(); ui.postDelayed(tick, 1000 - System.currentTimeMillis() % 1000); } }
    private void count() { boolean on = cfg.root.on(S.gfx_counter); if (on && counter == null) { counter = new Counter(this); root.addView(counter, new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.END)); } else if (!on && counter != null) { Ui.gone(counter); counter = null; } }

    // ---------- замок ----------
    boolean locked() { return cfg.root.on(S.lock_on); } void lockHint() { snack(getString(R.string.locked), getString(R.string.unlock), this::unlock); }
    void unlock() { Ui.Go g = () -> { cfg.set(cfg.root, S.lock_on, 0f); every(); toast(R.string.unlocked); }; if (cfg.root.e(S.lock_by) == S.lockby_phone) prove(g); else g.on(); }
    private Ui.Go proven; /** Отпечаток или PIN спрашивает сам телефон, лаунчер их не видит. */
    void prove(Ui.Go g) {
        KeyguardManager k = (KeyguardManager) getSystemService(KEYGUARD_SERVICE); if (Build.VERSION.SDK_INT < 23 ? !k.isKeyguardSecure() : !k.isDeviceSecure()) { snack(getString(R.string.no_pin), null, null); g.on(); return; }
        if (Build.VERSION.SDK_INT >= 30) { new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle(getString(R.string.app)).setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK | android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build().authenticate(new android.os.CancellationSignal(), getMainExecutor(), new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() { @Override public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r) { g.on(); } }); return; }
        Intent i = k.createConfirmDeviceCredentialIntent(getString(R.string.app), null); if (i == null) { g.on(); return; } files.wait(i, (r, d) -> { if (r == RESULT_OK) g.on(); });
    }

    // ---------- запуск ----------
    void launch(String key, RectF from, Cfg.Scope s) {
        Apps.App a = apps.all.get(key); if (a == null) { toast(R.string.app_gone); return; } if (s == null) s = model.apps.containsKey(key) ? cfg.root : cfg.root; int fx = calm() ? S.openfx_none : s.e(S.open_fx); Rect r = from == null ? new Rect(desk.W / 2 - 1, desk.H / 2 - 1, desk.W / 2 + 1, desk.H / 2 + 1) : new Rect(Math.round(from.left), Math.round(from.top), Math.round(from.right), Math.round(from.bottom)); desk.drawer.leave();
        ActivityOptions o; if (fx == S.openfx_system) o = Build.VERSION.SDK_INT >= 23 ? ActivityOptions.makeClipRevealAnimation(root, r.left, r.top, r.width(), r.height()) : ActivityOptions.makeScaleUpAnimation(root, r.left, r.top, r.width(), r.height()); else if (fx == S.openfx_grow) o = ActivityOptions.makeScaleUpAnimation(root, r.left, r.top, r.width(), r.height()); else if (fx == S.openfx_none) o = ActivityOptions.makeCustomAnimation(this, 0, 0); else { Open.play(this, fx, r, Math.round(s.n(S.open_time) * 100 / cfg.root.n(S.move_speed)), key); o = ActivityOptions.makeCustomAnimation(this, R.anim.show, R.anim.stay); }
        try { apps.service.startMainActivity(a.cn, a.user, r, o.toBundle()); apps.count(key); sound.play(S.sound_launch); } catch (RuntimeException e) { Open.stop(this); toast(R.string.app_no); }
    }
    void start(Intent i) { try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { toast(R.string.app_no); } } void send(PendingIntent p) { try { if (Build.VERSION.SDK_INT >= 34) { ActivityOptions o = ActivityOptions.makeBasic(); o.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED); p.send(this, 0, null, null, null, null, o.toBundle()); } else p.send(); } catch (PendingIntent.CanceledException e) { toast(R.string.app_no); } }
    void call(Model.Item i) { String n = i.app; if (n.isEmpty()) { toast(R.string.no_number); return; } Uri u = Uri.fromParts("tel", n, null); if (cfg.root.on(S.easy_on) && cfg.root.on(S.easy_call) && (Build.VERSION.SDK_INT < 23 || checkSelfPermission(android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED)) start(new Intent(Intent.ACTION_CALL, u)); else start(new Intent(Intent.ACTION_DIAL, u)); }
    void uninstall(String key) { Apps.App a = apps.all.get(key); if (a == null) return; Intent i = new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", a.cn.getPackageName(), null)); if (a.work) i.putExtra(Intent.EXTRA_USER, a.user); start(i); } void info(String key) { Apps.App a = apps.all.get(key); if (a != null) try { apps.service.startAppDetailsActivity(a.cn, a.user, null, null); } catch (RuntimeException e) { toast(R.string.app_no); } }
    void remove(Model.Item i) { before("remove " + System.identityHashCode(i)); model.detach(i); String n = nameOf(i); changed(); snack(getString(R.string.removed, n), getString(R.string.undo), () -> undo(false)); }
    void search() { int o = cfg.root.e(S.search_open); if (o == S.searchopen_web) { Intent i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, ""); if (i.resolveActivity(getPackageManager()) == null) i = new Intent("android.search.action.GLOBAL_SEARCH"); if (i.resolveActivity(getPackageManager()) != null) { start(i); return; } } else if (o == S.searchopen_voice) { Intent i = new Intent(Intent.ACTION_VOICE_COMMAND); if (i.resolveActivity(getPackageManager()) != null) { start(i); return; } } desk.list(true); desk.drawer.type(); }
    void askNotes() { Ui.ask(this, getString(R.string.notes_title), getString(R.string.notes_why), getString(R.string.open_settings), false, () -> start(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))); }
    void askKeys() { Ui.ask(this, getString(R.string.keys_title), getString(R.string.keys_why), getString(R.string.open_settings), false, () -> start(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))); }
    boolean isHome() { android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY); return r != null && r.activityInfo.packageName.equals(getPackageName()); }
    void makeHome() { if (Build.VERSION.SDK_INT >= 29) { android.app.role.RoleManager m = getSystemService(android.app.role.RoleManager.class); if (m != null && m.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) && !m.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) { files.wait(m.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), (r, d) -> { if (panel.open()) panel.refresh(); }); return; } } start(new Intent(Settings.ACTION_HOME_SETTINGS)); }

    // ---------- действия ----------
    private boolean torch; void act(String a, RectF from) { if (desk.blank()) return;
        if (a == null || a.isEmpty() || a.equals("none")) return; int c = a.indexOf(':'); String v = c < 0 ? "" : a.substring(c + 1), n = c < 0 ? a : a.substring(0, c);
        switch (n) {
            case "list": desk.list(true); break; case "search": search(); break; case "shade": shadePanel(false); break; case "quick": shadePanel(true); break; case "home": desk.go(Math.round(cfg.root.n(S.page_home)) - 1, false); break; case "page": try { desk.go(Math.max(0, Math.min(model.shown.size(), Integer.parseInt(v)) - 1), false); } catch (NumberFormatException e) { } break; case "next": desk.go((desk.now() + 1) % desk.pages.size(), false); break; case "prev": desk.go((desk.now() - 1 + desk.pages.size()) % desk.pages.size(), false); break;
            case "app": { String k = apps.real(v); if (k != null) launch(k, from, null); else toast(R.string.app_gone); break; } case "folder": break; case "style": if (guard()) themes.style(v, true); break; case "theme": if (guard()) themes.use(v); break; case "mode": if (guard()) rules.mode(v); break; case "surprise": if (guard()) themes.surprise(); break;
            case "lock": if (Build.VERSION.SDK_INT < 28) toast(R.string.needs_new); else if (!Keys.press(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)) askKeys(); break; case "recents": if (!Keys.press(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_RECENTS)) askKeys(); break; case "locker": if (locked()) unlock(); else { cfg.set(cfg.root, S.lock_on, 1f); every(); toast(R.string.lock_done); } break;
            case "settings": if (guard()) panel.main(); break; case "edit": if (guard()) panel.desk(); break; case "pages": if (guard()) panel.pages(); break; case "wallpaper": if (guard()) panel.wall(); break; case "hidden": panel.hiddenApps(); break; case "dark": if (guard()) { before("dark"); cfg.set(cfg.root, S.color_theme, (float) (cfg.dark ? S.theme_light : S.theme_dark)); every(); } break;
            case "clock": role("clock", from); break; case "calendar": role("calendar", from); break; case "camera": role("camera", from); break; case "dial": start(new Intent(Intent.ACTION_DIAL)); break; case "assistant": start(new Intent(Intent.ACTION_VOICE_COMMAND)); break; case "volume": ((android.media.AudioManager) getSystemService(AUDIO_SERVICE)).adjustStreamVolume(android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.ADJUST_SAME, android.media.AudioManager.FLAG_SHOW_UI); break;
            case "play": phone.key(1); break; case "song_next": phone.key(2); break; case "song_prev": phone.key(0); break; case "torch": light(); break; default: }
    }
    private boolean guard() { if (locked()) { lockHint(); return false; } return true; } private void role(String r, RectF f) { String k = apps.roles.get(r); if (k != null) launch(k, f, null); else toast(R.string.app_gone); }
    private void light() { if (Build.VERSION.SDK_INT < 23) { toast(R.string.needs_new); return; } try { android.hardware.camera2.CameraManager m = (android.hardware.camera2.CameraManager) getSystemService(CAMERA_SERVICE); for (String id : m.getCameraIdList()) if (Boolean.TRUE.equals(m.getCameraCharacteristics(id).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE))) { torch = !torch; m.setTorchMode(id, torch); return; } } catch (Exception e) { } toast(R.string.no_torch); }
    /** Шторку умеет открывать только закрытый вызов системы. Не вышло: через специальные возможности. */
    private void shadePanel(boolean quick) { try { Object s = getSystemService("statusbar"); s.getClass().getMethod(quick ? "expandSettingsPanel" : "expandNotificationsPanel").invoke(s); } catch (Exception e) { if (!Keys.press(quick ? android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS : android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)) askKeys(); } }
    void menu(Board b, Board.Cell c) { menu.show(b, c); } void menuOff() { menu.close(); } void edit(String what, Model.Item i) { if (locked()) { lockHint(); return; } panel.edit(what, i); }
}
