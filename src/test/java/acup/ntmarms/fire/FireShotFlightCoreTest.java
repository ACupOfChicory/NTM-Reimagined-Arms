package acup.ntmarms.fire;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.ntmarms.Vec3d;
import acup.ntmarms.Vecs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * FireShotFlight in core flies a flame bullet as FireStream.Shot did on 26.2 (FireShotFlightOld): bullets of all speeds,
 * falls and lives, aimed and not, among a floor, a wall, a ceiling, water and a moving mob (its hit tested again, some
 * gone by then), the server's places now on the flight, now off it, now far; every field after every call the same,
 * every point, line and end.
 */
class FireShotFlightCoreTest {
    // the mob's place: it walks across the way with the frames
    private static double mobX, mobZ;
    private static int faces, waters, mobs, rechecks, corrections;

    // a floor at y 64, a ceiling at 72, a wall at x 112 (below y 68): the first met
    private static BlockHitResult clip(Vec3 a, Vec3 b) {
        double best = 2;
        Direction d = null;
        if (b.y < 64 && a.y >= 64) { best = (a.y - 64) / (a.y - b.y); d = Direction.UP; }
        if (b.y > 72 && a.y <= 72 && (72 - a.y) / (b.y - a.y) < best) { best = (72 - a.y) / (b.y - a.y); d = Direction.DOWN; }
        if (b.x >= 112 && a.x < 112 && a.y < 68 && (112 - a.x) / (b.x - a.x) < best) { best = (112 - a.x) / (b.x - a.x); d = Direction.WEST; }
        if (d == null) return BlockHitResult.miss(b, Direction.UP, BlockPos.containing(b));
        faces++;
        Vec3 at = a.lerp(b, best);
        return new BlockHitResult(at, d, BlockPos.containing(at), false);
    }

    // water where z is over 6, below y 66
    private static boolean water(Vec3 p) {
        return p.z > 6 && p.y < 66;
    }

    // a mob: a column 0.6 wide at mobX, mobZ, y 64..66 (0.3 wider as NTM's test), met by a way crossing it; its id 7
    private static Vec3 meet(Vec3 a, Vec3 b, boolean first, int owner) {
        if (owner == 7) return null;
        double lo = mobX - 0.6, hi = mobX + 0.6;
        if (first && a.x >= lo && a.x <= hi && Math.abs(a.z - mobZ) <= 0.6 && a.y >= 63.7 && a.y <= 66.3) return a;
        var box = new net.minecraft.world.phys.AABB(lo, 63.7, mobZ - 0.6, hi, 66.3, mobZ + 0.6);
        return box.clip(a, b).orElse(null);
    }

    private static void same(FireShotFlightOld a, FireShotFlight b, String at) {
        assertArrayEquals(a.path, b.path, at + " path");
        assertEquals(a.steps, b.steps, at + " steps");
        assertEquals(a.over, b.over, at + " over");
        if (a.hit == null) assertNull(b.hit, at + " hit");
        else {
            assertEquals(a.hit.getLocation(), Vecs.mc(b.hit.at()), at + " hit");
            assertEquals(a.hit.getDirection().get3DDataValue(), b.hit.face(), at + " hit's face");
        }
        if (a.mobAt == null) assertNull(b.mobAt, at + " mobAt");
        else assertEquals(a.mobAt, Vecs.mc(b.mobAt), at + " mobAt");
        double[][] d = {{a.mx, b.mx}, {a.my, b.my}, {a.mz, b.mz}, {a.tx, b.tx}, {a.ty, b.ty}, {a.tz, b.tz}, {a.qx, b.qx}, {a.qy, b.qy}, {a.qz, b.qz},
                {a.hx, b.hx}, {a.hy, b.hy}, {a.hz, b.hz}, {a.px, b.px}, {a.py, b.py}, {a.pz, b.pz}, {a.vx, b.vx}, {a.vy, b.vy}, {a.vz, b.vz},
                {a.cx, b.cx}, {a.cy, b.cy}, {a.cz, b.cz}, {a.lineVx, b.lineVx}, {a.lineVy, b.lineVy}, {a.lineVz, b.lineVz}};
        for (int i = 0; i < d.length; i++) assertEquals(d[i][0], d[i][1], 0, at + " number " + i);
        assertEquals(a.born, b.born, at + " born");
        assertEquals(a.done, b.done, at + " done");
        assertEquals(a.tk, b.tk, at + " tk");
        assertEquals(a.mob, b.mob, at + " mob");
        assertEquals(a.rechecked, b.rechecked, at + " rechecked");
        assertEquals(a.qSteps, b.qSteps, at + " qSteps");
        assertEquals(a.qEnd, b.qEnd, 0F, at + " qEnd");
        assertEquals(a.slip, b.slip, 0F, at + " slip");
    }

