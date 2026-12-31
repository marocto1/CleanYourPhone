package dev.marocto.cleanhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Настройки. Половина экрана: сверху живой уменьшенный стол, снизу строки. Касание вещи на столе открывает её настройки. */
final class Panel {
    interface Body { void on(LinearLayout l); }
    static final class Page { final String title; final boolean half; final Body body; Ui.Go gone; int y; String what = ""; Page(String t, boolean h, Body b) { title = t; half = h; body = b; } }
    final Home h; Ui ui; final List<Page> stack = new ArrayList<>(); final Rows rows; final Shelf shelf; private FrameLayout box; private Sheet sheet; private ScrollView scroll; private boolean held; private int kb; private String look = ""; String find = ""; private EditText seek; private Ui.Go found;
    Panel(Home h) { this.h = h; ui = new Ui(h); rows = new Rows(this); shelf = new Shelf(this); }

    // ---------- окно ----------
    boolean open() { return !stack.isEmpty(); } boolean full() { return open(); } Page top() { return stack.get(stack.size() - 1); }
    private int tall(boolean half) { int full = h.desk.H - h.desk.inT - Ui.dp(4); return half ? Math.min(full, Math.round(h.desk.H * .54f) + kb) : full; }
    /** Лист снизу. Фон тянется ниже края: при резком движении под ним не видно дыры. */
    private final class Sheet extends LinearLayout {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private float y0, x0, t0; private VelocityTracker vt; private boolean drag;
        Sheet(Context c) { super(c); setOrientation(VERTICAL); setWillNotDraw(false); }
        @Override protected void onDraw(Canvas c) { p.setColor(ui.bg); float r = Ui.dp(28); c.drawRoundRect(0, 0, getWidth(), getHeight() + h.desk.H, r, r, p); p.setColor(ui.line); c.drawRoundRect(getWidth() / 2f - Ui.dp(17), Ui.dp(8), getWidth() / 2f + Ui.dp(17), Ui.dp(12), Ui.dp(2), Ui.dp(2), p); }
        /** Строки растворяются над системными кнопками, а не лезут под них. */
        private android.graphics.LinearGradient veil; private int veilAt, veilOf;
        @Override protected void dispatchDraw(Canvas c) { super.dispatchDraw(c); int b = h.desk.inB; if (b <= 0 || kb > 0) return; int hh = getHeight(), t = hh - b - Ui.dp(20); if (veil == null || veilAt != hh || veilOf != ui.bg) { veilAt = hh; veilOf = ui.bg; veil = new android.graphics.LinearGradient(0, t, 0, hh - b * .45f, ui.bg & 0xFFFFFF, ui.bg | 0xFF000000, android.graphics.Shader.TileMode.CLAMP); } p.setShader(veil); c.drawRect(0, t, getWidth(), hh, p); p.setShader(null); }
        /** За шапку лист тянется вниз и закрывается, если его бросили или увели далеко. */
        @Override public boolean onInterceptTouchEvent(MotionEvent e) { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { y0 = e.getRawY(); x0 = e.getRawX(); t0 = getTranslationY(); drag = false; if (vt != null) vt.recycle(); vt = VelocityTracker.obtain(); at(e); return false; } if (vt != null) at(e); if (e.getActionMasked() == MotionEvent.ACTION_MOVE && e.getY() - e.getRawY() + y0 < Ui.dp(76) && e.getRawY() - y0 > Ui.dp(9) && Math.abs(e.getRawY() - y0) > Math.abs(e.getRawX() - x0)) { animate().cancel(); drag = true; return true; } return false; }
        private void at(MotionEvent e) { MotionEvent q = MotionEvent.obtain(e); q.setLocation(e.getRawX(), e.getRawY()); vt.addMovement(q); q.recycle(); }
        @Override public boolean onTouchEvent(MotionEvent e) { int a = e.getActionMasked(); if (vt != null) at(e); if (a == MotionEvent.ACTION_MOVE) { if (!drag && Math.abs(e.getRawY() - y0) > Ui.dp(9)) drag = true; if (drag) setTranslationY(Math.max(0, t0 + e.getRawY() - y0)); } else if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && drag) { drag = false; vt.computeCurrentVelocity(1000); float v = vt.getYVelocity(); if (getTranslationY() + v * .16f > getHeight() * .42f) close(); else animate().translationY(0).setDuration(260).setInterpolator(Ui.SHEET); } return true; }
    }
    void push(String title, boolean half, Body b) { push(title, half, b, null); }
    void push(String title, boolean half, Body b, Ui.Go gone) { push(title, half, "", b, gone); }
    void push(String title, boolean half, String what, Body b, Ui.Go gone) { if (open()) top().y = scroll.getScrollY(); Page p = new Page(title, half, b); p.gone = gone; p.what = what; stack.add(p); show(1); }
    void back() { if (stack.size() < 2) { close(); return; } Page p = stack.remove(stack.size() - 1); if (p.gone != null) p.gone.on(); show(-1); }
    /** Закрыть верхние страницы до нужной: выбор сделан. */
    void swap(String title, boolean half, Body b) { Page p = stack.remove(stack.size() - 1); if (p.gone != null) p.gone.on(); push(title, half, b); }
    void close() { known = false;
        if (!open()) return; for (int n = stack.size() - 1; n >= 0; n--) if (stack.get(n).gone != null) stack.get(n).gone.on(); stack.clear(); find = ""; final FrameLayout b = box; final Sheet s = sheet; box = null; sheet = null; scroll = null; hide(b); b.setOnClickListener(null); b.setClickable(false); s.animate().translationY(s.getHeight()).setDuration(h.calm() ? 1 : 240).setInterpolator(Ui.OUT).withEndAction(() -> Ui.gone(b)); mini(0); scene(""); h.bars(); h.save(false); h.tips.next();
    }
    private void hide(View v) { ((android.view.inputmethod.InputMethodManager) h.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0); }
    private void show(int dir) {
        h.menu.close(); h.frame.stop(); Page p = top(); int was = sheet == null ? 0 : sheet.getHeight() - Math.round(sheet.getTranslationY()), to = tall(p.half); boolean first = box == null;
        if (first) { ui = new Ui(h); box = new FrameLayout(h); box.setClipChildren(false); sheet = new Sheet(h); box.addView(sheet, new FrameLayout.LayoutParams(-1, to, Gravity.BOTTOM)); h.top.addView(box, new FrameLayout.LayoutParams(-1, -1)); } else { hide(sheet); sheet.getLayoutParams().height = to; sheet.requestLayout(); }
        build(); if (h.calm()) { sheet.setTranslationY(0); sheet.setAlpha(0); sheet.animate().alpha(1).setDuration(160); } else { sheet.setTranslationY(to - was); sheet.animate().translationY(0).setDuration(first ? 360 : 260).setInterpolator(Ui.SHEET); if (!first) { scroll.setAlpha(0); scroll.setTranslationX(dir * Ui.dp(22)); scroll.animate().alpha(1).translationX(0).setDuration(200).setInterpolator(Ui.OUT); } } mini(p.half ? 1 : 2); scene(p.what); h.bars();
    }
    /** Стол становится маленьким над листом, но остаётся живым: видно каждую правку. */
    private void mini(int how) {
        View s = h.stage; float free = h.desk.H - Math.round(h.desk.H * .54f) - h.desk.inT - Ui.dp(22), k = how == 1 ? free / h.desk.H : 1; s.setPivotX(h.desk.W / 2f); s.setPivotY(0); final float r = Ui.dp(24) / k; if (how == 1) { s.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r); } }); s.setClipToOutline(true); }
        under(how); if (how != 2) s.setVisibility(View.VISIBLE); s.animate().scaleX(k).scaleY(k).translationY(how == 1 ? h.desk.inT + Ui.dp(10) : 0).setDuration(h.calm() ? 1 : how == 0 ? 280 : 360).setInterpolator(how == 0 ? Ui.OUT : Ui.SHEET).withEndAction(() -> { if (how == 2 && open() && !top().half) s.setVisibility(View.INVISIBLE); if (how == 0 && !open()) { s.setClipToOutline(false); s.setOutlineProvider(null); h.root.setBackgroundColor(0); } });
    }
    /** Что показать на маленьком столе: список, папку или обычную страницу. */
    private void scene(String what) { if (what.equals("list")) { if (h.desk.fold.to > 0) h.desk.fold(false); h.desk.list(true); } else { if (h.desk.open.to > 0) h.desk.list(false); if (what.equals("folder")) { if (h.desk.fold.to == 0) for (Board b : new Board[]{h.desk.board(), h.desk.dock}) for (Board.Cell c : b.cells) if (c.item.is("folder") && h.desk.fold.to == 0) h.desk.openFolder(c.item, b, c); } else if (h.desk.fold.to > 0) h.desk.fold(false); } }

    private void build() {
        Page p = top(); sheet.removeAllViews(); look = ui.bg + "," + ui.ink + "," + ui.accent + "," + ui.k; LinearLayout bar = ui.row(); Ui.pad(bar, 8, 18, 8, 4); boolean many = stack.size() > 1; if (many) bar.addView(ui.icon(Ui.Glyph.BACK, R.string.back, this::back)); TextView t = ui.text(p.title, p.title.length() > 22 ? (many ? 17 : 20) : many ? 19 : 23, ui.ink, 600); t.setPadding(many ? Ui.dp(4) : Ui.dp(14), 0, 0, 0); t.setMaxLines(3); t.setEllipsize(android.text.TextUtils.TruncateAt.END); bar.addView(t, Ui.lp(0, -2, 1f));
        View u = ui.icon(Ui.Glyph.UNDO, R.string.undo, () -> h.undo(false)), q = ui.icon(Ui.Glyph.REDO, R.string.redo, () -> h.undo(true)); boolean a = h.model.canUndo(), b = h.model.canRedo(); u.setAlpha(a ? 1 : .3f); u.setEnabled(a); q.setAlpha(b ? 1 : .3f); q.setEnabled(b); bar.addView(u); if (b) bar.addView(q); bar.addView(ui.icon(Ui.Glyph.CLOSE, R.string.close, this::close)); sheet.addView(bar, Ui.lp(-1, -2, 0f));
        scroll = new ScrollView(h) { @Override public boolean dispatchTouchEvent(MotionEvent e) { int m = e.getActionMasked(); if (m == MotionEvent.ACTION_DOWN) held = true; else if (m == MotionEvent.ACTION_UP || m == MotionEvent.ACTION_CANCEL) { held = false; if (late) later(); } return super.dispatchTouchEvent(e); } }; scroll.setVerticalScrollBarEnabled(false); scroll.setClipToPadding(false); scroll.setFillViewport(false); scroll.setPadding(0, 0, 0, h.desk.inB + Ui.dp(24)); LinearLayout l = ui.col(); p.body.on(l); scroll.addView(l); sheet.addView(scroll, Ui.lp(-1, 0, 1f)); if (kb > 0) scroll.setPadding(0, 0, 0, (p.half ? 0 : kb) + Ui.dp(24));
        if (p.y > 0) { final ScrollView v = scroll; final int y = p.y; v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() { @Override public boolean onPreDraw() { v.getViewTreeObserver().removeOnPreDrawListener(this); v.scrollTo(0, y); return true; } }); }
    }
    /** Собрать страницу заново, не сдвигая её под пальцем. */
    void refresh() { late = false; if (!open() || sheet == null) return; if (held) { late = true; return; } View f = sheet.findFocus(); if (f instanceof EditText) { if (f == seek) found.on(); return; } top().y = scroll.getScrollY(); ui = new Ui(h); sheet.invalidate(); build(); under(pose); h.bars(); }
    private int pose; /** Цвет позади уменьшенного стола: меняется вместе с темой. */ private void under(int how) { pose = how; h.root.setBackgroundColor(how == 0 ? 0 : h.back.system ? 0x66000000 : Fill.mix(ui.bg, Fill.light(ui.bg) < .18 ? 0xFFFFFFFF : 0xFF000000, .06f) | 0xFF000000); }
    private boolean late; private final Runnable again = this::refresh; void later() { Home.ui.removeCallbacks(again); Home.ui.postDelayed(again, 210); }
    /** Настройки поменялись: цвета самой панели могли стать другими. */
    void repaint() { Ui n = new Ui(h); if (!(n.bg + "," + n.ink + "," + n.accent + "," + n.k).equals(look)) later(); }
    void keyboard(int px) { kb = px; if (sheet == null) return; Page p = top(); sheet.getLayoutParams().height = tall(p.half); sheet.requestLayout(); scroll.setPadding(0, 0, 0, px == 0 ? h.desk.inB + Ui.dp(24) : (p.half ? px : px) + Ui.dp(24)); View f = sheet.findFocus(); if (f != null && px > 0) f.post(() -> f.requestRectangleOnScreen(new android.graphics.Rect(0, 0, f.getWidth(), f.getHeight()))); }

    // ---------- куда идти ----------
    void main() { reset(); push(h.getString(R.string.settings), false, this::mainBody); } private void reset() { known = false; for (int n = stack.size() - 1; n >= 0; n--) if (stack.get(n).gone != null) stack.get(n).gone.on(); stack.clear(); }
    void desk() { reset(); push(h.getString(R.string.edit_desk), true, shelf::desk); } void pages() { reset(); push(h.getString(R.string.pages_title), true, shelf::pages); } void wall() { reset(); push(h.getString(R.string.wall_title), true, shelf::wall); }
    /** Хозяин уже показал PIN или отпечаток, пока открыта эта панель. */
    private boolean known; /** Скрытое под замком: имена этих приложений никому не показываем и снять замок не даём. */
    boolean shut() { return !known && h.cfg.root.on(S.hidden_lock); }
    void knock(Ui.Go g) { if (shut()) h.prove(() -> { known = true; g.on(); }); else g.on(); }
    void hiddenApps() { knock(() -> { boolean k = known; reset(); known = k; push(h.getString(R.string.hidden_title), false, shelf::hidden); }); }
    void preview(Themes.Pack p) { push(p.name, false, l -> shelf.preview(l, p), () -> { if (p.dir != null) Files.wipe(p.dir); }); }
    /** Правка одной вещи: зовут долгое нажатие и касание маленького стола. */
    void edit(String what, Model.Item i) {
        if (h.locked()) { h.lockHint(); return; } if (stack.size() > 6) reset(); switch (what) { case "dock": rows.section("dock", h.cfg.dock, null); break; case "search": rows.section("search", h.cfg.root, null); break; case "dots": rows.section("pages", h.cfg.root, null); break; case "list": rows.section("list", h.cfg.list, null); break; case "wall": push(h.getString(R.string.wall_title), true, shelf::wall); break; default: if (i != null) shelf.item(i); else rows.section(what, h.cfg.root, null); }
    }
    void pick(Board b, Model.Item i) { h.buzz(false); if (b == h.desk.drawer.board) { rows.section("icons", h.cfg.list, null); return; } while (stack.size() > 1 && top().what.startsWith("item")) stack.remove(stack.size() - 1); if (open() && top().what.startsWith("item")) stack.remove(stack.size() - 1); shelf.item(i); }

    // ---------- главная страница ----------
    private static final int[] GLYPH = {Ui.Glyph.GRID, Ui.Glyph.PAGES, Ui.Glyph.SHAPE, Ui.Glyph.TEXT, Ui.Glyph.DOCK, Ui.Glyph.FOLDER, Ui.Glyph.MENU, Ui.Glyph.FIND, Ui.Glyph.CLOCK, Ui.Glyph.HAND, Ui.Glyph.MOVE, Ui.Glyph.IMAGE, Ui.Glyph.STYLE, Ui.Glyph.WIDGET, Ui.Glyph.SPARK, Ui.Glyph.BELL, Ui.Glyph.MENU, Ui.Glyph.BARS, Ui.Glyph.SPARK, Ui.Glyph.CHIP, Ui.Glyph.SHAPE, Ui.Glyph.SOUND, Ui.Glyph.CHIP, Ui.Glyph.LOCK, Ui.Glyph.MUSIC, Ui.Glyph.USER};
    boolean all() { return h.prefs.getBoolean("full", false); }
    private void mainBody(LinearLayout l) {
        LinearLayout results = ui.col(), rest = ui.col(); EditText e = ui.field(find, h.getString(R.string.find_set), false, s -> { boolean was = find.trim().isEmpty(); find = s; results.removeAllViews(); boolean none = s.trim().isEmpty(); rest.setVisibility(none ? View.VISIBLE : View.GONE); if (!none) results(results, s.trim()); }); e.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI); seek = e; found = () -> { if (find.trim().isEmpty()) return; results.removeAllViews(); results(results, find.trim()); }; l.addView(e, Ui.lp(-1, -2, 12, 6, 12, 10)); l.addView(results); l.addView(rest); if (!find.trim().isEmpty()) { rest.setVisibility(View.GONE); results(results, find.trim()); }
        if (!h.isHome()) { LinearLayout c = ui.card(rest); c.addView(ui.line(h.getString(R.string.make_home), h.getString(R.string.make_home_why), ui.more(), h::makeHome)); }
        ui.grid(rest, 3, ui.tile(Ui.Glyph.STYLE, h.getString(R.string.t_styles), () -> push(h.getString(R.string.t_styles), true, shelf::styles)), ui.tile(Ui.Glyph.IMAGE, h.getString(R.string.wall_title), () -> push(h.getString(R.string.wall_title), true, shelf::wall)), ui.tile(Ui.Glyph.SPARK, h.getString(R.string.ai_tile), () -> new Ask(h).start()), ui.tile(Ui.Glyph.EDIT, h.getString(R.string.edit_desk), () -> push(h.getString(R.string.edit_desk), true, shelf::desk)), ui.tile(Ui.Glyph.PAGES, h.getString(R.string.pages_title), () -> push(h.getString(R.string.pages_title), true, shelf::pages)), ui.tile(Ui.Glyph.SAVE, h.getString(R.string.themes_title), () -> push(h.getString(R.string.themes_title), false, shelf::themes)));
        LinearLayout sw = ui.card(rest); sw.addView(ui.toggle(h.getString(R.string.all_settings), h.getString(all() ? R.string.all_on : R.string.all_off, S.COUNT), all(), b -> { h.prefs.edit().putBoolean("full", b).apply(); later(); }));
        if (all()) { rest.addView(ui.head(h.getString(R.string.sections))); LinearLayout c = ui.card(rest); for (int n = 0; n < S.SECTIONS.length; n++) { final String id = S.SECTIONS[n]; if (id.equals("elem")) continue; int ch = 0; for (int k = 0; k < S.COUNT; k++) if (Cfg.SECTION[k] == n && Cfg.SCOPES[k].indexOf('L') >= 0 && h.cfg.changed(h.cfg.root, k)) ch++; c.addView(lead(GLYPH[Math.min(n, GLYPH.length - 1)], h.getString(Res.SECTION[n]), ch > 0 ? h.many(R.plurals.changed_n, ch) : null, () -> rows.section(id, h.cfg.root, null))); } }
        else { int sec = -1; LinearLayout c = null; for (int k = 0; k < S.COUNT; k++) { if (!Cfg.simple(k) || !Cfg.shown(h.cfg.root, k)) continue; if (Cfg.SECTION[k] != sec) { sec = Cfg.SECTION[k]; rest.addView(ui.head(h.getString(Res.SECTION[sec]))); c = ui.card(rest); } Cfg.Scope s = rows.best(k); rows.row(c, s, k, false); } }
        rest.addView(ui.head(h.getString(R.string.phone_part))); LinearLayout g = ui.card(rest); g.addView(lead(Ui.Glyph.CHIP, h.getString(R.string.gfx_title), h.getString(R.string.gfx_now, h.optionName(S.gfx_level, h.gfx.level + 1), Math.round(h.gfx.hz)), () -> push(h.getString(R.string.gfx_title), true, shelf::graphics))); g.addView(lead(Ui.Glyph.HAND, h.getString(R.string.modes_title), h.getString(R.string.modes_why), () -> push(h.getString(R.string.modes_title), false, shelf::modes))); g.addView(lead(Ui.Glyph.RULE, h.getString(R.string.rules_title), h.getString(R.string.rules_why), () -> push(h.getString(R.string.rules_title), false, shelf::rules))); g.addView(lead(Ui.Glyph.EYE, h.getString(R.string.hidden_title), null, () -> knock(() -> push(h.getString(R.string.hidden_title), false, shelf::hidden)))); g.addView(lead(Ui.Glyph.GRID, h.getString(R.string.groups_title), h.getString(R.string.groups_why), () -> push(h.getString(R.string.groups_title), false, shelf::groups)));
        g.addView(lead(Ui.Glyph.USER, h.getString(R.string.easy_title), h.getString(R.string.easy_why), () -> push(h.getString(R.string.easy_title), true, shelf::easy))); g.addView(lead(Ui.Glyph.CAKE, h.getString(R.string.hol_title), h.getString(R.string.hol_why), () -> push(h.getString(R.string.hol_title), true, shelf::holidays))); rest.addView(ui.head(h.getString(R.string.other_part))); LinearLayout o = ui.card(rest); o.addView(lead(Ui.Glyph.SAVE, h.getString(R.string.backup_title), h.getString(R.string.backup_why), () -> push(h.getString(R.string.backup_title), false, shelf::backup))); o.addView(lead(Ui.Glyph.HOME, h.getString(R.string.move_title), h.getString(R.string.move_why), () -> push(h.getString(R.string.move_title), false, shelf::moving))); o.addView(lead(Ui.Glyph.LANG, h.getString(R.string.lang_title), h.getString(R.string.lang_name), () -> push(h.getString(R.string.lang_title), false, shelf::language))); o.addView(lead(Ui.Glyph.LOCK, h.getString(R.string.access_title), h.getString(R.string.access_why), () -> push(h.getString(R.string.access_title), false, shelf::access))); o.addView(lead(Ui.Glyph.INFO, h.getString(R.string.about_title), null, () -> push(h.getString(R.string.about_title), false, shelf::about))); o.addView(lead(Ui.Glyph.RESET, h.getString(R.string.reset_all), null, this::resetAll));
    }
    LinearLayout lead(int glyph, CharSequence t, CharSequence sub, Ui.Go g) { LinearLayout l = ui.line(t, sub, ui.more(), g); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24)); p.setMarginEnd(Ui.dp(16)); l.addView(new Ui.Glyph(h, glyph, ui.ink), 0, p); return l; }
    private void resetAll() { Ui.ask(h, h.getString(R.string.reset_all_q), h.getString(R.string.reset_all_why), h.getString(R.string.reset_all_do), true, () -> { h.before("resetall"); Cfg c = h.cfg; boolean shut = shut(); c.user.clear(); c.userLight.clear(); c.levels.clear(); c.dock.own.clear(); c.list.own.clear(); c.folder.own.clear(); for (Model.Page p : h.model.pages) p.scope.own.clear(); for (Cfg.Layer a : h.model.apps.values()) a.clear(); h.model.sweep(i -> { if (i.icon()) { Object n = i.scope.own.get(S.icon_name); i.scope.own.clear(); if (n != null) i.scope.own.put(S.icon_name, n); if (i.inner != null) i.inner.own.clear(); } return true; }); if (shut) c.set(c.root, S.hidden_lock, 1f); h.replaced(); refresh(); h.snack(h.getString(R.string.reset_done), h.getString(R.string.undo), () -> h.undo(false)); }); }

    // ---------- поиск ----------
    private String[] words;
    /** Ищем по названию, группе, разделу, вариантам и скрытым словам. Ошибка в одной букве не мешает. */
    private void results(LinearLayout l, String q) {
        if (words == null) try { words = new String(Files.bytes(h.getAssets().open("words.txt"), 1 << 20), "UTF-8").split("\n", -1); } catch (java.io.IOException e) { words = new String[S.COUNT]; } String[] w = Apps.norm(q).split("\\s+"); List<int[]> hit = new ArrayList<>();
        for (int k = 0; k < S.COUNT; k++) { StringBuilder b = new StringBuilder(rows.title(k, true)).append(' '); int main = b.length(); b.append(h.getString(Res.SECTION[Cfg.SECTION[k]])).append(' '); if (k < words.length && words[k] != null) b.append(words[k]); if (Cfg.KIND[k] == 'e') for (int i = 0; i + 1 < S.ENUMS[Cfg.ENUM[k]].length; i++) b.append(' ').append(h.optionName(k, i)); String s = Apps.norm(b.toString()); int score = 0; for (String x : w) { int at = s.indexOf(x); if (at < 0 && x.length() > 4) { at = s.indexOf(x.substring(0, x.length() - 1)); if (at < 0) at = s.indexOf(x.substring(1)); } if (at < 0) { score = -1; break; } score += at == 0 ? 6 : at < main ? s.charAt(at - 1) == ' ' ? 4 : 2 : 1; } if (score > 0) hit.add(new int[]{k, score * 4 + (Cfg.simple(k) ? 1 : 0)}); }
        java.util.Collections.sort(hit, (a, b) -> b[1] - a[1]); if (hit.isEmpty()) { l.addView(ui.note(h.getString(R.string.find_none, q))); return; } LinearLayout c = ui.card(l); int n = 0; for (int[] x : hit) { if (++n > 40) break; Cfg.Scope s = rows.best(x[0]); rows.row(c, s, x[0], true); }
    }
}
