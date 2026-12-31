package dev.marocto.cleanhome;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Outline;
import android.os.Build;
import android.os.Bundle;
import android.util.SizeF;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Виджеты других приложений: выбор, разрешение, настройка, размер, стопки. */
final class Widgets {
    static final int HOST = 7401, BIND = 71, SETUP = 72; private final Home h; final AppWidgetManager man; private final AppWidgetHost host; private final Map<Integer, View> views = new HashMap<>(); private final Map<Model.Item, Stack> stacks = new HashMap<>(); private boolean on; private int wait = -1; Model.Item stack; private final Map<Model.Item, Board> boards = new HashMap<>(); private Model.Item into; private AppWidgetProviderInfo info;
    Widgets(Home h) { this.h = h; man = AppWidgetManager.getInstance(h.getApplicationContext()); host = new AppWidgetHost(h.getApplicationContext(), HOST); }
    void start() { if (on) return; on = true; try { host.startListening(); } catch (RuntimeException e) { } } void stop() { if (!on) return; on = false; try { host.stopListening(); } catch (RuntimeException e) { } }
    void forget() { views.clear(); stacks.clear(); boards.clear(); }

    /** Пачка из нескольких виджетов: листается вверх и вниз. */
    final class Stack extends FrameLayout { int now; Stack(Context c) { super(c); } void turn(int by) { int n = getChildCount(); if (n < 2) return; View a = getChildAt(now); now = (now + by + n) % n; View b = getChildAt(now); b.setVisibility(VISIBLE); float d = getHeight() * .35f * by; b.setTranslationY(h.calm() ? 0 : d); b.setAlpha(0); b.animate().translationY(0).alpha(1).setDuration(260).setInterpolator(Ui.OUT); a.animate().translationY(h.calm() ? 0 : -d).alpha(0).setDuration(180).setInterpolator(Ui.OUT).withEndAction(() -> { if (getChildAt(now) != a) a.setVisibility(INVISIBLE); a.setTranslationY(0); }); } }

