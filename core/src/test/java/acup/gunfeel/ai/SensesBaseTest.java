package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ModelBox;
import acup.gunfeel.host.Body;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;

// A look off the game (SensesBase): its range and the same place, its field of view and one close at its back, the
// three parts in their order (the chest first when it wants only whether it sees), a wall, smoke past 3, and the time
// to notice: the distance, its back, one creeping, one looked for, lying, running.
class SensesBaseTest {
    static final AiProfile P = SensesTest.P;

    /** a body for a look: where it is, how tall, its eye 1.6 up, the way it looks; upright, still, no lean */
    static final class Fake {
        double x, y, z, h = 1.8, w = 0.3, vx = 1, vy, vz, sx, sz;
        boolean player, lying, crouching, sprinting;

        Fake(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        Body body() {
            return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
                case "living" -> true;
                case "x" -> x;
                case "y" -> y;
                case "z" -> z;
                case "bbHeight" -> (float) h;
                case "player" -> player;
                case "lying" -> lying;
                case "crouching" -> crouching;
                case "sprinting" -> sprinting;
                case "eye" -> put((double[]) a[0], x, y + 1.6, z);
                case "view" -> put((double[]) a[1], vx, vy, vz);
                case "lastSpeed" -> put((double[]) a[0], sx, 0, sz);
                case "box" -> {
                    double[] o = (double[]) a[0];
                    o[0] = x - w;
                    o[1] = y;
                    o[2] = z - w;
                    o[3] = x + w;
                    o[4] = y + h;
                    o[5] = z + w;
                    yield null;
                }
                default -> throw new AssertionError(m.getName());
            });
        }

