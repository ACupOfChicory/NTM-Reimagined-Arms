package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * FireCubes in core (its blocks through Walls, its frame into ints) moves and draws as it did on 26.2 (FireCubesOld):
 * the same cubes spawned into both, among a floor, a ceiling and a wall, stepped, sized, aged, killed and moved to a new
 * anchor; every array equal after each step, every frame's bytes equal.
 */
class FireCubesCoreTest {
    private static final int CAP = 3000;
    // the faces met, by Direction (both sims together)
    private static final int[] hits = new int[6];

    // a floor at y 64 (and under it inside), a ceiling at 68 and a wall at x 103 (from x 103 to 104): the first met
    private static BlockHitResult clip(Vec3 a, Vec3 b) {
        if (a.y < 64) return new BlockHitResult(a, Direction.UP, BlockPos.ZERO, true);
        double best = 2;
        Direction d = null;
        if (b.y < 64 && a.y >= 64) {
            best = (a.y - 64) / (a.y - b.y);
            d = Direction.UP;
        }
        if (b.y > 68 && a.y <= 68) {
            double t = (68 - a.y) / (b.y - a.y);
            if (t < best) {
                best = t;
                d = Direction.DOWN;
            }
        }
        if (b.x > 103 && a.x <= 103 && a.y < 66.5) {
            double t = (103 - a.x) / (b.x - a.x);
            if (t < best) {
                best = t;
                d = Direction.WEST;
            }
        }
        if (d == null) return BlockHitResult.miss(b, Direction.UP, BlockPos.ZERO);
        hits[d.ordinal()]++;
        return new BlockHitResult(a.lerp(b, best), d, BlockPos.ZERO, false);
    }

    // the same new cubes into both: all ramps; burning, the stream's own (on its clock), the stream's core (held above 0),
    // falling drops and lying lumps (held below 0), aged ones, sized ones; short lives
    private static void spawn(Random r, int n, FireCubesOld a, FireCubes b) {
        for (int k = 0; k < n; k++) {
            double wx = 100 + r.nextGaussian() * 3, wy = 64.2 + r.nextDouble() * 3.5, wz = -50 + r.nextGaussian() * 3;
            float sx = (float) r.nextGaussian() * 3, sy = (float) r.nextGaussian() * 2, sz = (float) r.nextGaussian();
            float life = r.nextInt(4) == 0 ? 0.02F + r.nextFloat() * 0.05F : 0.3F + r.nextFloat() * 1.5F;
            int ramp = r.nextInt(5), kind = r.nextInt(7);
            float hold = kind == 0 ? 0.1F + r.nextFloat() * 0.8F : kind == 1 ? -(0.1F + r.nextFloat() * 0.5F) : 0F;
            if (kind == 0 && r.nextBoolean()) sx = sy = sz = 0F;
            float up = kind == 1 && r.nextBoolean() ? 0F : r.nextFloat() * 9.8F;
            float day = r.nextInt(3) == 0 ? 0F : r.nextInt(2) == 0 ? 1F : r.nextFloat(), seed = r.nextFloat() * 10;
            boolean ba, bb;
            if (kind == 6) {
                float age = r.nextFloat() * 2, t = r.nextFloat() * 5;
                ba = a.spawnAged(wx, wy, wz, sx, sy, sz, life, 64.0, ramp, seed, up, day, age, t);
                bb = b.spawnAged(wx, wy, wz, sx, sy, sz, life, 64.0, ramp, seed, up, day, age, t);
            } else {
                ba = a.spawn(wx, wy, wz, sx, sy, sz, life, 64.0, ramp, seed, up, day, hold);
                bb = b.spawn(wx, wy, wz, sx, sy, sz, life, 64.0, ramp, seed, up, day, hold);
            }
            assertEquals(ba, bb, "spawned");
            if (ba && hold == 0F && kind != 6 && r.nextInt(3) == 0) {
                float ts = r.nextBoolean() ? 1F : 2.5F;
                a.stream[a.count - 1] = b.stream[b.count - 1] = true;
                a.timeScale[a.count - 1] = b.timeScale[b.count - 1] = ts;
            }
            if (r.nextInt(4) == 0) {
                float s = 1F + r.nextFloat() * 2;
                a.sized(s);
                b.sized(s);
            }
        }
    }

