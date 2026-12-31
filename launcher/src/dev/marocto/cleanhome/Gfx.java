package dev.marocto.cleanhome;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Display;
import android.view.FrameMetrics;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import java.util.Arrays;

/** Графика под телефон: уровень ставит настройки разом, каждую можно поменять отдельно. «Авто» следит за кадрами. */
final class Gfx {
    //                                  blur, тени, частицы, картинки, видео, слои, шейдеры
    private static final float[][] SET = {{0, 0, 0, 0, 0, 1, 0}, {0, 1, 25, 1, 0, 1, 0}, {50, 1, 60, 2, 1, 3, 0}, {100, 1, 100, 2, 1, 4, 1}, {100, 1, 100, 2, 1, 5, 1}};
    private static final int[] KEY = {S.gfx_blur, S.gfx_shadow, S.gfx_parts, S.gfx_image, S.gfx_video, S.gfx_layers, S.gfx_shader};
    private final Home h; int level = 1, cut; float hz = 60, max = 60; private boolean busy; long ram; int cores; private Object listener; private Handler back;
    final long[] took = new long[240]; int at, seen, late, all; private int windowLate, windowAll, badWindows; private long windowAt, goodSince; volatile float fps, slow; private volatile long lastNs; private volatile int inSecond; private volatile long secondAt;
    Gfx(Home h) { this.h = h; ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo(); ((ActivityManager) h.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(m); ram = m.totalMem; cores = Runtime.getRuntime().availableProcessors(); display(); }

    /** Самая высокая частота при том же разрешении. */
    @SuppressWarnings("deprecation") void display() {
        Display d = h.getWindowManager().getDefaultDisplay(); hz = max = d.getRefreshRate(); if (Build.VERSION.SDK_INT < 23) return; Display.Mode now = d.getMode(), best = now; float cap = h.cfg.root.n(S.gfx_fps); for (Display.Mode m : d.getSupportedModes()) if (m.getPhysicalWidth() == now.getPhysicalWidth()) { max = Math.max(max, m.getRefreshRate()); if (m.getRefreshRate() > best.getRefreshRate() && (cap == 0 || m.getRefreshRate() <= cap + 1) || best.getRefreshRate() > cap + 1 && cap > 0 && m.getRefreshRate() < best.getRefreshRate()) best = m; }
        if (saver()) for (Display.Mode m : d.getSupportedModes()) if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getRefreshRate() >= 59 && m.getRefreshRate() < best.getRefreshRate()) best = m; WindowManager.LayoutParams p = h.getWindow().getAttributes(); if (p.preferredDisplayModeId != best.getModeId()) { p.preferredDisplayModeId = best.getModeId(); h.getWindow().setAttributes(p); } hz = best.getRefreshRate(); if (Build.VERSION.SDK_INT >= 35 && h.desk != null) h.desk.setRequestedFrameRate(View.REQUESTED_FRAME_RATE_CATEGORY_HIGH);
    }
    /** Осторожная догадка, пока проверки не было. */
    int guess() { int gb = Math.round(ram / 1.074e9f); return gb <= 1 ? 0 : gb <= 2 || Build.VERSION.SDK_INT < 24 ? 1 : gb <= 6 || cores < 8 ? 2 : 3; }
    void apply() {
        int own = h.cfg.root.e(S.gfx_level), auto = h.prefs.getInt("level", guess()), g = h.cfg.root.e(S.gfx_goal); level = own == S.level_auto ? Math.max(0, Math.min(4, auto + (g == S.goal_beauty ? 1 : g == S.goal_fps ? -1 : 0))) : own - 1; if (own == S.level_auto && g == S.goal_beauty && auto < 2) level = auto; if (g == S.goal_save && own == S.level_auto) level = Math.min(level, 1);
        h.cfg.gfx.clear(); for (int n = 0; n < KEY.length; n++) h.cfg.gfx.put(KEY[n], SET[level][n]); h.cfg.setLevel(level); caps(); display();
    }
    private void caps() { Look.shadows = h.cfg.root.on(S.gfx_shadow); Glass.on = blur() > 0; Glass.shader = h.cfg.root.on(S.gfx_shader) && cut < 2; Pics.limit = image() == S.quality_high ? 4096 : image() == S.quality_mid ? 2048 : 1280; }
    boolean saver() { return h.phone != null && (h.phone.saving || h.phone.hot) || h.cfg.root.e(S.gfx_goal) == S.goal_save; }
    float blur() { return saver() && h.phone != null && h.phone.hot || cut >= 3 ? 0 : h.cfg.root.n(S.gfx_blur) / 100; } float parts() { return h.cfg.root.n(S.gfx_parts) / 100 * (cut >= 1 ? .4f : 1) * (saver() ? .5f : 1); }
    int image() { return h.cfg.root.e(S.gfx_image); } boolean video() { return h.cfg.root.on(S.gfx_video) && cut < 4; } int layers() { return cut >= 1 ? Math.min(2, Math.round(h.cfg.root.n(S.gfx_layers))) : Math.round(h.cfg.root.n(S.gfx_layers)); }
    boolean moving() { return level > 0 || h.cfg.user.get(S.gfx_parts) != null || h.cfg.user.get(S.gfx_video) != null; } boolean reflect() { return level >= 4 && cut == 0 && Glass.shader; }
    float partsFps() { float cap = h.cfg.root.n(S.gfx_fps); float f = level >= 4 ? max : level == 3 ? 60 : level == 2 ? 45 : 30; if (saver()) f = 24; return cap > 0 ? Math.min(cap, f) : f; }
    void calm() { caps(); display(); }

