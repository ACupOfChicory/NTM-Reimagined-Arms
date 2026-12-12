package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import net.minecraft.world.phys.Vec3;

/**
 * FireMuzzleLook and FireAmbient in core (their cubes, chances, clock, smoke and the tongue's start given) draw the
 * stream's looks as they did on 26.2 (FireMuzzleLookOld, FireAmbientOld): the same drops of every fuel, near the nozzle
 * and far, under F10's settings changed, with more shells than the budget; every cube spawned, sized, every smoke and
 * every number the same.
 */
class FireLooksCoreTest {
    // every spawn, its numbers, in order; some refused (no room)
    static final class Log implements FireSpawn {
        final StringBuilder b = new StringBuilder();
        int n;

        private boolean room() {
            return ++n % 11 != 5;
        }

        @Override
        public boolean spawn(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float held) {
            b.append("\nspawn ").append(x).append(' ').append(y).append(' ').append(z).append(' ').append(vx).append(' ').append(vy).append(' ').append(vz).append(' ')
                    .append(life).append(' ').append(floor).append(' ').append(ramp).append(' ').append(seed).append(' ').append(rise).append(' ').append(day).append(' ').append(held);
            return room();
        }

        @Override
        public void sized(float size) {
            b.append("\nsized ").append(size);
        }

        @Override
        public boolean spawnTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float timeScale) {
            b.append("\ntongue ").append(x).append(' ').append(y).append(' ').append(z).append(' ').append(vx).append(' ').append(vy).append(' ').append(vz).append(' ')
                    .append(life).append(' ').append(floor).append(' ').append(ramp).append(' ').append(seed).append(' ').append(day).append(' ').append(timeScale);
            return room();
        }

        @Override
        public boolean spawnTongueFrom(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float day, float from) {
            b.append("\nfrom ").append(from);
            return spawnTongue(x, y, z, vx, vy, vz, life, floor, ramp, seed, day, 1F);
        }

