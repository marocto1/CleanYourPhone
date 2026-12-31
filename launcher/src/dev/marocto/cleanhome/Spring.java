package dev.marocto.cleanhome;

/** Пружина с точным решением: одинаково при 30 и 144 Гц, помнит скорость, её можно перехватить на полпути. */
final class Spring {
    float v, vel, to;
    Spring(float v) { this.v = to = v; }
    void jump(float x) { v = to = x; vel = 0; }
    /** time секунд до цели, bounce 0..0.9 упругость. true, если ещё движется. */
    boolean step(float dt, float time, float bounce, float eps) {
        if (v == to && vel == 0) return false;
        if (time <= 0) { jump(to); return false; }
        double w = 2 * Math.PI / time, z = Math.max(.1, 1 - bounce), a = v - to, b;
        if (z > .999) { b = vel + w * a; double e = Math.exp(-w * dt), q = a + b * dt; v = (float) (to + q * e); vel = (float) ((b - w * q) * e); }
        else {
            double wd = w * Math.sqrt(1 - z * z), e = Math.exp(-z * w * dt), c = Math.cos(wd * dt), s = Math.sin(wd * dt); b = (vel + z * w * a) / wd;
            double q = a * c + b * s; v = (float) (to + e * q); vel = (float) (e * ((b * wd - z * w * a) * c - (a * wd + z * w * b) * s));
        }
        if (Math.abs(v - to) < eps && Math.abs(vel) < eps * 12) { v = to; vel = 0; return false; }
        return true;
    }
}
