package dev.marocto.cleanhome;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

/** Рамка вокруг вещи на столе: размер за углы и края, поворот за верхнюю точку, свободную вещь двигают прямо пальцем. */
final class Frame extends View {
    private static final int NONE = 0, MOVE = 1, CORNER = 2, WIDE = 3, TALL = 4, TURN = 5; private final Home h; private Model.Item i; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private int mode; private float x0, y0, bx, by, bw, bh, t0, guideX = -1, guideY = -1; private float[] b; private boolean soon; private float nx, ny, nw, nh;
    Frame(Home h) { super(h); this.h = h; setVisibility(GONE); }
    boolean on() { return i != null; }
    void start(Model.Item x) { i = x; if (x == null || x.parent != null) { stop(); return; } setVisibility(VISIBLE); post(this::invalidate); }
    void stop() { i = null; mode = NONE; setVisibility(GONE); }
    private boolean turns() { return i.free && !i.is("widget") && !i.is("stack"); } private float turn() { return turns() ? i.scope.n(S.el_turn) : 0; } private float k() { float s = h.stage.getScaleX(); return s < .05f ? 1 : s; }
    @Override protected void onDraw(Canvas c) {
        if (i == null || (b = h.desk.box(i)) == null) return; float k = k(), d = Look.dp / k, x = b[0], y = b[1], w = b[2], hh = b[3]; int col = h.panel.ui.accent; p.setStrokeWidth(d * 1.6f);
        if (guideX >= 0) { p.setColor(col); c.drawLine(guideX, 0, guideX, getHeight(), p); } if (guideY >= 0) { p.setColor(col); c.drawLine(0, guideY, getWidth(), guideY, p); }
        c.save(); c.rotate(turn(), x + w / 2, y + hh / 2); p.setStyle(Paint.Style.STROKE); p.setColor(0x66000000); p.setStrokeWidth(d * 3.2f); c.drawRoundRect(x, y, x + w, y + hh, d * 8, d * 8, p); p.setColor(col); p.setStrokeWidth(d * 1.8f); c.drawRoundRect(x, y, x + w, y + hh, d * 8, d * 8, p); p.setStyle(Paint.Style.FILL);
        dot(c, x + w, y + hh, d * 9, col); bar(c, x + w, y + hh / 2, d, false, col); bar(c, x + w / 2, y + hh, d, true, col); if (turns()) { p.setColor(col); p.setStrokeWidth(d * 1.8f); c.drawLine(x + w / 2, y, x + w / 2, y - d * 26, p); dot(c, x + w / 2, y - d * 26, d * 8, col); } c.restore();
    }
    private void dot(Canvas c, float x, float y, float r, int col) { p.setColor(0xFFFFFFFF); c.drawCircle(x, y, r, p); p.setColor(col); c.drawCircle(x, y, r * .72f, p); }
    private void bar(Canvas c, float x, float y, float d, boolean flat, int col) { float a = flat ? d * 12 : d * 4, e = flat ? d * 4 : d * 12; p.setColor(0xFFFFFFFF); c.drawRoundRect(x - a, y - e, x + a, y + e, d * 4, d * 4, p); p.setColor(col); a -= d * 1.4f; e -= d * 1.4f; c.drawRoundRect(x - a, y - e, x + a, y + e, d * 3, d * 3, p); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (i == null) return false; float d = Look.dp / k();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                if (h.locked() || (b = h.desk.box(i)) == null) return false; float[] q = local(e.getX(), e.getY()); float x = q[0] - b[0], y = q[1] - b[1], w = b[2], hh = b[3], r = d * 26; mode = NONE; if (turns() && Math.hypot(x - w / 2, y + d * 26) < r) mode = TURN; else if (Math.hypot(x - w, y - hh) < r) mode = CORNER; else if (Math.abs(x - w) < r * .8f && y > 0 && y < hh) mode = WIDE; else if (Math.abs(y - hh) < r * .8f && x > 0 && x < w) mode = TALL; else if (i.free && x > 0 && y > 0 && x < w && y < hh) mode = MOVE; if (mode == NONE) return false;
                x0 = e.getX(); y0 = e.getY(); bx = i.x; by = i.y; bw = i.w; bh = i.h; t0 = turn(); h.buzz(false); return true;
            }
            case MotionEvent.ACTION_MOVE: go(e.getX(), e.getY(), d); return true; case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: mode = NONE; guideX = guideY = -1; invalidate(); if (h.panel.open()) h.panel.later(); return true; default: return true;
        }
    }
    /** Точка в осях самой вещи: рамка может быть повёрнута. */
    private float[] local(float x, float y) { double a = -Math.toRadians(turn()); float cx = b[0] + b[2] / 2, cy = b[1] + b[3] / 2, dx = x - cx, dy = y - cy; return new float[]{(float) (cx + dx * Math.cos(a) - dy * Math.sin(a)), (float) (cy + dx * Math.sin(a) + dy * Math.cos(a))}; }
    private void go(float x, float y, float d) {
        float W = h.desk.W, H = h.desk.H, dx = x - x0, dy = y - y0; double a = -Math.toRadians(t0); float lx = (float) (dx * Math.cos(a) - dy * Math.sin(a)), ly = (float) (dx * Math.sin(a) + dy * Math.cos(a)); nx = bx; ny = by; nw = bw; nh = bh; guideX = guideY = -1;
        if (mode == TURN) { float cx = b[0] + b[2] / 2, cy = b[1] + b[3] / 2; float t = (float) Math.toDegrees(Math.atan2(y - cy, x - cx)) + 90; if (t > 180) t -= 360; t = Math.round(t); for (int q = -180; q <= 180; q += 45) if (Math.abs(t - q) < 4) t = q; h.before("turn" + System.identityHashCode(i)); h.set(i.scope, S.el_turn, t); invalidate(); return; }
        if (i.free) {
            float min = .03f; if (mode == MOVE) { nx = bx + dx / W; ny = by + dy / H; float cx = nx + nw / 2, cy = ny + nh / 2; if (Math.abs(cx - .5f) * W < d * 7) { nx = .5f - nw / 2; guideX = W / 2; } if (Math.abs(cy - .5f) * H < d * 7) { ny = .5f - nh / 2; guideY = H / 2; } nx = Math.max(-nw * .9f, Math.min(1 - nw * .1f, nx)); ny = Math.max(-nh * .9f, Math.min(1 - nh * .1f, ny)); }
            else if (mode == CORNER) { float k = Math.max(.1f, 1 + (lx / (bw * W) + ly / (bh * H)) / 2); k = Math.max(k, min / Math.max(bw, bh)); nw = Math.min(3, bw * k); nh = Math.min(3, bh * k); } else if (mode == WIDE) nw = Math.max(min, Math.min(3, bw + lx / W)); else nh = Math.max(.005f, Math.min(3, bh + ly / H));
        } else { Board q = h.desk.where(i); if (q == null) return; float st = h.cfg.root.on(S.grid_half) ? .5f : 1; if (mode != TALL) nw = Math.max(st, Math.round((bw + lx / (q.cw + q.gx)) / st) * st); if (mode != WIDE) nh = Math.max(st, Math.round((bh + ly / (q.ch + q.gy)) / st) * st); nw = Math.min(nw, q.cols - i.x); nh = Math.min(nh, q.rows - i.y); if (nw == i.w && nh == i.h) return; h.buzz(false); }
        if (soon) return; soon = true; postOnAnimation(() -> { soon = false; if (i != null) h.panel.shelf.resize(i, nx, ny, nw, nh); invalidate(); });
    }
}
