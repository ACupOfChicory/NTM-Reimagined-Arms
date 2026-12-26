package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.client.model.geom.ModelPart;

/** One model poses every mob of its kind: what a bot's pose adds must not stay on its parts for the next one drawn. */
class BotRestTest {
    /** what 1.21.1's HumanoidModel.setupAnim writes of a standing mob's parts; the rest it leaves as it was */
    private static void vanilla1211(BotPoser.Parts p) {
        p.head().xRot = p.head().yRot = 0F;
        p.head().y = p.body().y = 0F;
        p.body().xRot = p.body().yRot = 0F;
        for (ModelPart arm : new ModelPart[] { p.rightArm(), p.leftArm() }) {
            arm.x = arm == p.rightArm() ? -5F : 5F;
            arm.y = 2F;
            arm.z = arm.xRot = arm.yRot = arm.zRot = 0F;
        }
        for (ModelPart leg : new ModelPart[] { p.rightLeg(), p.leftLeg() }) {
            leg.y = 12F;
            leg.z = 0.1F;
            leg.xRot = leg.yRot = leg.zRot = 0F;
        }
    }

    /** a mob just hit in the head */
    private static BotAnimator.Frame hit() {
        return new BotAnimator.Frame(0F, 0F, new float[] { 1F, 0F, 0F, 0F }, null, BotAnimator.NO_ACTS,
                new BotAnimator.Hit[] { new BotAnimator.Hit(BotClips.HIT_HEAD, 0.15F, 1F) }, 0F, 0);
    }

    private static BotPoser.Parts drawn(int mobs, boolean rest) {
        BotPoser.Parts p = BotPoserTest.parts();
        for (int i = 0; i < mobs; i++) {
            if (rest) BotPoser.toRest(p);
            vanilla1211(p);
            BotPoser.apply(p, hit(), 0F, 0F, 0F);
        }
        return p;
    }

    private static double off(BotPoser.Parts a, BotPoser.Parts b) {
        double most = 0;
        ModelPart[] x = BotPoserTest.all(a), y = BotPoserTest.all(b);
        for (int i = 0; i < x.length; i++) most = Math.max(most, Math.max(Math.abs(x[i].x - y[i].x), Math.max(Math.abs(x[i].y - y[i].y), Math.abs(x[i].z - y[i].z))));
        return most;
    }

    @Test
    void theThousandthMobIsPosedAsTheFirst() {
        BotPoser.Parts first = drawn(1, true), last = drawn(1000, true);
        assertEquals(0.0, off(first, last));
        ModelPart[] a = BotPoserTest.all(first), b = BotPoserTest.all(last);
        for (int i = 0; i < a.length; i++) {
            assertEquals(a[i].xRot, b[i].xRot, "part " + i);
            assertEquals(a[i].yRot, b[i].yRot, "part " + i);
            assertEquals(a[i].zRot, b[i].zRot, "part " + i);
        }
    }

    @Test
    void notPutBackTheHeadFliesOff() {
        double blocks = off(drawn(1, false), drawn(1000, false)) / 16;
        assertTrue(blocks > 1, "moved by " + blocks + " blocks only: vanilla or the clip has changed, is toRest needed still?");
    }
}
