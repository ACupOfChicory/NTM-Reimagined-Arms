package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import acup.gunfeel.guard.Body;
import acup.gunfeel.guard.PoseCheck;

/** A player lying down is longer than the box the game gives them (0.6 each way): their honest pose is not refused, a false one is. */
class GuardLyingTest {
    // as the game draws a crawling player: the body turned face down about its feet, a block back and 0.3 up; then to their yaw
    private static List<ModelBox> lying(List<ModelBox> boxes, double yaw) {
        double c = Math.cos(yaw), s = Math.sin(yaw);
        return boxes.stream().map(b -> new ModelBox(b.part(), b.x(), 0.3 - b.z(), b.y() - 1, b.ux(), -b.uz(), b.uy(), b.vx(), -b.vz(), b.vy(), b.wx(), -b.wz(), b.wy()))
                .map(b -> new ModelBox(b.part(), b.x() * c - b.z() * s, b.y(), b.x() * s + b.z() * c, b.ux() * c - b.uz() * s, b.uy(), b.ux() * s + b.uz() * c,
                        b.vx() * c - b.vz() * s, b.vy(), b.vx() * s + b.vz() * c, b.wx() * c - b.wz() * s, b.wy(), b.wx() * s + b.wz() * c)).toList();
    }

    private static final PoseCheck.Whose WHOSE = new PoseCheck.Whose("minecraft:player", 0.6, 0.6, 1, new Body(-0.3, 0, -0.3, 0.3, 0.6, 0.3, Body.player(true)));

    private static String problem(double scale, double up, Random r) {
        double yaw = r.nextDouble() * 2 * Math.PI;
        return PoseCheck.problem(WHOSE, lying(GuardPoseTest.body("minecraft:player", scale, r, 0.6), yaw).stream().map(b -> GuardPoseTest.moved(b, 0, up, 0, 1)).toList(),
                (float) Math.toDegrees(yaw), 0.25);
    }

    @Test
    void anHonestOneIsTakenAFalseOneIsNot() {
        for (int i = 0; i < 1000; i++) {
            Random r = new Random(i);
            assertNull(problem(1, 0, r), "try " + i);
            assertEquals("scale", problem(0.05 + r.nextDouble() * 0.7, 0, r));
            assertEquals("bounds", problem(1, 3, r));
        }
    }
}
