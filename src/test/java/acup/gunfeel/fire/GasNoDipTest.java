package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import acup.gunfeel.Vec3d;

/**
 * The owner 11-23 on X2231, the gas: «первые пару метров она идёт с подъёмом, потом уходит вниз, потом идёт вверх»,
 * plainest with F10's opening at 0. Its core from the muzzle as drawn when NTM's animation plays (the eye's guess,
 * FireStream.muzzleOf) with the flamer's bullets' start (NTM's offset), level and aimed 3 and 6 degrees down: once up,
 * its height never falls back again.
 */
class GasNoDipTest {
    @AfterEach void back() {
        FireTuneScreen.reset();
    }

    // the drops' mean height every half block 0.5..11 out along the look (blocks over the eye)
    static double[] heights(double pitchDown) {
        double p = Math.toRadians(pitchDown);
        Vec3d eye = new Vec3d(0, 50, 0), aim = new Vec3d(Math.cos(p), -Math.sin(p), 0), right = new Vec3d(0, 0, 1), up = right.cross(aim);
        Vec3d muzzle = eye.add(aim).add(right.scale(0.28)).add(0, -0.32, 0);
        Vec3d spawn = eye.add(aim.scale(0.75)).add(up.scale(-0.0625)).add(right.scale(0.25));
        var sim = new FireStreamDrops(31);
        double[] sum = new double[22], n = new double[22];
        for (int i = 0; i < 150; i++) {
            var e = sim.source(1, FireStreamDrops.GAS, false, FireStreamPhysicsTest.GAS, muzzle, aim, true);
            e.spawn = spawn;
            boolean count = i >= 60;
            sim.frame(1 / 60.0, new FireStreamDrops.World() {
                public FireStreamDrops.Hit hit(Vec3d a, Vec3d b, int owner) { return null; }
                public boolean wet(Vec3d a, Vec3d b, int f) { return false; }
                public void puff(int f, Vec3d at, int c, Vec3d v, float day) { }
                public void drop(FireStreamDrops.Drop d) {
                    if (d.id < 0 || !count) return;
                    Vec3d o = d.position.subtract(eye);
                    int k = (int) Math.round(o.dot(aim) * 2) - 1;
                    if (k < 0 || k >= 22) return;
                    sum[k] += o.y();
                    n[k]++;
                }
            });
        }
        double[] h = new double[22];
        for (int k = 0; k < 22; k++) h[k] = n[k] < 10 ? Double.NaN : sum[k] / n[k];
        return h;
    }

    // how far it falls back once it has risen (blocks)
    static double dip(double[] h) {
        double peak = Double.NaN, depth = 0;
        for (int k = 1; k < h.length; k++) {
            if (Double.isNaN(h[k]) || Double.isNaN(h[k - 1])) continue;
            if (h[k] > h[k - 1]) peak = Double.isNaN(peak) ? h[k] : Math.max(peak, h[k]);
            if (!Double.isNaN(peak)) depth = Math.max(depth, peak - h[k]);
        }
        return depth;
    }

    @Test void theGasRisesWithoutADipAtTheOwnersSettingsAndBy() {
        StringBuilder all = new StringBuilder();
        java.util.List<Runnable> checks = new java.util.ArrayList<>();
        for (String tune : new String[] {"", "width=0.05:open_from=0:open=0"}) {
            for (double pitch : new double[] {0, 3, 6}) {
                FireTuneCheck.standTune(tune);
                double[] h = heights(pitch);
                double d = dip(h);
                StringBuilder row = new StringBuilder();
                for (int k = 0; k < h.length; k += 2) row.append(String.format(Locale.ROOT, " %.1f:%+.3f", (k + 1) / 2.0, h[k]));
                String name = (tune.isEmpty() ? "X2223" : "owner's") + " down " + pitch + "°";
                all.append(String.format(Locale.ROOT, "%n%s dip %.3f |%s", name, d, row));
                checks.add(() -> assertTrue(d < 0.02, name + " falls back " + d + " blocks once up"));
            }
        }
        System.out.println("[gas-dip] the gas's height off the eye along its way" + all);
        checks.forEach(Runnable::run);
    }
}