    private static void same(FireCubesOld a, FireCubes b, String at) {
        assertEquals(a.count, b.count, at + ": count");
        assertEquals(a.snaps, b.snaps, at + ": snaps");
        int n = a.count;
        for (float[][] p : new float[][][] {{a.x, b.x}, {a.y, b.y}, {a.z, b.z}, {a.vx, b.vx}, {a.vy, b.vy}, {a.vz, b.vz}, {a.age, b.age}, {a.life, b.life},
                {a.seed, b.seed}, {a.floor, b.floor}, {a.rise, b.rise}, {a.day, b.day}, {a.timeScale, b.timeScale}, {a.held, b.held}})
            assertArrayEquals(java.util.Arrays.copyOf(p[0], n), java.util.Arrays.copyOf(p[1], n), at);
        assertArrayEquals(java.util.Arrays.copyOf(a.type, n), java.util.Arrays.copyOf(b.type, n), at + ": type");
        assertArrayEquals(java.util.Arrays.copyOf(a.size, n), java.util.Arrays.copyOf(b.size, n), at + ": size");
        assertArrayEquals(java.util.Arrays.copyOf(a.stream, n), java.util.Arrays.copyOf(b.stream, n), at + ": stream");
        int m = a.snaps;
        for (float[][] p : new float[][][] {{a.sx, b.sx}, {a.sy, b.sy}, {a.sz, b.sz}, {a.sheld, b.sheld}, {a.sday, b.sday}})
            assertArrayEquals(java.util.Arrays.copyOf(p[0], m), java.util.Arrays.copyOf(p[1], m), at + ": snapshots");
        assertArrayEquals(java.util.Arrays.copyOf(a.ssize, m), java.util.Arrays.copyOf(b.ssize, m), at + ": snapshots' size");
        assertEquals(a.ax, b.ax, at);
        assertEquals(a.ay, b.ay, at);
        assertEquals(a.az, b.az, at);
    }

    @Test
    void movesAndDrawsAsOn262() {
        Random r = new Random(11);
        FireCubesOld a = new FireCubesOld(CAP);
        FireCubes b = new FireCubes(CAP);
        a.obstacles = FireCubesCoreTest::clip;
        b.obstacles = FireWalls.walls(FireCubesCoreTest::clip);
        a.cone2 = b.cone2 = 0.3F;
        ByteBuffer ga = ByteBuffer.allocateDirect(CAP * 16).order(ByteOrder.nativeOrder()), da = ByteBuffer.allocateDirect(CAP * 16).order(ByteOrder.nativeOrder());
        ByteBuffer gb = ByteBuffer.allocateDirect(CAP * 16).order(ByteOrder.nativeOrder()), db = ByteBuffer.allocateDirect(CAP * 16).order(ByteOrder.nativeOrder());
        for (int f = 0; f < 240; f++) {
            String at = "frame " + f;
            if (f % 8 == 0) spawn(r, 250, a, b);
            // the blocks known as air or not (the step's shortcut), then none asked
            if (f == 60) {
                a.open = (x, y, z) -> y >= 64 && y < 68 && x != 103;
                b.open = (x, y, z) -> y >= 64 && y < 68 && x != 103;
            } else if (f == 160) {
                a.open = null;
                b.open = null;
            }
            if (f == 100) {
                a.anchor(96, 60, -60);
                b.anchor(96, 60, -60);
            }
            if (f % 37 == 20) {
                var blocks = new LongOpenHashSet(new long[] {BlockPos.asLong(100, 63, -50), BlockPos.asLong(101, 64, -49), BlockPos.asLong(99, 63, -51)});
                assertEquals(a.killOver(blocks), b.killOver(blocks), at + ": killOver");
                assertEquals(a.killIn(98, 64, -52, 101, 66, -48, f % 5), b.killIn(98, 64, -52, 101, 66, -48, f % 5), at + ": killIn");
            }
            float dt = f % 50 == 49 ? 0F : 0.01F + (f % 7) * 0.004F;
            a.step(dt, 1F + f * 0.02F);
            b.step(dt, 1F + f * 0.02F);
            same(a, b, at);
            double cx = 100.2 + Math.sin(f * 0.1) * 2, cz = -50.3 + Math.cos(f * 0.1) * 2;
            float fx = (float) Math.sin(f * 0.21), fz = (float) Math.cos(f * 0.21);
            for (ByteBuffer z : new ByteBuffer[] {ga, da, gb, db}) MemoryUtil.memSet(MemoryUtil.memAddress(z), 0x5A, z.capacity());
            int darkRoom = f % 3 == 0 ? 40 : CAP, glowRoom = f % 11 == 0 ? 100 : CAP;
            ga.limit(glowRoom * 16);
            gb.limit(glowRoom * 16);
            da.limit(darkRoom * 16);
            db.limit(darkRoom * 16);
            assertEquals(a.write(ga, da, cx, 65.62, cz, fx, 0F, fz, CpuCubes.NEAR), CpuCubes.write(b, gb, db, cx, 65.62, cz, fx, 0F, fz, CpuCubes.NEAR), at);
            for (ByteBuffer z : new ByteBuffer[] {ga, da, gb, db}) z.limit(z.capacity());
            assertEquals(ga, gb, at + ": glow's bytes");
            assertEquals(da, db, at + ": dark's bytes");
            same(a, b, at + " drawn");
        }
        // (the walls were met: the floor's top, the ceiling, the wall's side)
        for (Direction d : new Direction[] {Direction.UP, Direction.DOWN, Direction.WEST}) org.junit.jupiter.api.Assertions.assertTrue(hits[d.ordinal()] > 20, d + " " + hits[d.ordinal()]);
    }
}
