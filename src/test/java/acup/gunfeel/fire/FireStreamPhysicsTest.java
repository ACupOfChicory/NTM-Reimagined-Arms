package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ammo.FlamerArc;
import acup.gunfeel.BulletMotion;
import acup.gunfeel.Vec3d;

/** The stream flies the bullets' arc (FireFlight as NTM's MK4 moves a bullet), the first stream's look on it. */
class FireStreamPhysicsTest {
    static final FireFlight NAPALM = new FireFlight(20, 0.02, 0, 199, false);
    static final FireFlight GAS = new FireFlight(FlamerArc.GAS_SPEED * 20, 0, 0, FlamerArc.GAS_LIFE, true);

    // NTM's MK4 a tick: it moves heading × velocity (the gas's heading first raised by its step), and the heading loses
    // the config's gravity after the move; from NEXT 1.0.5 on its motion in blocks a tick does, and before the move
    static Vec3d[] ticks(BulletMotion ntm, FireFlight f, Vec3d heading, int n) {
        Vec3d[] at = new Vec3d[n + 1];
        at[0] = Vec3d.ZERO;
        double v = f.speed() / 20, hx = heading.x(), hy = heading.y(), hz = heading.z();
        Vec3d p = Vec3d.ZERO;
        for (int t = 0; t < n; t++) {
            if (ntm == BulletMotion.SPEED && !f.risingGas()) hy -= f.gravity() / v;
            // the gas's heading raised by its rise so far (MixinFlamerGas: gasStep(t) / v in all), so it moves up gasStep(t)
            p = p.add(hx * v, hy * v + (f.risingGas() ? FireFlight.gasStep(t, f.speed()) : 0), hz * v);
            if (ntm == BulletMotion.HEADING && !f.risingGas()) hy -= f.gravity();
            at[t + 1] = p;
        }
        return at;
    }

    @Test void theLineIsTheBulletsArcAtEachTickAndStraightBetween() {
        for (BulletMotion ntm : BulletMotion.values()) for (FireFlight f : new FireFlight[] {NAPALM, GAS}) {
            Vec3d heading = new Vec3d(0.3, 0.2, 1).normalize();
            int n = (int) Math.round(f.life() * 20);
            Vec3d[] at = ticks(ntm, f, heading, n);
            for (int t = 0; t <= n; t++) {
                Vec3d line = f.at(ntm, Vec3d.ZERO, heading.scale(f.speed()), t / 20.0);
                assertEquals(0, line.distanceTo(at[t]), 1e-9, "tick " + t);
            }
            for (int t = 0; t < n; t++) {
                Vec3d mid = f.at(ntm, Vec3d.ZERO, heading.scale(f.speed()), (t + 0.5) / 20.0);
                assertEquals(0, mid.distanceTo(at[t].lerp(at[t + 1], 0.5)), 1e-9, "between " + t);
            }
        }
    }

    @Test void gasRisesAsTheDemosNoFall() {
        Vec3d heading = new Vec3d(0, 0, 1);
        for (int t = 0; t <= GAS.life() * 20; t++) {
            double s = t / 20.0, y = GAS.at(Vec3d.ZERO, heading.scale(GAS.speed()), s).y();
            // the demo's curl along the way: 4.5 (t − 0.12)² at 20 b/s, t the demo's time to this far out
            double out = s * GAS.speed();
            assertEquals(4.5 * Math.pow(Math.max(0, out / 20 - 0.12), 2), y, 1e-12);
        }
        // as high 10 blocks out as the demo's gas (half a second at 20 b/s)
        double far = GAS.at(Vec3d.ZERO, heading.scale(GAS.speed()), 10 / GAS.speed()).y();
        assertEquals(4.5 * 0.38 * 0.38, far, 0.05);
    }

    static final FireStreamDrops.World AIR = new FireStreamDrops.World() {
        public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
        public boolean wet(Vec3d a, Vec3d b, int fuel) { return false; }
        public void puff(int fuel, Vec3d at, int count, Vec3d v, float day) { }
    };

