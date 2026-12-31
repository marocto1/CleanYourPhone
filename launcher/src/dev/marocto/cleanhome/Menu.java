package dev.marocto.cleanhome;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Меню долгого нажатия. Растёт из значка, под пальцем ничего не сдвигает. */
final class Menu {
    static final String[] ALL = {"shortcuts", "edit", "remove", "hide", "info", "delete"};
    static int name(String s) { switch (s) { case "shortcuts": return R.string.m_shortcuts; case "edit": return R.string.change; case "remove": return R.string.take_off; case "hide": return R.string.m_hide; case "info": return R.string.about_app; case "delete": return R.string.uninstall; default: return 0; } }
    private static int glyph(String s) { switch (s) { case "edit": return Ui.Glyph.EDIT; case "remove": return Ui.Glyph.CLOSE; case "hide": return Ui.Glyph.EYE; case "info": return Ui.Glyph.INFO; default: return Ui.Glyph.TRASH; } }
    private final Home h; private FrameLayout box; private Card card; Menu(Home h) { this.h = h; }

    /** Подложка из настроек: цвет, стекло, рамка, картинка. */
    private final class Card extends LinearLayout {
        final Look.Box back; final int[] at = new int[2]; Card(Context c) { super(c); setOrientation(VERTICAL); setWillNotDraw(false); back = Look.box(h.cfg.root, S.menu_fill); }
        @Override protected void onDraw(Canvas c) { getLocationInWindow(at); back.draw(c, 0, 0, getWidth(), getHeight(), at[0], at[1], 1); }
    }
    boolean open() { return box != null; }
    void close() { if (box == null) return; final FrameLayout b = box; box = null; b.setClickable(false); b.setOnTouchListener(null); card.animate().alpha(0).scaleX(h.calm() ? 1 : .95f).scaleY(h.calm() ? 1 : .95f).setDuration(110).setInterpolator(Ui.OUT).withEndAction(() -> Ui.gone(b)); h.tips.next(); }

