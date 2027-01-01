package acup.ntmarms.smoke.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

// SmokePlan and SmokeTimer against SmokeRender's own lines before them (main 9d6cfad), copied as they were: the quality's
// numbers, wanted and slices (with the shader pack asked as often and as late), the failures over time, the glass steps
// of a frame for every input, and the timer's ring.
class SmokePlanSameTest {
    // ---- the old lines

    static int oldQuality(String q) {
        return switch (q) {
            case "off" -> 0;
            case "slices" -> 1;
            case "low" -> 1;
            case "medium" -> 2;
            case "ultra" -> 4;
            default -> 3;
        };
    }

    static int oldDivisor(int q) {
        return switch (q) {
            case 0 -> 5;
            case 1 -> 4;
            case 2 -> 3;
            case 4 -> 1;
            default -> 2;
        };
    }

    static float oldStepLength(int q) {
        return switch (q) {
            case 0, 1 -> 0.6F;
            case 2 -> 0.45F;
            case 4 -> 0.22F;
            default -> 0.3F;
        };
    }

    static int oldMaxSteps(int q) {
        return switch (q) {
            case 0, 1 -> 16;
            case 2 -> 28;
            case 4 -> 72;
            default -> 48;
        };
    }

    static final class OldFailures {
        int failures;
        long failedAt;
        final List<String> log = new ArrayList<>();

        void fail(long now) {
            failures++;
            failedAt = now;
            if (failures == 1) log.add("error");
            else if (failures >= 3) log.add("warn");
            else log.add("debug");
        }

        boolean failedNow(long now) {
            return failures > 0 && (failures >= 3 || now - failedAt < 10_000_000_000L);
        }

        void healed(long now) {
            if (failures > 0 && failures < 3 && now - failedAt > 60_000_000_000L) failures = 0;
        }

        boolean wanted(String q, Iris iris, long now) {
            return oldQuality(q) > 0 && !failedNow(now) && !iris.ask() && !"slices".equals(q);
        }

        boolean slicesWanted(String q, Iris iris, long now) {
            return oldQuality(q) > 0 && ("slices".equals(q) || failedNow(now) || iris.ask());
        }
    }

    // the shader pack, counting how often it is asked
    static final class Iris implements java.util.function.BooleanSupplier {
        boolean pack;
        int asked;

        boolean ask() {
            asked++;
            return pack;
        }

        @Override public boolean getAsBoolean() {
            return ask();
        }
    }

    // marchAndLay's glass part and its passes, as what it did in order
    static List<String> oldSteps(boolean alphaCleared, boolean chainThere, boolean layersFit, int standOld) {
        List<String> out = new ArrayList<>();
        boolean chain = alphaCleared ? false : chainThere;
        boolean glass = alphaCleared || chain;
        boolean layers = chain && layersFit;
        String mode = layers ? "fold" : chain ? "chain" : glass ? "alpha" : "none";
        out.add("mode " + mode);
        if (layers) {
            out.add("fold");
            chain = false;
        }
        if (glass) {
            String with = chain ? "chain" : "main";
            if (layers) out.add("depth near");
            else if ((standOld & 2) != 0) out.add("depth copy " + with);
            else out.add("depth " + with);
            out.add("copy post " + with);
            if (chain) out.add("copy opaque main");
            out.add("front target");
        }
        out.add("params");
        if (glass) out.add("march front");
        out.add("march");
        if (chain) {
            out.add("composite chain main");
            out.add("composite chain glass");
        } else out.add(glass ? "composite glass" : "composite");
        return out;
    }

