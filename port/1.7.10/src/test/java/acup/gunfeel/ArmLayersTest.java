package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

import org.junit.jupiter.api.Test;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;

/** armArmor (ArmLayers): the player model posed as the arm box, the armour models following that pose, the cut planes. */
class ArmLayersTest {
    // the posed player model (1.7.10's RenderPlayer.modelBipedMain is a ModelBiped): the drawn arm where the arm box
    // hangs, unturned; every other part far down; the pose taken back exactly
    @Test
    void thePlayerModelIsPosedAsTheArmBox() {
        for (float grow : new float[] {0F, 0.5F}) {
            for (boolean right : new boolean[] {true, false}) {
                ModelBiped model = new ModelBiped(grow);
                scramble(model, 0.7F);
                ArmLayers.Pose before = new ArmLayers.Pose(model);
                ArmLayers.pose(model, right);
                ModelRenderer arm = right ? model.bipedRightArm : model.bipedLeftArm;
                assertEquals(right ? -5F : 5F, arm.rotationPointX);
                assertEquals(2F, arm.rotationPointY);
                assertEquals(0F, arm.rotationPointZ);
                assertEquals(0F, arm.rotateAngleX);
                assertEquals(0F, arm.rotateAngleY);
                assertEquals(0F, arm.rotateAngleZ);
                for (ModelRenderer p : ArmLayers.parts(model))
                    if (p != arm) assertTrue(p.rotationPointY >= ArmLayers.AWAY - 20F, "moved away");
                before.load(model);
                assertArrayEquals(before.v, new ArmLayers.Pose(model).v);
            }
        }
    }

    // vanilla's armour model (RenderPlayer's modelArmorChestplate, 1 pixel out) takes the posed pose after its own
    // setRotationAngles: its arm is the arm box's 1 pixel out on every side (classic: x- 1, x+ 1, y 1, 1, z 1, 1; a
    // slim arm box, x -2..1, makes x- 2: 26.2's slim numbers), the rest far away
    @Test
    void anArmourModelFollowsThePosedArm() throws Exception {
        ModelBiped parent = new ModelBiped(0F);
        ArmLayers.pose(parent, true);
        ModelBiped chest = new ModelBiped(1F);
        // its own pose first, as ModelBiped.render does: swinging, sneaking, riding
        chest.isSneak = true;
        chest.isRiding = true;
        chest.onGround = 0.3F;
        posing(parent);
        try {
            chest.setRotationAngles(1.3F, 0.8F, 40F, 15F, 5F, 0.0625F, null);
            ArmLayers.Pose own = new ArmLayers.Pose(chest);
            ArmLayers.follow(chest);
            ArmLayers.follow(chest);
            ModelRenderer[] a = ArmLayers.parts(parent), b = ArmLayers.parts(chest);
            for (int i = 0; i < a.length; i++) {
                assertEquals(a[i].rotationPointX, b[i].rotationPointX);
                assertEquals(a[i].rotationPointY, b[i].rotationPointY);
                assertEquals(a[i].rotationPointZ, b[i].rotationPointZ);
                assertEquals(a[i].rotateAngleX, b[i].rotateAngleX);
                assertEquals(a[i].rotateAngleY, b[i].rotateAngleY);
                assertEquals(a[i].rotateAngleZ, b[i].rotateAngleZ);
            }
            // the armour arm's box in the arm part's pixels (the part's rotation point at -5, 2, 0)
            // (ModelBox keeps its size as given, the armour's 1 pixel out goes to its vertices)
            ModelBox box = (ModelBox) chest.bipedRightArm.cubeList.get(0);
            float g = 1F;
            float x0 = chest.bipedRightArm.rotationPointX + box.posX1 - g + 5F, x1 = chest.bipedRightArm.rotationPointX + box.posX2 + g + 5F;
            float y0 = chest.bipedRightArm.rotationPointY + box.posY1 - g - 2F, y1 = chest.bipedRightArm.rotationPointY + box.posY2 + g - 2F;
            // classic right arm box: x -3..1, y -2..10, z -2..2; slim: x -2..1
            assertEquals(1F, -3F - x0);
            assertEquals(2F, -2F - x0);
            assertEquals(1F, x1 - 1F);
            assertEquals(1F, -2F - y0);
            assertEquals(1F, y1 - 10F);
            assertEquals(1F, -2F - (box.posZ1 - g));
            assertEquals(1F, box.posZ2 + g - 2F);
            // the player model drawn again by a layer gets its posed pose back
            ArmLayers.Pose posedPose = new ArmLayers.Pose(parent);
            scramble(parent, 0.5F);
            ArmLayers.follow(parent);
            assertArrayEquals(posedPose.v, new ArmLayers.Pose(parent).v);
            // after the layers the armour model has its own pose back: its setRotationAngles never sets the body's
            // rotation point, which would stay AWAY in third person (RenderPlayer's armour models are every player's)
            ArmLayers.unfollow();
            assertArrayEquals(own.v, new ArmLayers.Pose(chest).v);
            assertTrue(chest.bipedBody.rotationPointY < 100F);
        } finally {
            posing(null);
        }
        // not posing: nothing follows
        ModelBiped other = new ModelBiped(0.5F);
        other.setRotationAngles(1.3F, 0.8F, 40F, 15F, 5F, 0.0625F, null);
        float x = other.bipedRightArm.rotateAngleX;
        ArmLayers.follow(other);
        assertEquals(x, other.bipedRightArm.rotateAngleX);
    }

