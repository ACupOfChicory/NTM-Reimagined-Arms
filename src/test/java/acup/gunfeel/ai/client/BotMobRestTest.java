package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import net.minecraft.client.model.geom.ModelPart;

/** BotRestTest for a mob whose arms and legs are whole (BotStraight), a zombie's or a piglin's: posed twice a frame, its pose kept. */
class BotMobRestTest {
    private static BotPoser.Parts whole() {
        BotPoser.Parts p = BotPoserTest.parts();
        return new BotPoser.Parts(p.head(), p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg(), null, null, null, null);
    }

    /** what the game's setupAnim leaves of a standing mob, of the numbers it writes */
    private static void game(BotPoser.Parts p) {
        p.head().xRot = p.head().yRot = p.head().y = 0F;
        p.body().xRot = p.body().yRot = p.body().y = 0F;
        p.rightArm().setPos(-5F, 2F, 0F);
        p.leftArm().setPos(5F, 2F, 0F);
        p.rightArm().setRotation(-1.5F, 0F, 0F);
        p.leftArm().setRotation(-1.5F, 0F, 0F);
        for (ModelPart leg : new ModelPart[] {p.rightLeg(), p.leftLeg()}) {
            leg.y = 12F;
            leg.z = 0.1F;
            leg.setRotation(0F, 0F, 0F);
        }
    }

    private static BotAnimator.Frame hit(int n, boolean over) {
        BotAnimator.Hit[] hits = over ? BotAnimator.NO_HITS
                : new BotAnimator.Hit[] {new BotAnimator.Hit(n % 2 == 0 ? BotClips.HIT_HEAD : BotClips.HIT_CHEST, 0.15F, 1F)};
        return new BotAnimator.Frame(0F, n % 3 == 0 ? 1F : 0F, new float[] {0F, 1F, 0F, 0F}, null, BotAnimator.NO_ACTS, hits, 0F, 0);
    }

    private static void draw(BotPoser.Parts p, BotPoseCache.Model m, BotAnimator.Frame f) {
        BotPoser.toRest(p);
        game(p);
        BotPoseCache cache = BotPoseCache.pose(null, m, f, 0F, 0F, 0F);
        // the mob's own model moves its arms after the biped's setupAnim
        p.leftArm().setRotation(-1.2F, 0.3F, 0F);
        BotPoseCache.again(cache, m, f);
    }

    private static float[] numbers(BotPoser.Parts p) {
        ModelPart[] parts = {p.head(), p.body(), p.rightArm(), p.leftArm(), p.rightLeg(), p.leftLeg()};
        float[] out = new float[parts.length * 6];
        for (int i = 0; i < parts.length; i++) {
            float[] of = {parts[i].x, parts[i].y, parts[i].z, parts[i].xRot, parts[i].yRot, parts[i].zRot};
            System.arraycopy(of, 0, out, i * 6, 6);
        }
        return out;
    }

    @Test
    void afterTenHitsItIsPosedAsBeforeThem() {
        BotPoser.Parts p = whole();
        BotPoseCache.Model m = BotPoseCache.Model.of(p);
        draw(p, m, hit(1, true));
        float[] before = numbers(p);
        for (int i = 0; i < 10; i++) for (int frame = 0; frame < 30; frame++) draw(p, m, hit(i, false));
        draw(p, m, hit(1, true));
        assertArrayEquals(before, numbers(p));
    }

    @Test
    void aMobTheAiDoesNotDriveIsAsTheGameHasIt() {
        BotPoser.Parts bot = whole(), plain = whole();
        BotPoseCache.Model m = BotPoseCache.Model.of(bot);
        for (int i = 0; i < 10; i++) draw(bot, m, hit(i, false));
        BotPoser.toRest(bot);
        game(bot);
        game(plain);
        assertArrayEquals(numbers(plain), numbers(bot));
        assertEquals(1F, bot.leftArm().yScale);
    }

    /** calm, the gun lowered: down from the level and aside, degrees */
    private static float[] gun(BotPoser.Parts p) {
        draw(p, BotPoseCache.Model.of(p), new BotAnimator.Frame(0F, 0F, new float[] {1F, 0F, 0F, 0F, 0F}, null, BotAnimator.NO_ACTS,
                BotAnimator.NO_HITS, 0F, 11, 0F, 0F, -1F, 0F, 0F, 0F, 0F, 0F, 0F, 0F, null, 0F, null, BotAnimator.NO_MOVES));
        ModelPart arm = p.rightArm(), low = p.rightForearm();
        Quaternionf q = new Quaternionf().rotationZYX(arm.zRot, arm.yRot, arm.xRot);
        if (low != null) q.mul(new Quaternionf().rotationZYX(low.zRot, low.yRot, low.xRot));
        Vector3f way = q.transform(new Vector3f(0F, 1F, 0F));
        return new float[] {(float) Math.toDegrees(Math.asin(way.y)), (float) Math.toDegrees(Math.atan2(way.x, -way.z))};
    }

    @Test
    void itsGunPointsAsTheAgentsDoes() {
        float[] agent = gun(BotPoserTest.parts()), mob = gun(whole());
        assertArrayEquals(new float[] {27F, 40F}, agent, 0.5F);
        assertArrayEquals(agent, mob, 0.5F);
    }
}
