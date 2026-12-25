package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** The motion of NTM's bullet under the two NTMs (BulletMotion), against their ticks written out here. */
class BulletMotionTest {
    private static final Vec3d AIM = new Vec3d(0.6, 0.48, -0.64);

    private static void same(Vec3d a, Vec3d b) {
        assertEquals(0, a.distanceTo(b), 1e-12, a + " and " + b);
    }

    @Test
    void withoutAVersionItIsTheHeading() {
        assertSame(BulletMotion.HEADING, BulletMotion.ntm());
    }

    @Test
    void theHeadingAndTheSpeedComeBackFromTheMotion() {
        for (BulletMotion ntm : BulletMotion.values()) for (double mult : new double[] {0.3, 2, 16, 75}) {
            Vec3d motion = ntm.motion(AIM, mult);
            same(AIM, ntm.heading(motion, mult, Vec3d.ZERO));
            same(AIM.scale(mult), ntm.perTick(motion, mult));
            assertEquals(AIM.y() * mult, ntm.perTick(motion.y(), mult), 1e-12);
        }
        assertEquals(AIM, BulletMotion.HEADING.motion(AIM, 16));
        assertEquals(AIM.scale(16), BulletMotion.SPEED.motion(AIM, 16));
    }

    // the mod's bulletSpeed, the rest of a tick after a ricochet, water: the speed changes, the way does not
    @Test
    void aChangeOfSpeedKeepsTheHeading() {
        for (BulletMotion ntm : BulletMotion.values()) {
            Vec3d motion = ntm.motion(AIM, 10);
            double was = 10;
            for (double now : new double[] {16, 16 * 0.37, 16 * 0.37 * 0.2, 16}) {
                motion = ntm.changed(motion, was, now, Vec3d.ZERO);
                same(AIM, ntm.heading(motion, now, Vec3d.ZERO));
                same(AIM.scale(now), ntm.perTick(motion, now));
                was = now;
            }
        }
        // the mistake it is there for: the motion left as it was
        Vec3d left = BulletMotion.SPEED.motion(AIM, 10);
        assertEquals(10, BulletMotion.SPEED.perTick(left, 16).length(), 1e-12);
        assertEquals(10 / 16.0, BulletMotion.SPEED.heading(left, 16, Vec3d.ZERO).length(), 1e-12);
    }

    // a rocket leaves the tube at no speed and gains it on the way (NTM's own: 0.4 a tick, up to 7)
    @Test
    void aBulletAtRestKeepsTheHeadingItWasGiven() {
        for (BulletMotion ntm : BulletMotion.values()) {
            Vec3d motion = ntm.motion(AIM, 0), last = AIM;
            double speed = 0;
            for (int t = 0; t < 20; t++) {
                last = ntm.heading(motion, speed, last);
                double now = speed < 7 ? speed + 0.4 : speed;
                motion = ntm.changed(motion, speed, now, last);
                speed = now;
                same(AIM.scale(speed), ntm.perTick(motion, speed));
            }
        }
    }

    // from any tick on: the move as NTM makes it is the plain steps from nextMove
    @Test
    void theFlightIsPlainStepsFromTheNextMove() {
        double mult = 4.7, gravity = 0.0245 / 4.7, fall = gravity * mult;
        for (BulletMotion ntm : BulletMotion.values()) for (int seen : new int[] {0, 1, 7}) {
            double motion = ntm.motion(AIM, mult).y(), y = 0;
            double plainY = Double.NaN, plainV = Double.NaN;
            for (int t = 0; t < 60; t++) {
                if (t == seen) {
                    plainY = y;
                    plainV = ntm.nextMove(ntm.perTick(motion, mult), fall);
                }
                if (ntm == BulletMotion.HEADING) {
                    y += motion * mult;
                    motion -= gravity;
                } else {
                    motion -= gravity * mult;
                    y += motion;
                }
                if (t < seen) continue;
                plainY += plainV;
                plainV -= fall;
                assertEquals(y, plainY, 1e-9, ntm + ", tick " + t + " seen from " + seen);
            }
            // fallen by then: n(n - 1)/2 steps, or n(n + 1)/2
            int n = ntm == BulletMotion.HEADING ? 60 * 59 / 2 : 60 * 61 / 2;
            assertEquals(n * fall, AIM.y() * mult * 60 - y, 1e-9);
        }
    }
}
