package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Random;

import org.junit.jupiter.api.Test;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;

/**
 * CpuCubes on core's CpuCubesSim moves the cubes as OldCpuCubes (26.2's as it was) did, frame by frame: every field of
 * their FireCubes alike (bit for bit), the same answers (spawned or not, fuel, killed, count) and the same cubes born
 * by ramp with the stand on (core's sim, the stand's flag given) — through spawns of every kind, sizes, kills, motion
 * begun on the cubes' thread with spawns before and after it, frames with none begun, the camera jumping (the anchor
 * moved, with or without a motion running) and clears. The old code moved the anchor before it waited for the motion
 * (a race: a cube's shift could be lost, bugs.md); the new waits first, so in a jump's frame with a motion running the
 * old is compared as waited for first (its sync, then its frame) — every other frame the old as it was. No level (no walls): the game's blocks are the version's, set by the same lines.
 */
class CpuCubesSimSameTest {
    private static final int CAP = 600;

    @Test
    void theSameCubesFrameByFrame() throws Exception {
        long spawned = 0, moved = 0, raced = 0;
        boolean wasStand = OldCpuCubes.stand;
        OldCpuCubes.stand = true;
        try {
            for (long seed = 1; seed <= 5; seed++) {
                OldCpuCubes old = new OldCpuCubes(CAP, 0);
                CpuCubes neu = new CpuCubes(CAP, 0);
                CpuCubesSim stand = new CpuCubesSim(CAP, true);
                long[] oldBorn = OldCpuCubes.BORN.clone(), newBorn = CpuCubes.BORN.clone();
                Random r = new Random(seed);
                double cx = 0, cy = 70, cz = 0;
                float clock = 0;
                for (int f = 0; f < 400; f++) {
                    String at = "seed " + seed + " frame " + f;
                    long s = r.nextLong();
                    int n = r.nextInt(f % 100 < 60 ? 12 : 2);
                    for (int k = 0; k < n; k++) {
                        Random a = new Random(s + k), b = new Random(s + k), c = new Random(s + k);
                        boolean x = spawnSome(old, a), y = spawnSome(neu, b), z = spawnSome(stand, c);
                        assertEquals(x, y, at + ": spawned");
                        assertEquals(x, z, at + ": spawned (stand)");
                        if (x) spawned++;
                    }
                    if (r.nextInt(15) == 0) {
                        double x0 = cx - 5 + r.nextDouble() * 4, y0 = 60 + r.nextDouble() * 4, z0 = cz - 5 + r.nextDouble() * 4;
                        int ramp = r.nextInt(6);
                        int a = old.killIn(x0, y0, z0, x0 + 6, y0 + 8, z0 + 6, ramp);
                        assertEquals(a, neu.killIn(x0, y0, z0, x0 + 6, y0 + 8, z0 + 6, ramp), at + ": killIn");
                        assertEquals(a, stand.killIn(x0, y0, z0, x0 + 6, y0 + 8, z0 + 6, ramp), at + ": killIn (stand)");
                    }
                    if (r.nextInt(20) == 0) {
                        LongOpenHashSet blocks = new LongOpenHashSet();
                        for (int k = 0; k < 30; k++) blocks.add(BlockPos.asLong((int) cx - 4 + r.nextInt(8), 58 + r.nextInt(8), (int) cz - 4 + r.nextInt(8)));
                        int a = old.killOver(blocks);
                        assertEquals(a, neu.killOver(blocks), at + ": killOver");
                        assertEquals(a, stand.killOver(blocks), at + ": killOver (stand)");
                    }
                    // the camera wanders, now and then jumps past the anchor's 512 blocks
                    boolean jump = r.nextInt(60) == 0;
                    if (jump) cx += 700 * (r.nextBoolean() ? 1 : -1);
                    cx += r.nextGaussian();
                    cz += r.nextGaussian();
                    float dt = 0.01F + r.nextFloat() * 0.04F;
                    clock += dt;
                    int how = r.nextInt(4);
                    if (how > 0) {
                        // motion begun on the cubes' thread, spawns there before it and after (the stream's)
                        long bs = r.nextLong();
                        boolean before = how >= 2, after = how == 3;
                        old.begin(dt, clock, null, before ? () -> spawnSome(old, new Random(bs)) : null, after ? () -> spawnSome(old, new Random(bs + 1)) : null);
                        neu.begin(dt, clock, null, before ? () -> spawnSome(neu, new Random(bs)) : null, after ? () -> spawnSome(neu, new Random(bs + 1)) : null);
                        stand.begin(dt, clock, null, before ? () -> spawnSome(stand, new Random(bs)) : null, after ? () -> spawnSome(stand, new Random(bs + 1)) : null,
                                CpuCubes.GROUND);
                        // a jump with a motion running: the old moved the anchor racing the cubes' thread; waited for first
                        if (jump) {
                            old.sync();
                            if (old.count() > 0) raced++;
                        }
                        assertEquals(FireCubeSim.Batch.NONE, old.frame(dt, clock, cx, cy, cz, 0, 0, 1, false));
                        assertEquals(FireCubeSim.Batch.NONE, neu.frame(dt, clock, cx, cy, cz, 0, 0, 1, false));
                    } else {
                        // none begun: the frame moves them itself, in the client's level (none here)
                        assertEquals(FireCubeSim.Batch.NONE, old.frame(dt, clock, cx, cy, cz, 0, 0, 1, false));
                        assertTrue(!neu.sim().frame(dt, clock, cx, cy, cz, false, CpuCubes.GROUND, () -> null));
                    }
                    assertTrue(!stand.frame(dt, clock, cx, cy, cz, false, CpuCubes.GROUND, () -> null));
                    assertEquals(old.count(), neu.count(), at + ": count");
                    assertArrayEquals(old.fuel(), neu.fuel(), at + ": fuel");
                    assertArrayEquals(old.fuel(), stand.fuel(), at + ": fuel (stand)");
                    same(old.cubes(), neu.cubes(), at);
                    same(old.cubes(), stand.cubes(), at + " (stand)");
                    moved += old.count();
                    if (f % 170 == 169) {
                        old.clear();
                        neu.clear();
                        stand.clear();
                    }
                }
                long[] bornOld = minus(OldCpuCubes.BORN, oldBorn), bornStand = minus(CpuCubes.BORN, newBorn);
                assertArrayEquals(bornOld, bornStand, "seed " + seed + ": born by ramp");
                assertTrue(Arrays.stream(bornOld).sum() > 0);
                old.clear();
                neu.clear();
                stand.clear();
            }
        } finally {
            OldCpuCubes.stand = wasStand;
        }
        assertTrue(spawned > 2000 && moved > 50_000, "spawned " + spawned + ", cube-frames " + moved);
        assertTrue(raced >= 3, "jumps with a motion running over cubes: " + raced);
    }

