package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

/**
 * TEMPORARY, with FireTuneScreen (the owner's F10; on X2227, 11-23: «все эти слайдеры ничего не изменяют»): each of the
 * stream's settings at its least and its most changes the drops' own width off their line, for every fuel, each on
 * its own (none scaled to keep a width somewhere else).
 */
class FireTuneShapeTest {
    static final FireBulletFlight THICK = FireStreamPhysicsTest.NAPALM, GAS = FireStreamPhysicsTest.GAS;
    static final double[] AT = {1, 5, 10};

    @AfterEach void back() {
        FireTuneScreen.reset();
    }

    // the drops' root mean square distance off their line about 1, 5 and 10 blocks out, a still gun firing 2 s at 60 fps
    static double[] widths(int fuel) {
        var sim = new FireStreamDrops(31);
        double[] sum = new double[AT.length], n = new double[AT.length];
        FireBulletFlight flight = fuel == FireStreamDrops.GAS ? GAS : THICK;
        for (int i = 0; i < 120; i++) {
            sim.source(1, fuel, false, flight, new Vec3(0, 50, 0), new Vec3(1, 0, 0), true);
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3 a, Vec3 b, int owner) { return null; }
                public boolean wet(Vec3 a, Vec3 b, int f) { return false; }
                public void puff(int f, Vec3 at, int count, Vec3 v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    if (d.id < 0) return;
                    for (int k = 0; k < AT.length; k++)
                        if (Math.abs(d.out - AT[k]) <= 0.5) {
                            sum[k] += d.position.distanceToSqr(d.line);
                            n[k]++;
                        }
                }
            });
        }
        double[] w = new double[AT.length];
        for (int k = 0; k < AT.length; k++) w[k] = n[k] < 20 ? Double.NaN : Math.sqrt(sum[k] / n[k]);
        return w;
    }

    static double[] with(String key, String end, int fuel) {
        FireTuneCheck.standTune(key + "=" + end);
        return widths(fuel);
    }

    static String text(double[] w) {
        return String.format(Locale.ROOT, "%.3f / %.3f / %.3f", w[0], w[1], w[2]);
    }

    @Test void eachStreamSettingChangesItsWidthForEveryFuel() {
        StringBuilder all = new StringBuilder();
        java.util.List<Runnable> checks = new java.util.ArrayList<>();
        for (int fuel : FireTuneScreen.FUELS) {
            FireTuneScreen.reset();
            double[] first = widths(fuel);
            double[] w0 = with("width", "min", fuel), w1 = with("width", "max", fuel);
            double[] f0 = with("open_from", "min", fuel), f1 = with("open_from", "max", fuel);
            double[] o0 = with("open", "min", fuel), o1 = with("open", "max", fuel);
            String name = FireTuneScreen.NAMES[fuel];
            all.append(String.format(Locale.ROOT, "%n%s at 1/5/10 bl: X2223 %s | width %s → %s | open_from %s → %s | open %s → %s", name, text(first), text(w0), text(w1),
                    text(f0), text(f1), text(o0), text(o1)));
            // the least of each is X2223's or narrower, the most wider: by a third of a block at the nozzle (width), by
            // half again 5 blocks out (open from the nozzle against from 10 blocks), twice 10 blocks out (open ×5 against 0)
            checks.add(() -> assertTrue(w1[0] > w0[0] + 0.3, name + " width at 1 bl " + text(w0) + " → " + text(w1)));
            checks.add(() -> assertTrue(f0[1] > 1.5 * f1[1], name + " open_from at 5 bl " + text(f0) + " → " + text(f1)));
            checks.add(() -> assertTrue(o1[2] > 2 * o0[2], name + " open at 10 bl " + text(o0) + " → " + text(o1)));
            // by default X2223's: no width at the nozzle
            checks.add(() -> assertEquals(first[0], w0[0], 1e-9, name + " width 0 is X2223's"));
        }
        System.out.println("[fire-tune] drops' width off their line" + all);
        checks.forEach(Runnable::run);
    }
}
