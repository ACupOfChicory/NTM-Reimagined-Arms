package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.joml.Quaternionf;
import org.junit.jupiter.api.Test;

import acup.ntmarms.Vec3d;

class Gl54ScreenTest {
    @Test
    void theRectanglesCoverTheFontsPixelsOnce() {
        for (String text : List.of("0123456789", "40+1", "200-3", "---")) {
            Set<String> covered = new HashSet<>(), lit = new HashSet<>();
            for (int[] r : Gl54Screen.rectangles(text))
                for (int c = r[0]; c < r[2]; c++) for (int y = r[1]; y < r[3]; y++) assertTrue(covered.add(c + "," + y), text + ": twice at " + c + "," + y);
            for (int[] p : ReflexMath.pixels(text)) lit.add(p[0] + "," + p[1]);
            assertEquals(lit, covered, text);
        }
    }

    @Test
    void everyNumberStaysOnTheScreen() {
        float left = Gl54Screen.LEFT, right = left - Gl54Screen.WIDTH * Gl54Screen.ACROSS;
        for (String text : List.of("7", "40", "128", "40+1", "200-3", "---")) {
            for (Gl54Screen.Strip s : Gl54Screen.strips(text)) {
                assertTrue(s.z0() <= left + 1e-5 && s.z1() >= right - 1e-5 && s.z0() > s.z1(), text + " " + s);
                assertTrue(s.top() <= Gl54Screen.TOP + 1e-5 && s.bottom() >= Gl54Screen.TOP - Gl54Screen.HEIGHT * Gl54Screen.UP - 1e-5 && s.top() > s.bottom(), text + " " + s);
            }
        }
        // three figures have the texture's own pixels
        assertEquals(left, Gl54Screen.strips("888").stream().map(Gl54Screen.Strip::z0).max(Float::compare).orElseThrow(), 1e-5);
    }

    @Test
    void itSaysTheDistanceAloneAndChangesAsOneWalks() {
        assertEquals("---", ReflexMarks.number(Float.NaN));
        assertEquals("40", ReflexMarks.number(40.2F));
        // the point found 40 blocks ahead (to -z): the number is from where the shooter stands now, not from where it was measured
        Vec3d target = new Vec3d(0, 64, -40);
        String there = ReflexMarks.number(hints(target, new Vec3d(0, 64, 0))), nearer = ReflexMarks.number(hints(target, new Vec3d(0, 64, -20)));
        assertEquals("39", there);
        assertEquals("19", nearer);
        // far away from it: three figures, in the sight too
        assertEquals("999", ReflexMarks.number(hints(target, new Vec3d(0, 64, 5000))));
        assertEquals("999+2", ReflexMath.rangeText(1000000F, 2));
        assertEquals("999", ReflexMath.rangeText(999.4F, 0));
        assertEquals("40", ReflexMarks.number(hints(null, new Vec3d(0, 64, -20))));
    }

    private static ReflexMarks.Hints hints(Vec3d target, Vec3d eye) {
        return new ReflexMarks.Hints(40F, 1, target, eye, new Quaternionf(), 0);
    }
}