    View view(Model.Item i, int w, int hh) {
        if (i.is("stack")) { Stack s = stacks.get(i); if (s == null) stacks.put(i, s = new Stack(h)); List<View> need = new ArrayList<>(); for (Model.Item k : i.kids) { View v = one(k, w, hh); if (v != null) need.add(v); } boolean same = need.size() == s.getChildCount(); for (int n = 0; same && n < need.size(); n++) same = s.getChildAt(n) == need.get(n); if (!same) { s.removeAllViews(); for (View v : need) { if (v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v); s.addView(v, new FrameLayout.LayoutParams(-1, -1)); } s.now = Math.min(s.now, Math.max(0, need.size() - 1)); } for (int n = 0; n < s.getChildCount(); n++) s.getChildAt(n).setVisibility(n == s.now ? View.VISIBLE : View.INVISIBLE); return s; }
        return one(i, w, hh);
    }
    private View one(Model.Item i, int w, int hh) {
        if (!i.is("widget")) return own(i, w, hh);
        View v = views.get(i.widget); if (v == null) { AppWidgetProviderInfo f = i.widget < 0 ? null : man.getAppWidgetInfo(i.widget); if (f != null) { try { AppWidgetHostView a = host.createView(h.getApplicationContext(), i.widget, f); a.setAppWidget(i.widget, f); v = a; } catch (RuntimeException e) { v = null; } } if (v == null) v = lost(i); views.put(i.widget, v); }
        dress(v, i.scope); size(i, v, w, hh); return v;
    }
    /** Свои часы или музыка внутри стопки. */
    private Board own(Model.Item i, int w, int hh) {
        Board b = boards.get(i); if (b == null) { final Board n = b = new Board(h); n.folder = true; n.page = new Model.Page(i.scope.up); n.scope = i.scope; n.cols = n.rows = 1; boards.put(i, n); n.setOnClickListener(v -> { if (!n.cells.isEmpty()) h.desk.tap(n, n.cells.get(0)); }); }
        i.on = b.page; if (!i.free) { i.ex = i.ey = 0; i.ew = i.eh = 1; } b.area.set(0, 0, w, hh); b.arrange(Collections.singletonList(i), false); return b;
    }
    private void dress(View v, Cfg.Scope s) { final float r = s.n(S.widget_r) * Look.dp; v.setAlpha(s.n(S.widget_alpha) / 100); v.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View x, Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), Math.min(r, Math.min(x.getWidth(), x.getHeight()) / 2f)); } }); v.setClipToOutline(r > 0); v.setPadding(0, 0, 0, 0); }
    private void size(Model.Item i, View v, int w, int hh) { if (!(v instanceof AppWidgetHostView) || w <= 0) return; int pad = Math.round(i.scope.n(S.widget_pad) * 2), a = Math.max(10, Math.round(w / Look.dp) - pad), b = Math.max(10, Math.round(hh / Look.dp) - pad); String k = a + "x" + b; if (k.equals(v.getTag())) return; v.setTag(k); try { if (Build.VERSION.SDK_INT >= 31) ((AppWidgetHostView) v).updateAppWidgetSize(new Bundle(), Collections.singletonList(new SizeF(a, b))); else ((AppWidgetHostView) v).updateAppWidgetSize(null, a, b, a, b); } catch (RuntimeException e) { } }
    /** Виджет из копии или темы: его надо поставить заново, система не переносит разрешения. */
    private View lost(Model.Item i) { TextView t = new TextView(h); t.setGravity(Gravity.CENTER); t.setTextColor(0xFFFFFFFF); t.setBackgroundColor(0x66303036); t.setTextSize(13); t.setText(R.string.widget_lost); t.setOnClickListener(x -> { ComponentName c = ComponentName.unflattenFromString(i.provider); AppWidgetProviderInfo f = null; if (c != null) for (AppWidgetProviderInfo q : man.getInstalledProviders()) if (q.provider.equals(c)) f = q; if (f != null) { into = i; add(f); } else h.toast(R.string.widget_gone); }); return t; }

    List<AppWidgetProviderInfo> all() { List<AppWidgetProviderInfo> l = new ArrayList<>(man.getInstalledProviders()); return l; }
    /** Добавить: если система не разрешает сразу, она сама спросит хозяина. */
    void add(AppWidgetProviderInfo f) {
        info = f; wait = host.allocateAppWidgetId(); boolean ok = false; try { ok = man.bindAppWidgetIdIfAllowed(wait, f.getProfile(), f.provider, null); } catch (RuntimeException e) { } if (ok) { setup(); return; }
        Intent i = new Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wait).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, f.provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, f.getProfile()); try { h.startActivityForResult(i, BIND); } catch (RuntimeException e) { cancel(); h.toast(R.string.widget_no); }
    }
    private void setup() { if (info.configure != null && !(Build.VERSION.SDK_INT >= 28 && (info.widgetFeatures & AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0)) try { host.startAppWidgetConfigureActivityForResult(h, wait, 0, SETUP, null); return; } catch (RuntimeException e) { } done(); }
    void result(int code, int res) { if (wait < 0) return; if (code == BIND) { if (res == Activity.RESULT_OK) setup(); else { cancel(); h.toast(R.string.widget_no); } } else if (code == SETUP) { if (res == Activity.RESULT_OK) done(); else cancel(); } }
    private void cancel() { if (wait >= 0) host.deleteAppWidgetId(wait); wait = -1; into = null; stack = null; }
    /** Сколько клеток просит виджет. Новые виджеты говорят прямо, у старых считаем по размеру. Samsung часто пишет ноль: тогда 2 на 2. */
    int[] cells(AppWidgetProviderInfo f) {
        Model.Page p = h.desk.page(); int w = Build.VERSION.SDK_INT >= 31 ? f.targetCellWidth : 0, t = Build.VERSION.SDK_INT >= 31 ? f.targetCellHeight : 0; float pad = 8 * Look.dp;
        if (w <= 0) w = f.minWidth <= 0 ? 2 : (int) Math.ceil((f.minWidth + pad) / h.desk.cellW()); if (t <= 0) t = f.minHeight <= 0 ? 2 : (int) Math.ceil((f.minHeight + pad) / h.desk.cellH());
        return new int[]{Math.max(1, Math.min(p.cols, w)), Math.max(1, Math.min(p.rows, t))};
    }
    private void done() {
        AppWidgetProviderInfo f = info; int id = wait; wait = -1; h.before("widget"); if (into != null) { into.widget = id; into = null; h.changed(); return; } Model.Page p = h.desk.page(); Model.Item i = h.model.item("widget", p); i.widget = id; i.provider = f.provider.flattenToString(); if (stack != null) { Model.Item s = stack; stack = null; s.kids.add(i); h.model.adopt(i, s.page, s); h.changed(); return; } int[] z = cells(f); i.w = z[0]; i.h = z[1]; h.desk.drop(i);
    }
    void delete(int id) { if (id >= 0) { views.remove(id); host.deleteAppWidgetId(id); } }
    void delete(Model.Item i) { if (i.is("widget")) delete(i.widget); if (i.kids != null) for (Model.Item k : i.kids) delete(k); stacks.remove(i); }
    static boolean scrolls(View v, float x, float y, int dir) { if (v instanceof ViewGroup) { ViewGroup g = (ViewGroup) v; for (int n = g.getChildCount() - 1; n >= 0; n--) { View k = g.getChildAt(n); float a = x + g.getScrollX() - k.getLeft(), b = y + g.getScrollY() - k.getTop(); if (k.getVisibility() == View.VISIBLE && a >= 0 && b >= 0 && a < k.getWidth() && b < k.getHeight() && scrolls(k, a, b, dir)) return true; } } return v.canScrollVertically(dir); }
}
