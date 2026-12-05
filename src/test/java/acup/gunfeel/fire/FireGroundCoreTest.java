package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

/**
 * FireGround in core burns the ground's cells as VoxelFire did on 26.2 (FireGroundOld): cells of fuel thick and thin,
 * of all ramps, under open sky and not, the eye turning about them (cells going out of the view and coming into it,
 * warmed up within the frame's budget, the budget run out), the pool filling, near and far (FireLod), the stand's count
 * on and off; every cube born the same, every cell's mark of being seen, the budget left, the view's answers.
 */
class FireGroundCoreTest {
    // the cubes' pool: what is put in (a line each), some refused; filling as cubes are born
    private static final class Pool implements FireGroundOld.Pool {
        final List<String> got = new ArrayList<>();
        int count, calls;
        final int capacity = 4000;

        @Override
        public boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
            got.add(x + " " + y + " " + z + " " + vx + " " + vy + " " + vz + " " + life + " " + floor + " " + ramp + " " + seed + " " + rise + " " + day + " " + held);
            return born();
        }

        @Override
        public boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age, float t) {
            got.add("aged " + x + " " + y + " " + z + " " + vx + " " + vy + " " + vz + " " + life + " " + floor + " " + ramp + " " + seed + " " + rise + " " + day + " " + age + " " + t);
            return born();
        }

        private boolean born() {
            if (++calls % 9 == 4 || count >= capacity) return false;
            count++;
            return true;
        }

        @Override
        public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale) {
            throw new AssertionError("the ground's are no tongues");
        }

        @Override
        public void sized(float s) {
            got.add("sized " + s);
        }

        @Override
        public int count() {
            return count;
        }

        @Override
        public int capacity() {
            return capacity;
        }

        @Override
        public float density() {
            return FireSpawn.density(count, capacity);
        }
    }

    @Test
    void groundAsOn262() {
        Random r = new Random(59);
        var fa = new FireFuel();
        var fb = new FireFuel();
        FireGroundOld.FUEL = fa;
        int warmed = 0, unseen = 0, born = 0, full = 0;
        for (int round = 0; round < 60; round++) {
            var pa = new Pool();
            var pb = new Pool();
            FireGroundOld.SIM = pa;
            fa.clear();
            fb.clear();
            // a fire's cells about a place: fuel thick and thin, some all but out
            double ox = r.nextGaussian() * 40, oz = r.nextGaussian() * 40, oy = 60 + r.nextInt(10);
            int cells = 20 + r.nextInt(300);
            for (int c = 0; c < cells; c++) {
                int cx = (int) Math.floor(ox * 8) + r.nextInt(40) - 20, cz = (int) Math.floor(oz * 8) + r.nextInt(40) - 20;
                double y = oy + r.nextInt(3) * 0.5;
                int ramp = r.nextInt(5);
                int i = fa.touch(cx, cz, y, ramp);
                assertEquals(i, fb.touch(cx, cz, y, ramp));
                float add = r.nextInt(8) == 0 ? 0.01F : r.nextFloat() * 1.4F, rise = 1F + r.nextFloat() * 0.7F, sky = r.nextFloat();
                byte seen = (byte) r.nextInt(3);
                fa.add(i, add);
                fb.add(i, add);
                fa.rise[i] = fb.rise[i] = rise;
                fa.sky[i] = fb.sky[i] = sky;
                fa.seen[i] = fb.seen[i] = seen;
                if (r.nextInt(6) == 0) {
                    fa.flare(i, 2F);
                    fb.flare(i, 2F);
                }
            }
            long seed = r.nextLong();
            var ra = new FireRng(seed);
            var rb = new FireRng(seed);
            FireGroundOld.STAND = r.nextBoolean();
            List<String> support = new ArrayList<>();
            FireGround.Support sb = FireGroundOld.STAND ? (x, y, z) -> support.add(0 + " " + x + " " + y + " " + z + " " + 0.0 + " " + 0.0) : null;
            FireGroundOld.SUPPORT.clear();
            for (int frame = 0; frame < 40; frame++) {
                String at = "round " + round + " frame " + frame;
                // the eye: near the fire or off, looking about; known (FireLod's distances) or not
                FireLod.viewKnown = r.nextInt(4) != 0;
                FireLod.viewX = ox + r.nextGaussian() * (r.nextBoolean() ? 4 : 40);
                FireLod.viewY = oy + 1.6 + r.nextGaussian();
                FireLod.viewZ = oz + r.nextGaussian() * (r.nextBoolean() ? 4 : 40);
                double yaw = r.nextDouble() * 6.3, pitch = r.nextGaussian() * 0.4;
                FireLod.lookX = FireGroundOld.lookX = Math.cos(pitch) * Math.cos(yaw);
                FireLod.lookY = FireGroundOld.lookY = Math.sin(pitch);
                FireLod.lookZ = FireGroundOld.lookZ = Math.cos(pitch) * Math.sin(yaw);
                FireLod.viewCos = FireGroundOld.viewCos = r.nextInt(10) == 0 ? -1 : Math.cos(0.6 + r.nextDouble());
                for (int k = 0; k < 30; k++) {
                    double x = ox + r.nextGaussian() * 20, y = oy + r.nextGaussian() * 3, z = oz + r.nextGaussian() * 20, rr = r.nextDouble();
                    assertEquals(FireGroundOld.inView(x, y, z, rr), FireLod.inView(x, y, z, rr), at + " inView");
                }
                int budget = r.nextInt(5) == 0 ? r.nextInt(30) : FireGround.WARM;
                FireGroundOld.warmLeft = FireGround.warmLeft = budget;
                float dt = r.nextInt(10) == 0 ? 0.2F : 1F / (30 + r.nextInt(200));
                float daylight = r.nextFloat(), clock = r.nextFloat() * 500;
                FireGroundOld.daylight = daylight;
                FireGroundOld.clock = clock;
                if (r.nextInt(8) == 0) {
                    // a cell warmed on its own (a fire first seen already burning)
                    int i = r.nextInt(fa.count);
                    FireGroundOld.warmCell(i, ra);
                    FireGround.warmCell(fb, i, pb, rb, daylight, clock);
                } else {
                    FireGroundOld.ground(dt, ra);
                    FireGround.ground(fb, pb, rb, dt, daylight, clock, sb);
                }
                assertEquals(pa.got, pb.got, at + " cubes");
                assertEquals(FireGroundOld.SUPPORT, support, at + " stand");
                assertEquals(FireGroundOld.warmLeft, FireGround.warmLeft, at + " budget");
                assertEquals(Float.floatToRawIntBits(FireGroundOld.density()), Float.floatToRawIntBits(pb.density()), at + " density");
                for (int i = 0; i < fa.count; i++) assertEquals(fa.seen[i], fb.seen[i], at + " seen " + i);
                warmed += budget - FireGround.warmLeft;
                for (int i = 0; i < fa.count; i++) if (fa.seen[i] == 0) unseen++;
                if (pa.count >= pa.capacity * 3 / 4) full++;
            }
            born += pa.got.size();
        }
        FireLod.viewKnown = false;
        FireLod.viewX = FireLod.viewY = FireLod.viewZ = FireLod.lookX = FireLod.lookY = FireLod.lookZ = 0;
        FireLod.viewCos = -1;
        assertTrue(warmed > 3000 && unseen > 3000 && born > 50000 && full > 20, warmed + " " + unseen + " " + born + " " + full);
    }
}
