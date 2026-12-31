package dev.marocto.cleanhome;

/** Любой цвет: #RRGGBB, #AARRGGBB, accent, text, surface, wall1..3, none; /50 прозрачность; a>b@45 переход. */
public final class Fill {
    public static final Fill NONE = new Fill(0, 0, 0, false);
    public final int a, b; public final float angle; public final boolean grad;
    Fill(int a, int b, float angle, boolean grad) { this.a = a; this.b = b; this.angle = angle; this.grad = grad; }
    public boolean empty() { return (a >>> 24) == 0 && (!grad || (b >>> 24) == 0); }

    interface Names { int color(String name, int depth); }

    static boolean valid(String s) {
        if (s == null || s.length() > 80) return false;
        int at = s.indexOf('@');
        if (at >= 0) { try { Float.parseFloat(s.substring(at + 1)); } catch (NumberFormatException e) { return false; } s = s.substring(0, at); }
        String[] p = s.split(">", -1); if (p.length > 2) return false;
        for (String x : p) if (!one(x.trim())) return false;
        return true;
    }
    private static boolean one(String x) {
        int sl = x.indexOf('/');
        if (sl >= 0) { try { float f = Float.parseFloat(x.substring(sl + 1)); if (!(f >= 0 && f <= 100)) return false; } catch (NumberFormatException e) { return false; } x = x.substring(0, sl); }
        if (x.startsWith("#")) { if (x.length() != 7 && x.length() != 9) return false; for (int i = 1; i < x.length(); i++) if (Character.digit(x.charAt(i), 16) < 0) return false; return true; }
        return x.equals("accent") || x.equals("text") || x.equals("surface") || x.equals("none") || x.equals("wall1") || x.equals("wall2") || x.equals("wall3");
    }
    static Fill parse(String s, Names n, int depth) {
        if (!valid(s)) return NONE;
        float ang = 90; int at = s.indexOf('@');
        if (at >= 0) { ang = Float.parseFloat(s.substring(at + 1)); s = s.substring(0, at); }
        int g = s.indexOf('>');
        if (g < 0) { int c = color(s.trim(), n, depth); return new Fill(c, c, ang, false); }
        return new Fill(color(s.substring(0, g).trim(), n, depth), color(s.substring(g + 1).trim(), n, depth), ang, true);
    }
    private static int color(String x, Names n, int depth) {
        float al = 1; int sl = x.indexOf('/');
        if (sl >= 0) { al = Float.parseFloat(x.substring(sl + 1)) / 100; x = x.substring(0, sl); }
        int c = x.startsWith("#") ? (int) Long.parseLong(x.length() == 7 ? "FF" + x.substring(1) : x.substring(1), 16) : x.equals("none") ? 0 : n.color(x, depth);
        return fade(c, al);
    }

    // ---------- цвета ----------
    static int fade(int c, float a) { return (Math.round(clamp((c >>> 24) * a, 0, 255)) << 24) | (c & 0xFFFFFF); }
    static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    static int mix(int a, int b, float t) {
        int r = 0; for (int sh = 0; sh < 32; sh += 8) { float x = (a >>> sh) & 255, y = (b >>> sh) & 255; r |= Math.round(x + (y - x) * t) << sh; } return r;
    }
    /** Яркость по WCAG: нужна, чтобы текст оставался читаемым. */
    static double light(int c) {
        double s = 0; double[] k = {0.0722, 0.7152, 0.2126};
        for (int i = 0; i < 3; i++) { double v = ((c >>> (8 * i)) & 255) / 255.0; s += k[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4)); }
        return s;
    }
    static double contrast(int a, int b) { double x = light(a), y = light(b); return (Math.max(x, y) + .05) / (Math.min(x, y) + .05); }
    static String hex(int c) { return (c >>> 24) == 255 ? String.format("#%06X", c & 0xFFFFFF) : String.format("#%08X", c); }
    static float[] hsv(int c) {
        float r = ((c >> 16) & 255) / 255f, g = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f, mx = Math.max(r, Math.max(g, b)), mn = Math.min(r, Math.min(g, b)), d = mx - mn, h = 0;
        if (d > 0) h = mx == r ? ((g - b) / d + 6) % 6 : mx == g ? (b - r) / d + 2 : (r - g) / d + 4;
        return new float[]{h * 60, mx == 0 ? 0 : d / mx, mx};
    }
    static int hsv(float h, float s, float v) {
        h = ((h % 360) + 360) % 360 / 60; float f = h - (int) h, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f)), r, g, b;
        switch ((int) h) { case 0: r = v; g = t; b = p; break; case 1: r = q; g = v; b = p; break; case 2: r = p; g = v; b = t; break; case 3: r = p; g = q; b = v; break; case 4: r = t; g = p; b = v; break; default: r = v; g = p; b = q; }
        return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }
}
