package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import acup.gunfeel.Vec3d;

/**
 * TEMPORARY, with FireTuneScreen. The owner on X2233 (11-23): «Ширина у дула» at 1.5 seen only on the gas, the others
 * «не вижу разницы»: their tongues, most of what is seen by the nozzle (each lives half a second, a drop a frame), were
 * born at NEAR of the width there and in a flat sheet, their drops halved up and down. Now within 2 blocks of the
 * nozzle at 1.5 every fuel's drops and tongues are 0.75 off the line each way (round); at 0 as thin as X2223's.
 */
class MuzzleWidthTest {
    @AfterEach void back() { FireTuneScreen.reset(); }

    // within 2 blocks of the nozzle, 3 s of a still gun: drops' and tongues' rms off the line across and up (blocks)
    static double[] near(int fuel) {
        var sim = new FireStreamDrops(31);
        FireFlight flight = fuel == FireStreamDrops.GAS ? FireStreamPhysicsTest.GAS : FireStreamPhysicsTest.NAPALM;
        double[] s = new double[6];
        for (int i = 0; i < 240; i++) {
            boolean count = i >= 60;
            sim.source(1, fuel, false, flight, new Vec3d(0, 50, 0), new Vec3d(1, 0, 0), true);
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d at, int c, Vec3d v, float day) { tongue(at); }
                public void puff(int f, Vec3d at, int c, Vec3d v, float day, float calm) { tongue(at); }
                void tongue(Vec3d at) {
                    if (!count || at.x() > 2) return;
                    s[3]++;
                    s[4] += at.z() * at.z();
                    s[5] += (at.y() - 50) * (at.y() - 50);
                }
                public void drop(FireStreamDrops.Drop d) {
                    if (d.id < 0 || !count || d.position.x() > 2) return;
                    s[0]++;
                    s[1] += Math.pow(d.position.z() - d.line.z(), 2);
                    s[2] += Math.pow(d.position.y() - d.line.y(), 2);
                }
            });
        }
        return new double[] {Math.sqrt(s[1] / s[0]), Math.sqrt(s[2] / s[0]), Math.sqrt(s[4] / s[3]), Math.sqrt(s[5] / s[3])};
    }

    @Test void theWidthAtTheNozzleIsSeenRoundForEveryFuel() {
        StringBuilder all = new StringBuilder();
        java.util.List<Runnable> checks = new java.util.ArrayList<>();
        for (int fuel : FireTuneScreen.FUELS) {
            String name = FireTuneScreen.NAMES[fuel];
            FireTuneCheck.standTune("width=0");
            double[] thin = near(fuel);
            FireTuneCheck.standTune("width=1.5");
            double[] wide = near(fuel);
            all.append(String.format(Locale.ROOT, "%n%s drops across/up, tongues across/up: width 0 %.3f %.3f %.3f %.3f | 1.5 %.3f %.3f %.3f %.3f", name, thin[0], thin[1], thin[2], thin[3],
                    wide[0], wide[1], wide[2], wide[3]));
            for (int k = 0; k < 4; k++) {
                int q = k;
                checks.add(() -> assertTrue(thin[q] < 0.05, name + " at width 0 thin as X2223's: " + thin[q]));
                checks.add(() -> assertEquals(0.75, wide[q], 0.08, name + " at width 1.5 (" + q + ")"));
            }
        }
        System.out.println("[muzzle-width] rms off the line within 2 bl" + all);
        checks.forEach(Runnable::run);
    }

    // the looks at the nozzle all off: a drop's cube as X2233's (its colour as held)
    @Test void theLooksOffLeaveTheDropsColour() {
        FireTuneCheck.standTune("shell=0:colour=0:ragged=0");
        var d = new FireStreamDrops.Drop();
        d.fuel = FireStreamDrops.DIESEL;
        d.position = new Vec3d(0.3, 0.2, 1);
        d.line = new Vec3d(0, 0, 1);
        for (double out : new double[] {0, 1, 2, 3}) {
            d.out = out;
            assertEquals(0.2F, FireMuzzleLook.held(d, 0.2F, 0F), 1e-6, "at " + out);
        }
        // on: the core white-yellow at the nozzle, gone past TO
        FireTuneCheck.standTune("shell=1:colour=0:ragged=0");
        d.out = 0.5;
        assertEquals((float) FireMuzzleLook.CORE[FireStreamDrops.DIESEL], FireMuzzleLook.held(d, 0.2F, 0F), 1e-6);
        d.out = FireMuzzleLook.TO;
        assertEquals(0.2F, FireMuzzleLook.held(d, 0.2F, 0F), 1e-6);
    }
}
