package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

// WaterTickBase against the expressions 26.2's WaterTick had before them (e96baf6), copied as they were, bit for bit
class WaterTickBaseTest {
    static final double[] D = {Double.NaN, 0.0, -0.0, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MIN_VALUE,
            -Double.MIN_VALUE, Double.MIN_NORMAL / 3, -Double.MIN_NORMAL / 3, Double.MAX_VALUE, -Double.MAX_VALUE, 1e-4,
            Math.nextUp(1e-4), Math.nextDown(1e-4), 1e-7, Math.nextUp(1e-7), -1e-7, 0.01, Math.nextUp(0.01), Math.nextDown(0.01),
            0.05, -0.05, Math.nextUp(-0.05), Math.nextDown(-0.05), Math.nextUp(0.05), 0.3, -0.3, 1, -1, 0.5, 2, 1e300, -1e300,
            1e-300, 3.7, -12.25, 0.02, -0.02, 0.1};

    static void same(double a, double b, String what) {
        assertEquals(Double.doubleToRawLongBits(a), Double.doubleToRawLongBits(b), what + ": " + a + " vs " + b);
    }

    static void same(float a, float b, String what) {
        assertEquals(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b), what + ": " + a + " vs " + b);
    }

    @Test
    void constantsAreTheOldOnes() {
        same(0.05, WaterTickBase.SINK, "SINK");
        same(0.01, WaterTickBase.MIN_G, "MIN_G");
        same(1e-4, WaterTickBase.FLAT_MIN, "FLAT_MIN");
    }

    @Test
    void sinkAsBefore() {
        for (double g : D)
            for (double v : D) {
                double vy = v;
                if (g < 0.01) vy -= 0.01 - g;
                double old = Math.clamp(vy, -0.05, 0);
                same(old, WaterTickBase.sinkSpeed(WaterTickBase.sinkVy(g, v)), "sink g=" + g + " vy=" + v);
                same(vy, WaterTickBase.sinkVy(g, v), "sinkVy g=" + g + " vy=" + v);
            }
    }

    @Test
    void flatAsBefore() {
        for (double x : D)
            for (double z : D) {
                double h = Math.sqrt(x * x + z * z);
                same(h, WaterTickBase.flatLength(x, z), "flat " + x + "," + z);
                assertEquals(h < 1e-4, WaterTickBase.flatLength(x, z) < WaterTickBase.FLAT_MIN, "flat edge " + x + "," + z);
            }
    }

    @Test
    void seedAsBefore() {
        int[] ints = {Integer.MIN_VALUE, Integer.MAX_VALUE, -1, 0, 1, 7, 123456, -98765, 1 << 30};
        for (int id : ints)
            for (int skips : ints)
                assertEquals(id * 0x9E3779B97F4A7C15L + skips * 7919L, WaterTickBase.seed(id, skips), "seed " + id + "," + skips);
    }

    @Test
    void kAsBefore() {
        for (double f : D)
            for (double unit : D) {
                double q = f / unit;
                same((float) (q * q), WaterTickBase.kOf(f, unit), "k " + f + "/" + unit);
            }
    }

    @Test
    void endAsBefore() {
        for (double hitT : D)
            for (double endT : D)
                assertEquals(!Double.isNaN(hitT) && hitT < endT - 1e-7,
                        WaterTickBase.inPath(hitT) && WaterTickBase.before(hitT, endT), "blocked " + hitT + "," + endT);
        for (double f0 : D)
            for (double f1 : D)
                same((float) ((f1 / f0) * (f1 / f0)), WaterTickBase.damageMult(f0, f1), "damage " + f0 + "," + f1);
    }

    // a float damage times the factor stays what it was: damage *= (float) (...)
    @Test
    void damageCompoundAsBefore() {
        float[] dmg = {0F, -0F, 1F, 7.5F, Float.MAX_VALUE, Float.MIN_VALUE, Float.NaN};
        for (float d : dmg)
            for (double f0 : D)
                for (double f1 : D) {
                    float a = d, b = d;
                    a *= (float) ((f1 / f0) * (f1 / f0));
                    b *= WaterTickBase.damageMult(f0, f1);
                    same(a, b, "damage*= " + d);
                }
    }
}