    @Test
    void fliesAsOn262() {
        long[] time = {0};
        FireShotFlightOld.CLIP = FireShotFlightCoreTest::clip;
        FireShotFlightOld.WATER = FireShotFlightCoreTest::water;
        FireShotFlightOld.MEET = (a, b, first, owner, s) -> {
            Vec3 m = meet(a, b, first, owner);
            if (m != null) s.mob = 7;
            return m;
        };
        FireShotFlightOld.TIME = () -> time[0];
        FireShotFlight.World world = new FireShotFlight.World() {
            @Override
            public FireShotFlight.Block clip(Vec3d a, Vec3d b) {
                BlockHitResult h = FireShotFlightCoreTest.clip(Vecs.mc(a), Vecs.mc(b));
                return h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? new FireShotFlight.Block(Vecs.of(h.getLocation()), h.getDirection().get3DDataValue()) : null;
            }

            @Override
            public boolean water(Vec3d p) {
                return FireShotFlightCoreTest.water(Vecs.mc(p));
            }

            @Override
            public Vec3d meet(Vec3d a, Vec3d b, boolean first, int owner, FireShotFlight f) {
                Vec3 m = FireShotFlightCoreTest.meet(Vecs.mc(a), Vecs.mc(b), first, owner);
                if (m != null) f.mob = 7;
                return m == null ? null : Vecs.of(m);
            }

            @Override
            public long time() {
                return time[0];
            }
        };
        Random r = new Random(41);
        for (int n = 0; n < 600; n++) {
            double sx = 100 + r.nextDouble() * 4, sy = 64.3 + r.nextDouble() * 5, sz = r.nextGaussian() * 3;
            double speed = 0.2 + r.nextDouble() * 1.5, yaw = r.nextGaussian() * 0.6, pitch = r.nextGaussian() * 0.4;
            double mx = Math.cos(yaw) * Math.cos(pitch) * speed, my = Math.sin(pitch) * speed, mz = Math.sin(yaw) * Math.cos(pitch) * speed;
            double mult = r.nextInt(4) == 0 ? 1 : 0.5 + r.nextDouble() * 2.5, grav = r.nextInt(3) == 0 ? 0 : r.nextDouble() * 0.06;
            int expires = r.nextInt(6) == 0 ? 3 + r.nextInt(5) : r.nextInt(6) == 0 ? 400 : 20 + r.nextInt(100);
            time[0] = 1000 + r.nextInt(1000);
            long born = time[0];
            var a = new FireShotFlightOld(sx, sy, sz, mx, my, mz, mult, grav, expires, born);
            var b = new FireShotFlight(acup.ntmarms.BulletMotion.HEADING, sx, sy, sz, mx, my, mz, mult, grav, expires, born);
            int owner = r.nextInt(4) == 0 ? 7 : r.nextInt(3) - 1;
            a.owner = b.owner = owner;
            if (r.nextBoolean()) {
                // aimed: its line off its own heading a bit, from a little aside, some ticks out of the gun
                a.aimed = b.aimed = true;
                a.hx = b.hx = mx + r.nextGaussian() * 0.05;
                a.hy = b.hy = my + r.nextGaussian() * 0.05;
                a.hz = b.hz = mz + r.nextGaussian() * 0.05;
                a.qx = b.qx = a.qx + r.nextGaussian() * 0.1;
                a.qy = b.qy = a.qy + r.nextGaussian() * 0.1;
                a.qz = b.qz = a.qz + r.nextGaussian() * 0.1;
                a.lead = b.lead = r.nextInt(4);
            } else {
                a.hx = b.hx = mx;
                a.hy = b.hy = my;
                a.hz = b.hz = mz;
            }
            mobX = 102 + r.nextDouble() * 8;
            mobZ = sz + (mobX - sx) * Math.tan(yaw) + r.nextGaussian() * 0.5;
            same(a, b, "shot " + n + " made");
            float t = 0;
            for (int f = 0; f < 200; f++) {
                String at = "shot " + n + " frame " + f;
                float dt = r.nextInt(8) == 0 ? 1.7F : 0.1F + r.nextFloat() * 0.6F;
                t += dt;
                mobX += r.nextGaussian() * 0.2;
                if (r.nextInt(3) == 0) {
                    time[0] = born + (long) t + (r.nextInt(5) == 0 ? r.nextInt(7) - 3 : 0);
                    // the server's place: on the flight, a bit off it, or far
                    int k = Math.min(a.steps, Math.max(0, (int) t - r.nextInt(3)));
                    Vec3 p = new Vec3(a.path[3 * k], a.path[3 * k + 1], a.path[3 * k + 2]);
                    int how = r.nextInt(6);
                    if (how == 0) p = p.add(r.nextGaussian() * 0.3, r.nextGaussian() * 0.3, r.nextGaussian() * 0.3);
                    else if (how == 1) p = p.add(r.nextGaussian() * 3, r.nextGaussian(), r.nextGaussian() * 3);
                    else if (how == 2) p = p.add(mx * mult * 2, my * mult * 2, mz * mult * 2);
                    int steps = a.steps;
                    a.seen(null, p);
                    b.seen(world, Vecs.of(p));
                    if (a.steps != steps || how > 0) corrections++;
                    same(a, b, at + " seen");
                }
                boolean wasRechecked = a.rechecked;
                a.at(null, t);
                b.at(world, t);
                same(a, b, at + " at");
                if (a.rechecked && !wasRechecked) rechecks++;
                if (r.nextInt(4) == 0) {
                    float q = t + r.nextFloat() * 3;
                    assertEquals(a.point(null, q), Vecs.mc(b.point(world, q)), at + " point");
                    same(a, b, at + " point");
                }
                assertEquals(a.ended(t), b.ended(t), at + " ended");
                assertEquals(Float.floatToRawIntBits(a.bend()), Float.floatToRawIntBits(b.bend()), at + " bend");
                if (a.ended(t) && r.nextInt(10) != 0) break;
            }
            if (a.mobAt != null) mobs++;
            if (a.over && a.hit == null && a.mobAt == null && a.steps * 3 + 3 < a.path.length) waters++;
        }
        assertTrue(faces > 500 && mobs > 30 && rechecks > 30 && corrections > 1000 && waters > 10,
                faces + " " + mobs + " " + rechecks + " " + corrections + " " + waters);
    }
}
