package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

// AiGunnerBase.look and track: the version's aim and track as they were (AiGunner), on the gunner's numbers.
class AiGunnerTrackTest {
    private final double[] eye = {0.5, 1.62, 0.5};
    private double mx = 0.5, mz = 0.5;

    private final class Gunner extends AiGunnerBase {
        Gunner() {
            super(body(), new AiAmmo(0));
        }

        @Override boolean swims() { throw new AssertionError(); }
        @Override boolean lobsOnly() { throw new AssertionError(); }
        @Override void traceLine(boolean shoot, boolean friend) { throw new AssertionError(); }
        @Override void countSuppressHold() { throw new AssertionError(); }
        @Override boolean recoilLying() { throw new AssertionError(); }
        @Override void leanEye(double[] out) { System.arraycopy(eye, 0, out, 0, 3); }
        @Override float @Nullable [] rubberDrift() { throw new AssertionError(); }
        @Override boolean proneBlocks() { throw new AssertionError(); }
        @Override double bulletSpeed() { return 3.7; }
    }

    private Body body() {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, args) -> switch (m.getName()) {
            case "x" -> mx;
            case "z" -> mz;
            case "hashCode" -> System.identityHashCode(p);
            case "equals" -> p == args[0];
            case "random" -> Proxy.newProxyInstance(acup.gunfeel.GameRandom.class.getClassLoader(), new Class<?>[] {acup.gunfeel.GameRandom.class},
                    (q, n, b) -> { throw new AssertionError("no draw"); });
            default -> throw new AssertionError(m.getName());
        });
    }

    // the former AiGunner.track, word for word on its own sight (Vec3's distanceTo and add as the game's)
    private final AiAim formerSight = new AiAim();
    private boolean formerTracking;
    private int formerTracked = Integer.MIN_VALUE;

    private double[] former(int id, double cx, double cy, double cz, double up, long tick) {
        AiSkill skill = AiSkill.current();
        if (!formerTracking || id != formerTracked) formerSight.retarget();
        formerTracking = true;
        formerTracked = id;
        formerSight.see(id, cx, cy, cz, tick, skill, mx, mz);
        double dx = eye[0] - cx, dy = eye[1] - cy, dz = eye[2] - cz;
        double flight = AiGunnerBase.LEAVES + Math.sqrt(dx * dx + dy * dy + dz * dz) / 3.7;
        double[] at = formerSight.lead(tick, skill, flight) ? new double[] {formerSight.spotX, formerSight.spotY, formerSight.spotZ} : new double[] {cx, cy, cz};
        return new double[] {at[0] + 0, at[1] + up, at[2] + 0};
    }

    @Test
    void trackAimsWhereTheFormerDidAndLookLetsGo() {
        Gunner g = new Gunner();
        for (long t = 0; t < 60; t++) {
            int id = t < 30 ? 4 : 9;
            double cx = 12 + 0.31 * t + (t % 7 == 0 ? 0.4 : 0), cy = 1.3 + 0.02 * t, cz = -3 + Math.sin(t * 0.4) * 2;
            double up = t % 3 == 0 ? 0.6 : 0;
            mx = 0.5 + 0.05 * t;
            g.track(id, cx, cy, cz, up, 0.25, t);
            double[] want = former(id, cx, cy, cz, up, t);
            assertTrue(g.hasAim);
            assertTrue(g.tracking);
            assertEquals(id, g.tracked);
            assertEquals(0.25, g.halfHeight);
            assertEquals(Double.doubleToRawLongBits(want[0]), Double.doubleToRawLongBits(g.aimX), "x at " + t);
            assertEquals(Double.doubleToRawLongBits(want[1]), Double.doubleToRawLongBits(g.aimY), "y at " + t);
            assertEquals(Double.doubleToRawLongBits(want[2]), Double.doubleToRawLongBits(g.aimZ), "z at " + t);
        }
        g.look(true, 1, 2, 3);
        assertFalse(g.tracking);
        assertEquals(AiAim.HALF_HEIGHT, g.halfHeight);
        assertEquals(2, g.aimY);
        g.look(false, 0, 0, 0);
        assertFalse(g.hasAim);
    }

    @Test
    void aShotCountsOnceATick() {
        Gunner g = new Gunner();
        assertEquals(Long.MIN_VALUE, g.shotTick());
        assertTrue(g.shotOnce(5));
        assertFalse(g.shotOnce(5));
        assertTrue(g.shotOnce(6));
        assertEquals(6, g.shotTick());
        assertEquals(2, g.fresh);
    }
}
