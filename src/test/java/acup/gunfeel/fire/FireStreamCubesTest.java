package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// Burning fuel snapshots in FireCubes, a drop falling to a tongue, and the lingering
// fires' blot (a spot, not a square)
class FireStreamCubesTest {
    @Test
    void fastGasTongueKeepsDemoMotionAndFadeOnItsDistanceClock() {
        var demo = new CpuCubes(4, 0);
        var gas = new CpuCubes(4, 0);
        demo.spawnTongue(3, 1, 0, 4F, 0.5F, 0.1F, 0.5F, -2, FireCubes.GAS, 42, 0, 1F);
        gas.spawnTongue(3, 1, 0, 4F, 0.5F, 0.1F, 0.5F, -2, FireCubes.GAS, 42, 0, 2.5F);
        FireCubes a = demo.cubes(), b = gas.cubes();
        for (int step = 1; step <= 60; step++) {
            a.step(1 / 100F, step / 100F);
            b.step(1 / 250F, step / 250F);
            assertEquals(a.count, b.count);
            if (a.count == 0) continue;
            assertEquals(a.x[0], b.x[0], 1e-5F);
            assertEquals(a.y[0], b.y[0], 1e-5F);
            assertEquals(a.z[0], b.z[0], 1e-5F);
            assertEquals(a.age[0] / a.life[0], b.age[0] / b.life[0], 1e-5F);
        }
        assertEquals(0, b.count);
    }

    @Test
    void externalSnapshotIsDrawnOneFrame() {
        // put before a step (undrawn): through it, then gone
        FireCubes c = new FireCubes(16);
        c.spawn(1, 2, 3, 0, 0, 0, 1F, 0, FireCubes.FIRE, 0F, 0F, 0F, 0.2F);
        assertEquals(0, c.count, "a snapshot, not a moving cube");
        c.step(1 / 60F, 0F);
        assertEquals(1, c.snaps, "drawn the frame it is put there");
        c.step(1 / 60F, 0F);
        assertEquals(0, c.snaps, "gone the next");
        // put after the step and drawn: gone at the next step, never drawn twice
        c.spawn(1, 2, 3, 0, 0, 0, 1F, 0, FireCubes.FIRE, 0F, 0F, 0F, 0.2F);
        var buf = java.nio.ByteBuffer.allocateDirect(16 * FireCubes.STRIDE).order(java.nio.ByteOrder.nativeOrder());
        var dark = java.nio.ByteBuffer.allocateDirect(16 * FireCubes.STRIDE).order(java.nio.ByteOrder.nativeOrder());
        assertEquals(1L, CpuCubes.write(c, buf, dark, 0, 0, 0, 0F, 0F, 1F, 0F), "drawn");
        c.step(1 / 60F, 0F);
        assertEquals(0, c.snaps, "gone after it was drawn");
    }

    @Test
    void streamCubeInAnAirBlockIsNotClipped() {
        var sim = new CpuCubes(4, 0);
        sim.spawnTongue(0.5, 0.5, 0.5, 0.2F, 0F, 0F, 5F, -10, FireCubes.FIRE, 1F, 0F);
        FireCubes c = sim.cubes();
        int[] clips = {0};
        c.obstacles = FireWalls.walls((a, b) -> {
            clips[0]++;
            return net.minecraft.world.phys.BlockHitResult.miss(b, net.minecraft.core.Direction.UP, net.minecraft.core.BlockPos.ZERO);
        });
        boolean[] air = {true};
        c.open = (x, y, z) -> air[0];
        c.step(1 / 60F, 0F);
        assertEquals(0, clips[0], "within one block of air: no clip");
        air[0] = false;
        c.step(1 / 60F, 0F);
        assertEquals(1, clips[0], "not air: clipped");
        c.open = null;
        c.step(1 / 60F, 0F);
        assertEquals(2, clips[0], "not asked: clipped");
    }

    @Test
    void dropFallsAndLiesAsALump() {
        FireCubes c = new FireCubes(16);
        c.spawn(0, 3, 0, 1F, 0, 0, 3F, 0, FireCubes.FIRE, 0F, FireStream.FALL, 0F, -0.2F);
        float y0 = c.y[0];
        c.step(0.05F, 0F);
        assertTrue(c.y[0] < y0, "falls");
        assertTrue(c.x[0] > 0F, "goes on the way it was thrown");
        for (int i = 0; i < 40 && c.rise[0] != 0F; i++) c.step(0.05F, 0F);
        // on the ground a lump of burning fuel lies there smouldering (the owner 11-19: its hot bits stay seen)
        assertTrue(c.held[0] < 0F && c.rise[0] == 0F, "a lump of fuel on the ground");
        assertTrue(c.y[0] >= FireCubes.LIFT - 1e-4F, "over the ground");
        float x = c.x[0], y = c.y[0];
        for (int i = 0; i < 20; i++) c.step(0.05F, 0F);
        assertEquals(1, c.count, "still there a second on");
        assertEquals(x, c.x[0], 0F, "where it fell");
        assertEquals(y, c.y[0], 0F, "where it fell");
        for (int i = 0; i < 60; i++) c.step(0.05F, 0F);
        assertEquals(0, c.count, "burnt out within twice its least");
    }

    @Test
    void lingeringFireIsABlotNotASquare() {
        double half = 1.25;
        int inSquare = 0, burning = 0, corners = 0;
        float centre = FireFuel.blot(0.01, 0.01, half, 0, 0, 42), rim = 0F;
        for (int i = -10; i < 10; i++) for (int j = -10; j < 10; j++) {
            double dx = (i + 0.5) / 8, dz = (j + 0.5) / 8;
            inSquare++;
            float w = FireFuel.blot(dx, dz, half, i, j, 42);
            if (w >= 0) burning++;
            if (Math.abs(dx) > 0.9 * half && Math.abs(dz) > 0.9 * half && w >= 0) corners++;
            if (Math.abs(Math.hypot(dx, dz) / half - 0.6) < 0.05 && w > rim) rim = w;
        }
        assertTrue(burning < inSquare * 0.8, "not the whole square: " + burning + " of " + inSquare);
        assertTrue(corners <= 2, "the corners mostly empty: " + corners);
        assertTrue(centre > rim, "thickest in the middle: " + centre + " vs " + rim);
    }
}
