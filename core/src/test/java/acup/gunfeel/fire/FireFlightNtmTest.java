package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import acup.gunfeel.BulletMotion;
import acup.gunfeel.Vec3d;

/** The drawn stream's flight (FireFlight) against the bullet's own ticks on both NTMs: before or after the move it falls. */
class FireFlightNtmTest {
    @Test
    void fliesAsTheBulletDoes() {
        // the Daybreaker's: 2 blocks a tick, a fall of 0.035
        var flight = new FireFlight(40, 0.035, 0, 60, false);
        Vec3d aim = new Vec3d(0.8, 0.6, 0);
        for (BulletMotion ntm : BulletMotion.values()) {
            double x = 0, y = 0, my = 0.6 * 2;
            for (int t = 1; t <= 40; t++) {
                double was = y;
                if (ntm == BulletMotion.SPEED) my -= 0.035 * 2;
                assertEquals(my * 20, flight.velocity(ntm, aim.scale(40), (t - 1) / 20.0).y(), 1e-9, ntm + " speed in tick " + t);
                x += 0.8 * 2;
                y += my;
                if (ntm == BulletMotion.HEADING) my -= 0.035 * 2;
                Vec3d at = flight.at(ntm, Vec3d.ZERO, aim.scale(40), t / 20.0), half = flight.at(ntm, Vec3d.ZERO, aim.scale(40), (t - 0.5) / 20.0);
                assertEquals(x, at.x(), 1e-9);
                assertEquals(y, at.y(), 1e-9, ntm + " tick " + t);
                assertEquals((was + y) / 2, half.y(), 1e-9, ntm + " in the middle of tick " + t);
            }
        }
    }
}
