package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

/**
 * CpuCubes.split (the frame's cubes written in two at once, the second half on the cubes' thread) writes what
 * CpuCubes.write writes in one, byte for byte, and leaves the cubes as it does (the frame's snapshots seen, the held
 * cubes' first frame marked): over frames of thousands of cubes and snapshots, near the eye and behind it, with the room
 * for the glowing or the black ones too small now and then (each cut where the one write cut it).
 */
class FireCubesSplitWriteTest {
    private static final int CAP = 12000, DARK = 3000;

    // the same new cubes into both: all ramps, burning, held (the stream's core), falling and lying; snapshots
    private static void spawn(Random r, int n, FireCubes... into) {
        for (int k = 0; k < n; k++) {
            double wx = 100 + r.nextGaussian() * 4, wy = 64 + r.nextDouble() * 3, wz = -50 + r.nextGaussian() * 4;
            if (r.nextInt(20) == 0) {
                wx = 100 + r.nextGaussian() * 0.2;
                wy = 65.6 + r.nextGaussian() * 0.2;
                wz = -50 + r.nextGaussian() * 0.2;
            }
            boolean snap = r.nextInt(8) == 0;
            float sx = snap ? 0F : (float) r.nextGaussian(), sy = snap ? 0F : r.nextFloat() * 2, sz = snap ? 0F : (float) r.nextGaussian();
            float life = r.nextInt(4) == 0 ? 0.02F + r.nextFloat() * 0.05F : 0.3F + r.nextFloat() * 1.5F;
            int ramp = r.nextInt(FireCubes.LUT.length), kind = snap ? 0 : r.nextInt(6);
            float hold = kind == 0 ? 0.1F + r.nextFloat() * 0.8F : kind == 1 ? -(0.1F + r.nextFloat() * 0.5F) : 0F;
            float up = kind == 1 && r.nextBoolean() ? 0F : r.nextFloat() * 9.8F;
            float day = r.nextInt(3) == 0 ? 0F : r.nextInt(2) == 0 ? 1F : r.nextFloat(), seed = r.nextFloat() * 10;
            for (FireCubes c : into) c.spawn(wx, wy, wz, sx, sy, sz, life, 64.0, ramp, seed, up, day, hold);
        }
    }

    private static ByteBuffer direct(int cubes) {
        return ByteBuffer.allocateDirect(cubes * FireCubes.STRIDE).order(ByteOrder.nativeOrder());
    }

    @Test
    void splitWritesWhatOneWrites() {
        CpuCubes split = new CpuCubes(CAP, DARK);
        Random r = new Random(7);
        FireCubes a = new FireCubes(CAP), b = new FireCubes(CAP);
        ByteBuffer ga = direct(CAP), da = direct(DARK), gb = direct(CAP), db = direct(DARK);
        int halves = 0, cut = 0;
        for (int f = 0; f < 120; f++) {
            spawn(r, f < 20 ? 900 : 250, a, b);
            a.step(0.02F, 1F + f * 0.02F);
            b.step(0.02F, 1F + f * 0.02F);
            double cx = 100.2 + Math.sin(f * 0.1) * 2, cz = -50.3 + Math.cos(f * 0.1) * 2;
            float fx = (float) Math.sin(f * 0.21), fz = (float) Math.cos(f * 0.21);
            for (ByteBuffer z : new ByteBuffer[] {ga, da, gb, db}) MemoryUtil.memSet(MemoryUtil.memAddress(z, 0), 0x5A, z.capacity());
            // the room now and then too small for the glowing ones or the black ones
            int glowRoom = f % 5 == 1 ? 1500 + f * 7 : CAP, darkRoom = f % 3 == 0 ? 40 + f : DARK;
            for (ByteBuffer z : new ByteBuffer[] {ga, gb}) z.limit(glowRoom * FireCubes.STRIDE);
            for (ByteBuffer z : new ByteBuffer[] {da, db}) z.limit(darkRoom * FireCubes.STRIDE);
            String at = "frame " + f + " (" + a.count + " cubes, " + a.snaps + " snapshots)";
            if (a.count >= CpuCubes.SPLIT_FROM) halves++;
            long one = CpuCubes.write(a, ga, da, cx, 65.62, cz, fx, 0F, fz, CpuCubes.NEAR);
            if ((int) one == glowRoom || (int) (one >>> 32) == darkRoom) cut++;
            assertEquals(one, split.split(b, gb, db, cx, 65.62, cz, fx, 0F, fz, CpuCubes.NEAR), at + ": counts");
            for (ByteBuffer z : new ByteBuffer[] {ga, da, gb, db}) z.limit(z.capacity());
            assertEquals(ga, gb, at + ": glow's bytes");
            assertEquals(da, db, at + ": dark's bytes");
            assertArrayEquals(a.age, b.age, at + ": ages");
            assertArrayEquals(a.sseen, b.sseen, at + ": snapshots seen");
        }
        assertTrue(halves > 80, "frames written in two: " + halves);
        assertTrue(cut > 10, "frames cut by their room: " + cut);
    }
}