    // the same done by the plan's steps, as SmokeRender does them
    static List<String> newSteps(SmokePlan plan, boolean alphaCleared, boolean chainThere, boolean layersFit, int standOld) {
        List<String> out = new ArrayList<>();
        boolean chain = alphaCleared ? false : chainThere;
        boolean layers = chain && layersFit;
        int mode = plan.lay(alphaCleared, chain, layers, standOld);
        out.add("mode " + plan.modeName());
        assertEquals(SmokePlan.MODES[mode], plan.modeName());
        String with = mode == SmokePlan.CHAIN ? "chain" : "main";
        for (int i = 0; i < plan.befores; i++)
            out.add(switch (plan.before[i]) {
                case SmokePlan.FOLD_LAYERS -> "fold";
                case SmokePlan.DEPTH_NEAR -> "depth near";
                case SmokePlan.DEPTH_COPY -> "depth copy " + with;
                case SmokePlan.DEPTH_TARGET -> "depth " + with;
                case SmokePlan.COPY_POST -> "copy post " + with;
                case SmokePlan.COPY_OPAQUE -> "copy opaque main";
                case SmokePlan.FRONT_TARGET -> "front target";
                default -> throw new AssertionError(plan.before[i]);
            });
        out.add("params");
        for (int i = 0; i < plan.afters; i++)
            out.add(switch (plan.after[i]) {
                case SmokePlan.MARCH_FRONT -> "march front";
                case SmokePlan.MARCH -> "march";
                case SmokePlan.COMPOSITE -> "composite";
                case SmokePlan.COMPOSITE_GLASS -> "composite glass";
                case SmokePlan.COMPOSITE_CHAIN_MAIN -> "composite chain main";
                case SmokePlan.COMPOSITE_CHAIN_GLASS -> "composite chain glass";
                default -> throw new AssertionError(plan.after[i]);
            });
        return out;
    }

    // ---- the tests

    // the old "off" and "ultra" are the stands' only
    @org.junit.jupiter.api.BeforeEach void standLooks() {
        SmokePlan.standLooks = true;
    }

    @org.junit.jupiter.api.AfterEach void playersLooks() {
        SmokePlan.standLooks = false;
    }

    // a player's old "off" would show who is behind a cloud: it is the cheapest step now, drawn; "ultra" is realism
    @Test void aPlayerCannotTurnTheSmokeOff() {
        SmokePlan.standLooks = false;
        SmokePlan plan = new SmokePlan();
        for (String q : new String[] {"off", "minimal", "low", "medium", "high", "realism", "ultra", "slices", ""})
            for (boolean pack : new boolean[] {false, true})
                assertTrue(plan.wanted(q, () -> pack, 0) != plan.slicesWanted(q, () -> pack, 0), q + " " + pack);
        assertEquals(SmokePlan.quality("minimal"), SmokePlan.quality("off"));
        assertEquals(SmokePlan.quality("high"), SmokePlan.quality("realism"));
        assertEquals(SmokePlan.quality("high"), SmokePlan.quality("ultra"));
    }

    // a shader pack hides no cloud and thins none: the volume is marched under it too, whatever the quality, and laid
    // over its picture; the slices only stand in for a march that failed
    @Test void theVolumeUnderAShaderPack() {
        SmokePlan plan = new SmokePlan();
        for (String q : new String[] {"minimal", "low", "medium", "high", "realism", "ultra", "slices", ""})
            for (boolean pack : new boolean[] {false, true}) {
                assertEquals(pack || !"slices".equals(q), plan.wantedOverPack(q, () -> pack, 0), q + " " + pack);
                assertTrue(plan.wantedOverPack(q, () -> pack, 0) != plan.slicesWantedOverPack(q, () -> pack, 0), q + " " + pack);
                // without a pack as ever
                if (!pack) assertEquals(plan.wanted(q, () -> false, 0), plan.wantedOverPack(q, () -> false, 0), q);
            }
        plan.fail(0);
        assertFalse(plan.wantedOverPack("high", () -> true, 1));
        assertTrue(plan.slicesWantedOverPack("high", () -> true, 1));
    }

    // over a pack's picture: the depth with the hand in it, one march to the opaque world, one lay
    @Test void theStepsOverAShaderPack() {
        SmokePlan plan = new SmokePlan();
        assertEquals(SmokePlan.PACK, plan.layOverPack(false));
        assertEquals("pack", plan.modeName());
        assertEquals(1, plan.befores);
        assertEquals(SmokePlan.DEPTH_TARGET, plan.before[0]);
        assertEquals(2, plan.afters);
        assertEquals(SmokePlan.MARCH, plan.after[0]);
        assertEquals(SmokePlan.COMPOSITE_PACK, plan.after[1]);
        plan.none();
        assertEquals("none", plan.modeName());
    }

