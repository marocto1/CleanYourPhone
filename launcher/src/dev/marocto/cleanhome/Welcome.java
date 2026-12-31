package dev.marocto.cleanhome;

import android.widget.LinearLayout;

/** Первый запуск: один экран, четыре вида, каждый сразу виден на настоящем столе. */
final class Welcome {
    private final Home h; private String pick = "black"; Welcome(Home h) { this.h = h; }
    void show() { Panel p = h.panel; pick = h.cfg.base; p.push(h.getString(R.string.hello), true, this::body, this::done); }
    private void body(LinearLayout l) {
        Ui u = h.panel.ui; l.addView(u.note(h.getString(R.string.hello_why))); LinearLayout c = u.card(l); int[] nm = {R.string.style_black, R.string.style_soft, R.string.style_clean, R.string.style_glass}, why = {R.string.style_black_why, R.string.style_soft_why, R.string.style_clean_why, R.string.style_glass_why};
        for (int i = 0; i < 4; i++) { final String id = Themes.STYLES[i]; c.addView(u.line(h.getString(nm[i]), h.getString(why[i]), id.equals(pick) ? new Ui.Glyph(h, Ui.Glyph.CHECK, u.accent) : null, () -> set(id))); }
        l.addView(u.button(h.getString(R.string.hello_go), true, h.panel::close), Ui.lp(-1, -2, 12, 0, 12, 4)); l.addView(u.link(h.getString(R.string.skip), () -> { set("black"); h.panel.close(); }), Ui.lp(-1, -2, 12, 0, 12, 8));
    }
    private void set(String id) { if (id.equals(pick)) return; pick = id; h.themes.style(id, false); h.themes.firstDesk(); h.replaced(); h.panel.later(); }
    private void done() { h.model.forget(); h.themes.save(); Home.ui.postDelayed(() -> new Probe(h).show(() -> { h.prefs.edit().putBoolean("welcomed", true).apply(); Home.ui.postDelayed(h.tips::next, 700); }), 260); }
}