    // the drops near a distance out (±0.5 block), their mean off the bullets' arc there, over frames of 2..4 s firing
    static double[] centre(FireFlight f, int fuel, double out) {
        var sim = new FireStreamDrops(3);
        Vec3d dir = new Vec3d(0, 0.05, 1).normalize();
        double[] s = new double[4];
        for (int i = 0; i < 240; i++) {
            sim.source(1, fuel, false, f, Vec3d.ZERO, dir, true);
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int fuel) { return false; }
                public void puff(int fuel, Vec3d at, int count, Vec3d v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    if (sim.time < 2 || Math.abs(d.line.z() - out) > 0.5) return;
                    // the arc at this drop's way out: the line its own fuel flies
                    s[0]++;
                    s[1] += d.position.x() - d.line.x();
                    s[2] += d.position.y() - d.line.y();
                    s[3] = Math.max(s[3], d.line.distanceTo(f.at(Vec3d.ZERO, d.axis.scale(f.speed()), d.age)));
                }
            });
        }
        return new double[] {s[0], s[1] / s[0], s[2] / s[0], s[3]};
    }

    @Test void dropsLieAboutTheBulletsArcAt5And10And20Blocks() {
        for (double out : new double[] {5, 10, 20}) {
            double[] c = centre(NAPALM, FireStreamDrops.NAPALM, out);
            assertTrue(c[0] > 100, "drops near " + out);
            assertEquals(0, Math.hypot(c[1], c[2]), 0.05, "napalm's mean off the arc at " + out);
            assertEquals(0, c[3], 1e-9, "a still aim's line is the arc");
        }
        for (double out : new double[] {5, 10}) {
            double[] c = centre(GAS, FireStreamDrops.GAS, out);
            assertTrue(c[0] > 100, "gas drops near " + out);
            assertEquals(0, Math.hypot(c[1], c[2]), 0.1, "gas's mean off the arc at " + out);
        }
    }

    @Test void theFirstStreamsLookThickerDieselBurnsOutNapalmDrips() {
        int[] events = new int[3];
        for (int fuel : new int[] {FireStreamDrops.DIESEL, FireStreamDrops.NAPALM}) {
            var sim = new FireStreamDrops(5);
            for (int i = 0; i < 180; i++) {
                sim.source(1, fuel, false, NAPALM, Vec3d.ZERO, new Vec3d(0, 0, 1), true);
                sim.frame(1 / 60.0, new FireStreamDrops.World() {
                    public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                    public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                    public void puff(int f, Vec3d at, int count, Vec3d v, float day) { if (count == 4) events[0]++; }
                    public void fall(int f, Vec3d at, Vec3d v, float day) { events[1]++; }
                });
            }
            assertEquals(FireStreamDrops.PER_BLOCK, sim.slices.getFirst().n, "drops a block at 20 b/s");
        }
        assertTrue(events[0] > 0, "diesel burns out in the air");
        assertTrue(events[1] > 0, "napalm's pieces break off and fall");
        var gas = new FireStreamDrops.Slice(1, 1, FireStreamDrops.GAS, false, GAS, 0, Vec3d.ZERO, new Vec3d(0, 0, 1));
        assertEquals(Math.round(GAS.speed() * FireStreamDrops.SLICE * FireStreamDrops.PER_BLOCK), gas.n, "gas as dense a block as the demo's");
    }

    @Test void endsAtAWallWithAPuffBackOffIt() {
        var sim = new FireStreamDrops(6);
        int[] puffs = new int[1];
        double[] far = new double[1];
        FireStreamDrops.World wall = new FireStreamDrops.World() {
            public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) {
                return b.z() < 3 ? null : new FireStreamDrops.Hit(a.lerp(b, (3 - a.z()) / (b.z() - a.z())), 2 /* north */);
            }
            public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
            public void puff(int f, Vec3d at, int count, Vec3d v, float day) { if (count == 5) puffs[0]++; }
            public void drop(FireStreamDrops.Drop d) { far[0] = Math.max(far[0], d.position.z()); }
        };
        for (int i = 0; i < 120; i++) {
            sim.source(1, FireStreamDrops.NAPALM, false, NAPALM, Vec3d.ZERO, new Vec3d(0, 0, 1), true);
            sim.frame(1 / 60.0, wall);
        }
        assertTrue(puffs[0] > 0);
        assertTrue(far[0] <= 3 + 1e-3, "no drop past the wall: " + far[0]);
    }

    @Test void waterEndsItWithNoFire() {
        var sim = new FireStreamDrops(7);
        int[] puffs = new int[1];
        for (int i = 0; i < 60; i++) {
            sim.source(1, FireStreamDrops.NAPALM, false, NAPALM, Vec3d.ZERO, new Vec3d(0, 0, 1), true);
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return b.z() > 2; }
                public void puff(int f, Vec3d at, int count, Vec3d v, float day) { if (at.z() > 2.2) puffs[0]++; }
            });
        }
        assertEquals(0, puffs[0]);
    }
}
