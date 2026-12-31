package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.os.Build;
import android.view.Surface;
import android.view.TextureView;

/** Видео на фоне: играет железо в отдельном слое, значки при этом не перерисовываются. Ушли со стола: декодер отпущен. */
final class Video implements TextureView.SurfaceTextureListener {
    interface Out { void shown(); void failed(); void frame(); }
    final TextureView view; private final Out out; private MediaPlayer mp; private Surface surface; private String name = ""; private int loop, w, h; private float speed; private boolean want, sound, fit, first, back; private int stay;
    Video(Home c, Out o) { view = new TextureView(c); view.setOpaque(false); view.setAlpha(0); view.setSurfaceTextureListener(this); out = o; }

    void play(String n, int loop, float speed, boolean fit, boolean sound) { boolean same = n.equals(name) && loop == this.loop && speed == this.speed && sound == this.sound; this.loop = loop; this.speed = speed; this.sound = sound; if (fit != this.fit) { this.fit = fit; crop(); } if (!same) { stay = 0; close(); name = n; } want = true; open(); }
    private void open() {
        if (!want || mp != null || surface == null || name.isEmpty()) return; first = true; back = false;
        try {
            mp = new MediaPlayer(); mp.setDataSource(Home.file(name).getPath()); mp.setSurface(surface); mp.setVolume(sound ? 1 : 0, sound ? 1 : 0); if (!sound) mp.selectTrack(-1);
        } catch (IllegalStateException e) { /* выбор дорожек до подготовки не нужен */ } catch (Exception e) { fail(); return; }
        try {
            mp.setLooping(loop == S.loop_loop); mp.setOnErrorListener((m, a, b) -> { fail(); return true; }); mp.setOnVideoSizeChangedListener((m, a, b) -> { w = a; h = b; crop(); });
            mp.setOnPreparedListener(m -> { try { if (Build.VERSION.SDK_INT >= 23 && speed != 1) m.setPlaybackParams(m.getPlaybackParams().setSpeed(speed)); if (stay > 0) m.seekTo(stay); m.start(); } catch (Exception e) { fail(); } });
            mp.setOnCompletionListener(m -> { if (loop == S.loop_pingpong && Build.VERSION.SDK_INT >= 26) { back = true; rewind(m, m.getDuration()); } else if (loop == S.loop_pingpong) { m.seekTo(0); m.start(); } }); mp.prepareAsync();
        } catch (Exception e) { fail(); }
    }
    /** Назад: декодеры не умеют играть задом наперёд, поэтому шагаем по кадрам. */
    private void rewind(MediaPlayer m, int at) { if (m != mp || !want || Build.VERSION.SDK_INT < 26) return; try { if (at <= 0) { back = false; m.setOnSeekCompleteListener(null); m.seekTo(0); m.start(); return; } final int next = at - 66; m.setOnSeekCompleteListener(x -> view.postDelayed(() -> rewind(m, next), 12)); m.seekTo(Math.max(0, at), MediaPlayer.SEEK_CLOSEST); } catch (IllegalStateException e) { } }
    private void fail() { close(); want = false; name = ""; out.failed(); }
    private void crop() { int vw = view.getWidth(), vh = view.getHeight(); if (w == 0 || vw == 0) return; float kx = (float) vw / w, ky = (float) vh / h, k = fit ? Math.min(kx, ky) : Math.max(kx, ky); Matrix m = new Matrix(); m.setScale(k / kx, k / ky, vw / 2f, vh / 2f); view.setTransform(m); }
    Bitmap shot() { if (mp == null || first || view.getWidth() == 0) return null; try { stay = loop == S.loop_once ? 0 : mp.getCurrentPosition(); return view.getBitmap(Math.max(1, view.getWidth() / 2), Math.max(1, view.getHeight() / 2)); } catch (RuntimeException e) { return null; } }
    /** Остановить и вернуть последний кадр. */
    Bitmap stop(boolean keep) { Bitmap b = null; if (keep && mp != null && !first) try { b = view.getBitmap(Math.max(1, view.getWidth() / 2), Math.max(1, view.getHeight() / 2)); stay = loop == S.loop_once ? 0 : mp.getCurrentPosition(); } catch (RuntimeException e) { } want = false; close(); return b; }
    private void close() { if (mp != null) { try { mp.setSurface(null); mp.release(); } catch (RuntimeException e) { } mp = null; } view.setAlpha(0); }
    boolean playing() { return mp != null && !first; } boolean on() { return want; }
    @Override public void onSurfaceTextureAvailable(SurfaceTexture s, int w, int h) { surface = new Surface(s); open(); }
    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture s, int w, int h) { crop(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture s) { close(); if (surface != null) surface.release(); surface = null; return true; }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture s) { if (first && mp != null) { first = false; crop(); view.setAlpha(1); out.shown(); } else if (mp != null) out.frame(); }

    static Bitmap poster(String n) { MediaMetadataRetriever r = new MediaMetadataRetriever(); try { r.setDataSource(Home.file(n).getPath()); return Build.VERSION.SDK_INT >= 27 ? r.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 1080, 1920) : r.getFrameAtTime(0); } catch (Exception e) { return null; } finally { try { r.release(); } catch (Exception e) { } } }
    /** Размер и умение телефона: {ширина, высота, 1 если декодер справится, длина в мс}, null если это не видео. */
    static int[] check(String path) {
        android.media.MediaExtractor x = new android.media.MediaExtractor();
        try { x.setDataSource(path); for (int i = 0; i < x.getTrackCount(); i++) { android.media.MediaFormat f = x.getTrackFormat(i); String m = f.getString(android.media.MediaFormat.KEY_MIME); if (m == null || !m.startsWith("video/")) continue; int w = f.getInteger(android.media.MediaFormat.KEY_WIDTH), h = f.getInteger(android.media.MediaFormat.KEY_HEIGHT), ok = 0; for (android.media.MediaCodecInfo c : new android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).getCodecInfos()) if (!c.isEncoder()) for (String t : c.getSupportedTypes()) if (t.equalsIgnoreCase(m) && c.getCapabilitiesForType(t).getVideoCapabilities().isSizeSupported(w, h)) ok = 1; return new int[]{w, h, ok, f.containsKey(android.media.MediaFormat.KEY_DURATION) ? (int) (f.getLong(android.media.MediaFormat.KEY_DURATION) / 1000) : 0}; } } catch (Exception e) { } finally { x.release(); } return null;
    }
}
