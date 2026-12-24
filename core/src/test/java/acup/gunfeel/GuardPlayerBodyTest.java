package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import acup.gunfeel.guard.Body;
import acup.gunfeel.guard.PlayerBody;
import acup.gunfeel.guard.PlayerBody.Arm;
import acup.gunfeel.guard.PlayerBody.Look;
import acup.gunfeel.guard.PlayerBody.Stance;
import acup.gunfeel.guard.PoseCheck;
import org.junit.jupiter.api.Test;

/** The body the server builds of a player is the one the game draws: its parts, where they are in each stance, its turns. */
class GuardPlayerBodyTest {
    private static Look look(Stance s, float yaw, float head, float pitch, float walk, float speed, Arm arm) {
        return new Look(s, yaw, head, pitch, walk, speed, s == Stance.LIE ? 1 : 0, false, s == Stance.GLIDE ? 1 : 0, s == Stance.SLEEP ? 90 : 0, 0,
                s == Stance.SLEEP ? -1.52F : 0, false, arm, Arm.EMPTY, 1);
    }

    private static Vec3d middle(List<ModelBox> boxes, String part) {
        return boxes.stream().filter(b -> b.part().equals(part)).findFirst().orElseThrow().point(.5, .5, .5);
    }

    private static void at(double x, double y, double z, Vec3d p, double off) {
        assertTrue(p.distanceTo(new Vec3d(x, y, z)) <= off, () -> p + " not at " + new Vec3d(x, y, z));
    }

    @Test
    void standingItIsTheKeptModel() {
        var boxes = PlayerBody.boxes(look(Stance.STAND, 0, 0, 0, 0, 0, Arm.EMPTY));
        var kept = HeadProfiles.get("minecraft:player").parts();
        assertEquals(kept.size(), boxes.size());
        for (var part : kept) at(part.center().x(), part.center().y(), part.center().z(), middle(boxes, part.name()), 1e-3);
    }

    private static final java.util.Set<String> BAD = new java.util.TreeSet<>();

    @Test
    void eachStanceIsABodyItMayBe() {
        for (Stance s : Stance.values()) for (int yaw = 0; yaw < 360; yaw += 45) for (float head : new float[] {-50, 0, 50})
            for (int pitch = -90; pitch <= 90; pitch += 15) for (int walk = 0; walk < 26; walk += 5) for (Arm arm : Arm.values()) {
                // a steep dive or a spin upright reaches further than a lying body is let: such a pose is refused from a client,
                // and the server's own body, which is not asked, stands in
                if ((s == Stance.GLIDE || s == Stance.SPIN) && pitch >= 60) continue;
                boolean flat = s != Stance.STAND && s != Stance.CROUCH;
                double w = s == Stance.SLEEP ? 0.2 : 0.6, h = s == Stance.SLEEP ? 0.2 : flat ? 0.6 : s == Stance.CROUCH ? 1.5 : 1.8;
                var whose = new PoseCheck.Whose("minecraft:player", w, h, 1, new Body(-w / 2, 0, -w / 2, w / 2, h, w / 2, Body.player(flat)));
                var why = PoseCheck.problem(whose, PlayerBody.boxes(look(s, yaw, head, pitch, walk, 1, arm)), yaw, 0.25);
                if (why != null) BAD.add(s + " " + pitch + " " + why);
            }
        assertEquals(java.util.Set.of(), BAD);
    }

    @Test
    void theHeadIsKnownInEachStance() {
        for (Stance s : Stance.values()) for (float head : new float[] {-50, 0, 50}) {
            var zones = ModelHeads.resolve("minecraft:player", PlayerBody.boxes(look(s, 30, head, 20, 7, 1, Arm.GUN)), 30).zones();
            assertEquals(1, zones.size(), s + " " + head);
            assertEquals("root/head", zones.get(0).box().part());
        }
    }

    @Test
    void crouchingItIsLowerAndLyingLong() {
        double standing = middle(PlayerBody.boxes(look(Stance.STAND, 0, 0, 0, 0, 0, Arm.EMPTY)), "root/head").y();
        double crouching = middle(PlayerBody.boxes(look(Stance.CROUCH, 0, 0, 0, 0, 0, Arm.EMPTY)), "root/head").y();
        // the head 4.2 px down in the model, and the whole drawn 2 px lower
        assertEquals(standing - 4.2 / 16 * 0.9375 - 0.125, crouching, 1e-3);
        var lying = PlayerBody.boxes(look(Stance.LIE, 0, 0, 0, 0, 0, Arm.EMPTY));
        Vec3d head = middle(lying, "root/head"), leg = middle(lying, "root/left_leg");
        // facing +z: the head ahead of its place, the legs behind, all near the ground
        assertTrue(head.z() > 0.4 && leg.z() < -0.5 && head.y() < 0.6 && leg.y() < 0.6 && leg.y() > 0, head + " " + leg);
    }

    @Test
    void theHeadTurnsAloneAndTheBodyAsAWhole() {
        var ahead = PlayerBody.boxes(look(Stance.STAND, 0, 0, 0, 0, 0, Arm.EMPTY));
        var turned = PlayerBody.boxes(look(Stance.STAND, 0, 45, 60, 0, 0, Arm.EMPTY));
        for (int i = 1; i < ahead.size(); i++) assertEquals(ahead.get(i), turned.get(i));
        // looking down (60) the head leans over its neck, toward where it looks: yaw 45 is -x +z
        Vec3d head = middle(turned, "root/head");
        assertTrue(head.x() < -0.1 && head.z() > 0.1 && head.y() < 1.6, head.toString());
        // yaw 90 faces -x: the right arm at -z
        at(0.0115, 1.057, -0.3305, middle(PlayerBody.boxes(look(Stance.STAND, 90, 0, 0, 0, 0, Arm.EMPTY)), "root/right_arm"), 1e-3);
    }

    @Test
    void theLegsSwingAndTheBodyTurnsAsItGoes() {
        var w = new PlayerBody.Walk();
        w.tick(0, 0, 0, Float.NaN, false);
        for (int i = 1; i <= 40; i++) w.tick(0.28 * i, 0, 0, Float.NaN, false);
        // sideways to its look: the body half a turn toward the way, the look no more than 50 off it
        assertEquals(-50, w.yaw(), 0.1);
        assertEquals(1, w.speed(), 0.01);
        assertEquals(40, w.walk(), 2);
        for (int i = 0; i < 40; i++) w.tick(0.28 * 40, 0, 0, Float.NaN, false);
        assertEquals(0, w.speed(), 0.01);
        // a teleport is not a step
        w.tick(500, 0, 0, Float.NaN, false);
        assertEquals(0, w.speed(), 0.01);
    }
}