    private static long[] minus(long[] a, long[] b) {
        long[] d = new long[a.length];
        for (int i = 0; i < a.length; i++) d[i] = a[i] - b[i];
        return d;
    }

    /** One spawn of a kind r picks. */
    private static boolean spawnSome(Object to, Random r) {
        double x = r.nextGaussian() * 6, y = 62 + r.nextDouble() * 4, z = r.nextGaussian() * 6, floor = 60 + r.nextInt(3);
        float vx = (float) r.nextGaussian(), vy = r.nextFloat() * 3, vz = (float) r.nextGaussian(), life = 0.3F + r.nextFloat() * 2;
        int ramp = r.nextInt(6), kind = r.nextInt(7);
        float seed = r.nextFloat(), day = r.nextFloat(), rise = r.nextInt(4) == 0 ? 0F : r.nextFloat() * 2;
        float held = kind == 0 ? 0.2F + r.nextFloat() : kind == 1 ? -0.3F - r.nextFloat() : 0F, from = r.nextFloat() * 1.2F - 0.2F, size = 0.0625F + r.nextFloat() * 3;
        float age = r.nextFloat() * life, t = r.nextFloat() * 10, scale = 0.5F + r.nextFloat() * 2;
        boolean sized = r.nextInt(5) == 0;
        boolean done;
        if (to instanceof FireCubeSim s) {
            done = switch (kind) {
                case 0, 1, 2 -> s.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, held);
                case 3 -> s.spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day);
                case 4 -> s.spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, scale);
                case 5 -> s.spawnTongueFrom(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, from);
                default -> to instanceof OldCpuCubes o ? o.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, age, t)
                        : ((CpuCubes) to).spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, age, t);
            };
            if (done && sized) s.sized(size);
        } else {
            CpuCubesSim s = (CpuCubesSim) to;
            done = switch (kind) {
                case 0, 1, 2 -> s.spawn(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, held);
                case 3 -> s.spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day);
                case 4 -> s.spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, scale);
                case 5 -> s.spawnTongueFrom(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, from);
                default -> s.spawnAged(x, y, z, vx, vy, vz, life, floor, ramp, seed, rise, day, age, t);
            };
            if (done && sized) s.sized(size);
        }
        return done;
    }

    /** Every field of the two FireCubes alike, their arrays element by element (floats and doubles by their bits). */
    private static void same(FireCubes a, FireCubes b, String at) throws IllegalAccessException {
        for (Field f : FireCubes.class.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            // the game's blocks (no level: none) and its own scratch objects are not the cubes' state
            if (f.getName().equals("obstacles") || f.getName().equals("open")) continue;
            f.setAccessible(true);
            Object x = f.get(a), y = f.get(b);
            String w = at + ": " + f.getName();
            if (x == null || y == null) assertEquals(x == null, y == null, w);
            else if (x instanceof float[] p) assertArrayEquals(p, (float[]) y, w);
            else if (x instanceof double[] p) assertArrayEquals(p, (double[]) y, w);
            else if (x instanceof int[] p) assertArrayEquals(p, (int[]) y, w);
            else if (x instanceof long[] p) assertArrayEquals(p, (long[]) y, w);
            else if (x instanceof boolean[] p) assertArrayEquals(p, (boolean[]) y, w);
            else if (x instanceof byte[] p) assertArrayEquals(p, (byte[]) y, w);
            else if (x instanceof short[] p) assertArrayEquals(p, (short[]) y, w);
            else if (f.getType().isPrimitive()) assertEquals(x, y, w);
            else if (x.getClass().isArray()) fail(w + ": an array of " + x.getClass().getComponentType() + " not compared");
            else if (!(x instanceof FireCubes.Hit)) fail(w + ": a field of " + f.getType() + " not compared");
        }
    }
}
