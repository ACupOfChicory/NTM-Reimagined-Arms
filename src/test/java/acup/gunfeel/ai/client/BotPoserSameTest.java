package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.AiPose;
import acup.gunfeel.ai.client.old.PoseOracle;

/** Every posed part, the carried rifle and the ankle feedback retain the reference's bits. */
class BotPoserSameTest {
    static final long SEED = 0x4b32426f74506f73L;

    static void bits(float[] a, float[] b, String at) {
        if (a == null || b == null) {
            assertTrue(a == b, at + ": null");
            return;
        }
        assertEquals(a.length, b.length, at);
        for (int i = 0; i < a.length; i++) {
            if (Float.floatToRawIntBits(a[i]) != Float.floatToRawIntBits(b[i]))
                assertEquals(Float.floatToRawIntBits(a[i]), Float.floatToRawIntBits(b[i]), at + "[" + i + "]");
        }
    }

    static float[] carry(BotPoserCore.Carry c) {
        if (c == null) return null;
        float[] a = new float[18];
        c.fromLeft.get(a);
        a[16] = c.w;
        a[17] = c.k;
        return a;
    }

    static void feet(acup.gunfeel.ai.client.old.BotAnimator.Frame old, BotAnimator.Frame f, String at) {
        bits(PoseOracle.neutral(old), f.feet() == null ? null : f.feet().neutral, at + ".neutral");
        bits(PoseOracle.shortOf(old), f.feet() == null ? null : f.feet().shortOf, at + ".shortOf");
    }

    static final class Pair {
        final BotPoseInputs.Tree before, after;
        final PoseOracle oracle;
        final BotPoser.Carry carry = new BotPoser.Carry();

        Pair(boolean split, boolean alias) {
            this(split, alias, 0);
        }

        Pair(boolean split, boolean alias, int defaults) {
            before = new BotPoseInputs.Tree(split, alias, defaults);
            after = new BotPoseInputs.Tree(split, alias, defaults);
            oracle = new PoseOracle(before.all);
        }

        void apply(acup.gunfeel.ai.client.old.BotAnimator.Frame old, BotAnimator.Frame f, SplittableRandom r,
                float swim, boolean withCarry, String at) {
            before.setup(r);
            before.copy(after);
            oracle.apply(old, swim, f.walk(), f.walkPos(), withCarry);
            BotPoser.apply(after.parts, f, swim, f.walk(), f.walkPos(), withCarry ? carry : null);
            bits(oracle.values(), BotPoseCache.read(after.parts), at + ".parts");
            if (withCarry) bits(oracle.carry(false), carry(carry), at + ".carry");
            feet(old, f, at);
        }
    }

    @Test
    void realAnimatorHistoriesOnBothTrees() throws ReflectiveOperationException {
        SplittableRandom r = new SplittableRandom(SEED);
        Pair split = new Pair(true, false), whole = new Pair(false, false);
        boolean back = BotPoser.crouchBack;
        int[] calls = { 0 };
        try {
            BotAnimatorSameTest.histories((old, f, s, at) -> {
                BotPoser.crouchBack = (calls[0] & 512) == 0;
                PoseOracle.crouchBack(BotPoser.crouchBack);
                float swim = calls[0] % 3 == 0 ? s.swimAmount : calls[0] % 3 == 1 ? 0F : r.nextFloat();
                split.apply(old, f, r, swim, true, at + ".split");
                whole.apply(old, f, r, swim, (calls[0] & 1) == 0, at + ".whole");
                calls[0] += 2;
            }, 800);
            assertEquals(320_000, calls[0]);
            System.out.println("BotPoserSameTest seed=" + SEED + "; real frames=160000; apply calls=" + calls[0]);
        } finally {
            BotPoser.crouchBack = back;
            PoseOracle.crouchBack(back);
        }
    }

    @Test
    void recordedFightsOnBothTrees() throws Exception {
        SplittableRandom r = new SplittableRandom(SEED + 4);
        Pair split = new Pair(true, false), whole = new Pair(false, false);
        int[] calls = { 0 };
        int[] n = BotAnimatorSameTest.recorded((old, f, s, at) -> {
            float swim = calls[0] % 4 == 0 ? r.nextFloat() : 0F;
            split.apply(old, f, r, swim, true, at + ".split");
            whole.apply(old, f, r, swim, true, at + ".whole");
            calls[0] += 2;
        });
        assertEquals(n[1] * 2, calls[0]);
        System.out.println("BotPoserSameTest recordings=" + n[0] + "; frames=" + n[1] + "; apply calls=" + calls[0]);
    }

