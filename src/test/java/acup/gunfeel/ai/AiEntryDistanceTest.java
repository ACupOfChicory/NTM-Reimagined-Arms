package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

// N10: core's distances in an entry (AiEntryBase.distanceSqr; make's to a way's place, fragFought's root of it) against
// the former Vec3 a.distanceToSqr(b) and a.distanceTo(b), by the raw bits: at the edges and at random.
class AiEntryDistanceTest {
    private static void same(double ax, double ay, double az, double bx, double by, double bz) {
        Vec3 a = new Vec3(ax, ay, az), b = new Vec3(bx, by, bz);
        double now = AiEntryBase.distanceSqr(ax, ay, az, bx, by, bz);
        String at = ax + " " + ay + " " + az + " / " + bx + " " + by + " " + bz;
        assertEquals(bits(a.distanceToSqr(b)), bits(now), at);
        assertEquals(bits(a.distanceTo(b)), bits(Math.sqrt(now)), at);
    }

    // the raw bits, but any NaN as one: Java leaves a NaN's sign and payload to the code that made it, and the JIT's
    // (C2: x86's default NaN, the sign set) differs from the interpreter's, at a time that moves with the run's order
    private static long bits(double v) {
        return Double.isNaN(v) ? Double.doubleToLongBits(Double.NaN) : Double.doubleToRawLongBits(v);
    }

    @Test
    void theSumAndItsRootAsVec3sByTheRawBits() {
        double[] edge = {0, -0.0, 0.5, -0.5, 1e-300, -1e-300, 29_999_999.5, -29_999_999.5, Double.MIN_VALUE, Math.nextUp(0.5), 1e154, -1e154, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MAX_VALUE};
        for (double a : edge)
            for (double b : edge) {
                same(a, b, a, b, a, b);
                same(a, 64, -b, b + 0.5, 64.0, a);
                same(a, b, 0.0, -0.0, a, b);
            }
        Random r = new Random(10);
        for (int i = 0; i < 300_000; i++) {
            double scale = i % 3 == 0 ? 64 : i % 3 == 1 ? 1e6 : 3e7;
            double bx = Math.floor((r.nextDouble() * 2 - 1) * 3e7) + 0.5, by = Math.floor(r.nextGaussian() * 300), bz = Math.floor((r.nextDouble() * 2 - 1) * 3e7) + 0.5;
            same(bx, by + 0.0, bz, bx + (r.nextDouble() * 2 - 1) * scale, by + r.nextGaussian() * 8, bz + (r.nextDouble() * 2 - 1) * scale);
        }
    }
}
