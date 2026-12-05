package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ModelBox;
import net.minecraft.world.phys.Vec3;

/**
 * FireBurning in core burns a mob as VoxelFire did on 26.2 (FireBurningOld): bodies small and big, with their model's
 * parts or only their hitbox, one fire in them or several, fuel stuck to some, near and far, going out of the view and
 * coming back (warmed up, the budget running out), the pool filling; the same scenes played by both (FireBody's skins
 * are made once a frame for all: each played on its own, from nothing), the stand's counts among them, every cube born the same, in the same order,
 * every count and the budget left.
 */
class FireBurningCoreTest {
    private static final class Pool implements FireSpawn {
        final List<String> got;
        int calls;

        Pool(List<String> got) {
            this.got = got;
        }

        @Override
        public boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
            got.add(x + " " + y + " " + z + " " + vx + " " + vy + " " + vz + " " + life + " " + floor + " " + ramp + " " + seed + " " + rise + " " + day + " " + held);
            return ++calls % 11 != 5;
        }

        @Override
        public boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age, float t) {
            got.add("aged " + x + " " + y + " " + z + " " + vx + " " + vy + " " + vz + " " + life + " " + floor + " " + ramp + " " + seed + " " + rise + " " + day + " " + age + " " + t);
            return ++calls % 11 != 5;
        }

        @Override
        public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale) {
            throw new AssertionError("a body's are no tongues");
        }

        @Override
        public void sized(float s) {
            got.add("sized " + s);
        }
    }

    private static FireBody body(Random r, double x, double y, double z, float w, float h) {
        List<ModelBox> boxes = new ArrayList<>();
        int n = 1 + r.nextInt(12);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * 6.3, sx = 0.1 + r.nextDouble() * w, sy = 0.1 + r.nextDouble() * h * 0.6, sz = 0.1 + r.nextDouble() * w;
            boxes.add(new ModelBox("part" + r.nextInt(4), x + r.nextGaussian() * w * 0.3, y + r.nextDouble() * h * 0.7, z + r.nextGaussian() * w * 0.3,
                    Math.cos(a) * sx, 0, Math.sin(a) * sx, 0, sy, 0, -Math.sin(a) * sz, 0, Math.cos(a) * sz));
        }
        return FireBody.of(boxes);
    }

    // a scene played by the old code or the new: its log
    private static List<String> play(long seed, boolean fresh) {
        List<String> log = new ArrayList<>();
        Random r = new Random(seed);
        var pool = new Pool(log);
        FireBurningOld.SIM = pool;
        long rngSeed = r.nextLong();
        var rng = new FireRng(rngSeed);
        FireBurningOld.RNG = rng;
        FireBody.clearSkins();
        int bodies = 1 + r.nextInt(6);
        var oldFires = new FireBurningOld.Burn[bodies];
        var newFires = new FireBurning.Fire[bodies];
        for (int i = 0; i < bodies; i++) {
            oldFires[i] = new FireBurningOld.Burn();
            newFires[i] = new FireBurning.Fire();
        }
        float[] w = new float[bodies], h = new float[bodies];
        boolean[] model = new boolean[bodies];
        for (int i = 0; i < bodies; i++) {
            w[i] = r.nextInt(5) == 0 ? 0.2F + r.nextFloat() * 3F : 0.6F;
            h[i] = r.nextInt(5) == 0 ? 0.3F + r.nextFloat() * 4F : 1.8F;
            model[i] = r.nextBoolean();
        }
        long now = 10000 + r.nextInt(1000);
        boolean[] on = new boolean[3];
        for (int frame = 0; frame < 30; frame++) {
            if (r.nextInt(3) == 0) now++;
            FireBody.frame(now);
            int budget = r.nextInt(4) == 0 ? r.nextInt(200) : FireGround.WARM;
            FireBurningOld.warmLeft = FireGround.warmLeft = budget;
            float dt = r.nextInt(10) == 0 ? 0.3F : 1F / (30 + r.nextInt(200));
            float clock = r.nextFloat() * 300;
            FireBurningOld.clock = clock;
            for (int i = 0; i < bodies; i++) {
                double x = r.nextGaussian() * 50, y = 64 + r.nextDouble() * 3, z = r.nextGaussian() * 50;
                int active = 0;
                for (int t = 0; t < 3; t++) if (on[t] = r.nextInt(3) != 0) active++;
                if (active == 0) {
                    on[FireCubes.FIRE] = true;
                    active = 1;
                }
                if (r.nextInt(6) == 0) {
                    // out of the view
                    if (fresh) newFires[i].inView = false;
                    else oldFires[i].inView = false;
                    log.add("unseen " + i);
                    continue;
                }
                float size = r.nextInt(3) == 0 ? 1F + r.nextFloat() * 2F : 1F, density = r.nextInt(4) == 0 ? r.nextFloat() : 1F, day = r.nextFloat();
                boolean stuck = r.nextInt(4) == 0;
                FireBody b = model[i] ? body(r, x, y, z, w[i], h[i]) : null;
                int id = 100 + i;
                if (fresh) {
                    var f = newFires[i];
                    FireBurning.due(f, w[i], h[i], size, density, stuck, dt);
                    log.add("due " + f.due + " " + f.aged + " " + f.carry + " " + f.inView + " " + FireGround.warmLeft);
                    FireBurning.emit(f, on, active, x, y, z, w[i], h[i], day, size, b, id, now, pool, rng, clock,
                            (m, sx, sy, sz) -> log.add("stand " + m + " " + new Vec3(x, y, z) + " " + sx + " " + sy + " " + sz));
                } else {
                    var f = oldFires[i];
                    FireBurningOld.standOn = true;
                    FireBurningOld.STAND = log;
                    int[] d = FireBurningOld.due(f, w[i], h[i], size, density, stuck, dt);
                    log.add("due " + d[0] + " " + d[1] + " " + f.carry + " " + f.inView + " " + FireBurningOld.warmLeft);
                    FireBurningOld.emit(d[0], d[1], on, active, new Vec3(x, y, z), w[i], h[i], day, size, b, id, now);
                }
            }
        }
        return log;
    }

    @Test
    void burnsAsOn262() {
        Random r = new Random(67);
        int cubes = 0, aged = 0, scenes = 0;
        for (int k = 0; k < 150; k++) {
            long seed = r.nextLong();
            List<String> a = play(seed, false), b = play(seed, true);
            assertEquals(a, b, "scene " + k);
            for (String s : a) {
                if (s.startsWith("aged")) aged++;
                else if (!s.startsWith("due") && !s.startsWith("unseen") && !s.startsWith("sized") && !s.startsWith("stand")) cubes++;
            }
            scenes++;
        }
        FireBody.clearSkins();
        assertTrue(cubes > 20000 && aged > 1000 && scenes == 150, cubes + " " + aged);
    }
}