    static BotAnimator.Frame frame(int i, SplittableRandom r) {
        int arm = i % 5;
        float[] arms = new float[5];
        arms[arm] = 1F;
        byte kind = (byte) (i % 11);
        float u = new float[] { 0F, 1e-6F, 0.1F, 0.3F, 0.49999F, 0.5F, 0.9F, 0.999999F, 1F }[(i / 11) % 9];
        float w = new float[] { 0F, 0.001F, 0.29F, 0.3F, 0.8F, 1F }[(i / 99) % 6];
        BotAnimator.Act act = new BotAnimator.Act(kind, u, w, u * 30F);
        BotAnimator.Act[] fading = { new BotAnimator.Act(AiPose.THROW, 0.7F, 0.6F, 20F),
                new BotAnimator.Act(AiPose.RELOAD, 0.5F, 0.3F, 10F) };
        String[] hitNames = { BotClips.HIT_HEAD, BotClips.HIT_CHEST, BotClips.HIT_BACK, BotClips.HIT_FOLD, BotClips.HIT_KNOCK };
        BotAnimator.Hit[] hits = { new BotAnimator.Hit(hitNames[i % 5], r.nextFloat(), r.nextFloat()),
                new BotAnimator.Hit(hitNames[(i + 1) % 5], r.nextFloat(), r.nextFloat()) };
        BotAnimator.Feet feet = new BotAnimator.Feet();
        feet.w = r.nextFloat();
        for (int k = 0; k < feet.at.length; k++) feet.at[k] = r.nextFloat() * 12F - 6F;
        BotClip clip = BotClips.get(BotClips.CROUCH_WALK);
        BotAnimator.Moving[] moves = { new BotAnimator.Moving(clip, u * clip.length(), w, 0.5F, u - 0.5F, false),
                new BotAnimator.Moving(clip, u * clip.length(), w, 0.7F, 0.5F - u, true) };
        return new BotAnimator.Frame(r.nextFloat(), r.nextFloat() * 2F - 1F, arms, act,
                i % 4 == 0 ? BotAnimator.NO_ACTS : fading, i % 4 == 0 ? BotAnimator.NO_HITS : hits,
                r.nextFloat() * 100F, i % 7, r.nextFloat() * 0.4F, r.nextFloat() * 6.3F,
                i % 3 == 0 ? r.nextFloat() * 3F : -1F, r.nextFloat(), r.nextFloat() * 100F,
                r.nextFloat(), r.nextFloat(), r.nextFloat(), 0F, 0F, i % 4 == 0 ? null : feet,
                r.nextFloat() * 2F, i % 4 == 0 ? null : new float[] { 0.2F, -0.3F, 0.1F, 0F, 0F, 0F },
                i % 4 == 0 ? BotAnimator.NO_MOVES : moves);
    }

    @Test
    void actionsPhasesFeetAndAliasedParts() throws ReflectiveOperationException {
        BotAnimator.initialize();
        SplittableRandom r = new SplittableRandom(SEED + 1);
        Pair[] pairs = { new Pair(true, false), new Pair(false, false), new Pair(true, true) };
        boolean back = BotPoser.crouchBack;
        try {
            for (int i = 0; i < 11 * 9 * 6 * 5; i++) {
                BotPoser.crouchBack = (i & 1) == 0;
                PoseOracle.crouchBack(BotPoser.crouchBack);
                for (Pair pair : pairs) {
                    BotAnimator.Frame f = frame(i, r);
                    var old = PoseOracle.frame(f);
                    float swim = i % 3 == 0 ? 0F : i % 3 == 1 ? 1F : r.nextFloat();
                    pair.apply(old, f, r, swim, true, "seed=" + SEED + "; action=" + i);
                }
            }
            System.out.println("BotPoserSameTest action/phase/arm cases=8910; aliased trees included");
        } finally {
            BotPoser.crouchBack = back;
            PoseOracle.crouchBack(back);
        }
    }

    @Test
    void defaultPosesAlsoDriveThePoser() throws ReflectiveOperationException {
        BotAnimator.initialize();
        SplittableRandom r = new SplittableRandom(SEED + 3);
        Pair[] pairs = { new Pair(true, false, 1), new Pair(false, false, 2) };
        for (int i = 0; i < 500; i++) {
            for (Pair pair : pairs) {
                BotAnimator.Frame f = frame(i, r);
                pair.apply(PoseOracle.frame(f), f, r, i % 3 == 0 ? 0F : r.nextFloat(), true, "default pose=" + i);
            }
        }
        System.out.println("BotPoserSameTest nonzero default pivots/turns/scales: apply calls=1000");
    }
}