        private static Object put(double[] o, double x, double y, double z) {
            o[0] = x;
            o[1] = y;
            o[2] = z;
            return null;
        }
    }

    /** nobody leans */
    static final AiLeanBase.Staff UPRIGHT = new AiLeanBase.Staff() {
        @Override public LeanPose pose(Body body) {
            return new LeanPose() {
                @Override public byte stance() { return Stance.STAND; }
                @Override public byte lean() { return 0; }
                @Override public byte prevLean() { return 0; }
                @Override public int leanTick() { return 0; }
            };
        }
        @Override public long gameTime(Body body) { return 0; }
        @Override public boolean hitsEnabled() { return false; }
        @Override public long caught(Object level, Body body) { throw new AssertionError(); }
        @Override public void forget(Object level, Body body, long put) { throw new AssertionError(); }
        @Override public void put(Object level, Body body, float yaw, List<ModelBox> boxes) { throw new AssertionError(); }
    };

    /** smoke this thick on every line (none at all: empty) */
    static final class Smoke extends SmokeCloudSet<SmokeCloud> {
        final float depth;
        final boolean empty;

        Smoke(float depth, boolean empty) {
            super(c -> null);
            this.depth = depth;
            this.empty = empty;
        }

        @Override public boolean isEmpty() { return empty; }
        @Override public float opticalDepth(double fx, double fy, double fz, double tx, double ty, double tz) { return depth; }
    }

    private static int look(SensesTest.Blocks b, @Nullable Smoke smoke, Fake mob, Fake target, boolean whole, boolean primed) {
        return SensesBase.look(b, smoke, UPRIGHT, mob.body(), target.body(), P, whole, primed);
    }

    @Test
    void straightAheadAllThreePartsInTheTimeForItsDistance() {
        SensesTest.Blocks b = new SensesTest.Blocks();
        long rays = SensesBase.rays;
        // 10 blocks ahead: 8 + round(4 · 10.01 / 16) = 11 ticks
        assertEquals(11, look(b, null, new Fake(0, 64, 0), new Fake(10, 64, 0), true, false));
        assertEquals(SensesBase.WHOLE, SensesBase.parts);
        assertEquals(3, SensesBase.rays - rays);
        rays = SensesBase.rays;
        assertEquals(11, look(b, null, new Fake(0, 64, 0), new Fake(10, 64, 0), false, false));
        assertEquals(SensesBase.CHEST, SensesBase.parts, "only whether it sees: the chest first, then no more");
        assertEquals(1, SensesBase.rays - rays);
    }

    @Test
    void aWallHidesThePartsBehindItTheChestTriedFirst() {
        SensesTest.Blocks b = new SensesTest.Blocks();
        // a block before its legs only
        b.put(5, 64, 0, SensesTest.STONE);
        assertEquals(11, look(b, null, new Fake(0, 64, 0), new Fake(10, 64, 0), true, false));
        assertEquals(SensesBase.HEAD | SensesBase.CHEST, SensesBase.parts);
        long rays = SensesBase.rays;
        look(b, null, new Fake(0, 64, 0), new Fake(10, 64, 0), false, false);
        assertEquals(SensesBase.CHEST, SensesBase.parts);
        assertEquals(1, SensesBase.rays - rays);
        // a block before its head and chest: the legs, after both are tried
        SensesTest.Blocks high = new SensesTest.Blocks();
        high.put(5, 65, 0, SensesTest.STONE);
        rays = SensesBase.rays;
        assertEquals(11, look(high, null, new Fake(0, 64, 0), new Fake(10, 64, 0), false, false));
        assertEquals(SensesBase.LEGS, SensesBase.parts);
        assertEquals(3, SensesBase.rays - rays);
        // all hidden: not seen, the parts left as the last look that saw
        high.put(5, 64, 0, SensesTest.STONE);
        assertEquals(-1, look(high, null, new Fake(0, 64, 0), new Fake(10, 64, 0), true, false));
        assertEquals(SensesBase.LEGS, SensesBase.parts);
    }

    @Test
    void outOfRangeNotSeenTheSamePlaceAtOnce() {
        SensesTest.Blocks b = new SensesTest.Blocks();
        SensesBase.parts = SensesBase.HEAD;
        long rays = SensesBase.rays;
        assertEquals(-1, look(b, null, new Fake(0, 64, 0), new Fake(100, 64, 0), true, false));
        assertEquals(SensesBase.WHOLE, SensesBase.parts);
        assertEquals(0, SensesBase.rays - rays);
        // its middle at the eye
        assertEquals(P.reaction(), look(b, null, new Fake(0, 64, 0), new Fake(0, 65.6 - 1.08, 0), true, false));
    }

    @Test
    void behindItsBackOnlyOneCloseAndSlower() {
        SensesTest.Blocks b = new SensesTest.Blocks();
        Fake mob = new Fake(0, 64, 0);
        mob.vx = -1;
        long rays = SensesBase.rays;
        assertEquals(-1, look(b, null, mob, new Fake(10, 64, 0), true, false));
        assertEquals(0, SensesBase.rays - rays, "out of its field of view: no ray");
        // 2 blocks behind (boxes 1.4 apart): ceil(9 · BEHIND)
        mob.vx = 1;
        assertEquals(14, look(b, null, mob, new Fake(-2, 64, 0), true, false));
        // a player crouching still there: ceil(9 · CREEPING), then crouching's 1.3
        Fake creeper = new Fake(-2, 64, 0);
        creeper.player = true;
        creeper.crouching = true;
        assertEquals(36, look(b, null, mob, creeper, true, false));
        // ... moving: not creeping
        creeper.sx = 0.05;
        assertEquals(19, look(b, null, mob, creeper, true, false), "ceil(14 · 1.3)");
        // boxes NEAR apart exactly (half widths 0.25): still near
        Fake narrow = new Fake(0, 64, 0), back = new Fake(-2, 64, 0);
        narrow.w = 0.25;
        back.w = 0.25;
        assertEquals(14, look(b, null, narrow, back, true, false));
        back.x = Math.nextDown(-2.0);
        assertEquals(-1, look(b, null, narrow, back, true, false), "a hair past NEAR: not near");
        // 2.2 behind: boxes 1.6 apart, not seen
        assertEquals(-1, look(b, null, mob, new Fake(-2.2, 64, 0), true, false));
    }

    @Test
    void oneLookedForSoonerButNotAtOnce() {
        SensesTest.Blocks b = new SensesTest.Blocks();
        // 10 ahead: round(11 · 0.5) = 6
        assertEquals(6, look(b, null, new Fake(0, 64, 0), new Fake(10, 64, 0), true, true));
        // 1.9 ahead: round(8 · 0.5) = 4, PRIMED_MIN at least
        assertEquals(SensesBase.PRIMED_MIN, look(b, null, new Fake(0, 64, 0), new Fake(1.9, 64, 0), true, true));
    }

    @Test
    void lyingCrouchingRunningAsItsBearing() {
        SensesTest.Blocks b = new SensesTest.Blocks();
        Fake t = new Fake(10, 64, 0);
        t.lying = true;
        assertEquals(20, look(b, null, new Fake(0, 64, 0), t, true, false), "ceil(11 · 1.75)");
        t.crouching = true;
        assertEquals(20, look(b, null, new Fake(0, 64, 0), t, true, false), "lying is asked first");
        t.lying = false;
        assertEquals(15, look(b, null, new Fake(0, 64, 0), t, true, false), "ceil(11 · 1.3)");
        t.crouching = false;
        t.sprinting = true;
        assertEquals(9, look(b, null, new Fake(0, 64, 0), t, true, false), "ceil(11 · 0.75)");
        t.sprinting = false;
        t.sx = 0.26;
        assertEquals(9, look(b, null, new Fake(0, 64, 0), t, true, false), "faster than RUN_PACE");
        t.sx = 0.25;
        assertEquals(11, look(b, null, new Fake(0, 64, 0), t, true, false), "RUN_PACE itself is no run");
    }

    @Test
    void smokePastThreeHides() {
        SensesTest.Blocks b = new SensesTest.Blocks();
        assertEquals(11, look(b, new Smoke(3F, false), new Fake(0, 64, 0), new Fake(10, 64, 0), true, false), "3 itself lets it through");
        assertEquals(-1, look(b, new Smoke(Math.nextUp(3F), false), new Fake(0, 64, 0), new Fake(10, 64, 0), true, false));
        assertEquals(11, look(b, new Smoke(50F, true), new Fake(0, 64, 0), new Fake(10, 64, 0), true, false), "an empty set is not asked");
        assertTrue(SensesBase.clearLine(b, null, 0, 65.6, 0, 10, 65, 0));
        assertTrue(SensesBase.clearLine(b, new Smoke(3F, false), 0, 65.6, 0, 10, 65, 0));
        assertFalse(SensesBase.clearLine(b, new Smoke(3.5F, false), 0, 65.6, 0, 10, 65, 0));
        b.put(5, 65, 0, SensesTest.STONE);
        assertFalse(SensesBase.clearLine(b, null, 0, 65.6, 0, 10, 65, 0));
    }
}
