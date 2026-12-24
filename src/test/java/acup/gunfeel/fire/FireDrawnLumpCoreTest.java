package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * FireDrawnLump in core draws a lump of thick fuel as VoxelFire did on 26.2 (FireDrawnLumpOld): lumps told of falling,
 * sliding down a wall, lying on the ground, a wall, a ceiling; words from the server now on the path, now off it, at
 * any frame rate; their own small fires near and far, the pool full now and then; every number the same, every cube
 * born the same.
 */
class FireDrawnLumpCoreTest {
    // the cubes' pool: what is put in (a line each), some refused
    private static final class Pool implements FireSpawn {
        final List<String> got = new ArrayList<>();
        int calls;

        @Override
        public boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
            got.add(x + " " + y + " " + z + " " + vx + " " + vy + " " + vz + " " + life + " " + floor + " " + ramp + " " + seed + " " + rise + " " + day + " " + held);
            return ++calls % 7 != 3;
        }

        @Override
        public boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age, float clock) {
            throw new AssertionError("a lump's fire is born new");
        }

        @Override
        public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale) {
            throw new AssertionError("a lump's fire is no tongue");
        }

        @Override
        public void sized(boolean born, float s) {
            got.add("sized " + born + " " + s);
        }
    }

    // a floor at y 64, a wall (its north face at z 3) from x 0 to 4 up to y 67, a ceiling over it at 69
    private static BlockHitResult clip(Vec3 a, Vec3 b) {
        if (b.y <= 64 && a.y > 64) {
            Vec3 at = a.lerp(b, (a.y - 64) / (a.y - b.y));
            return new BlockHitResult(at, Direction.UP, BlockPos.containing(at.x, 63, at.z), false);
        }
        var wall = new AABB(0, 64, 3, 4, 67, 5).clip(a, b);
        if (wall.isPresent()) return new BlockHitResult(wall.get(), Direction.NORTH, BlockPos.containing(wall.get()), false);
        var top = new AABB(-4, 69, -4, 8, 70, 8).clip(a, b);
        if (top.isPresent()) return new BlockHitResult(top.get(), Direction.DOWN, BlockPos.containing(top.get()), false);
        return BlockHitResult.miss(b, Direction.DOWN, BlockPos.containing(b));
    }

    private static void same(FireDrawnLumpOld.Lump a, FireDrawnLump b, String at) {
        double[][] d = {{a.x, b.x}, {a.y, b.y}, {a.z, b.z}, {a.phase, b.phase}, {a.errorX, b.errorX}, {a.errorY, b.errorY}, {a.errorZ, b.errorZ},
                {a.motion.x, b.motion.x}, {a.motion.y, b.motion.y}, {a.motion.z, b.motion.z}, {a.motion.vx, b.motion.vx}, {a.motion.vy, b.motion.vy},
                {a.motion.vz, b.motion.vz}, {a.next.x, b.next.x}, {a.next.y, b.next.y}, {a.next.z, b.next.z}, {a.next.vx, b.next.vx},
                {a.next.vy, b.next.vy}, {a.next.vz, b.next.vz}};
        for (int i = 0; i < d.length; i++) assertEquals(d[i][0], d[i][1], 0, at + " number " + i);
        float[][] f = {{a.vx, b.vx}, {a.vy, b.vy}, {a.vz, b.vz}, {a.carry, b.carry}, {a.correcting, b.correcting}};
        for (int i = 0; i < f.length; i++) assertEquals(Float.floatToRawIntBits(f[i][0]), Float.floatToRawIntBits(f[i][1]), at + " float " + i);
        assertEquals(a.face, b.face, at + " face");
        assertEquals(a.sliding, b.sliding, at + " sliding");
        assertEquals(a.nextReady, b.nextReady, at + " nextReady");
        assertEquals(a.motion.face, b.motion.face, at + " motion face");
        assertEquals(a.motion.sliding, b.motion.sliding, at + " motion sliding");
        assertEquals(a.next.face, b.next.face, at + " next face");
        assertEquals(a.next.sliding, b.next.sliding, at + " next sliding");
    }

    @Test
    void drawnAsOn262() {
        Random r = new Random(53);
        var pa = new Pool();
        var pb = new Pool();
        FireDrawnLumpOld.SIM = pa;
        long seed = r.nextLong();
        FireDrawnLumpOld.RNG = new FireRng(seed);
        var rb = new FireRng(seed);
        int landed = 0, flames = 0, words = 0;
        for (int n = 0; n < 300; n++) {
            var a = new FireDrawnLumpOld.Lump();
            var b = new FireDrawnLump();
            float lumpSeed = r.nextFloat();
            a.seed = b.seed = lumpSeed;
            a.ramp = b.ramp = r.nextInt(5);
            a.day = b.day = r.nextFloat();
            boolean fresh = true;
            for (int k = 0; k < 120; k++) {
                String at = "lump " + n + " step " + k;
                if (fresh || r.nextInt(15) == 0) {
                    // the server's word: falling from above, sliding down the wall's face, lying on the floor, the wall, the ceiling
                    int how = r.nextInt(5);
                    double x = r.nextDouble() * 4, y = 64 + r.nextDouble() * 4, z = r.nextDouble() * 2.9;
                    float vx = (float) r.nextGaussian() * 0.1F, vy = (float) r.nextGaussian() * 0.2F, vz = (float) r.nextGaussian() * 0.1F;
                    byte type = FireLumpsPayload.FALLING, face = -1;
                    if (how == 1) {
                        type = FireLumpsPayload.SLIDING;
                        face = 2;
                        z = 2.98;
                        vy = -0.01F;
                    } else if (how == 2) {
                        type = FireLumpsPayload.LANDED;
                        face = 1;
                        y = 64;
                    } else if (how == 3) {
                        type = FireLumpsPayload.LANDED;
                        face = (byte) (2 + r.nextInt(4));
                    } else if (how == 4) {
                        type = FireLumpsPayload.LANDED;
                        face = 0;
                        y = 69;
                    }
                    if (!fresh && r.nextBoolean()) {
                        // on the path drawn, a little off
                        x = a.x + r.nextGaussian() * 0.05;
                        y = a.y + r.nextGaussian() * 0.05;
                        z = a.z + r.nextGaussian() * 0.05;
                    }
                    var e = new FireLumpsPayload.Event(type, n, (byte) 0, x, y, z, vx, vy, vz, face);
                    FireDrawnLumpOld.lumpEvent(a, e, fresh);
                    b.event(e.x(), e.y(), e.z(), e.vx(), e.vy(), e.vz(), e.face(), e.type() == FireLumpsPayload.SLIDING, fresh);
                    same(a, b, at + " told");
                    fresh = false;
                    words++;
                }
                float dt = r.nextInt(10) == 0 ? 0.25F : 1F / (20 + r.nextInt(220));
                FireDrawnLumpOld.lumpAdvance(a, dt, FireDrawnLumpCoreTest::clip);
                b.advance(dt, FireWalls.walls(FireDrawnLumpCoreTest::clip));
                same(a, b, at + " advance");
                if (a.face >= 0 && !a.sliding) landed++;
                float density = r.nextInt(8) == 0 ? r.nextFloat() : 1F;
                boolean lod = r.nextBoolean();
                int ea = FireDrawnLumpOld.lumpFlames(a, dt, density, lod), eb = b.flames(pb, rb, dt, density, lod);
                assertEquals(ea, eb, at + " flames");
                flames += ea;
                same(a, b, at + " flames");
                assertEquals(pa.got, pb.got, at + " cubes");
                FireDrawnLumpOld.clock = (float) (r.nextDouble() * 1000);
                float held = FireDrawnLumpOld.LUMP_HELD + 0.12F * r.nextFloat();
                assertEquals(Float.floatToRawIntBits(FireDrawnLumpOld.lumpGlow(lumpSeed, held)),
                        Float.floatToRawIntBits(FireDrawnLump.glow(lumpSeed, held, FireDrawnLumpOld.clock)), at + " glow");
            }
            pa.got.clear();
            pb.got.clear();
        }
        assertTrue(landed > 5000 && flames > 5000 && words > 2000, landed + " " + flames + " " + words);
    }
}
