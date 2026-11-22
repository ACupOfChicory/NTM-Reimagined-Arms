package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Field;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.EntityBody;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.Vec3;

// N09b: core's distance from a cell's floor middle (AiBunkerBase.distanceToSqr, the sum by hand) against the former
// Entity.distanceToSqr(new Vec3(x + 0.5, y + 0, z + 0.5)), by the raw bits: at the edges and at random.
class AiBunkerDistanceTest {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        // the game's bootstrap for its entity classes, as WaterSurfaceAllocTest's
        java.lang.reflect.Method b = Class.forName("acup.gunfeel.water.WaterSurfaceAllocTest").getDeclaredMethod("bootstrap");
        b.setAccessible(true);
        b.invoke(null);
    }

    private static Entity at(double x, double y, double z) throws Exception {
        Field u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        u.setAccessible(true);
        Entity e = (Entity) ((sun.misc.Unsafe) u.get(null)).allocateInstance(Marker.class);
        Field p = Entity.class.getDeclaredField("position");
        p.setAccessible(true);
        p.set(e, new Vec3(x, y, z));
        return e;
    }

    private static void same(double x, double y, double z, long cell) throws Exception {
        Entity e = at(x, y, z);
        // the former: mid(cell, 0), up a double 0
        double old = e.distanceToSqr(new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + 0.0, BlockPos.getZ(cell) + 0.5));
        double now = AiBunkerBase.distanceToSqr(new EntityBody(e), BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + 0, BlockPos.getZ(cell) + 0.5);
        assertEquals(Double.doubleToRawLongBits(old), Double.doubleToRawLongBits(now), x + " " + y + " " + z + " " + BlockPos.of(cell));
    }

    @Test
    void theSumAsTheEntitysByTheRawBits() throws Exception {
        double[] edge = {0, -0.0, 0.5, -0.5, 1e-300, -1e-300, 29_999_999.5, -29_999_999.5, Double.MIN_VALUE, Math.nextUp(0.5), 1e154, -1e154, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        int[] cells = {0, -1, 1, 30_000_000 - 1, -30_000_000, -64, 319};
        for (double a : edge)
            for (int c : cells) {
                same(a, a, a, BlockPos.asLong(c, Math.max(-2048, Math.min(2047, c)), c));
                same(a, 64, -a, BlockPos.asLong(-c, 64, c));
            }
        Random r = new Random(9);
        for (int i = 0; i < 200_000; i++) {
            int bx = r.nextInt(60_000_000) - 30_000_000, by = r.nextInt(4096) - 2048, bz = r.nextInt(60_000_000) - 30_000_000;
            double scale = i % 3 == 0 ? 64 : i % 3 == 1 ? 1e6 : 3e7;
            same(bx + (r.nextDouble() * 2 - 1) * scale, by + r.nextGaussian() * 8, bz + (r.nextDouble() * 2 - 1) * scale, BlockPos.asLong(bx, by, bz));
        }
    }
}
