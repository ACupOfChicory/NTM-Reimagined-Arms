package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;

/**
 * A flame bullet's flight put back onto the server's places (FireShotFlight.seen) and its mob hit tested again (at):
 * the path's end not written past, the aim line's blocks clipped anew, a moved mob's hit both ends of the last step.
 * Its world: every way meets a block at its end (west face), the game's time 4, the mob met where the test puts it.
 */
class FireShotFlightTest {
    private Vec3d nextHit;

    private final FireShotFlight.World world = new FireShotFlight.World() {
        @Override
        public FireShotFlight.Block clip(Vec3d a, Vec3d b) {
            return new FireShotFlight.Block(b, 4);
        }

        @Override
        public boolean water(Vec3d p) {
            return false;
        }

        @Override
        public Vec3d meet(Vec3d a, Vec3d b, boolean first, int owner, FireShotFlight f) {
            return nextHit;
        }

        @Override
        public long time() {
            return 4;
        }
    };

    // first seen at 0 heading +x a block a tick, no fall, its path {@code points} long, at tick 0; over (its end known)
    private static FireShotFlight shot(int points) {
        var s = new FireShotFlight(0, 0, 0, 1, 0, 0, 1, 0, points - 1, 0);
        s.over = true;
        return s;
    }

    @Test
    void correctionToLastGasPointEndsWithoutWritingPastPath() {
        var s = shot(5);
        assertEquals(15, s.path.length);
        s.seen(world, new Vec3d(4, 0.1, 0));
        assertEquals(4, s.steps);
        assertDoesNotThrow(() -> s.at(world, 4F));
        assertTrue(s.over);
        assertEquals(4.0, s.px);
        assertEquals(0.1, s.py);
    }

    @Test
    void correctionInvalidatesCachedAimCollision() {
        var s = shot(10);
        s.aimed = true;
        s.qSteps = 3;
        s.qEnd = 3.25F;
        s.seen(world, new Vec3d(2, 0.1, 0));
        assertEquals(-1, s.qSteps, "После коррекции блоки прицельной линии проверяются заново");
        assertEquals(Float.MAX_VALUE, s.qEnd);
    }

    @Test
    void recheckedMovingTargetUpdatesBothEndpoints() {
        var s = shot(5);
        s.steps = 1;
        s.mobAt = new Vec3d(1, 0, 0);
        s.path[3] = 1;
        nextHit = new Vec3d(1.2, 0.1, -0.1);
        s.at(world, 1F);
        assertEquals(nextHit, s.mobAt);
        assertEquals(1.2, s.path[3]);
        assertEquals(0.1, s.path[4]);
        assertEquals(-0.1, s.path[5]);
        assertEquals(1.2, s.px);
        assertEquals(0.1, s.py);
        assertEquals(-0.1, s.pz);
    }

    @Test
    void correctionBeforeLastPointStillFliesOn() {
        var s = shot(5);
        s.seen(world, new Vec3d(3, 0.1, 0));
        assertEquals(3, s.steps);
        assertEquals(false, s.over);
        s.at(world, 4F);
        assertEquals(4, s.steps);
        assertEquals(4.0, s.px);
    }

    // seen a tick out of the gun, as the client first has it: followed on, it is where the bullet's own ticks take it,
    // on an NTM that moves and then falls and on one that falls first; so is the line it is drawn on
    @Test
    void fliesAsTheBulletOnBothNtms() {
        double mult = 2, grav = 0.035;
        FireShotFlight.World open = new FireShotFlight.World() {
            @Override public FireShotFlight.Block clip(Vec3d a, Vec3d b) { return null; }
            @Override public boolean water(Vec3d p) { return false; }
            @Override public Vec3d meet(Vec3d a, Vec3d b, boolean first, int owner, FireShotFlight f) { return null; }
            @Override public long time() { return 0; }
        };
        for (var ntm : acup.gunfeel.BulletMotion.values()) {
            boolean first = ntm == acup.gunfeel.BulletMotion.SPEED;
            double h = 0.6, y = 0;
            // the tick it was fired in
            if (first) h -= grav;
            y += h * mult;
            if (!first) h -= grav;
            var s = new FireShotFlight(ntm, 0.8 * mult, y, 0, 0.8, h, 0, mult, grav, 40, 0);
            s.aimed = true;
            s.hx = 0.8;
            s.hy = h;
            for (int t = 1; t <= 30; t++) {
                if (first) h -= grav;
                y += h * mult;
                if (!first) h -= grav;
                s.at(open, t);
                assertEquals(0.8 * mult * (t + 1), s.px, 1e-9);
                assertEquals(y, s.py, 1e-9, ntm + " tick " + t);
                assertEquals(0, s.cy, 1e-9, ntm + " the line, tick " + t);
                assertEquals(h - (first ? grav : 0), s.lineVy / mult, 1e-9, ntm + " the line's way, tick " + t);
            }
        }
    }
}
