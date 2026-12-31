package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * A bullet's flight with its ricochets (BulletRest) and a change of speed on the way (water) under the two NTMs, their
 * ticks written out here: the old one moves and then falls, the new one falls and then moves. Given the same first
 * move, the bullet is at the same place after every tick, and the clients are told one flight for both.
 */
class BulletMotionFlightTest {
    // blocks a tick; the fall a tick of a heading
    private static final double V = 16, G = 0.004;

    /** What MixinBulletServer does on either NTM. {@code told} false: the motion is not told of a change of its share. */
    private static final class Shot implements BulletRest.Bullet {
        final BulletMotion ntm;
        final BulletRest rest = new BulletRest();
        boolean told = true;
        double x, y = 40, f = 1;
        Vec3d motion, out;
        int bounced;

        Shot(BulletMotion ntm, Vec3d heading) {
            this.ntm = ntm;
            motion = ntm.motion(heading, speed());
            // the same first move: the new NTM takes the fall off it first
            if (ntm == BulletMotion.SPEED) motion = motion.add(0, G * V, 0);
        }

        double speed() {
            return V * f * rest.share();
        }

        void water(double now) {
            double was = speed();
            f = now;
            motion = ntm.changed(motion, was, speed(), Vec3d.ZERO);
        }

        @Override public void ntmarms$shared(double was, double now) {
            if (told) motion = ntm.changed(motion, V * f * was, V * f * now, Vec3d.ZERO);
        }

        @Override public void ntmarms$pass() {
            // the new NTM's gravity is off for the rest of a tick: the tick has fallen already
            if (ntm == BulletMotion.SPEED && !rest.goesOn()) motion = motion.add(0, -G * speed(), 0);
            Vec3d way = ntm.perTick(motion, speed());
            double k = way.y() < 0 && y + way.y() < 0 ? -y / way.y() : 2;
            if (k <= 1) {
                bounced++;
                x += way.x() * k;
                y = 0;
                motion = new Vec3d(motion.x(), -motion.y(), 0);
                rest.met(k, 1);
                out = ntm.heading(motion, speed(), Vec3d.ZERO);
            } else {
                x += way.x();
                y += way.y();
            }
            if (ntm == BulletMotion.HEADING) motion = motion.add(0, -G, 0);
        }

        @Override public boolean ntmarms$gone() { return false; }
        @Override public void ntmarms$stretch() {}
        @Override public void ntmarms$again() { motion = ntm.motion(out, speed()); }
        @Override public boolean ntmarms$waits() { return false; }
    }

    private static List<Double> fly(Shot s) {
        List<Double> at = new ArrayList<>();
        for (int t = 0; t < 60; t++) {
            s.rest.tick(s);
            // into water, deeper, and out through its surface again
            if (t == 20) s.water(0.6);
            if (t == 23) s.water(0.25);
            at.add(s.x);
            at.add(s.y);
        }
        return at;
    }

    @Test
    void oneFlightOnBothNtms() {
        for (double angle : new double[] {2, 7, 15, 40}) {
            Vec3d aim = new Vec3d(Math.cos(Math.toRadians(angle)), -Math.sin(Math.toRadians(angle)), 0);
            Shot old = new Shot(BulletMotion.HEADING, aim), now = new Shot(BulletMotion.SPEED, aim);
            List<Double> a = fly(old), b = fly(now);
            assertTrue(old.bounced > 0, "the case has a ricochet: " + angle);
            assertEquals(old.bounced, now.bounced);
            for (int i = 0; i < a.size(); i++) assertEquals(a.get(i), b.get(i), 1e-7, angle + " degrees, tick " + i / 2);
        }
    }

    // the mistake it is there for: the rest of a tick is short, and the bullet would keep that speed for good
    @Test
    void aShareNotToldSlowsTheBullet() {
        Vec3d aim = new Vec3d(0.8, -0.6, 0);
        Shot now = new Shot(BulletMotion.SPEED, aim), left = new Shot(BulletMotion.SPEED, aim);
        left.told = false;
        fly(now);
        fly(left);
        assertTrue(left.x < now.x * 0.9, left.x + " of " + now.x);
    }
}
