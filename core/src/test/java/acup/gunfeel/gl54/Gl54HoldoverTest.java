package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import acup.gunfeel.BulletMotion;

/** The GL-54's sight against the flight it is for: the grenade fired as it says, flown by each NTM's own tick. */
class Gl54HoldoverTest {
    private static final double V = Gl54Ballistics.SPEED, G = Gl54Ballistics.GRAVITY;

    /** the grenade's height over the barrel as it goes by {@code distance} blocks out, by NTM's tick */
    private static double passes(BulletMotion ntm, double angle, double distance) {
        double x = 0, y = 0, mx = Math.cos(angle), my = Math.sin(angle);
        if (ntm == BulletMotion.SPEED) {
            mx *= V;
            my *= V;
        }
        for (int t = 0; t < Gl54Ballistics.TICKS; t++) {
            double dx, dy;
            if (ntm == BulletMotion.HEADING) { // EntityThrowableNT.tick: the heading times the speed, then the gravity
                dx = mx * V;
                dy = my * V;
                my -= G;
            } else { // ThrowableProjectile.tick: the gravity (config's times the speed), then the speed as it is
                my -= G * V;
                dx = mx;
                dy = my;
            }
            if (x + dx >= distance) return y + dy * (distance - x) / dx;
            x += dx;
            y += dy;
        }
        throw new AssertionError("gone before " + distance);
    }

    private static BulletMotion other(BulletMotion ntm) {
        return ntm == BulletMotion.SPEED ? BulletMotion.HEADING : BulletMotion.SPEED;
    }

    @Test
    void theGrenadeGoesThroughThePointAimedAt() {
        for (BulletMotion ntm : BulletMotion.values()) for (double d : new double[] {50, 100}) for (double h : new double[] {-10, 0, 10}) {
            var aim = Gl54Ballistics.elevation(ntm, d, h, V, G, 1);
            assertTrue(aim.reachable());
            assertEquals(h, passes(ntm, aim.angle(), d), 1e-6, ntm + ", " + d + " blocks, " + h + " up");
            // by the other NTM's sums it goes by a quarter of a block off at 50 and half a block at 100
            assertEquals(d / 100 * 0.52, Math.abs(passes(other(ntm), aim.angle(), d) - h), 0.06, ntm + ", " + d + " blocks, " + h + " up");
        }
    }

    @Test
    void theHoldoverOnLevelGroundToo() {
        for (BulletMotion ntm : BulletMotion.values()) for (double d : new double[] {3, 50, 100}) {
            var aim = Gl54Ballistics.holdover(ntm, d, V, G, 1);
            assertTrue(aim.reachable());
            // so near that the flat shot has not begun to fall it needs no raise, where the bullet moves first
            if (ntm == BulletMotion.HEADING && d == 3) assertEquals(0, aim.angle());
            else assertEquals(0, passes(ntm, aim.angle(), d), 1e-6, ntm + ", " + d + " blocks");
        }
    }
}
