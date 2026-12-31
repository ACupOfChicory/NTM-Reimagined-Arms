package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.ModelHitsSameTest.Fresh;
import acup.ntmarms.ModelHitsSameTest.Key;
import acup.ntmarms.ModelHitsSameTest.Level;
import acup.ntmarms.ModelHitsSameTest.LivingEntity;
import acup.ntmarms.ai.AiLeanBase;
import acup.ntmarms.ai.Stance;
import acup.ntmarms.guard.GuardSettings;

/**
 * A person drawn with an outer layer of the skin: a shot that stops on the hat is on the head, on a sleeve or a trouser
 * leg on the limb, on the jacket on the body, as it would be with the layer off.
 */
class SkinLayerTest {
    /** a player's model pixel, blocks */
    static final double S = .9375 / 16;
    static final List<Key> PEOPLE = List.of(new Key("minecraft", "player"), new Key("minecraft", "mannequin"), new Key("hbm", "entity_fbi"),
            new Key("hbm", "entity_test_dummy"));

    final ModelHitsSameTest old = new ModelHitsSameTest();
    final Level level = new Level(1);
    final LivingEntity target = level.add(new LivingEntity(), 17);
    final Fresh game = new Fresh();

    @BeforeEach
    void world() throws Exception {
        old.keepState();
    }

    @AfterEach
    void done() {
        old.putStateBack();
    }

    static ModelBox box(String part, double cx, double cy, double cz, double w, double h, double d, double grown) {
        w += 2 * grown;
        h += 2 * grown;
        d += 2 * grown;
        return new ModelBox(part, (cx - w / 2) * S, (cy - h / 2) * S, (cz - d / 2) * S, w * S, 0, 0, 0, h * S, 0, 0, 0, d * S);
    }

    /** a player's or an agent's model, feet at nought, facing +z; {@code layer}: what the layers' names end in, null for none */
    static List<ModelBox> person(String layer) {
        var out = new ArrayList<ModelBox>();
        part(out, layer, "root/head", "hat", 0, 28, 8, 8, 8, .5);
        part(out, layer, "root/body", "jacket", 0, 18, 8, 12, 4, .25);
        part(out, layer, "root/right_arm", "right_sleeve", -6, 18, 4, 12, 4, .25);
        part(out, layer, "root/left_arm", "left_sleeve", 6, 18, 4, 12, 4, .25);
        part(out, layer, "root/right_leg", "right_pants", -2, 6, 4, 12, 4, .25);
        part(out, layer, "root/left_leg", "left_pants", 2, 6, 4, 12, 4, .25);
        return out;
    }

    private static void part(List<ModelBox> out, String layer, String part, String over, double x, double y, double w, double h, double d, double grown) {
        out.add(box(part, x, y, 0, w, h, d, 0));
        if (layer != null) out.add(box(part + "/" + over + layer, x, y, 0, w, h, d, grown));
    }

    /** the same as 1.21.1 names them: a layer hangs on the model's root, beside its part ("root/hat"), not in it */
    static List<ModelBox> beside(List<ModelBox> boxes) {
        var out = new ArrayList<ModelBox>();
        for (ModelBox b : boxes) {
            String[] names = b.part().split("/");
            out.add(names.length < 3 ? b : new ModelBox(b.part().replace("/" + names[1] + "/", "/"), b.x(), b.y(), b.z(), b.ux(), b.uy(), b.uz(),
                    b.vx(), b.vy(), b.vz(), b.wx(), b.wy(), b.wz()));
        }
        return out;
    }

    /** where a shot from before the model at this place of it, model pixels, stops */
    Vec3d shot(double x, double y) {
        Vec3d at = game.clip(target, new Vec3d(x * S, y * S, 3), new Vec3d(x * S, y * S, -3));
        assertNotNull(at, "the shot at " + x + ", " + y + " met nothing");
        return at;
    }

    String zone(Vec3d at) {
        return game.head(target, at).head() ? "head" : game.limb(target, at) ? "limb" : "body";
    }

    void stands(Key type, List<ModelBox> boxes) {
        target.type = type;
        game.clear(level);
        game.put(level, target, 0, boxes);
    }

    @Test
    void aShotOnALayerIsOnThePartUnderIt() {
        for (Key type : PEOPLE) for (boolean beside : new boolean[] { false, true }) for (String layer : new String[] { null, "", "/skin3d" }) {
            stands(type, beside ? beside(person(layer)) : person(layer));
            String who = type + ", layer " + layer + (beside ? " beside its part" : "");
            assertEquals("head", zone(shot(0, 28.3)), who + ": the forehead");
            assertEquals("head", zone(shot(3.7, 30)), who + ": the head's side");
            assertEquals("body", zone(shot(0, 18)), who + ": the chest");
            assertEquals("limb", zone(shot(-6, 18)), who + ": the right arm");
            assertEquals("limb", zone(shot(6, 18)), who + ": the left arm");
            assertEquals("limb", zone(shot(-2, 6)), who + ": the right leg");
            assertEquals("limb", zone(shot(2, 6)), who + ": the left leg");
            if (layer == null) continue;
            assertEquals("head", zone(shot(4.3, 28)), who + ": the hat's edge, past the head");
            assertEquals("head", zone(shot(0, 32.3)), who + ": the hat's top edge");
            assertEquals("limb", zone(shot(-8.1, 18)), who + ": the sleeve's edge");
            assertEquals("limb", zone(shot(-4.1, 3)), who + ": the trouser leg's edge");
        }
    }

