package acup.gunfeel.ai;

import acup.gunfeel.ReaimTimes;

/** The AI mobs' suppression setting (26.2: AiUnderFire, which tells them the shots and blasts round them). */
public class AiUnderFireBase {
    public interface Positions<T> {
        double distanceSqr(T from, T to);
    }

    /** the last blast counted: the same one told twice (vanilla's within NTM's) counts once */
    public static final class BlastHistory<T> {
        private T last;
        private long lastTick = Long.MIN_VALUE / 2;
        private float lastSize;

        public boolean repeated(T at, long tick, float size, Positions<T> positions) {
            if (last != null && Math.abs(tick - lastTick) <= 2 && positions.distanceSqr(last, at) <= 1.0 && size <= lastSize) return true;
            last = at;
            lastTick = tick;
            lastSize = size;
            return false;
        }
    }

    /** the server setting: AI mobs are suppressed by the players' scale; off: three shots close past pin one, as before */
    public static final String KEY = "aiSuppression";

    protected AiUnderFireBase() {
    }

    public static boolean on() {
        return ReaimTimes.flag(KEY, true);
    }

    /** the square of the distance from the eye e to the stretch's nearest point (from a along d, at k of it) */
    public static double distanceSqr(double ax, double ay, double az, double dx, double dy, double dz,
            double ex, double ey, double ez, double k) {
        double kk = Math.clamp(k, 0.0, 1.0);
        double nx = ax + dx * kk - ex, ny = ay + dy * kk - ey, nz = az + dz * kk - ez;
        return nx * nx + ny * ny + nz * nz;
    }
}
