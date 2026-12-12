package acup.gunfeel.hitmarker;

// HitMarkerLook.indicator as it was (59c95fe): every pixel of the square looked at each frame, its direction by atan2.
final class HitMarkerIndicatorOld {
    private HitMarkerIndicatorOld() {
    }

    static boolean indicator(double dir, double t, HitMarkerLook.Pixel out) {
        double a0 = HitMarkerLook.strength(HitMarkerLook.INDICATOR_HOLD, HitMarkerLook.INDICATOR_FADE, t);
        if (a0 <= 0) return false;
        int R = (int) HitMarkerLook.INDICATOR_OUT + 1;
        for (int y = -R; y < R; y++) {
            for (int x = -R; x < R; x++) {
                double px = x + 0.5, py = y + 0.5, r = Math.sqrt(px * px + py * py);
                if (r < HitMarkerLook.INDICATOR_IN || r >= HitMarkerLook.INDICATOR_OUT) continue;
                // StrictMath: fdlibm's atan2, the one the page's JavaScript has
                double ang = StrictMath.atan2(px, -py) * 180 / Math.PI;
                double diff = Math.abs((((ang - dir) % 360) + 540) % 360 - 180);
                if (diff > HitMarkerLook.INDICATOR_HALF) continue;
                double f = 1, s = HitMarkerLook.INDICATOR_HALF * HitMarkerLook.INDICATOR_TAPER;
                if (diff > s) f = 1 - (1 - HitMarkerLook.INDICATOR_END) * (diff - s) / (HitMarkerLook.INDICATOR_HALF - s);
                int A = (int) Math.floor(a0 * HitMarkerLook.INDICATOR_ALPHA * f * 255);
                if (A > 0) out.put(x, y, A << 24 | HitMarkerLook.INDICATOR_RGB);
            }
        }
        return true;
    }
}