    // a pose of its own
    private static void scramble(ModelBiped model, float k) {
        int i = 1;
        for (ModelRenderer p : ArmLayers.parts(model)) {
            p.rotationPointX += k * i;
            p.rotationPointY -= k * i * 0.5F;
            p.rotationPointZ += k;
            p.rotateAngleX = k * i;
            p.rotateAngleY = -k;
            p.rotateAngleZ = k * 0.3F * i++;
        }
    }

    private static void posing(ModelBiped parent) throws Exception {
        Field posed = ArmLayers.class.getDeclaredField("posed");
        Field pose = ArmLayers.class.getDeclaredField("posedPose");
        posed.setAccessible(true);
        pose.setAccessible(true);
        posed.set(null, parent);
        pose.set(null, parent == null ? null : new ArmLayers.Pose(parent));
    }

    // the cut keeps the hand end (y at or past the cut in the arm's frame), the far plane what is within KEEP
    @Test
    void thePlanesKeepTheArmToItsCut() {
        float cut = 6 / 16F;
        assertTrue(side(ArmLayers.cutPlane(cut), 0F, 0.5F, 0F) > 0);
        assertTrue(side(ArmLayers.cutPlane(cut), 0F, 0.2F, 0F) < 0);
        assertEquals(0.0, side(ArmLayers.cutPlane(cut), 3F, cut, -2F), 1e-7);
        assertTrue(side(ArmLayers.keepPlane(), 0F, 0.6F, 0F) > 0);
        // a part moved away (AWAY pixels = AWAY / 16 blocks) is past it
        assertTrue(side(ArmLayers.keepPlane(), 0F, ArmLayers.AWAY / 16F, 0F) < 0);
        assertTrue(ArmLayers.AWAY / 16F > 4096F, "past the hand's far plane at any view distance");
    }

    private static double side(double[] eq, float x, float y, float z) {
        return eq[0] * x + eq[1] * y + eq[2] * z + eq[3];
    }

    // the sleeves (Et Futurum's skins): shown without an NTM suit; no player (before a world): shown
    @Test
    void sleevesWithoutASuit() {
        assertFalse(ArmLayers.suit(null));
        assertTrue(ArmLayers.sleeveShown(null));
    }

    // a chestplate that throws is left out after TRIES frames in a row, until the world is left
    @Test
    void aFailingChestplateIsLeftOut() {
        ArmLayers.leave();
        Object[] worn = {null, null, "chest", null};
        Runnable bad = () -> {
            throw new IllegalStateException("a test's failure");
        };
        for (int i = 0; i < ArmLayers.TRIES; i++) {
            ArmLayers.newFrame();
            assertFalse(ArmLayers.layer(String.class, worn, bad));
            // the other arm of the same frame counts no more
            assertFalse(ArmLayers.layer(String.class, worn, bad));
        }
        ArmLayers.newFrame();
        assertFalse(ArmLayers.layer(String.class, worn, () -> { }), "left out");
        assertTrue(ArmLayers.layer(String.class, new Object[4], () -> { }), "other armour");
        ArmLayers.leave();
        ArmLayers.newFrame();
        assertTrue(ArmLayers.layer(String.class, worn, () -> { }));
    }

    // a world left for the main menu: the player is held weakly and let go (26.2's ArmLayersLeaveTest)
    @Test
    void leavingLetsThePlayerGo() throws Exception {
        Field owner = ArmLayers.class.getDeclaredField("owner");
        Field prepared = ArmLayers.class.getDeclaredField("prepared");
        owner.setAccessible(true);
        prepared.setAccessible(true);
        assertEquals(WeakReference.class, owner.getType());
        Object player = new Object();
        owner.set(null, new WeakReference<>(player));
        prepared.setBoolean(null, true);
        ArmLayers.leave();
        assertNull(((WeakReference<?>) owner.get(null)).get());
        assertFalse(prepared.getBoolean(null));
    }
}
