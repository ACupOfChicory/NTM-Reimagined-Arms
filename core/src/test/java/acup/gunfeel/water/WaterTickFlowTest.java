package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import acup.gunfeel.host.NtmBullets;
import acup.gunfeel.host.WaterShots;

// WaterTickBase's tick on fake ports: what it asks the version, in what order, and what it does to the bullet's
// state. The same reads against the old 26.2 class: WaterTick26Test.chainsAsBefore
class WaterTickFlowTest {
    record P(double x, double y, double z) {
    }

    record Hit(P at, int face, boolean miss) {
    }

    static final class Bullet implements LiquidBullet {
        double f = 1, opened;
        int skips;
        boolean stopped, met, removed;
        LiquidPath.Result tick;
        WaterClass cls = WaterClass.of("ammo_test_bullet", false, 1, 0, 0, 3, false);

        @Override public double gunfeel$waterF() { return f; }
        @Override public void gunfeel$waterF(double f) { this.f = f; }
        @Override public int gunfeel$waterSkips() { return skips; }
        @Override public void gunfeel$waterSkips(int skips) { this.skips = skips; }
        @Override public boolean gunfeel$waterStopped() { return stopped; }
        @Override public void gunfeel$waterStopped(boolean stopped) { this.stopped = stopped; }
        @Override public boolean gunfeel$waterMet() { return met; }
        @Override public void gunfeel$waterMet(boolean met) { this.met = met; }
        @Override public LiquidPath.Result gunfeel$waterTick() { return tick; }
        @Override public void gunfeel$waterTick(LiquidPath.Result tick) { this.tick = tick; }
        @Override public WaterClass gunfeel$waterClass() { return cls; }
        @Override public WaterClass.Expansion gunfeel$waterExpansion() { return null; }
        @Override public double gunfeel$waterOpened() { return opened; }
        @Override public void gunfeel$waterOpened(double opened) { this.opened = opened; }
    }

    // water below y = 64, air above
    static final LiquidPath.Fluids SEA = new LiquidPath.Fluids() {
        @Override public LiquidPath.Cell at(int x, int y, int z) {
            return y < 64 ? new LiquidPath.Cell(LiquidEvents.Liquid.WATER, 1F, false) : null;
        }

        @Override public Vec3d flow(int x, int y, int z) {
            return new Vec3d(0, 0, 0);
        }
    };
    static final LiquidPath.Fluids AIR = new LiquidPath.Fluids() {
        @Override public LiquidPath.Cell at(int x, int y, int z) { return null; }
        @Override public Vec3d flow(int x, int y, int z) { return new Vec3d(0, 0, 0); }
    };

    // the ports: every call written down by name; an answer per name, none = the test did not expect it
    final List<String> calls = new ArrayList<>();
    final Map<String, Function<Object[], Object>> answers = new HashMap<>();

