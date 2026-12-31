package dev.marocto.cleanhome;

import android.animation.TimeInterpolator;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Из чего собраны меню и настройки. Цвета берутся из темы, но текст всегда остаётся читаемым. */
final class Ui {
    static final TimeInterpolator OUT = new PathInterpolator(.23f, 1, .32f, 1), SHEET = new PathInterpolator(.32f, .72f, 0, 1);
    interface Go { void on(); } interface Yes { void on(boolean b); } interface Num { void on(float v, boolean done); } interface Str { void on(String s); } interface One { void on(int i); }
    final Home h; final int bg, card, ink, soft, accent, onAccent, line, bad; final float k, r;
    Ui(Home h) {
        this.h = h; Cfg.Scope s = h.cfg.root; int sf = s.col(S.color_surface) | 0xFF000000, t = s.col(S.color_text) | 0xFF000000, ac = s.col(S.color_accent) | 0xFF000000; boolean dark = Fill.light(sf) < .18; bg = sf; ink = Fill.contrast(t, sf) >= 7 ? t : dark ? 0xFFFFFFFF : 0xFF111114; card = Fill.mix(sf, dark ? 0xFFFFFFFF : 0xFF000000, dark ? .075f : .045f);
        int so = Fill.mix(card, ink, .62f); for (float q = .66f; Fill.contrast(so, card) < 4.6 && q < 1; q += .05f) so = Fill.mix(card, ink, q); soft = so; accent = Fill.contrast(ac, card) >= 3 ? ac : ink; onAccent = Fill.contrast(0xFFFFFFFF, accent) >= 4.5 ? 0xFFFFFFFF : 0xFF101012; line = Fill.mix(card, ink, .13f); bad = dark ? 0xFFFF6961 : 0xFFC4261D; k = s.n(S.set_text) / 100; r = Math.max(10, Math.min(28, s.n(S.menu_r1))) * Look.dp;
    }
    static int dp(float v) { return Math.round(v * Look.dp); }