    // the fire laid over the picture first: the smoke before it is marched by itself, and the frame with the fire is read
    @Test void theStepsOverAShaderPackWithFire() {
        SmokePlan plan = new SmokePlan();
        assertEquals(SmokePlan.PACK, plan.layOverPack(true));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {SmokePlan.DEPTH_TARGET, SmokePlan.DEPTH_FIRE, SmokePlan.COPY_POST, SmokePlan.FRONT_TARGET},
                java.util.Arrays.copyOf(plan.before, plan.befores));
        org.junit.jupiter.api.Assertions.assertArrayEquals(new int[] {SmokePlan.MARCH_FRONT, SmokePlan.MARCH, SmokePlan.COMPOSITE_PACK_FIRE},
                java.util.Arrays.copyOf(plan.after, plan.afters));
    }

    @Test void theQualityAsBefore() {
        for (String q : new String[] {"off", "slices", "low", "medium", "high", "ultra", "", "HIGH", "x"}) {
            int k = oldQuality(q);
            assertEquals(k, SmokePlan.quality(q), q);
        }
        for (int q = -1; q <= 6; q++) {
            assertEquals(oldDivisor(q), SmokePlan.divisor(q));
            assertEquals(Float.floatToRawIntBits(oldStepLength(q)), Float.floatToRawIntBits(SmokePlan.stepLength(q)));
            assertEquals(oldMaxSteps(q), SmokePlan.maxSteps(q));
            for (boolean in : new boolean[] {false, true}) assertEquals(SmokePlan.divisor(q) <= 2 && in, SmokePlan.lowInside(SmokePlan.divisor(q), in));
        }
        for (int old = 0; old < 16; old++)
            for (boolean pv : new boolean[] {false, true}) assertEquals(!((old & 1) != 0 || !pv), SmokePlan.rect(old, pv));
        assertTrue(SmokePlan.clearsAlpha(false));
        assertFalse(SmokePlan.clearsAlpha(true));
    }

    // the glass steps in their order for every input: alpha cleared, a chain target, its layers fit, the stands' old way
    @Test void theGlassStepsAsBefore() {
        SmokePlan plan = new SmokePlan();
        int seen = 0;
        java.util.Set<String> modes = new java.util.HashSet<>();
        for (int a = 0; a < 2; a++) for (int c = 0; c < 2; c++) for (int l = 0; l < 2; l++)
            for (int old = 0; old < 16; old++) {
                List<String> was = oldSteps(a == 1, c == 1, l == 1, old), now = newSteps(plan, a == 1, c == 1, l == 1, old);
                assertEquals(was, now, "alpha " + a + " chain " + c + " layers " + l + " old " + old);
                modes.add(was.getFirst());
                seen++;
            }
        assertEquals(128, seen);
        assertEquals(4, modes.size(), modes.toString());
        plan.none();
        assertEquals("none", plan.modeName());
    }

    // failures, wanted and slices over time: a random run of fails, good frames, new worlds and asks, against the old
    @Test void theFailuresAsBefore() {
        SplittableRandom dice = new SplittableRandom(4);
        String[] qs = {"off", "slices", "low", "medium", "high", "ultra"};
        for (int run = 0; run < 3000; run++) {
            OldFailures was = new OldFailures();
            SmokePlan now = new SmokePlan();
            List<String> log = new ArrayList<>();
            Iris irisOld = new Iris(), irisNew = new Iris();
            long t = dice.nextLong(0, 1L << 50);
            for (int step = 0; step < 60; step++) {
                t += dice.nextLong(0, 30_000_000_000L);
                switch (dice.nextInt(6)) {
                    case 0 -> {
                        was.fail(t);
                        int how = now.fail(t);
                        log.add(how == SmokePlan.FIRST ? "error" : how == SmokePlan.OFF ? "warn" : "debug");
                    }
                    case 1 -> {
                        was.healed(t);
                        now.drewWell(t);
                    }
                    case 2 -> {
                        if (dice.nextInt(8) == 0) {
                            was.failures = 0;
                            now.forget();
                        }
                    }
                    default -> {
                        String q = qs[dice.nextInt(qs.length)];
                        irisOld.pack = irisNew.pack = dice.nextInt(4) == 0;
                        assertEquals(was.failedNow(t), now.failedNow(t));
                        assertEquals(was.wanted(q, irisOld, t), now.wanted(q, irisNew, t));
                        assertEquals(was.slicesWanted(q, irisOld, t), now.slicesWanted(q, irisNew, t));
                        // the shader pack asked as often (it looks at Iris once a second)
                        assertEquals(irisOld.asked, irisNew.asked);
                    }
                }
            }
            assertEquals(was.log, log);
        }
    }

    // SmokeRender's timer before: the ring, the marks, the sums into SmokeStats
    static final class OldTimer {
        final int[] marked = new int[8];
        int timerFrame, timerSlot = -1;
        boolean timerOff;
        long gpuMarch, frames;
        final long[] parts = new long[6];

        // values: the pool's 8 timestamps for a frame read back (null: not all there); fails: the pool throws
        void begin(boolean measuring, long[] values, boolean createFails, double period) {
            timerSlot = -1;
            if (timerOff || !measuring) return;
            if (createFails) {
                timerOff = true;
                timerSlot = -1;
                return;
            }
            int f = timerFrame++ % 8;
            if (marked[f] == (1 << 8) - 1) {
                if (values != null) {
                    long[] at = values.clone();
                    gpuMarch += (long) ((at[6] - at[3]) * period);
                    long[] part = {at[1] - at[0], at[3] - at[2], at[4] - at[3], at[5] - at[4], at[6] - at[5], at[7] - at[6]};
                    for (int k = 0; k < part.length; k++) parts[k] += (long) (part[k] * period);
                    frames++;
                }
            }
            marked[f] = 0;
            timerSlot = f;
            mark(0, false);
        }

        void mark(int k, boolean fails) {
            if (timerSlot < 0) return;
            if (fails) {
                timerOff = true;
                timerSlot = -1;
                return;
            }
            marked[timerSlot] |= 1 << k;
        }
    }

    // the same through SmokeTimer, as SmokeRender drives it
    static final class NewTimer {
        final SmokeTimer t = new SmokeTimer();

        void begin(boolean measuring, long[] values, boolean createFails, double period) {
            if (!t.on(measuring)) return;
            if (createFails) {
                t.off();
                return;
            }
            int f = t.next();
            if (t.full(f) && values != null) {
                System.arraycopy(values, 0, t.at, 0, 8);
                t.add(period);
            }
            t.start(f);
            mark(0, false);
        }

        void mark(int k, boolean fails) {
            if (t.slot() < 0) return;
            if (fails) {
                t.off();
                return;
            }
            t.marked(k);
        }
    }

    @Test void theTimerAsBefore() {
        SplittableRandom dice = new SplittableRandom(5);
        for (int run = 0; run < 2000; run++) {
            OldTimer was = new OldTimer();
            NewTimer now = new NewTimer();
            long gpu0 = SmokeStats.cardNanos, frames0 = SmokeStats.cardPartFrames;
            long[] parts0 = SmokeStats.cardPart.clone();
            double period = dice.nextInt(3) == 0 ? 1.0 : dice.nextDouble(0.5, 80);
            for (int frame = 0; frame < 40; frame++) {
                boolean measuring = dice.nextInt(10) != 0;
                boolean createFails = dice.nextInt(400) == 0;
                long[] values = null;
                if (dice.nextInt(6) != 0) {
                    values = new long[8];
                    long v = dice.nextLong(0, 1L << 40);
                    for (int k = 0; k < 8; k++) values[k] = v += dice.nextLong(0, 5_000_000);
                }
                was.begin(measuring, values, createFails, period);
                now.begin(measuring, values, createFails, period);
                for (int k = 1; k < 8; k++) {
                    boolean skip = dice.nextInt(30) == 0, fails = dice.nextInt(3000) == 0;
                    if (skip) continue;
                    was.mark(k, fails);
                    now.mark(k, fails);
                }
                // afterWeather's end
                was.timerSlot = -1;
                now.t.end();
                assertEquals(was.timerSlot, now.t.slot());
                if (dice.nextInt(50) == 0) {
                    java.util.Arrays.fill(was.marked, 0);
                    was.timerFrame = 0;
                    was.timerSlot = -1;
                    now.t.reset();
                }
            }
            assertEquals(was.gpuMarch, SmokeStats.cardNanos - gpu0, "run " + run);
            assertEquals(was.frames, SmokeStats.cardPartFrames - frames0);
            for (int k = 0; k < 6; k++) assertEquals(was.parts[k], SmokeStats.cardPart[k] - parts0[k]);
        }
    }
}