    @SuppressWarnings("unchecked")
    <T> T port(Class<T> type) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, m, args) -> {
            calls.add(m.getName());
            Function<Object[], Object> a = answers.get(m.getName());
            if (a == null) throw new AssertionError("unexpected " + m.getName());
            return a.apply(args == null ? new Object[0] : args);
        });
    }

    final NtmBullets b = port(NtmBullets.class);
    final WaterShots ws = port(WaterShots.class);

    void answer(String name, Function<Object[], Object> a) {
        answers.put(name, a);
    }

    void common(Object level, LiquidPath.Fluids fluids, WaterClass.Fuze fuze) {
        answer("id", a -> 7);
        answer("config", a -> "config");
        answer("fuze", a -> fuze);
        answer("liquids", a -> {
            assertSame(level, a[0]);
            return fluids;
        });
        answer("of", a -> {
            P p = (P) a[0];
            return new Vec3d(p.x(), p.y(), p.z());
        });
        answer("point", a -> new P((double) a[0], (double) a[1], (double) a[2]));
    }

    @Test
    void stoppedBulletSinksWithoutPath() {
        Bullet bullet = new Bullet();
        bullet.stopped = true;
        bullet.tick = LiquidPath.trace(AIR, new Vec3d(0, 70, 0), new Vec3d(1, 70, 0), 1, bullet.cls, null, 0, 0, 1, LiquidPath.Settings.DEFAULT, null);
        P to = new P(1, 2, 3);
        assertSame(to, WaterTickBase.pathOf(bullet, "level", new P(0, 0, 0), to, b, ws));
        assertNull(bullet.tick);
        assertEquals(List.of(), calls);
    }

    @Test
    void airPathAsksInTheOldOrderAndKeepsNothing() {
        Bullet bullet = new Bullet();
        common("level", AIR, WaterClass.Fuze.NONE);
        List<Object> points = new ArrayList<>();
        answer("of", a -> {
            points.add(a[0]);
            P p = (P) a[0];
            return new Vec3d(p.x(), p.y(), p.z());
        });
        P from = new P(0, 70, 0), to = new P(10, 70, 0);
        assertSame(to, WaterTickBase.pathOf(bullet, "level", from, to, b, ws));
        assertNull(bullet.tick);
        assertEquals(List.of("id", "config", "fuze", "liquids", "of", "of"), calls);
        assertEquals(List.of(from, to), points);
    }

    @Test
    void cutPathEndsAtOnePointMobsGetTheSame() {
        Bullet bullet = new Bullet();
        common("level", SEA, WaterClass.Fuze.NONE);
        P to = new P(40, 60, 0.5);
        Object end = WaterTickBase.pathOf(bullet, "level", new P(0, 60, 0.5), to, b, ws);
        LiquidPath.Result r = bullet.tick;
        assertNotNull(r);
        assertTrue(r.cut(), "40 blocks of water stop a bullet");
        assertNotSame(to, end);
        assertSame(r.versionEnd, end);
        assertEquals(new P(r.end().x(), r.end().y(), r.end().z()), end);
        assertEquals(List.of("id", "config", "fuze", "liquids", "of", "of", "point"), calls);
        // mobs: not past the end; a nearer `to` stays; the null `to` fails as the old to.x did
        assertSame(end, WaterTickBase.mobsToOf(bullet, to.x(), to.y(), to.z(), to));
        P near = new P(0.25, 60, 0.5);
        assertSame(near, WaterTickBase.mobsToOf(bullet, near.x(), near.y(), near.z(), near));
        assertThrows(NullPointerException.class, () -> WaterTickBase.mobsToOf(bullet, 0, 0, 0, null));
        bullet.tick = null;
        assertNull(WaterTickBase.mobsToOf(bullet, 0, 0, 0, null));
        assertSame(to, WaterTickBase.mobsToOf("not a bullet", 0, 0, 0, to));
    }

    // lava stops a bullet at once: an event, no water on the path; the tick is kept and cut there
    @Test
    void lavaKeepsTheTickWithNoWater() {
        Bullet bullet = new Bullet();
        LiquidPath.Fluids lava = new LiquidPath.Fluids() {
            @Override public LiquidPath.Cell at(int x, int y, int z) {
                return y < 64 ? new LiquidPath.Cell(LiquidEvents.Liquid.LAVA, 1F, false) : null;
            }

            @Override public Vec3d flow(int x, int y, int z) { return new Vec3d(0, 0, 0); }
        };
        common("level", lava, WaterClass.Fuze.NONE);
        P to = new P(0.5, 58, 0.5);
        Object end = WaterTickBase.pathOf(bullet, "level", new P(0.5, 66, 0.5), to, b, ws);
        LiquidPath.Result r = bullet.tick;
        assertNotNull(r);
        assertFalse(r.events.isEmpty());
        assertTrue(r.water <= 0, "no water: " + r.water);
        assertTrue(r.cut());
        assertSame(r.versionEnd, end);
    }

    @Test
    void sinkingAsksGravityThenMotionThenMoves() {
        // vy -0.02 with g under MIN_G: -0.026, inside the clamp (sinkVy shows)
        answer("gravity", a -> 0.004);
        answer("motionY", a -> -0.02);
        List<Double> moved = new ArrayList<>();
        answer("move", a -> {
            moved.addAll(List.of((Double) a[1], (Double) a[2], (Double) a[3]));
            return null;
        });
        WaterTickBase.sinkOf("bullet", b);
        assertEquals(List.of("gravity", "motionY", "move"), calls);
        assertEquals(List.of(0.0, WaterTickBase.sinkSpeed(WaterTickBase.sinkVy(0.004, -0.02)), 0.0), moved);
        assertEquals(-0.026, moved.get(1), 1e-12);
    }

    @Test
    void endWithoutPathSinksAStoppedBulletOnly() {
        Bullet bullet = new Bullet();
        answer("removed", a -> false);
        WaterTickBase.endOf(bullet, b, ws);
        assertEquals(List.of(), calls);
        bullet.stopped = true;
        answer("gravity", a -> 0.0);
        answer("motionY", a -> 0.0);
        answer("move", a -> null);
        WaterTickBase.endOf(bullet, b, ws);
        assertEquals(List.of("removed", "gravity", "motionY", "move"), calls);
        calls.clear();
        answer("removed", a -> true);
        WaterTickBase.endOf(bullet, b, ws);
        assertEquals(List.of("removed"), calls);
    }

    // a bullet stopped in water on the server: damage to the new f, effects once, put where it stopped, then gone or,
    // with an impact fuze, still
    @Test
    void endStopsTheBullet() {
        for (WaterClass.Fuze fuze : new WaterClass.Fuze[] {WaterClass.Fuze.NONE, WaterClass.Fuze.IMPACT}) {
            calls.clear();
            Bullet bullet = new Bullet();
            common("level", SEA, fuze);
            WaterTickBase.pathOf(bullet, "level", new P(0, 60, 0.5), new P(40, 60, 0.5), b, ws);
            LiquidPath.Result r = bullet.tick;
            assertNotNull(r.stop, "stopped in 40 blocks of water");
            calls.clear();
            answer("level", a -> "level");
            answer("clientLevel", a -> false);
            answer("removed", a -> false);
            List<Float> scaled = new ArrayList<>();
            answer("scaleDamage", a -> {
                scaled.add((Float) a[1]);
                return null;
            });
            answer("effects", a -> {
                assertSame(r, a[2]);
                return null;
            });
            List<Double> at = new ArrayList<>();
            answer("setPos", a -> {
                at.addAll(List.of((Double) a[1], (Double) a[2], (Double) a[3]));
                return null;
            });
            answer("discard", a -> null);
            answer("stopMotion", a -> null);
            double f0 = r.startF();
            WaterTickBase.endOf(bullet, b, ws);
            assertTrue(bullet.met);
            assertEquals(r.f, bullet.f);
            assertEquals(r.f, r.unit);
            assertEquals(List.of(WaterTickBase.damageMult(f0, r.f)), scaled);
            assertEquals(List.of(r.stop.x(), r.stop.y(), r.stop.z()), at);
            assertTrue(bullet.stopped);
            String last = fuze.any() ? "stopMotion" : "discard";
            // TestLog.server is off in core's tests: no id, no point for the log
            assertEquals(List.of("level", "clientLevel", "scaleDamage", "effects", "removed", "setPos", "config", "fuze", last), calls);
        }
    }

    // the client: no damage scaled, the rest the same
    @Test
    void endOnTheClientLeavesDamage() {
        Bullet bullet = new Bullet();
        common("level", SEA, WaterClass.Fuze.NONE);
        WaterTickBase.pathOf(bullet, "level", new P(0, 60, 0.5), new P(40, 60, 0.5), b, ws);
        calls.clear();
        answer("level", a -> "level");
        answer("clientLevel", a -> true);
        answer("removed", a -> true);
        answer("effects", a -> null);
        WaterTickBase.endOf(bullet, b, ws);
        assertEquals(List.of("level", "clientLevel", "effects", "removed"), calls);
    }

    @Test
    void blocksCutThePathAtTheBlockAndAddItsBottom() {
        Bullet bullet = new Bullet();
        common("level", SEA, WaterClass.Fuze.NONE);
        // 2 blocks of air, then water from x = 2 (a wall of water: the sea under y = 64 seen from above)
        WaterTickBase.pathOf(bullet, "level", new P(0, 66, 0.5), new P(0, 58, 0.5), b, ws);
        LiquidPath.Result r = bullet.tick;
        assertNotNull(r);
        calls.clear();
        answer("miss", a -> ((Hit) a[0]).miss());
        answer("location", a -> ((Hit) a[0]).at());
        answer("face", a -> ((Hit) a[0]).face());
        Hit miss = new Hit(new P(0, 58, 0.5), 1, true);
        assertSame(miss, WaterTickBase.blocksOf(bullet, miss, b, ws));
        assertEquals(List.of("config", "fuze", "miss"), calls);
        assertTrue(Double.isNaN(r.blockT));
        calls.clear();
        // the floor at y = 62: what lies under it does not happen, and its bottom is an event
        Hit floor = new Hit(new P(0, 62, 0.5), 1, false);
        int before = r.events.size();
        assertSame(floor, WaterTickBase.blocksOf(bullet, floor, b, ws));
        double t = r.t(new Vec3d(0, 62, 0.5));
        assertEquals(t, r.blockT);
        for (LiquidEvents.Hit e : r.events.subList(0, r.events.size() - 1)) assertTrue(r.t(e.at()) <= t + 1e-7, e.toString());
        assertTrue(r.events.size() <= before + 1);
        assertEquals(List.of("config", "fuze", "miss", "location", "of", "location", "of", "face"), calls);
    }

    // an impact fuze from the air: the surface's hit, made by the version, is what NTM gets and what surfaceHit knows
    @Test
    void fuzeGoesOffOnTheSurface() {
        Bullet bullet = new Bullet();
        common("level", SEA, WaterClass.Fuze.IMPACT);
        WaterTickBase.pathOf(bullet, "level", new P(0.5, 66, 0.5), new P(0.5, 58, 0.5), b, ws);
        LiquidPath.Result r = bullet.tick;
        assertNotNull(r);
        calls.clear();
        answer("miss", a -> ((Hit) a[0]).miss());
        answer("location", a -> ((Hit) a[0]).at());
        List<Object[]> made = new ArrayList<>();
        answer("blockHit", a -> {
            made.add(a);
            return new Hit(new P((double) a[0], (double) a[1], (double) a[2]), (int) a[3], false);
        });
        Hit miss = new Hit(new P(0.5, 58, 0.5), 1, true);
        Object got = WaterTickBase.blocksOf(bullet, miss, b, ws);
        assertNotSame(miss, got);
        assertSame(got, r.fuzeHit);
        assertTrue(WaterTickBase.surfaceHitOf(bullet, got));
        assertFalse(WaterTickBase.surfaceHitOf(bullet, miss));
        assertFalse(WaterTickBase.surfaceHitOf("not a bullet", got));
        assertEquals(1, made.size());
        assertEquals(64.0, (double) made.get(0)[1], 1e-9, "on the surface");
        assertEquals(List.of(0, 63, 0), List.of(made.get(0)[4], made.get(0)[5], made.get(0)[6]));
        // the fuze's own hit is cut at (its location), not added a bottom
        assertEquals(List.of("config", "fuze", "miss", "blockHit", "location", "of"), calls);
    }

    @Test
    void kIsOneWithoutAPathOrPoint() {
        Bullet bullet = new Bullet();
        assertEquals(1F, WaterTickBase.kAt(bullet, null, ws));
        assertEquals(1F, WaterTickBase.kAt(bullet, new P(0, 0, 0), ws));
        assertEquals(1F, WaterTickBase.kAt("not a bullet", new P(0, 0, 0), ws));
        assertEquals(List.of(), calls);
    }

    // an explosive water stopped goes down the same on both NTMs: one step slower than SINK, never past it. On the one
    // that falls before it moves its own gravity is off meanwhile (MixinBulletServer), and nothing is added to SINK
    @Test
    void sinksAlikeOnBothNtms() {
        for (double g : new double[] {0, 0.004, 0.02, 0.035}) {
            double[] vy = new double[2], y = new double[2];
            for (int t = 0; t < 12; t++) {
                for (var ntm : acup.gunfeel.BulletMotion.values()) {
                    int i = ntm.ordinal();
                    y[i] += vy[i];
                    if (ntm == acup.gunfeel.BulletMotion.HEADING) vy[i] -= g;
                    answer("gravity", a -> g);
                    answer("motionY", a -> vy[i]);
                    answer("move", a -> {
                        vy[i] = (double) a[2];
                        return null;
                    });
                    WaterTickBase.sinkOf(new Bullet(), b, ntm);
                    assertTrue(vy[i] < 0 && vy[i] >= -WaterTickBase.SINK, ntm + " " + vy[i]);
                }
                assertEquals(y[0], y[1], 1e-12, "gravity " + g + ", tick " + t);
            }
        }
    }
}