    void show(Board b, Board.Cell cell) {
        close(); final Model.Item i = cell.item; final boolean list = b == h.desk.drawer.board, app = i.is("app"), lock = h.locked(); final RectF r = h.desk.rect(b, cell); final Apps.App a = app ? h.apps.all.get(i.app) : null; Cfg.Scope s = h.cfg.root;
        box = new FrameLayout(h); box.setClipChildren(false); card = new Card(h); Ui.pad(card, 6, 6, 6, 6); int rows = 0;
        for (String x : s.s(S.menu_items).split(",")) { x = x.trim(); if (name(x) == 0) continue;
            if (x.equals("shortcuts")) { int n = Math.round(s.n(S.menu_shortcuts)); if (a == null || n == 0) continue; List<ShortcutInfo> l = quick(a, n); for (ShortcutInfo q : l) { CharSequence t = q.getShortLabel() == null ? q.getId() : q.getShortLabel(); ImageView v = new ImageView(h); Ui.later(() -> { Drawable d = null; try { d = h.apps.service.getShortcutIconDrawable(q, h.getResources().getDisplayMetrics().densityDpi); } catch (RuntimeException e) { } final Drawable z = d; Home.ui.post(() -> v.setImageDrawable(z)); }); row(t, v, false, () -> { try { h.apps.service.startShortcut(q, new android.graphics.Rect(Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom)), null); h.apps.count(a.key); } catch (RuntimeException e) { h.toast(R.string.app_no); } }); rows++; } if (!l.isEmpty()) { View line = new View(h); line.setBackgroundColor(Fill.fade(Look.txt(s, S.mtext_font).fill.a, .12f)); card.addView(line, Ui.lp(-1, 1, 12, 4, 12, 4)); } continue; }
            if (lock && !x.equals("info") || x.equals("hide") && !app || x.equals("info") && !app || x.equals("delete") && (a == null || a.system)) continue; final String id = x; int nm = name(x);
            if (x.equals("remove") && list) { row(h.getString(R.string.m_home), new Ui.Glyph(h, Ui.Glyph.HOME, Look.txt(s, S.mtext_font).fill.a, 22), false, () -> { h.before("tohome" + i.app); h.desk.drop(h.model.app(i.app, h.desk.page())); h.toast(R.string.m_home_done); }); rows++; continue; }
            row(h.getString(nm), new Ui.Glyph(h, glyph(x), x.equals("delete") ? h.panel.ui.bad : Look.txt(s, S.mtext_font).fill.a, 22), x.equals("delete"), () -> act(id, i)); rows++;
        }
        if (rows == 0) { box = null; return; }
        int w = Math.min(Ui.dp(300), h.desk.W - Ui.dp(24)); card.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED); int cw = Math.max(Ui.dp(208), card.getMeasuredWidth()), ch = card.getMeasuredHeight(), gap = Ui.dp(8), topLine = h.desk.inT + Ui.dp(6), low = h.desk.H - h.desk.inB - Ui.dp(6);
        boolean down = low - r.bottom - gap >= ch || low - r.bottom > r.top - topLine; int y = down ? Math.round(r.bottom) + gap : Math.round(r.top) - gap - ch; ch = Math.min(ch, low - topLine); y = Math.max(topLine, Math.min(low - ch, y)); float mid = r.centerX(); int x = Math.round(Math.max(Ui.dp(12), Math.min(h.desk.W - cw - Ui.dp(12), r.width() > cw ? mid - cw / 2f : r.left - Ui.dp(6))));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(cw, ch, Gravity.TOP | Gravity.LEFT); p.leftMargin = x; p.topMargin = y; box.addView(card, p); h.top.addView(box, new FrameLayout.LayoutParams(-1, -1)); box.setOnTouchListener((v, e) -> { if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) close(); return true; });
        card.setPivotX(Math.max(0, Math.min(cw, mid - x))); card.setPivotY(down ? 0 : ch); card.setAlpha(0); if (!h.calm()) { card.setScaleX(.9f); card.setScaleY(.9f); } card.animate().alpha(1).scaleX(1).scaleY(1).setDuration(h.calm() ? 100 : 180).setInterpolator(Ui.OUT);
    }
    private void row(CharSequence t, View pic, boolean bad, Ui.Go g) {
        Ui u = h.panel.ui; Look.Txt f = Look.txt(h.cfg.root, S.mtext_font); LinearLayout l = u.row(); l.setMinimumHeight(Ui.dp(48)); Ui.pad(l, 12, 6, 16, 6); if (h.cfg.root.on(S.menu_icons)) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(24), Ui.dp(24)); p.setMarginEnd(Ui.dp(14)); l.addView(pic, p); }
        TextView v = new TextView(h); v.setText(f.fix(String.valueOf(t))); v.setTypeface(f.p.getTypeface()); v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, f.p.getTextSize()); v.setLetterSpacing(f.p.getLetterSpacing()); v.setTextColor(bad ? u.bad : f.fill.a | 0xFF000000); v.setMaxLines(2); v.setEllipsize(android.text.TextUtils.TruncateAt.END); l.addView(v, new LinearLayout.LayoutParams(0, -2, 1)); l.setBackground(u.tap(null, Ui.dp(16))); Ui.role(l, "android.widget.Button"); l.setOnClickListener(x -> { close(); g.on(); }); card.addView(l, new LinearLayout.LayoutParams(-1, -2));
    }
    private void act(String id, Model.Item i) {
        switch (id) { case "edit": h.panel.edit("item", i); break; case "remove": h.remove(i); break; case "info": h.info(i.app); break; case "delete": h.uninstall(i.app); break; case "hide": h.before("hide" + i.app); h.model.hidden.add(i.app); h.desk.drawer.forget(); h.changed(); h.snack(h.getString(R.string.hid, h.nameOf(i)), h.getString(R.string.undo), () -> h.undo(false)); break; default: }
    }
    /** Быстрые действия приложения. Android отдаёт их только главному экрану по умолчанию. */
    private List<ShortcutInfo> quick(Apps.App a, int n) {
        if (Build.VERSION.SDK_INT < 25) return Collections.emptyList(); try { if (!h.apps.service.hasShortcutHostPermission()) return Collections.emptyList(); LauncherApps.ShortcutQuery q = new LauncherApps.ShortcutQuery(); q.setPackage(a.cn.getPackageName()); q.setActivity(a.cn); q.setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC | LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST); List<ShortcutInfo> l = h.apps.service.getShortcuts(q, a.user); if (l == null) return Collections.emptyList(); l = new ArrayList<>(l); Collections.sort(l, (x, y) -> x.isDeclaredInManifest() != y.isDeclaredInManifest() ? x.isDeclaredInManifest() ? -1 : 1 : x.getRank() - y.getRank()); return l.size() > n ? l.subList(0, n) : l; } catch (RuntimeException e) { return Collections.emptyList(); }
    }
}
