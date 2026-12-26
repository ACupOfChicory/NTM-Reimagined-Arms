package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.client.old.PoseOracle;
import net.minecraft.client.model.geom.PartPose;

/** Copies, recomputations and the verification counters follow the unchanged cache's sequence. */
class BotPoseCacheSameTest {
    @Test
    void sameSequenceAcrossModelsSwitchesAndVerification() throws ReflectiveOperationException {
        BotAnimator.initialize();
        SplittableRandom r = new SplittableRandom(BotPoserSameTest.SEED + 2);
        boolean on = BotPoseCache.on, verify = BotPoseCache.verify;
        long copies = BotPoseCache.COPIES.get(), worked = BotPoseCache.WORKED.get(), differ = BotPoseCache.DIFFER.get();
        BotPoserSameTest.Pair[] pairs = { new BotPoserSameTest.Pair(true, false), new BotPoserSameTest.Pair(true, false),
                new BotPoserSameTest.Pair(true, false, 1), new BotPoserSameTest.Pair(true, true) };
        BotPoseCache.Model[] models = new BotPoseCache.Model[pairs.length];
        for (int i = 0; i < pairs.length; i++) {
            models[i] = BotPoseCache.Model.of(pairs[i].after.parts);
            BotPoserSameTest.bits(pairs[i].oracle.signature(), models[i].signature(), "signature=" + i);
            BotPoserSameTest.bits(models[i].signature(), BotPoseCacheBase.Model.of(pairs[i].after.parts.bones()).signature(), "core signature=" + i);
        }
        try {
            BotPoseCache.COPIES.set(0);
            BotPoseCache.WORKED.set(0);
            BotPoseCache.DIFFER.set(0);
            PoseOracle.switches(true, true, true);
            int calls = 0;
            for (int i = 0; i < 4000; i++) {
                BotAnimator.Frame f = BotPoserSameTest.frame(i, r);
                var old = PoseOracle.frame(f);
                float swim = i % 3 == 0 ? 0F : i % 3 == 1 ? 1F : r.nextFloat();
                BotPoseCache cache = null;
                PoseOracle previous = null;
                for (int step = 0; step < 10; step++) {
                    int which = new int[] { 0, 0, 1, 1, 2, 2, 3, 3, 0, 0 }[step];
                    var pair = pairs[which];
                    BotPoseCache.on = i % 7 != 0;
                    BotPoseCache.verify = i % 5 != 0;
                    PoseOracle.switches(BotPoseCache.on, BotPoseCache.verify, false);
                    // The two split models have exactly the same input, but separate signature arrays.
                    pair.before.setup(new SplittableRandom(i * 17L + which / 2));
                    pair.before.copy(pair.after);
                    if (step == 3) {
                        pair.before.all[2].x = Math.nextUp(pair.before.all[2].x);
                        pair.after.all[2].x = pair.before.all[2].x;
                    }
                    if (previous != null) pair.oracle.cacheFrom(previous);
                    BotPoseCache before = cache;
                    boolean copied = pair.oracle.pose(old, swim, f.walk(), f.walkPos(), step == 0);
                    cache = BotPoseCache.pose(step == 0 ? null : cache, models[which], f, swim, f.walk(), f.walkPos());
                    assertEquals(copied, cache == before, "cache identity=" + i + ":" + step);
                    if (copied) assertSame(before, cache);
                    BotPoserSameTest.bits(pair.oracle.values(), BotPoseCache.read(pair.after.parts), "cache pose=" + i + ":" + step);
                    BotPoserSameTest.bits(pair.oracle.carry(true), BotPoserSameTest.carry(cache.carry()), "cache carry=" + i + ":" + step);
                    BotPoserSameTest.feet(old, f, "cache feet=" + i + ":" + step);
                    assertArrayEquals(PoseOracle.counts(), new long[] { BotPoseCache.COPIES.get(), BotPoseCache.WORKED.get(),
                            BotPoseCache.DIFFER.get() }, "counters=" + i + ":" + step);
                    previous = pair.oracle;
                    calls++;
                }
            }
            assertTrue(BotPoseCache.COPIES.get() > 0);
            assertTrue(BotPoseCache.WORKED.get() > 0);
            System.out.println("BotPoseCacheSameTest seed=" + (BotPoserSameTest.SEED + 2) + "; calls=" + calls
                    + "; COPIES=" + BotPoseCache.COPIES.get() + "; WORKED=" + BotPoseCache.WORKED.get()
                    + "; DIFFER=" + BotPoseCache.DIFFER.get());
        } finally {
            BotPoseCache.on = on;
            BotPoseCache.verify = verify;
            BotPoseCache.COPIES.set(copies);
            BotPoseCache.WORKED.set(worked);
            BotPoseCache.DIFFER.set(differ);
            PoseOracle.switches(on, verify, true);
        }
    }