        @Override
        public boolean spawnAged(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp, float seed, float rise, float day, float age,
                float t) {
            b.append("\naged");
            return room();
        }
    }

    // F10's numbers, the new class's set and the old copy's alike (each static double[] by its name)
    private static Map<String, double[]> arrays(Class<?> c) throws Exception {
        Map<String, double[]> m = new HashMap<>();
        for (Field f : c.getDeclaredFields())
            // CODE_*: the code's own numbers kept for the stream's damage (FireStreamWidth.…OfCode), not a setting
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == double[].class && !f.getName().startsWith("CODE_")) {
                f.setAccessible(true);
                m.put(f.getName(), (double[]) f.get(null));
            }
        return m;
    }

    private static void tune(Random r, Map<String, double[]> now, Map<String, double[]> old) {
        for (var e : now.entrySet()) {
            double[] a = e.getValue(), b = old.get(e.getKey());
            for (int i = 0; i < a.length; i++) {
                String k = e.getKey();
                // on/off toggles (0/1) and how much
                boolean toggle = k.equals("SHELL") || k.equals("COLOUR") || k.equals("RAGGED") || k.equals("SPARKS") || k.equals("EMBERS") || k.equals("SMOKE") || k.equals("DRIPS");
                double v = toggle ? (r.nextInt(5) == 0 ? 0 : 1) : k.equals("SHELL_LEN") ? (r.nextBoolean() ? FireMuzzleLook.LEN_ALL : 3 + r.nextDouble() * 20)
                        : k.endsWith("_N") ? r.nextDouble() * 4 : k.equals("SHELL_CUBES") ? 4 + r.nextInt(20) : k.equals("CORE") || k.equals("EDGE") ? r.nextDouble() * 0.8
                        : a[i] * (0.4 + r.nextDouble() * 1.4);
                a[i] = b[i] = v;
            }
        }
    }

    private static FireStreamDrops.Drop drop(Random r, int f) {
        var d = new FireStreamDrops.Drop();
        d.id = r.nextInt(9) == 0 ? -1 - r.nextInt(5) : r.nextInt(100000);
        d.owner = 1 + r.nextInt(3);
        d.fuel = r.nextInt(4);
        d.out = r.nextInt(3) == 0 ? r.nextDouble() * 3 : r.nextDouble() * 45;
        double yaw = r.nextDouble() * 6.28;
        Vec3d axis = r.nextInt(15) == 0 ? Vec3d.ZERO : new Vec3d(Math.sin(yaw), r.nextGaussian() * (r.nextInt(6) == 0 ? 3 : 0.2), Math.cos(yaw));
        d.axis = axis;
        d.origin = new Vec3d(r.nextGaussian() * 2, 64 + r.nextDouble(), r.nextGaussian() * 2);
        d.line = d.origin.add(axis.scale(d.out));
        d.position = d.line.add(r.nextGaussian() * 0.3, r.nextGaussian() * 0.3, r.nextGaussian() * 0.3);
        d.velocity = axis.scale(20).add(r.nextGaussian(), r.nextGaussian(), r.nextGaussian());
        d.age = r.nextDouble() * 2;
        d.life = r.nextInt(4) == 0 ? Double.MAX_VALUE : d.age + r.nextDouble() * 2;
        d.day = r.nextInt(3) == 0 ? 0F : r.nextFloat();
        return d;
    }

    @Test
    void looksAsOn262() throws Exception {
        Map<String, double[]> look = arrays(FireMuzzleLook.class), lookOld = arrays(FireMuzzleLookOld.class), amb = arrays(FireAmbient.class),
                ambOld = arrays(FireAmbientOld.class);
        Map<String, double[]> keep = new HashMap<>();
        for (var e : look.entrySet()) keep.put("L" + e.getKey(), e.getValue().clone());
        for (var e : amb.entrySet()) keep.put("A" + e.getKey(), e.getValue().clone());
        double vx = FireLod.viewX, vy = FireLod.viewY, vz = FireLod.viewZ;
        boolean known = FireLod.viewKnown;
        int spawned = 0, smokes = 0, tongues = 0;
        try {
            Random r = new Random(23);
            var a = new Log();
            var b = new Log();
            var sa = new StringBuilder();
            var sb = new StringBuilder();
            FireMuzzleLookOld.SIM = FireAmbientOld.SIM = a;
            FireMuzzleLookOld.STREAM_RNG = new FireRng(0x57AEL);
            FireAmbientOld.RNG = new FireRng(0x5EEDL);
            FireRng streamRng = new FireRng(0x57AEL), rng = new FireRng(0x5EEDL);
            FireAmbientOld.MIN_Y = -64;
            FireAmbientOld.SMOKE_TO = (thick, x, y, z, ux, uy, uz) -> sa.append("\nsmoke ").append(thick).append(' ').append(x).append(' ').append(y).append(' ').append(z)
                    .append(' ').append(ux).append(' ').append(uy).append(' ').append(uz);
            FireAmbient.Smoke smoke = (thick, x, y, z, ux, uy, uz) -> sb.append("\nsmoke ").append(thick).append(' ').append(x).append(' ').append(y).append(' ').append(z)
                    .append(' ').append(ux).append(' ').append(uy).append(' ').append(uz);
            // the ground under a point and a block in the way, the same for both
            FireMuzzleLookOld.FLOOR = p -> Math.floor(p.y) - (p.x > 0 ? 1 : 2);
            FireMuzzleLookOld.BLOCKED = (p, q) -> q.z > p.z + 0.02;
            FireMuzzleLookOld.PROBE = (x, y, z, ux, uy, uz, life, floor, ramp, seed, ts) -> sa.append("\nprobe ").append(x).append(' ').append(ux).append(' ').append(seed);
            FireMuzzleLook.Probe probe = (x, y, z, ux, uy, uz, life, floor, ramp, seed, ts) -> sb.append("\nprobe ").append(x).append(' ').append(ux).append(' ').append(seed);
            FireLod.viewKnown = true;
            FireLod.viewX = 0;
            FireLod.viewY = 65;
            FireLod.viewZ = 0;
            for (int f = 0; f < 120; f++) {
                if (f % 20 == 0) {
                    tune(r, look, lookOld);
                    tune(r, amb, ambOld);
                }
                float clock = f * 0.0173F + (f > 60 ? 1000F : 0F), dt = f % 9 == 4 ? 0.1F : 1F / (30 + f % 100);
                FireMuzzleLook.dt = FireMuzzleLookOld.dt = dt;
                FireMuzzleLookOld.clock = clock;
                FireMuzzleLook.frame();
                FireMuzzleLookOld.frame();
                int drops = f % 30 < 10 ? 800 : 60;
                for (int k = 0; k < drops; k++) {
                    String at = "frame " + f + " drop " + k;
                    var d = drop(r, f);
                    int ramp = r.nextInt(5);
                    float day = r.nextFloat(), held = r.nextFloat() * 0.9F;
                    assertEquals(Float.floatToRawIntBits(FireMuzzleLookOld.held(d, held)), Float.floatToRawIntBits(FireMuzzleLook.held(d, held, clock)), at + " held");
                    assertEquals(FireMuzzleLookOld.shellShare(d), FireMuzzleLook.shellShare(d), 0F, at + " shell share");
                    assertEquals(FireMuzzleLookOld.flicker(d.owner, d.fuel), FireMuzzleLook.flicker(d.owner, d.fuel, clock), 0F, at + " flicker");
                    FireMuzzleLookOld.cube(d, ramp, day, held);
                    FireMuzzleLook.cube(b, d, ramp, day, held);
                    FireMuzzleLookOld.shell(d, ramp, day);
                    FireMuzzleLook.shell(b, streamRng, clock, d, ramp, day);
                    FireAmbientOld.around(d, ramp);
                    FireAmbient.around(b, rng, smoke, -64, d, ramp);
                    assertEquals(FireMuzzleLookOld.onTongues(d.fuel, d.out), FireMuzzleLook.onTongues(d.fuel, d.out), at);
                    if (FireMuzzleLook.onTongues(d.fuel, d.out)) {
                        tongues++;
                        Vec3 p = Vecs.mc(d.position), v = Vecs.mc(d.velocity);
                        float calm = r.nextFloat();
                        FireMuzzleLookOld.tongue(p, d.fuel, ramp, v, day, calm, d.out, d.owner);
                        // what FireStreamClient.lookTongue does before it: the ground, the jitter, a block in the way
                        double floor = FireMuzzleLookOld.FLOOR.applyAsDouble(p);
                        float jitter = 0.05F * calm;
                        Vec3 q = p.add(streamRng.range(-jitter, jitter), streamRng.range(-jitter, jitter), streamRng.range(-jitter, jitter));
                        if (FireMuzzleLookOld.BLOCKED.test(p, q)) q = p;
                        FireMuzzleLook.tongue(b, streamRng, clock, Vecs.of(q), floor, d.fuel, ramp, Vecs.of(v), day, calm, d.out, d.owner, probe);
                    }
                    sa.append(a.b);
                    sb.append(b.b);
                    a.b.setLength(0);
                    b.b.setLength(0);
                    if (sa.length() > 1 << 20 || k == drops - 1) {
                        assertEquals(sa.toString(), sb.toString(), at);
                        spawned += sa.length();
                        smokes += sa.toString().split("\nsmoke", -1).length - 1;
                        sa.setLength(0);
                        sb.setLength(0);
                    }
                }
            }
        } finally {
            for (var e : look.entrySet()) System.arraycopy(keep.get("L" + e.getKey()), 0, e.getValue(), 0, e.getValue().length);
            for (var e : amb.entrySet()) System.arraycopy(keep.get("A" + e.getKey()), 0, e.getValue(), 0, e.getValue().length);
            FireLod.viewX = vx;
            FireLod.viewY = vy;
            FireLod.viewZ = vz;
            FireLod.viewKnown = known;
            FireMuzzleLook.dt = 1 / 60F;
            FireMuzzleLook.frame();
        }
        assertTrue(spawned > 1_000_000 && smokes > 100 && tongues > 1000, spawned + " " + smokes + " " + tongues);
    }
}
