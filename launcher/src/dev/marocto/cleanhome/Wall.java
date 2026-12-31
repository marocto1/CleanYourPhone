package dev.marocto.cleanhome;

import android.app.WallpaperColors;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaPlayer;
import android.os.Build;
import android.service.wallpaper.WallpaperService;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import java.io.File;
import java.util.Map;

/** Тот же живой фон для системных обоев и экрана блокировки. Источник общий со столом: Scene. */
public final class Wall extends WallpaperService {
    @Override public Engine onCreateEngine() { Home.prepare(this); return new It(); }
    private final class It extends Engine implements Choreographer.FrameCallback {
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG); private Cfg.Scope s; private Scene.Base base; private Scene.Parts parts; private MediaPlayer mp; private boolean on, ticking, ready; private int w, hh; private long last, stamp = -1;
        @Override public void onCreate(SurfaceHolder x) { super.onCreate(x); setTouchEventsEnabled(true); }
        @Override public void onSurfaceChanged(SurfaceHolder x, int f, int a, int b) { super.onSurfaceChanged(x, f, a, b); w = a; hh = b; stamp = -1; load(); }
        @Override public void onSurfaceDestroyed(SurfaceHolder x) { ready = false; stop(); close(); super.onSurfaceDestroyed(x); } @Override public void onDestroy() { stop(); close(); super.onDestroy(); }
        @Override public void onVisibilityChanged(boolean v) { on = v; if (v) { load(); go(); } else stop(); }
        @Override public void onTouchEvent(MotionEvent e) { if (parts != null && parts.touch) { boolean up = e.getActionMasked() == MotionEvent.ACTION_UP; parts.tx = up ? -1 : e.getX(); parts.ty = e.getY(); } }
        private void load() {
            File f = new File(getFilesDir(), "state.json"); long t = f.lastModified(); if (t == stamp || w == 0) return; stamp = t; Cfg c = new Cfg(); Model m = new Model(c); try { String q = Files.text(f); if (q != null) m.read(Json.object(q)); Map<String, Object> st = Json.object(new String(Files.bytes(getAssets().open("styles/" + (c.base.matches("[a-z]{2,20}") ? c.base : "black") + ".json"), 6 << 20), "UTF-8")); c.readStyle(st); } catch (Exception e) { } c.setDark(true); s = c.root; ready = false; close(); final Scene.Want o = new Scene.Want(s, w, hh, true, 1, S.quality_high); parts = Scene.Parts.make(s, w, hh, .7f); if (parts != null) { parts.speed = s.n(S.fx_speed) / 100; parts.wind = s.n(S.fx_wind) / 100; parts.alpha = s.n(S.fx_alpha) / 100; }
            if (o.kind == S.wallkind_video && !o.image.isEmpty() && !Anim.moving(o.image)) { video(o.image); return; } new Thread(() -> { Scene.Base b; try { b = Scene.bake(o); } catch (Throwable e) { b = new Scene.Base(); } final Scene.Base r = b; Home.ui.post(() -> { if (stamp != t) return; base = r; ready = true; if (Build.VERSION.SDK_INT >= 27) notifyColorsChanged(); draw(); go(); }); }, "wall").start();
        }
        private void video(String n) { try { mp = new MediaPlayer(); mp.setDataSource(Home.file(n).getPath()); mp.setSurface(getSurfaceHolder().getSurface()); mp.setVideoScalingMode(android.media.MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING); mp.setVolume(0, 0); mp.setLooping(true); mp.setOnPreparedListener(x -> { ready = true; if (on) x.start(); }); mp.setOnErrorListener((x, a, b) -> { close(); return true; }); mp.prepareAsync(); } catch (Exception e) { close(); } }
        private void close() { if (mp != null) { try { mp.release(); } catch (RuntimeException e) { } mp = null; } }
        private void go() { if (!on || !ready) return; if (mp != null) { try { mp.start(); } catch (IllegalStateException e) { } return; } if (parts != null && !ticking) { ticking = true; last = 0; Choreographer.getInstance().postFrameCallback(this); } else if (parts == null) draw(); }
        private void stop() { ticking = false; Choreographer.getInstance().removeFrameCallback(this); if (mp != null) try { if (mp.isPlaying()) mp.pause(); } catch (IllegalStateException e) { } }
        @Override public void doFrame(long now) { if (!ticking || !on) return; if (last == 0 || now - last > 31_000_000L) { if (last != 0) parts.step(Math.min(.1f, (now - last) / 1e9f)); last = now; draw(); } Choreographer.getInstance().postFrameCallback(this); }
        private void draw() { if (!ready || mp != null) return; SurfaceHolder x = getSurfaceHolder(); Canvas c = null; try { c = Build.VERSION.SDK_INT >= 26 ? x.lockHardwareCanvas() : x.lockCanvas(); if (c == null) return; c.drawColor(0xFF000000); if (base != null && base.pic != null) c.drawBitmap(base.pic, -(base.pic.getWidth() - w) / 2f * (base.pic.getHeight() == hh ? 1 : 0), 0, p); if (parts != null) parts.draw(c); } catch (RuntimeException e) { } finally { if (c != null) try { x.unlockCanvasAndPost(c); } catch (RuntimeException e) { } } }
        @Override public WallpaperColors onComputeColors() { if (Build.VERSION.SDK_INT < 27 || base == null || base.colors == null) return null; return new WallpaperColors(Color.valueOf(base.colors[0]), Color.valueOf(base.colors[1]), Color.valueOf(base.colors[2])); }
    }
}
