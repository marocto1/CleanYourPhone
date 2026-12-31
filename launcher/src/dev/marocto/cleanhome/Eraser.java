package dev.marocto.cleanhome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Простой ластик и обрезка своей картинки. Исходный файл не меняется, готовое ложится рядом. */
final class Eraser {
    private final Home h; private final String file; private final Ui.Str done; private Bitmap pic; private FrameLayout box; private boolean cut; private float size = 26; private final RectF crop = new RectF(0, 0, 1, 1);
    private static final class Line { final Path p = new Path(); float w; } private final List<Line> lines = new ArrayList<>();
    Eraser(Home h, String file, Ui.Str done) { this.h = h; this.file = file; this.done = done; }

    private final class Sheet extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), er = brush(); private final RectF at = new RectF(); private Line now; private float lx, ly, tx = -1, ty; private int grab; private boolean two;
        Sheet() { super(h); }
        private void place() { float w = getWidth() - Ui.dp(40), hh = getHeight() - Ui.dp(20), k = Math.min(w / pic.getWidth(), hh / pic.getHeight()), a = pic.getWidth() * k, b = pic.getHeight() * k; at.set((getWidth() - a) / 2, (getHeight() - b) / 2, (getWidth() + a) / 2, (getHeight() + b) / 2); }
        @Override protected void onDraw(Canvas c) {
            place(); float d = Look.dp, q = d * 10; c.save(); c.clipRect(at); for (int y = 0; y * q < at.height(); y++) for (int x = 0; x * q < at.width(); x++) { p.setColor((x + y) % 2 == 0 ? 0xFF8A8A8E : 0xFFA6A6AA); c.drawRect(at.left + x * q, at.top + y * q, at.left + (x + 1) * q, at.top + (y + 1) * q, p); } int n = c.saveLayer(at, null); p.setColor(0xFF000000); c.drawBitmap(pic, null, at, p); float k = at.width() / pic.getWidth(); c.translate(at.left, at.top); c.scale(k, k); for (Line l : lines) { er.setStrokeWidth(l.w); c.drawPath(l.p, er); } c.restoreToCount(n); c.restore();
            if (cut) { float l = at.left + crop.left * at.width(), t = at.top + crop.top * at.height(), r = at.left + crop.right * at.width(), b = at.top + crop.bottom * at.height(); p.setColor(0x99000000); c.drawRect(at.left, at.top, at.right, t, p); c.drawRect(at.left, b, at.right, at.bottom, p); c.drawRect(at.left, t, l, b, p); c.drawRect(r, t, at.right, b, p); p.setColor(0xFFFFFFFF); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d * 1.5f); c.drawRect(l, t, r, b, p); p.setStyle(Paint.Style.FILL); for (float[] o : new float[][]{{l, t}, {r, t}, {l, b}, {r, b}}) c.drawCircle(o[0], o[1], d * 9, p); }
            else if (tx >= 0) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d * 1.5f); p.setColor(0xFFFFFFFF); c.drawCircle(tx, ty, size * d / 2, p); p.setStyle(Paint.Style.FILL); }
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY(), k = pic.getWidth() / Math.max(1, at.width()), px = (x - at.left) * k, py = (y - at.top) * k; int a = e.getActionMasked();
            if (cut) { float fx = Math.max(0, Math.min(1, (x - at.left) / at.width())), fy = Math.max(0, Math.min(1, (y - at.top) / at.height())); if (a == MotionEvent.ACTION_DOWN) { float dl = Math.abs(fx - crop.left), dr = Math.abs(fx - crop.right), dt = Math.abs(fy - crop.top), db = Math.abs(fy - crop.bottom); grab = (dl < dr ? 1 : 2) | (dt < db ? 4 : 8); } else if (a == MotionEvent.ACTION_MOVE) { if ((grab & 1) != 0) crop.left = Math.min(fx, crop.right - .05f); if ((grab & 2) != 0) crop.right = Math.max(fx, crop.left + .05f); if ((grab & 4) != 0) crop.top = Math.min(fy, crop.bottom - .05f); if ((grab & 8) != 0) crop.bottom = Math.max(fy, crop.top + .05f); } invalidate(); return true; }
            tx = x; ty = y; if (a == MotionEvent.ACTION_DOWN) { now = new Line(); now.w = size * Look.dp * k; now.p.moveTo(px, py); now.p.lineTo(px + .1f, py); lines.add(now); lx = px; ly = py; } else if (a == MotionEvent.ACTION_MOVE && now != null) { for (int n = 0; n < e.getHistorySize(); n++) to((e.getHistoricalX(n) - at.left) * k, (e.getHistoricalY(n) - at.top) * k); to(px, py); } else { now = null; tx = -1; } invalidate(); return true;
        }
        private void to(float x, float y) { now.p.quadTo(lx, ly, (lx + x) / 2, (ly + y) / 2); lx = x; ly = y; }
    }
    private static Paint brush() { Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR)); return p; }

    void show() { Ui.later(() -> { Bitmap b = Pics.load(Home.file(file), 1600); Home.ui.post(() -> { if (b == null) { h.toast(R.string.file_bad); return; } pic = b; build(); }); }); }
    private void build() {
        Ui u = new Ui(h); box = new FrameLayout(h); box.setBackgroundColor(u.bg); box.setClickable(true); LinearLayout l = u.col(); l.setPadding(0, h.desk.inT, 0, h.desk.inB); Sheet v = new Sheet(); Ui.Go shut = () -> { h.dialogs.remove(box); Ui.gone(box); }; LinearLayout bar = u.row(); Ui.pad(bar, 8, 8, 12, 8); bar.addView(u.icon(Ui.Glyph.CLOSE, R.string.close, shut)); TextView t = u.text(h.getString(R.string.touch_up), 19, u.ink, 600); Ui.pad(t, 6, 0, 0, 0); bar.addView(t, Ui.lp(0, -2, 1f)); bar.addView(u.icon(Ui.Glyph.UNDO, R.string.undo, () -> { if (!lines.isEmpty()) lines.remove(lines.size() - 1); else crop.set(0, 0, 1, 1); v.invalidate(); })); bar.addView(u.button(h.getString(R.string.done), true, () -> { shut.on(); save(); })); l.addView(bar);
        l.addView(v, Ui.lp(-1, 0, 1f)); LinearLayout low = u.col(); Ui.Slide s = new Ui.Slide(u, size, 6, 90, 1, "", (x, end) -> { size = x; v.invalidate(); }); s.setContentDescription(h.getString(R.string.brush)); low.addView(u.chips(new CharSequence[]{h.getString(R.string.eraser), h.getString(R.string.crop)}, 0, n -> { cut = n == 1; s.setVisibility(cut ? View.INVISIBLE : View.VISIBLE); v.invalidate(); })); low.addView(s, Ui.lp(-1, -2, 18, 0, 18, 12)); l.addView(low); box.addView(l, new FrameLayout.LayoutParams(-1, -1)); box.setTag(shut); h.dialogs.add(box); h.top.addView(box, new FrameLayout.LayoutParams(-1, -1)); box.setAlpha(0); box.animate().alpha(1).setDuration(180);
    }
    private void save() {
        final Bitmap b = pic; Ui.later(() -> { String name = null; try { int w = Math.max(1, Math.round(b.getWidth() * crop.width())), hh = Math.max(1, Math.round(b.getHeight() * crop.height())); Bitmap r = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888); Canvas c = new Canvas(r); c.drawBitmap(b, 0, 0, null); Paint p = brush(); for (Line l : lines) { p.setStrokeWidth(l.w); c.drawPath(l.p, p); } r = Bitmap.createBitmap(r, Math.min(b.getWidth() - w, Math.round(b.getWidth() * crop.left)), Math.min(b.getHeight() - hh, Math.round(b.getHeight() * crop.top)), w, hh); File f = new File(new File(Home.media(), "images"), "cut-" + Long.toString(System.currentTimeMillis(), 36) + ".png"); try (FileOutputStream o = new FileOutputStream(f)) { r.compress(Bitmap.CompressFormat.PNG, 100, o); } name = "images/" + f.getName(); } catch (IOException | RuntimeException | OutOfMemoryError e) { } final String n = name; Home.ui.post(() -> { if (n == null) h.toast(R.string.save_no); else done.on(n); }); });
    }
}