    // from the four sides, all over the model: what the shot met first is what it counts as
    @Test
    void allOverTheModelTheLayerMetDecides() {
        var boxes = person("");
        for (Key type : PEOPLE) {
            stands(type, boxes);
            int[] shots = new int[3];
            for (int side = 0; side < 4; side++) for (double u = -8.6; u < 8.6; u += .37) for (double v = -.2; v < 32.6; v += .41) {
                double a = u * S, y = v * S;
                Vec3d from = side == 0 ? new Vec3d(a, y, 3) : side == 1 ? new Vec3d(a, y, -3) : side == 2 ? new Vec3d(3, y, a) : new Vec3d(-3, y, a);
                Vec3d to = new Vec3d(side < 2 ? a : -from.x(), y, side < 2 ? -from.z() : a);
                double best = 2;
                var met = new HashSet<String>();
                for (ModelBox b : boxes) {
                    double t = b.clip(from.x(), from.y(), from.z(), to.x(), to.y(), to.z());
                    if (t < 0 || t > best + 1e-9) continue;
                    if (t < best - 1e-9) met.clear();
                    best = Math.min(best, t);
                    met.add(b.part().contains("head") ? "head" : b.part().contains("body") ? "body" : "limb");
                }
                Vec3d at = game.clip(target, from, to);
                if (met.isEmpty()) {
                    assertNull(at);
                    continue;
                }
                assertNotNull(at);
                String zone = zone(at);
                // a sleeve and the jacket share a plane and a strip of it: either is right there
                assertTrue(met.contains(zone), type + " side " + side + " at " + u + ", " + v + ": " + zone + " of " + met);
                shots[zone.equals("head") ? 0 : zone.equals("limb") ? 1 : 2]++;
            }
            for (int n : shots) assertTrue(n > 100, type + ": too few shots on a part");
        }
    }

    // the pose the server makes for a leaning agent no client drew: its hat is a whole box
    @Test
    void aLeaningAgentsHatIsItsHead() {
        for (boolean aiming : new boolean[] { false, true }) for (float lean : new float[] { -1, 0, 1 }) {
            var boxes = AiLeanBase.boxes(Stance.STAND, aiming, lean, 0);
            stands(new Key("hbm", "entity_fbi"), boxes);
            for (ModelBox b : boxes) {
                if (!b.part().equals("root/head/hat")) continue;
                double x = b.x() + (b.ux() + b.vx() + b.wx()) / 2, y = b.y() + (b.uy() + b.vy() + b.wy()) / 2;
                Vec3d at = game.clip(target, new Vec3d(x, y, 3), new Vec3d(x, y, -3));
                assertNotNull(at);
                assertEquals("head", zone(at), "aiming " + aiming + ", lean " + lean);
            }
        }
    }

    // another mob's hat is as its own labels say, whatever they are
    @Test
    void aWitchsAndATradersHatStayAsTheyWere() {
        for (Key type : List.of(new Key("minecraft", "witch"), new Key("minecraft", "wandering_trader"), new Key("minecraft", "zombie"))) {
            var boxes = person("");
            stands(type, boxes);
            var heads = ModelHeads.resolve(type.toString(), boxes, 0);
            for (double y : new double[] { 24.5, 28.3, 32.3 }) {
                Vec3d at = shot(0, y);
                var hit = game.head(target, at);
                assertEquals(heads.reason(), heads.source().equals("height") ? heads.reason() : hit.reason(), type + "");
                if (!heads.source().equals("height")) assertEquals(HeadZone.contains(heads.zones(), at.x(), at.y(), at.z()), hit.head(), type + "");
            }
        }
    }

    // the server checks a head hit its client reports by headShape: one on the layer, its edges too, is near enough
    @Test
    void theGuardLetsAnHonestHeadHitOnTheHat() {
        for (Key type : PEOPLE) for (boolean beside : new boolean[] { false, true }) {
            stands(type, beside ? beside(person("")) : person(""));
            var shape = game.headShape(target);
            assertNotNull(shape);
            for (double x : new double[] { -4.4, 0, 4.4 }) for (double y : new double[] { 24.5, 28, 32.4 }) {
                Vec3d at = shot(x, y);
                assertEquals("head", zone(at));
                assertTrue(shape.off(at) <= GuardSettings.DEFAULTS.headMargin(), type + ": " + shape.off(at) + " off the head");
                assertFalse(shape.limb(at));
            }
            // and the chest is still too far for one
            assertTrue(shape.off(shot(0, 18)) > GuardSettings.DEFAULTS.headMargin());
        }
    }

    @Test
    void onlyALayerOfTheSkinIsOne() {
        assertEquals(ModelHitZones.Zone.HEAD, ModelHitZones.skinLayer("root/head/hat"));
        assertEquals(ModelHitZones.Zone.HEAD, ModelHitZones.skinLayer("root/hat"));
        assertEquals(ModelHitZones.Zone.BODY, ModelHitZones.skinLayer("root/body/jacket/skin3d"));
        for (String part : new String[] { "root/head", "root/body", "root/right_arm", "root/right_leg", "root/head/hat_rim", "" })
            assertNull(ModelHitZones.skinLayer(part), part);
    }
}