    // ---------- основа ----------
    TextView text(CharSequence s, float size, int color, int weight) { TextView t = new TextView(h); t.setText(s); t.setTextSize(size * k); t.setTextColor(color); t.setTypeface(Look.font("", weight, false)); t.setLineSpacing(0, size < 15 ? 1.18f : 1.1f); return t; }
    LinearLayout col() { LinearLayout l = new LinearLayout(h); l.setOrientation(LinearLayout.VERTICAL); return l; }
    LinearLayout row() { LinearLayout l = new LinearLayout(h); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    static GradientDrawable round(int c, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(c); g.setCornerRadius(r); return g; }
    static GradientDrawable ring(int c, float r, int line, float w) { GradientDrawable g = round(c, r); g.setStroke(Math.round(w * Look.dp), line); return g; }
    Drawable tap(Drawable d, float r) { return new RippleDrawable(ColorStateList.valueOf(Fill.fade(ink, .14f)), d, round(0xFFFFFFFF, r)); }
    static LinearLayout.LayoutParams lp(int w, int hh, float weight) { return new LinearLayout.LayoutParams(w, hh, weight); }
    static LinearLayout.LayoutParams lp(int w, int hh, int l, int t, int r, int b) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, hh); p.setMargins(dp(l), dp(t), dp(r), dp(b)); p.setMarginStart(dp(l)); p.setMarginEnd(dp(r)); return p; }
    static void pad(View v, float a, float b, float c, float d) { v.setPadding(dp(a), dp(b), dp(c), dp(d)); }
    /** Кнопка чуть сжимается под пальцем: отклик приходит на касание, а не на отпускание. */
    static <T extends View> T press(T v) { v.setOnTouchListener((x, e) -> { int a = e.getActionMasked(); if (a == MotionEvent.ACTION_DOWN && x.isEnabled()) x.animate().scaleX(.96f).scaleY(.96f).setDuration(110).setInterpolator(OUT); else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) x.animate().scaleX(1).scaleY(1).setDuration(170).setInterpolator(OUT); return false; }); return v; }

    TextView button(CharSequence s, boolean main, Go g) { TextView t = text(s, 16, main ? onAccent : ink, 500); t.setGravity(Gravity.CENTER); t.setMinHeight(dp(50)); pad(t, 20, 12, 20, 12); t.setBackground(tap(round(main ? accent : card, dp(25)), dp(25))); t.setOnClickListener(v -> g.on()); role(t, "android.widget.Button"); return press(t); }
    TextView link(CharSequence s, Go g) { TextView t = text(s, 15, accent, 500); t.setGravity(Gravity.CENTER); t.setMinHeight(dp(48)); pad(t, 14, 8, 14, 8); t.setBackground(tap(null, dp(24))); t.setOnClickListener(v -> g.on()); role(t, "android.widget.Button"); return t; }
    static void role(View v, String cls) { v.setAccessibilityDelegate(new View.AccessibilityDelegate() { @Override public void onInitializeAccessibilityNodeInfo(View x, AccessibilityNodeInfo n) { super.onInitializeAccessibilityNodeInfo(x, n); n.setClassName(cls); } }); }
    View icon(int kind, int say, Go g) { Glyph v = new Glyph(h, kind, ink); v.setContentDescription(h.getString(say)); v.setBackground(tap(null, dp(24))); v.setOnClickListener(x -> g.on()); role(v, "android.widget.Button"); v.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48))); return press(v); }

    // ---------- строки ----------
    /** Строка «название + пояснение + что-то справа». */
    LinearLayout line(CharSequence title, CharSequence sub, View right, Go g) {
        LinearLayout l = row(); l.setMinimumHeight(dp(56)); pad(l, 18, 10, 14, 10); LinearLayout c = col(); TextView t = text(title, 16, ink, 400); c.addView(t); if (sub != null && sub.length() > 0) { TextView s = text(sub, 13.5f, soft, 400); s.setPadding(0, dp(2), 0, 0); c.addView(s); } l.addView(c, lp(0, -2, 1)); if (right != null) { LinearLayout.LayoutParams p = right.getLayoutParams() instanceof LinearLayout.LayoutParams ? (LinearLayout.LayoutParams) right.getLayoutParams() : lp(-2, -2, 0f); p.setMarginStart(dp(12)); l.addView(right, p); } if (g != null) { l.setBackground(tap(null, r)); l.setOnClickListener(v -> g.on()); role(l, "android.widget.Button"); } return l;
    }
    View more() { return new Glyph(h, Glyph.NEXT, soft, 20); }
    LinearLayout toggle(CharSequence title, CharSequence sub, boolean on, Yes y) { Flip f = new Flip(h, this, on); f.setLayoutParams(new LinearLayout.LayoutParams(dp(50), dp(30))); LinearLayout l = line(title, sub, f, null); l.setBackground(tap(null, r)); l.setOnClickListener(v -> { f.set(!f.on, true); y.on(f.on); }); l.setAccessibilityDelegate(new View.AccessibilityDelegate() { @Override public void onInitializeAccessibilityNodeInfo(View x, AccessibilityNodeInfo n) { super.onInitializeAccessibilityNodeInfo(x, n); n.setClassName("android.widget.Switch"); n.setCheckable(true); n.setChecked(f.on); } }); return l; }
    /** Плитки с вариантами в ряд, лишнее листается вбок. */
    HorizontalScrollView chips(CharSequence[] s, int on, One o) { HorizontalScrollView v = new HorizontalScrollView(h); v.setHorizontalScrollBarEnabled(false); v.setClipToPadding(false); pad(v, 14, 0, 14, 10); LinearLayout l = row(); v.addView(l); for (int n = 0; n < s.length; n++) { final int i = n; TextView t = chip(s[n], n == on); t.setOnClickListener(x -> { for (int q = 0; q < l.getChildCount(); q++) lit((TextView) l.getChildAt(q), q == i); o.on(i); }); l.addView(t, lp(-2, -2, 0, 0, 8, 0)); } if (on > 1) v.post(() -> { if (on < l.getChildCount()) v.scrollTo(Math.max(0, l.getChildAt(on).getLeft() - dp(60)), 0); }); return v; }
    TextView chip(CharSequence s, boolean on) { TextView t = text(s, 14.5f, ink, 500); t.setGravity(Gravity.CENTER); t.setMinHeight(dp(42)); pad(t, 16, 8, 16, 8); t.setSingleLine(true); lit(t, on); return press(t); }
    void lit(TextView t, boolean on) { t.setTextColor(on ? onAccent : ink); t.setBackground(tap(on ? round(accent, dp(21)) : round(Fill.mix(card, ink, .08f), dp(21)), dp(21))); t.setSelected(on); }

    static void gone(View v) { if (v != null && v.getParent() != null) ((ViewGroup) v.getParent()).removeView(v); }

    // ---------- вопрос поверх всего ----------
    /** Окно подтверждения. Кнопки названы действием, а не «да» и «нет». */
    static View ask(Home h, CharSequence title, CharSequence body, CharSequence ok, boolean danger, Go g) { return ask(h, title, body, null, ok, danger, g, null); }
    /** Окно встаёт посередине свободного места: клавиатура не закрывает его кнопки. */
    static void above(Home h, View f) { if (f.getId() == android.R.id.custom) f.setPadding(0, h.desk.inT, 0, Math.max(h.keyboard, h.desk.inB)); }
    /** Просто сообщение: решать нечего, кнопка одна. */
    static View say(Home h, CharSequence title, CharSequence body) { View f = ask(h, title, body, null, h.getString(R.string.got_it), false, () -> { }, null); View no = f.findViewById(android.R.id.button2); if (no != null) no.setVisibility(View.GONE); return f; }
    static View ask(Home h, CharSequence title, CharSequence body, View inside, CharSequence ok, boolean danger, Go g, Go no) {
        Ui u = new Ui(h); FrameLayout f = new FrameLayout(h); f.setId(android.R.id.custom); above(h, f); f.setBackgroundColor(0x99000000); LinearLayout c = u.col(); c.setBackground(round(u.bg, dp(26))); pad(c, 24, 22, 24, 14); TextView t = u.text(title, 20, u.ink, 600); c.addView(t); if (body != null && body.length() > 0) { TextView b = u.text(body, 15, u.soft, 400); b.setPadding(0, dp(8), 0, 0); android.widget.ScrollView sc = new android.widget.ScrollView(h) { @Override protected void onMeasure(int w, int hh) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(Math.min(Math.round(h.desk.H * .5f), MeasureSpec.getSize(hh) == 0 ? Integer.MAX_VALUE >> 2 : MeasureSpec.getSize(hh)), MeasureSpec.AT_MOST)); } }; sc.addView(b); c.addView(sc, lp(-1, -2, 1f)); } if (inside != null) { LinearLayout.LayoutParams q = lp(-1, -2, 0, 12, 0, 0); q.weight = 1; c.addView(inside, q); } // места мало: сжимаются текст и поле, кнопки остаются
        final Go[] shut = new Go[1]; LinearLayout b = u.row(); b.setGravity(Gravity.END | Gravity.CENTER_VERTICAL); TextView n = u.link(h.getString(R.string.cancel), () -> { shut[0].on(); if (no != null) no.on(); }); n.setId(android.R.id.button2); b.addView(n); TextView y = u.link(ok, () -> { shut[0].on(); g.on(); }); if (danger) y.setTextColor(u.bad); b.addView(y); c.addView(b, lp(-1, -2, 0, 10, 0, 0)); FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER); int side = Math.max(dp(24), (h.desk.W - dp(440)) / 2); p.setMargins(side, 0, side, 0); f.addView(c, p); f.setOnClickListener(v -> { shut[0].on(); if (no != null) no.on(); }); c.setClickable(true);
        shut[0] = () -> { h.dialogs.remove(f); f.setClickable(false); f.animate().alpha(0).setDuration(120).withEndAction(() -> gone(f)); }; f.setTag(shut[0]); h.dialogs.add(f); h.top.addView(f, new FrameLayout.LayoutParams(-1, -1)); f.setAlpha(0); f.animate().alpha(1).setDuration(160); if (!h.calm()) { c.setScaleX(.97f); c.setScaleY(.97f); c.animate().scaleX(1).scaleY(1).setDuration(220).setInterpolator(OUT); } t.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_FOCUSED); return f;
    }

    // ---------- свои маленькие рисунки ----------
    /** Переключатель: ручка едет от того места, где она сейчас. */
    static final class Flip extends View {
        boolean on; private float at; private final Ui u; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private android.animation.ValueAnimator a; Flip(Home h, Ui u, boolean on) { super(h); this.u = u; this.on = on; at = on ? 1 : 0; }
        void set(boolean b, boolean move) { on = b; if (a != null) a.cancel(); if (!move || u.h.calm()) { at = b ? 1 : 0; invalidate(); return; } a = android.animation.ValueAnimator.ofFloat(at, b ? 1 : 0); a.setDuration(190); a.setInterpolator(OUT); a.addUpdateListener(x -> { at = (Float) x.getAnimatedValue(); invalidate(); }); a.start(); }
        @Override protected void onDraw(Canvas c) { float w = getWidth(), h = getHeight(), r = h / 2, in = dp(3); p.setColor(Fill.mix(Fill.mix(u.card, u.ink, .28f), u.accent, at)); c.drawRoundRect(0, 0, w, h, r, r, p); p.setColor(Fill.mix(0xFFFFFFFF, u.onAccent, at)); c.drawCircle(r + (w - h) * at, r, r - in, p); }
    }
    /** Ползунок. Рука может начать с любого места, значение видно сразу. */
    static final class Slide extends View {
        float v; final float min, max, step; private final Ui u; private final Num n; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private boolean held; private float x0, y0, v0; private final String unit;
        Slide(Ui u, float v, float min, float max, float step, String unit, Num n) { super(u.h); this.u = u; this.v = v; this.min = min; this.max = max; this.step = step; this.n = n; this.unit = unit; setFocusable(true); }
        void set(float x, boolean done, boolean tell) { x = Math.max(min, Math.min(max, Math.round((x - min) / step) * step + min)); boolean ch = x != v; v = x; invalidate(); if (tell && (ch || done)) n.on(v, done); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float in = dp(14), w = getWidth() - in * 2; switch (e.getActionMasked()) { case MotionEvent.ACTION_DOWN: x0 = e.getX(); y0 = e.getY(); v0 = v; held = false; return true;
                case MotionEvent.ACTION_MOVE: if (!held) { if (Math.abs(e.getX() - x0) < dp(6)) break; if (Math.abs(e.getY() - y0) > Math.abs(e.getX() - x0)) break; held = true; getParent().requestDisallowInterceptTouchEvent(true); float at = in + (v0 - min) / (max - min) * w; if (Math.abs(x0 - at) > dp(26)) { v0 = min + (x0 - in) / w * (max - min); } } set(v0 + (e.getX() - x0) / w * (max - min), false, true); break;
                case MotionEvent.ACTION_UP: if (!held) set(min + (e.getX() - in) / w * (max - min), true, true); else n.on(v, true); held = false; invalidate(); break; case MotionEvent.ACTION_CANCEL: if (held) n.on(v, true); held = false; invalidate(); break; } return true;
        }
        @Override protected void onDraw(Canvas c) { float in = dp(14), w = getWidth() - in * 2, y = getHeight() / 2f, x = in + (v - min) / (max - min) * w, t = dp(2.5f); boolean rtl = false; p.setColor(Fill.mix(u.card, u.ink, .2f)); c.drawRoundRect(in, y - t, in + w, y + t, t, t, p); p.setColor(u.accent); float from = min < 0 && max > 0 ? in - min / (max - min) * w : in; c.drawRoundRect(Math.min(from, x), y - t, Math.max(from, x), y + t, t, t, p); p.setColor(u.accent); c.drawCircle(x, y, dp(held ? 12 : 10), p); }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo i) { super.onInitializeAccessibilityNodeInfo(i); i.setClassName("android.widget.SeekBar"); i.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT, min, max, v)); i.addAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD); i.addAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD); }
        @Override public boolean performAccessibilityAction(int a, android.os.Bundle b) { if (a == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || a == AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) { set(v + (a == AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1) * Math.max(step, (max - min) / 20), true, true); return true; } return super.performAccessibilityAction(a, b); }
    }
    static String num(float v, String unit) { String s = v == Math.round(v) ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.getDefault(), "%.1f", v); return unit.isEmpty() ? s : unit.equals("%") || unit.equals("°") ? s + unit : s + " " + unit; }

    /** Простые значки меню, нарисованные линиями одной толщины. */
    static final class Glyph extends View {
        static final int NEXT = 0, BACK = 1, CLOSE = 2, UNDO = 3, REDO = 4, RESET = 5, FIND = 6, PLUS = 7, TRASH = 8, EDIT = 9, EYE = 10, INFO = 11, UP = 12, DOWN = 13, CHECK = 14, SIZE = 15, SPARK = 16, HOME = 17, IMAGE = 18, GRID = 19, GEAR = 20, STYLE = 21, WIDGET = 22, PAGES = 23, LOCK = 24, MORE = 25, COPY = 26, FOLDER = 27, DOCK = 28, CLOCK = 29, HAND = 30, MOVE = 31, SOUND = 32, BELL = 33, MOON = 34, USER = 35, CHIP = 36, TEXT = 37, SAVE = 38, LANG = 39, RULE = 40, MENU = 41, BARS = 42, MUSIC = 43, CAKE = 44, SHAPE = 45, LEFT = 46, RIGHT = 47;
        private final int kind, color; private final float side; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path f = new Path(); private int built;
        Glyph(Home h, int kind, int color) { this(h, kind, color, 24); } Glyph(Home h, int kind, int color, float side) { super(h); this.kind = kind; this.color = color; this.side = side; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color); draw(f, kind); }
        @Override protected void onMeasure(int w, int hh) { int s = dp(side); setMeasuredDimension(resolveSize(s, w), resolveSize(s, hh)); }
        @Override protected void onDraw(Canvas c) { float s = dp(side); paint(c, f, p, getWidth() / 2f - s / 2, getHeight() / 2f - s / 2, s); if (kind == MORE) for (int n = 0; n < 3; n++) { p.setStyle(Paint.Style.FILL); c.drawCircle(getWidth() / 2f, getHeight() / 2f + (n - 1) * dp(6), dp(1.8f), p); p.setStyle(Paint.Style.STROKE); } }
        static void paint(Canvas c, Path f, Paint p, float x, float y, float s) { c.save(); c.translate(x, y); c.scale(s / 24, s / 24); c.drawPath(f, p); c.restore(); }
        private static void o(Path f, float x, float y, float r) { f.addCircle(x, y, r, Path.Direction.CW); } private static void b(Path f, float l, float t, float r, float b, float q) { f.addRoundRect(l, t, r, b, q, q, Path.Direction.CW); } private static void l(Path f, float... a) { f.moveTo(a[0], a[1]); for (int i = 2; i < a.length; i += 2) f.lineTo(a[i], a[i + 1]); }
        static void draw(Path f, int k) {
            switch (k) {
                case NEXT: case RIGHT: l(f, 9.5f, 6, 15.5f, 12, 9.5f, 18); break; case BACK: l(f, 14.5f, 5.5f, 8, 12, 14.5f, 18.5f); break; case LEFT: l(f, 14.5f, 6, 8.5f, 12, 14.5f, 18); break; case CLOSE: l(f, 6.5f, 6.5f, 17.5f, 17.5f); l(f, 17.5f, 6.5f, 6.5f, 17.5f); break;
                case UNDO: l(f, 8.5f, 5, 4.5f, 9, 8.5f, 13); f.moveTo(4.5f, 9); f.lineTo(14, 9); f.arcTo(9, 9, 19, 19, -90, 180, false); f.lineTo(10, 19); break; case REDO: l(f, 15.5f, 5, 19.5f, 9, 15.5f, 13); f.moveTo(19.5f, 9); f.lineTo(10, 9); f.arcTo(5, 9, 15, 19, -90, -180, false); f.lineTo(14, 19); break; case RESET: f.addArc(5, 5, 19, 19, -60, 300); l(f, 15.6f, 2.8f, 15.6f, 6.4f, 19.2f, 6.4f); break;
                case FIND: o(f, 11, 11, 6); l(f, 15.5f, 15.5f, 20, 20); break; case PLUS: l(f, 12, 5, 12, 19); l(f, 5, 12, 19, 12); break; case TRASH: l(f, 4.5f, 7, 19.5f, 7); l(f, 9, 7, 9.6f, 4.5f, 14.4f, 4.5f, 15, 7); l(f, 6.5f, 7, 7.4f, 19.5f, 16.6f, 19.5f, 17.5f, 7); break; case EDIT: l(f, 5, 19, 5.8f, 15.2f, 15.8f, 5.2f, 18.8f, 8.2f, 8.8f, 18.2f, 5, 19); break;
                case EYE: f.moveTo(3, 12); f.quadTo(12, 1.5f, 21, 12); f.quadTo(12, 22.5f, 3, 12); o(f, 12, 12, 2.8f); break; case INFO: o(f, 12, 12, 8.2f); l(f, 12, 11.4f, 12, 16); l(f, 12, 8.05f, 12, 8.15f); break; case UP: l(f, 6, 14.5f, 12, 8.5f, 18, 14.5f); break; case DOWN: l(f, 6, 9.5f, 12, 15.5f, 18, 9.5f); break; case CHECK: l(f, 5.5f, 12.5f, 10, 17, 18.5f, 7.5f); break;
                case SIZE: l(f, 14, 5, 19, 5, 19, 10); l(f, 10, 19, 5, 19, 5, 14); l(f, 19, 5, 13.6f, 10.4f); l(f, 5, 19, 10.4f, 13.6f); break; case SPARK: f.moveTo(11, 4); f.quadTo(12, 11, 19, 12); f.quadTo(12, 13, 11, 20); f.quadTo(10, 13, 3, 12); f.quadTo(10, 11, 11, 4); l(f, 18.5f, 4, 18.5f, 7); l(f, 17, 5.5f, 20, 5.5f); break; case HOME: l(f, 4, 11.5f, 12, 4.5f, 20, 11.5f); l(f, 6.2f, 10, 6.2f, 19, 17.8f, 19, 17.8f, 10); break; case IMAGE: b(f, 4, 5, 20, 19, 3); o(f, 9, 10, 1.6f); l(f, 5, 17.5f, 10.5f, 13, 13.5f, 15.5f, 16.5f, 12.5f, 20, 16); break;
                case GRID: b(f, 4.5f, 4.5f, 10.5f, 10.5f, 1.6f); b(f, 13.5f, 4.5f, 19.5f, 10.5f, 1.6f); b(f, 4.5f, 13.5f, 10.5f, 19.5f, 1.6f); b(f, 13.5f, 13.5f, 19.5f, 19.5f, 1.6f); break; case GEAR: l(f, 4, 7, 11, 7); l(f, 17, 7, 20, 7); o(f, 14, 7, 2.4f); l(f, 4, 16.5f, 6, 16.5f); l(f, 12, 16.5f, 20, 16.5f); o(f, 9, 16.5f, 2.4f); break; case STYLE: b(f, 4, 4, 14, 14, 3); b(f, 10, 10, 20, 20, 3); break; case WIDGET: b(f, 4, 4.5f, 20, 12.5f, 2.6f); o(f, 7, 17.5f, 2.2f); o(f, 17, 17.5f, 2.2f); break; case PAGES: b(f, 8, 4.5f, 16, 19.5f, 2); l(f, 4.5f, 7, 4.5f, 17); l(f, 19.5f, 7, 19.5f, 17); break;
                case LOCK: b(f, 5.5f, 10.5f, 18.5f, 19.5f, 2.6f); f.moveTo(8.3f, 10.5f); f.lineTo(8.3f, 8); f.arcTo(8.3f, 4.3f, 15.7f, 11.7f, 180, 180, false); f.lineTo(15.7f, 10.5f); break; case COPY: b(f, 8.5f, 8.5f, 19, 19.5f, 2.4f); f.moveTo(15, 5); f.lineTo(7, 5); f.quadTo(5, 5, 5, 7); f.lineTo(5, 15); break; case FOLDER: f.moveTo(4, 18.5f); f.lineTo(4, 6); f.lineTo(10, 6); f.lineTo(12, 8.5f); f.lineTo(20, 8.5f); f.lineTo(20, 18.5f); f.close(); break; case DOCK: b(f, 5, 3.5f, 19, 20.5f, 3); l(f, 8.5f, 16.8f, 15.5f, 16.8f); break; case CLOCK: o(f, 12, 12, 8.2f); l(f, 12, 7.5f, 12, 12, 15, 14); break;
                case HAND: f.moveTo(9, 13); f.lineTo(9, 5.8f); f.arcTo(9, 4, 12, 7, 180, 180, false); f.lineTo(12, 11); f.lineTo(16.5f, 12); f.quadTo(18.5f, 12.6f, 18, 15); f.lineTo(17, 20); f.lineTo(10.5f, 20); f.lineTo(6, 14.5f); f.quadTo(7, 12.6f, 9, 14); break; case MOVE: l(f, 4, 12, 20, 12); l(f, 12, 4, 12, 20); l(f, 9.5f, 6.5f, 12, 4, 14.5f, 6.5f); l(f, 9.5f, 17.5f, 12, 20, 14.5f, 17.5f); l(f, 6.5f, 9.5f, 4, 12, 6.5f, 14.5f); l(f, 17.5f, 9.5f, 20, 12, 17.5f, 14.5f); break; case SOUND: l(f, 4.5f, 9.5f, 8, 9.5f, 12.5f, 5.5f, 12.5f, 18.5f, 8, 14.5f, 4.5f, 14.5f, 4.5f, 9.5f); f.addArc(11, 7.5f, 18.5f, 16.5f, -50, 100); break; case BELL: f.moveTo(5, 16.5f); f.quadTo(7, 14.5f, 7, 10.5f); f.arcTo(7, 4.5f, 17, 14.5f, 180, 180, false); f.quadTo(17, 14.5f, 19, 16.5f); f.close(); l(f, 10.5f, 19.5f, 13.5f, 19.5f); break;
                case MOON: f.moveTo(19, 14.5f); f.cubicTo(12, 17.5f, 6.5f, 11.5f, 9.8f, 5); f.cubicTo(3, 7.5f, 3.5f, 19, 12, 19.6f); f.cubicTo(15, 19.8f, 17.8f, 17.8f, 19, 14.5f); break; case USER: o(f, 12, 8.5f, 3.8f); f.moveTo(4.8f, 19.5f); f.cubicTo(6, 12.8f, 18, 12.8f, 19.2f, 19.5f); break; case CHIP: b(f, 7, 7, 17, 17, 2); for (int i = 0; i < 2; i++) { float q = 10 + i * 4; l(f, q, 4, q, 7); l(f, q, 17, q, 20); l(f, 4, q, 7, q); l(f, 17, q, 20, q); } break; case TEXT: l(f, 5, 7.5f, 5, 5.5f, 19, 5.5f, 19, 7.5f); l(f, 12, 5.5f, 12, 19); l(f, 9.5f, 19, 14.5f, 19); break; case SAVE: l(f, 12, 4.5f, 12, 14.5f); l(f, 8, 10.8f, 12, 14.8f, 16, 10.8f); l(f, 5, 15.5f, 5, 19, 19, 19, 19, 15.5f); break;
                case LANG: o(f, 12, 12, 8.2f); f.addOval(8.4f, 3.8f, 15.6f, 20.2f, Path.Direction.CW); l(f, 4, 12, 20, 12); break; case RULE: l(f, 5, 6, 10, 6, 14, 18, 19, 18); l(f, 16.8f, 15.5f, 19.4f, 18, 16.8f, 20.5f); l(f, 14, 6, 19, 6); break; case MENU: b(f, 5, 4, 19, 20, 3); l(f, 8.5f, 9, 15.5f, 9); l(f, 8.5f, 12.5f, 15.5f, 12.5f); l(f, 8.5f, 16, 13, 16); break; case BARS: b(f, 4, 4, 20, 20, 3); l(f, 4, 8, 20, 8); break; case MUSIC: o(f, 7.5f, 17, 2.6f); o(f, 16.5f, 15, 2.6f); l(f, 10.1f, 17, 10.1f, 6.5f, 19.1f, 4.5f, 19.1f, 15); break; case CAKE: b(f, 4.5f, 11, 19.5f, 19.5f, 2); l(f, 4.5f, 15, 19.5f, 15); l(f, 12, 11, 12, 8); l(f, 12, 4.6f, 12, 5); break; case SHAPE: o(f, 8.5f, 8.5f, 4.3f); b(f, 11, 11, 20, 20, 1.5f); break;
            }
        }
    }
    // ---------- карточки, подписи, поля ----------
    /** Заголовок над группой строк. */
    TextView head(CharSequence s) { TextView t = text(s, 14, soft, 500); pad(t, 22, 20, 22, 8); if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true); return t; }
    TextView note(CharSequence s) { TextView t = text(s, 14.5f, soft, 400); pad(t, 22, 6, 22, 10); return t; }
    /** Группа строк на общей подложке. */
    LinearLayout card(LinearLayout to) { LinearLayout l = col(); l.setBackground(round(card, r)); l.setClipToOutline(true); pad(l, 0, 4, 0, 4); to.addView(l, lp(-1, -2, 12, 0, 12, 12)); return l; }
    android.widget.EditText field(String v, String hint, boolean many, Str s) {
        android.widget.EditText e = new android.widget.EditText(h); e.setText(v); e.setHint(hint); e.setTextSize(16 * k); e.setTextColor(ink); e.setHintTextColor(soft); e.setTypeface(Look.font("", 400, false)); e.setBackground(ring(Fill.mix(card, ink, .05f), dp(16), line, 1)); pad(e, 16, 12, 16, 12); e.setMinHeight(dp(50)); e.setSingleLine(!many); if (many) { e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); e.setGravity(Gravity.TOP | Gravity.START); }
        e.setImeOptions(e.getImeOptions() | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI); e.addTextChangedListener(new android.text.TextWatcher() { @Override public void afterTextChanged(android.text.Editable x) { if (s != null) s.on(x.toString()); } @Override public void beforeTextChanged(CharSequence x, int a, int b, int c) { } @Override public void onTextChanged(CharSequence x, int a, int b, int c) { } }); return e;
    }
    /** Окно с одним полем: имя, шаблон, число. */
    static void type(Home h, CharSequence title, CharSequence body, String now, String hint, boolean many, Str done) { Ui u = new Ui(h); android.widget.EditText e = u.field(now, hint, many, null); if (many) { e.setMinLines(3); e.setMaxLines(6); } e.setSelection(e.length()); Go hide = () -> ((android.view.inputmethod.InputMethodManager) h.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(e.getWindowToken(), 0); View w = ask(h, title, body, e, h.getString(R.string.done), false, () -> { hide.on(); done.on(e.getText().toString().trim()); }, hide); e.requestFocus(); e.postDelayed(() -> ((android.view.inputmethod.InputMethodManager) h.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).showSoftInput(e, 0), 120); }
    /** Крупная кнопка-плитка со значком: главные вещи, которые ищут чаще всего. */
    LinearLayout tile(int glyph, CharSequence s, Go g) { LinearLayout l = col(); l.setGravity(Gravity.START); l.setBackground(tap(round(card, r), r)); pad(l, 16, 16, 12, 14); l.addView(new Glyph(h, glyph, accent, 26), new LinearLayout.LayoutParams(dp(26), dp(26))); TextView t = text(s, 15, ink, 500); t.setPadding(0, dp(12), 0, 0); l.addView(t); l.setMinimumHeight(dp(96)); l.setOnClickListener(v -> g.on()); role(l, "android.widget.Button"); return press(l); }
    /** Плитки сеткой по n в ряд. */
    void grid(LinearLayout to, int n, View... v) { for (int i = 0; i < v.length; i += n) { LinearLayout q = row(); q.setGravity(Gravity.FILL_VERTICAL); for (int j = 0; j < n; j++) { View x = i + j < v.length ? v[i + j] : new View(h); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); p.setMargins(dp(5), dp(5), dp(5), dp(5)); q.addView(x, p); } to.addView(q, lp(-1, -2, 7, 0, 7, 0)); } }
    /** Значок приложения: рисунок приходит из фона, список не ждёт. */
    private static final java.util.concurrent.ExecutorService LOAD = java.util.concurrent.Executors.newFixedThreadPool(2);
    android.widget.ImageView app(String key, int side) { android.widget.ImageView v = new android.widget.ImageView(h); v.setLayoutParams(new LinearLayout.LayoutParams(dp(side), dp(side))); Apps.App a = h.apps.all.get(key); if (a != null) LOAD.execute(() -> { Drawable d; try { d = a.info.getIcon(0); } catch (RuntimeException e) { d = null; } final Drawable x = d; Home.ui.post(() -> v.setImageDrawable(x)); }); return v; }
    static void later(Runnable r) { LOAD.execute(r); }
}