    @Test
    void bitInputsAndWriteOrderIncludeSignedZeroAndNanPayloads() {
        for (boolean alias : new boolean[] { false, true }) {
            var pair = new BotPoserSameTest.Pair(true, alias);
            float[] v = pair.oracle.values();
            for (int k = 0; k < v.length; k++) v[k] = switch (k % 7) {
                case 0 -> 0F;
                case 1 -> -0F;
                case 2 -> Float.intBitsToFloat(0x7fc00001);
                case 3 -> Float.intBitsToFloat(0x7fc00002);
                case 4 -> Float.POSITIVE_INFINITY;
                case 5 -> Float.NEGATIVE_INFINITY;
                default -> Float.MIN_VALUE;
            };
            pair.oracle.write(v);
            BotPoseCache.write(pair.after.parts, v);
            BotPoserSameTest.bits(pair.oracle.values(), BotPoseCache.read(pair.after.parts), "write order alias=" + alias);
            for (int k = 0; k < v.length; k++) {
                float[] input = pair.oracle.values();
                assertEquals(pair.oracle.same(input), BotPoseCache.same(pair.after.parts, input));
                input[k] = input[k] == 0F ? -input[k] : Float.isNaN(input[k]) ? Float.intBitsToFloat(0x7fc01234) : 7F;
                assertEquals(pair.oracle.same(input), BotPoseCache.same(pair.after.parts, input), "same bits=" + k);
            }
        }
    }

    @Test
    void defaultRotationsAndScalesAreInTheSignature() {
        var a = new BotPoseInputs.Tree(true, false);
        var b = new BotPoseInputs.Tree(true, false);
        for (int i = 0; i < a.all.length; i++) {
            PartPose d = new PartPose(i, i + 1F, -i, i * 0.1F, -i * 0.2F, i * 0.3F,
                    0.5F + i, 0.7F + i, 0.9F + i);
            a.all[i].setInitialPose(d);
            b.all[i].setInitialPose(d);
        }
        BotPoser.Parts p = new BotPoser.Parts(b.all[0], b.all[1], b.all[2], b.all[3], b.all[4], b.all[5],
                b.all[6], b.all[7], b.all[8], b.all[9]);
        PoseOracle oracle = new PoseOracle(a.all);
        BotPoseCache.Model model = BotPoseCache.Model.of(p);
        BotPoserSameTest.bits(oracle.signature(), model.signature(), "default signature");
        BotPoserSameTest.bits(oracle.signature(), BotPoseCacheBase.Model.of(p.bones()).signature(), "bone default signature");
    }

    @Test
    void scalarBitsAndDifferentDefaultPosesInvalidateTheCache() throws ReflectiveOperationException {
        BotAnimator.initialize();
        SplittableRandom r = new SplittableRandom(BotPoserSameTest.SEED + 4);
        boolean on = BotPoseCache.on, verify = BotPoseCache.verify;
        try {
            BotPoseCache.on = true;
            BotPoseCache.verify = false;
            PoseOracle.switches(true, false, true);
            var first = new BotPoserSameTest.Pair(true, false);
            var other = new BotPoserSameTest.Pair(true, false, 1);
            BotPoserSameTest.Pair[] pairs = { first, other };
            BotPoseCache.Model[] models = { BotPoseCache.Model.of(first.after.parts), BotPoseCache.Model.of(other.after.parts) };
            BotAnimator.Frame f = BotPoserSameTest.frame(0, r);
            var old = PoseOracle.frame(f);
            float[] values = { 0F, -0F, Float.intBitsToFloat(0x7fc00001), Float.intBitsToFloat(0x7fc00002), 0.5F, 1F };
            for (int key = 0; key < 3; key++) {
                BotPoseCache cache = null;
                PoseOracle previous = null;
                for (int i = 0; i < values.length * 6; i++) {
                    int which = i % 3 == 2 ? 1 : 0;
                    var pair = pairs[which];
                    first.before.setup(new SplittableRandom(7));
                    first.before.copy(pair.before);
                    pair.before.copy(pair.after);
                    float value = values[(i / 3) % values.length];
                    float swim = key == 0 ? value : 0F, walk = key == 1 ? value : 0.1F, pos = key == 2 ? value : 0.2F;
                    if (previous != null) pair.oracle.cacheFrom(previous);
                    boolean copied = pair.oracle.pose(old, swim, walk, pos, i == 0);
                    BotPoseCache before = cache;
                    cache = BotPoseCache.pose(cache, models[which], f, swim, walk, pos);
                    assertEquals(copied, cache == before, "scalar key=" + key + "; step=" + i);
                    if (which == 1) assertTrue(cache != before, "different initial pose");
                    float[] want = pair.oracle.values(), got = BotPoseCache.read(pair.after.parts);
                    if (Float.isNaN(value)) {
                        // The original cache's Arrays.equals and floatToIntBits canonicalize NaN payloads.
                        for (int k = 0; k < want.length; k++)
                            assertEquals(Float.floatToIntBits(want[k]), Float.floatToIntBits(got[k]), "NaN scalar pose=" + key + ":" + i + ":" + k);
                    } else BotPoserSameTest.bits(want, got, "scalar pose=" + key + ":" + i);
                    previous = pair.oracle;
                }
            }
        } finally {
            BotPoseCache.on = on;
            BotPoseCache.verify = verify;
            PoseOracle.switches(on, verify, true);
        }
    }
}
