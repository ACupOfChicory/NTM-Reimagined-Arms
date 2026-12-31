package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * FireLumpsMotion in core (its blocks through FireCubes.Walls, a face as a number) moves a drop as it did on 26.2
 * (FireLumpsMotionOld): drops falling, landing on a floor, against walls and a ceiling, sliding down walls and breaking
 * off them, some started inside a block; every field the same after every tick, and the same block met.
 */
class FireLumpsMotionCoreTest {
    private static final int[] faces = new int[7];

    // a floor at y 64 (solid under it), a ceiling at 70, a wall from x 103 (below y 67), a wall to z -55: the first met
    private static BlockHitResult clip(Vec3 a, Vec3 b) {
        if (a.y < 64) return new BlockHitResult(a, Direction.UP, BlockPos.containing(a), true);
        double best = 2;
        Direction d = null;
        if (b.y < 64 && a.y >= 64) { best = (a.y - 64) / (a.y - b.y); d = Direction.UP; }
        if (b.y > 70 && a.y <= 70 && (70 - a.y) / (b.y - a.y) < best) { best = (70 - a.y) / (b.y - a.y); d = Direction.DOWN; }
        if (b.x >= 103 && a.x < 103 && a.y < 67 && (103 - a.x) / (b.x - a.x) < best) { best = (103 - a.x) / (b.x - a.x); d = Direction.WEST; }
        if (b.z <= -55 && a.z > -55 && (a.z + 55) / (a.z - b.z) < best) { best = (a.z + 55) / (a.z - b.z); d = Direction.SOUTH; }
        if (d == null) return BlockHitResult.miss(b, Direction.UP, BlockPos.containing(b));
        faces[d.get3DDataValue()]++;
        Vec3 at = a.lerp(b, best);
        return new BlockHitResult(at, d, BlockPos.containing(at), false);
    }

    private static void same(FireLumpsMotionOld.Body a, FireLumpsMotion.Body b, String at) {
        assertEquals(a.x, b.x, 0, at + " x");
        assertEquals(a.y, b.y, 0, at + " y");
        assertEquals(a.z, b.z, 0, at + " z");
        assertEquals(a.vx, b.vx, 0, at + " vx");
        assertEquals(a.vy, b.vy, 0, at + " vy");
        assertEquals(a.vz, b.vz, 0, at + " vz");
        assertEquals(a.face, b.face, at + " face");
        assertEquals(a.sliding, b.sliding, at + " sliding");
    }

    @Test
    void stepsAsOn262() {
        Random r = new Random(17);
        int slid = 0, broke = 0;
        for (int n = 0; n < 400; n++) {
            var a = new FireLumpsMotionOld.Body();
            var b = new FireLumpsMotion.Body();
            int kind = r.nextInt(5);
            a.x = 100 + r.nextDouble() * 2.9;
            a.y = kind == 4 ? 63.5 : 64.2 + r.nextDouble() * 5.5;
            a.z = -54 + r.nextDouble() * 4;
            a.vx = r.nextGaussian() * 0.3;
            a.vy = r.nextGaussian() * 0.2 + (kind == 3 ? 0.4 : 0);
            a.vz = r.nextGaussian() * 0.3;
            if (kind == 1) {
                // sliding down the wall at x 103 (its west face) or off its top
                a.x = 103 - FireLumpsMotion.FACE_GAP;
                a.y = 64.5 + r.nextDouble() * 3.5;
                a.vx = a.vz = 0;
                a.vy = FireLumpsMotion.SLIDE_START;
                a.face = Direction.WEST.get3DDataValue();
                a.sliding = true;
            } else if (kind == 2) {
                a.z = -55 + FireLumpsMotion.FACE_GAP;
                a.vx = a.vz = 0;
                a.vy = FireLumpsMotion.SLIDE_START;
                a.face = Direction.SOUTH.get3DDataValue();
                a.sliding = true;
            }
            b.x = a.x; b.y = a.y; b.z = a.z; b.vx = a.vx; b.vy = a.vy; b.vz = a.vz; b.face = a.face; b.sliding = a.sliding;
            var walls = new FireWalls.Recorded(FireLumpsMotionCoreTest::clip);
            var hit = new FireCubes.Hit();
            for (int t = 0; t < 120; t++) {
                String at = "drop " + n + " tick " + t;
                boolean was = a.sliding;
                BlockHitResult old = FireLumpsMotionOld.step(a, FireLumpsMotionCoreTest::clip);
                boolean met = FireLumpsMotion.step(b, walls, hit);
                same(a, b, at);
                assertEquals(old.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK, met, at + " met");
                BlockHitResult now = walls.last;
                assertEquals(old.getType(), now.getType(), at);
                assertEquals(old.getLocation(), now.getLocation(), at);
                assertEquals(old.getDirection(), now.getDirection(), at);
                assertEquals(old.getBlockPos(), now.getBlockPos(), at);
                assertEquals(old.isInside(), now.isInside(), at);
                if (was) slid++;
                if (was && !a.sliding && a.face < 0) broke++;
                // (lying still: a new fall now and then)
                if (a.face >= 0 && !a.sliding && t % 30 == 29) {
                    a.face = b.face = -1;
                    a.vy = b.vy = 0.3;
                }
            }
        }
        String why = java.util.Arrays.toString(faces) + " slid " + slid + " broke off " + broke;
        for (Direction d : new Direction[] {Direction.UP, Direction.DOWN, Direction.WEST, Direction.SOUTH}) assertTrue(faces[d.get3DDataValue()] > 20, why);
        assertTrue(slid > 100 && broke > 5, why);
    }
}
