package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Quality;
import acup.gunfeel.QualitySteps;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.WorldView;

// What a bullet and a blast do to water at every quality step: a low step throws up fewer drops, foam and bubbles, never
// none; the rings, the water dust and the sounds of a hit, and all of a blast, are the same at every step.
class WaterSplashQualityTest {
    static final class Made implements WaterFxSink {
        final Map<WaterBit.Kind, Integer> bits = new EnumMap<>(WaterBit.Kind.class);
        final WaterBitSameTest.Seeded own = new WaterBitSameTest.Seeded(5);
        final double setting;
        int rings, sounds, crumbs, pushes;
        WaterBit gas;

        Made(double setting) {
            this.setting = setting;
        }

        @Override public WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size,
                float alpha) {
            bits.merge(kind, 1, Integer::sum);
            WaterBit b = new WaterBit(kind, x, y, z, vx, vy, vz, life, size, alpha, WaterBitSameTest.frames(kind), own);
            if (kind == WaterBit.Kind.GAS) gas = b;
            return b;
        }

        @Override public void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv) {
            rings++;
        }

        @Override public int scaled(int n) {
            return n <= 0 ? 0 : (int) Math.round(n * setting);
        }

        @Override public void sound(Sound sound, double x, double y, double z, float volume, float pitch) {
            sounds++;
        }

        @Override public void smoke(double x, double y, double z, double vx, double vy, double vz) {
        }

        @Override public void crumb(int bx, int by, int bz, double x, double y, double z, double vx, double vy, double vz) {
            crumbs++;
        }

        @Override public void push(double x, double y, double z, double power, boolean incendiary) {
            pushes++;
        }

        int thin() {
            int n = crumbs;
            for (var e : bits.entrySet())
                if (e.getKey() != WaterBit.Kind.MIST && e.getKey() != WaterBit.Kind.GAS) n += e.getValue();
            return n;
        }

        String same() {
            return "rings " + rings + " sounds " + sounds + " pushes " + pushes + " mist " + bits.get(WaterBit.Kind.MIST) + " gas " + bits.get(WaterBit.Kind.GAS);
        }
    }

    interface Does {
        void to(WaterSplash s, WorldView world, Made made, WaterBitSameTest.Table table);
    }

    // still water to y 62 with a floor (the table's), the effect and the ticks of its jet after it
    static Made made(Quality q, double setting, Does what) {
        Made m = new Made(setting);
        QualitySteps.at(q, () -> {
            WaterBit.forget();
            var table = new WaterBitSameTest.Table(7, true);
            var s = new WaterSplash(table, m, new WaterBitSameTest.Seeded(11));
            what.to(s, WaterBitSameTest.world(table), m, table);
            for (int i = 0; i < 20; i++) s.tick();
        });
        return m;
    }

    static LiquidEvents.Hit hit(LiquidEvents.Type type, WaterClass cls, LiquidEvents.Kind kind, Vec3d dir) {
        int face = type == LiquidEvents.Type.EXIT ? LiquidPath.SOUTH : LiquidPath.UP;
        Vec3d normal = new Vec3d(LiquidPath.STEP_X[face], LiquidPath.STEP_Y[face], LiquidPath.STEP_Z[face]);
        return new LiquidEvents.Hit(type, new Vec3d(0.5, 61.9, 0.5), face, normal, 1, cls, kind, LiquidEvents.Liquid.WATER, Vec3d.ZERO, 2, 0, dir, 0, 61, 0, null);
    }

    @Test
    void aBulletsSplashIsThinnerButThere() {
        Vec3d steep = new Vec3d(0.3, -0.95, 0).normalize(), flat = new Vec3d(1, -0.1, 0).normalize();
        int compared = 0;
        for (double setting : new double[] {1, 0.5, 0.25}) for (WaterClass cls : WaterClass.values()) for (LiquidEvents.Type type : LiquidEvents.Type.values())
            for (LiquidEvents.Kind kind : LiquidEvents.Kind.values()) for (Vec3d dir : List.of(steep, flat)) {
                String of = type + " " + cls + " " + kind + " " + setting;
                Does what = (s, world, m, table) -> s.event(world, hit(type, cls, kind, dir), false);
                Made high = made(Quality.HIGH, setting, what), before = null;
                if (high.thin() == 0) continue;
                compared++;
                for (Quality q : Quality.values()) {
                    Made m = made(q, setting, what);
                    assertEquals(high.same(), m.same(), of + " " + q.id);
                    assertTrue(m.thin() > 0, of + ": nothing at " + q.id);
                    for (var e : high.bits.entrySet()) assertTrue(m.bits.getOrDefault(e.getKey(), 0) > 0, of + ": no " + e.getKey() + " at " + q.id);
                    if (before != null) assertTrue(before.thin() <= m.thin(), of + ": more under " + q.id);
                    before = m;
                }
                assertEquals(high.bits, before.bits, of + ": realism is high");
                assertTrue(made(Quality.MINIMAL, setting, what).thin() <= high.thin());
            }
        assertTrue(compared > 100, "splashes compared: " + compared);
    }

    @Test
    void aBlastIsTheSameAtEveryStep() {
        for (float size : new float[] {1, 3, 8}) {
            Does what = (s, world, m, table) -> {
                s.blast(new Vec3d(0.5, 60.5, 0.5), size, false);
                s.blastPlume(new Vec3d(0.5, 61, 0.5), size);
            };
            Made high = made(Quality.HIGH, 1, what);
            assertTrue(high.thin() > 100, "the column: " + high.bits);
            for (Quality q : Quality.values()) {
                Made m = made(q, 1, what);
                assertEquals(high.bits, m.bits, q.id);
                assertEquals(high.same(), m.same(), q.id);
            }
        }
    }

    @Test
    void theTrailUnderWaterStays() {
        List<Vec3d[]> path = java.util.Collections.singletonList(new Vec3d[] {new Vec3d(0.5, 60.5, 0.5), new Vec3d(0.5, 60.4, 3.5)});
        int last = 0;
        for (Quality q : Quality.values()) {
            int n = made(q, 1, (s, world, m, table) -> s.trail(path)).thin();
            assertTrue(n > 0 && n >= last, q.id + ": " + n + " after " + last);
            last = n;
        }
        assertEquals(made(Quality.HIGH, 1, (s, world, m, table) -> s.trail(path)).thin(), last);
    }
}