    // ---------- замер кадров ----------
    void close() { watch(false); if (back != null) { back.getLooper().quitSafely(); back = null; } }
    void watch(boolean on) {
        if (Build.VERSION.SDK_INT < 24) return; if (on && listener == null) { if (back == null) { HandlerThread t = new HandlerThread("frames"); t.start(); back = new Handler(t.getLooper()); } Window.OnFrameMetricsAvailableListener l = (w, m, drop) -> frame(m.getMetric(FrameMetrics.TOTAL_DURATION), Build.VERSION.SDK_INT >= 31 ? m.getMetric(FrameMetrics.DEADLINE) : (long) (1e9 / hz), m.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1); listener = l; h.getWindow().addOnFrameMetricsAvailableListener(l, back); } else if (!on && listener != null) { try { h.getWindow().removeOnFrameMetricsAvailableListener((Window.OnFrameMetricsAvailableListener) listener); } catch (RuntimeException e) { } listener = null; }
    }
    private void frame(long ns, long limit, boolean first) {
        if (first) return; long now = System.nanoTime(); double one = 1e9 / hz; boolean bad = ns > Math.max(one, Math.min(limit, Math.max(2 * one, 24e6))) * 1.15; // срок от системы при живой картинке растёт без конца, поэтому у него есть потолок
        synchronized (took) { took[at] = ns; at = (at + 1) % took.length; seen = Math.min(seen + 1, took.length); all++; if (bad) late++; windowAll++; if (bad) windowLate++; }
        if (now - secondAt > 500_000_000L) { fps = inSecond * 1e9f / (now - secondAt); inSecond = 0; secondAt = now; } inSecond++; lastNs = now;
        if (now - windowAt > 1_000_000_000L) { final int a = windowAll, b = windowLate; windowAll = windowLate = 0; windowAt = now; if (a > hz * .4f || b >= 4) Home.ui.post(() -> judge((float) b / a, now)); }
    }
    /** Три секунды подряд плохо: снять самый дорогой эффект. Двадцать секунд хорошо: осторожно вернуть, и с каждым разом терпеливее. */
    private long patience = 20_000_000_000L; private long returned; void judge(float bad, long now) {
        slow = bad; if (h.cfg.root.e(S.gfx_level) != S.level_auto || busy) return; if (bad > .16f) { goodSince = 0; if (++badWindows >= 3 && cut < 4) { cut++; badWindows = 0; if (now - returned < 60_000_000_000L) patience = Math.min(patience * 2, 600_000_000_000L); moved(); } } else { badWindows = 0; if (bad < .04f) { if (goodSince == 0) goodSince = now; if (cut > 0 && now - goodSince > patience) { cut--; goodSince = now; returned = now; moved(); } } else goodSince = 0; }
    }
    private void moved() { caps(); h.back.media(); h.back.parts(); h.desk.glass(); h.phone.sensors(); h.desk.refresh(); android.util.Log.i("CleanHome", "auto cut=" + cut); }
    float part(float q) { synchronized (took) { if (seen == 0) return 0; long[] a = Arrays.copyOf(took, seen); Arrays.sort(a); return a[Math.min(seen - 1, (int) (seen * q))] / 1e6f; } }
    void zero() { synchronized (took) { at = seen = late = all = windowAll = windowLate = 0; } } void busy(boolean b) { busy = b; }
}
