package dev.marocto.cleanhome;

import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Четыре короткие подсказки прямо на столе. Повторил жест, и подсказка ушла. */
final class Tips {
    private static final String[] ID = {"up", "icon", "empty", "ai"}; private final Home h; private LinearLayout card; private Ui.Glyph pic; private final Runnable retry = this::next; Tips(Home h) { this.h = h; }
    private int at() { return h.prefs.getInt("tip", 0); }
    void again() { h.prefs.edit().putInt("tip", 0).apply(); hide(); Home.ui.postDelayed(retry, 500); }
    void did(String id) { int n = at(); if (n < ID.length && ID[n].equals(id) && card != null) { h.prefs.edit().putInt("tip", n + 1).apply(); hide(); Home.ui.postDelayed(retry, 900); } }
    private void end() { h.prefs.edit().putInt("tip", ID.length).apply(); hide(); }
    private void hide() { if (card == null) return; final LinearLayout c = card; card = null; pic.animate().cancel(); c.animate().alpha(0).setDuration(140).withEndAction(() -> Ui.gone(c)); }
    void next() {
        Home.ui.removeCallbacks(retry); int n = at(); if (n >= ID.length || !h.visible || !h.prefs.getBoolean("welcomed", false)) return; boolean busy = h.panel == null || h.panel.open() || h.menu.open() || !h.dialogs.isEmpty() || h.desk.open.to > 0 || h.desk.fold.to > 0 || h.locked(); if (busy) { if (card != null) hide(); Home.ui.postDelayed(retry, 900); return; } if (card != null) return;
        Ui u = new Ui(h); LinearLayout c = u.col(); c.setBackground(Ui.round(Fill.mix(u.bg, u.ink, .1f), Ui.dp(26))); Ui.pad(c, 20, 18, 12, 6); LinearLayout r = u.row(); pic = new Ui.Glyph(h, new int[]{Ui.Glyph.UP, Ui.Glyph.HAND, Ui.Glyph.HAND, Ui.Glyph.SPARK}[n], u.accent, 28); r.addView(pic); TextView t = u.text(h.getString(new int[]{R.string.tip_up, R.string.tip_icon, R.string.tip_empty, R.string.tip_ai}[n]), 17, u.ink, 500); Ui.pad(t, 16, 0, 8, 0); r.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); c.addView(r);
        LinearLayout q = u.row(); q.setGravity(Gravity.END); q.addView(u.link(h.getString(R.string.tip_skip), this::end)); if (n == 3) q.addView(u.link(h.getString(R.string.tip_ai_go), () -> { end(); new Ask(h).start(); })); c.addView(q, new LinearLayout.LayoutParams(-1, -2)); card = c;
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.min(h.desk.W - Ui.dp(40), Ui.dp(400)), -2, Gravity.CENTER_HORIZONTAL | Gravity.TOP); p.topMargin = Math.round(h.desk.H * .46f); h.top.addView(c, p); c.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE); c.setAlpha(0); c.animate().alpha(1).setDuration(260); if (!h.calm() && n == 0) wave();
    }
    private void wave() { final Ui.Glyph g = pic; g.animate().translationY(-Ui.dp(7)).setDuration(520).setInterpolator(Ui.OUT).withEndAction(() -> g.animate().translationY(0).setDuration(420).setStartDelay(500).withEndAction(() -> { g.animate().setStartDelay(0); if (g == pic && card != null && h.visible) wave(); })); }
}
