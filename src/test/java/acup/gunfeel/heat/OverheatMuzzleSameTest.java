package acup.gunfeel.heat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

// P10e: the muzzle as OverheatServer.muzzle had it on the game's own Vec3 (its body word for word, the look and the eyes
// given) against core's muzzleX/Y/Z, bit for bit: random looks and eyes, straight up and down, and flat normals right
// at the game's 1e-5F (normalize's none) and at the 1e-4 of older versions, a hair under and over.
class OverheatMuzzleSameTest {
    // the game's Vec3.normalize: none under 1e-5F (probed: 26.2's own, not 1e-4 as in older sources)
    static final double E = 1.0E-5F;

    static Vec3 old(Vec3 look, Vec3 eye) {
        Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
        return eye.add(look.scale(1.1)).add(right.scale(0.25)).add(0, -0.25, 0);
    }

    @Test
    void muzzleAsBefore() {
        List<double[]> looks = new ArrayList<>(List.of(new double[] {0, 1, 0}, new double[] {0, -1, 0}, new double[] {-0.0, 1, -0.0},
                new double[] {E, 0.5, 0}, new double[] {0, 0.5, E}, new double[] {Math.nextDown(E), 0, 0}, new double[] {Math.nextUp(E), 0, 0},
                new double[] {1e-4, 0.5, 0}, new double[] {Math.nextDown(1e-4), 0, 0}, new double[] {E / Math.sqrt(2), 0.9, E / Math.sqrt(2)},
                new double[] {Math.nextDown(E / Math.sqrt(2)), 0.9, Math.nextDown(E / Math.sqrt(2))}, new double[] {Math.nextUp(E / Math.sqrt(2)), 0.9, Math.nextUp(E / Math.sqrt(2))},
                new double[] {-0.6, 0, 0.8}));
        Random r = new Random(3);
        for (int i = 0; i < 20000; i++) {
            double s = i % 4 == 0 ? E * r.nextDouble() * 2 : 1;
            looks.add(new double[] {(r.nextDouble() * 2 - 1) * s, r.nextDouble() * 2 - 1, (r.nextDouble() * 2 - 1) * s});
        }
        for (double[] l : looks) {
            for (int k = 0; k < 3; k++) {
                Vec3 look = new Vec3(l[0], l[1], l[2]);
                Vec3 eye = k == 0 ? Vec3.ZERO : new Vec3(r.nextDouble() * 6e7 - 3e7, r.nextDouble() * 400 - 64, r.nextDouble() * 2000 - 1000);
                Vec3 o = old(look, eye);
                String at = l[0] + " " + l[1] + " " + l[2] + " at " + eye;
                assertEquals(Double.doubleToRawLongBits(o.x), Double.doubleToRawLongBits(Overheat.muzzleX(eye.x, look.x, look.z)), "x " + at);
                assertEquals(Double.doubleToRawLongBits(o.y), Double.doubleToRawLongBits(Overheat.muzzleY(eye.y, look.y, look.x, look.z)), "y " + at);
                assertEquals(Double.doubleToRawLongBits(o.z), Double.doubleToRawLongBits(Overheat.muzzleZ(eye.z, look.x, look.z)), "z " + at);
            }
        }
    }
}
