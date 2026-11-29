package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AiHatchPhasesParityTest {
    static void sameCounters(Class<?> a, Class<?> b) {
        Map<String, Object> left = HatchSmokeFixture.counters(a), right = HatchSmokeFixture.counters(b);
        assertEquals(left.keySet(), right.keySet());
        left.forEach((k, v) -> {
            if (v instanceof int[] array) assertArrayEquals(array, (int[]) right.get(k), k);
            else assertEquals(v, right.get(k), k);
        });
    }

    static void clearCounters(Class<?> type) {
        var values = HatchSmokeFixture.counters(type);
        values.replaceAll((k, v) -> v instanceof int[] a ? new int[a.length] : v instanceof Integer ? 0 : "-");
        HatchSmokeFixture.counters(type, values);
    }

    static Object invoke(boolean old, HatchSmokeFixture f, int action, long tick) {
        var b = f.bots.get((int) (tick % f.bots.size()));
        var op = f.op();
        return switch (action) {
            case 0 -> old ? OldHatchPhases.onLadder(f, b.s, b, f.level, tick) : AiHatchPhasesBase.onLadder(f, b.s, b, f.level, tick);
            case 1 -> old ? OldHatchPhases.step(f, b.s, b, f.level, f.contact((int) (tick % f.bots.size())), tick)
                    : AiHatchPhasesBase.step(f, b.s, b, f.level, f.contact((int) (tick % f.bots.size())), tick);
            case 2 -> {
                if (op == null) yield old ? OldHatchPhases.step(f, b.s, b, f.level, f.contact((int) (tick % f.bots.size())), tick)
                        : AiHatchPhasesBase.step(f, b.s, b, f.level, f.contact((int) (tick % f.bots.size())), tick);
                yield old ? OldHatchPhases.advance(f, op, b.s, b, f.level, tick) : AiHatchPhasesBase.advance(f, op, b.s, b, f.level, tick);
            }
            default -> throw new AssertionError(action);
        };
    }

    static void compare(HatchSmokeFixture a, HatchSmokeFixture b, Object x, Object y, String context) {
        assertEquals(a.value(x), b.value(y), "answer " + context);
        assertEquals(a.journal, b.journal, "journal " + context);
        assertEquals(a.snapshot(), b.snapshot(), "state " + context);
        // Returning a vector already handed to the staff must retain its identity too.
        assertEquals(x != null && x == a.lastLook, y != null && y == b.lastLook, "look identity " + context);
        assertEquals(x != null && x == a.lastMade, y != null && y == b.lastMade, "made identity " + context);
        sameCounters(OldHatchPhases.class, AiHatchPhasesBase.class);
        a.track(a.op());
        b.track(b.op());
    }

    @Test void twoThousandSquadHistories() {
        var initial = HatchSmokeFixture.counters(AiHatchPhasesBase.class);
        var initialOld = HatchSmokeFixture.counters(OldHatchPhases.class);
        var initialBase = HatchSmokeFixture.counters(AiHatchBase.class);
        long[] phases = new long[7];
        clearCounters(AiHatchPhasesBase.class);
        clearCounters(OldHatchPhases.class);
        try {
            for (int history = 0; history < 2000; history++) {
                var a = new HatchSmokeFixture(1 + history % 6);
                var b = new HatchSmokeFixture(1 + history % 6);
                var baseA = HatchSmokeFixture.counters(AiHatchBase.class);
                var baseB = HatchSmokeFixture.counters(AiHatchBase.class);
                try {
                    for (int t = 0; t < 200; t++) {
                        if (t % 25 == 0) {
                            int phase = (history + t / 25) % 7;
                            a.seedOp(phase, history % 2 == 0, history % 3, 500 + t - (t % 2 == 0 ? 450 : 0));
                            b.seedOp(phase, history % 2 == 0, history % 3, 500 + t - (t % 2 == 0 ? 450 : 0));
                        }
                        a.perturb(history + 13, t);
                        b.perturb(history + 13, t);
                        int action = t % 5 == 0 ? 0 : t % 5 == 1 ? 1 : 2;
                        if (a.op() != null) phases[a.op().phase]++;
                        HatchSmokeFixture.counters(AiHatchBase.class, baseA);
                        Object x = invoke(true, a, action, 500 + t);
                        baseA = HatchSmokeFixture.counters(AiHatchBase.class);
                        HatchSmokeFixture.counters(AiHatchBase.class, baseB);
                        Object y = invoke(false, b, action, 500 + t);
                        baseB = HatchSmokeFixture.counters(AiHatchBase.class);
                        compare(a, b, x, y, history + ":" + t);
                        for (String k : baseA.keySet()) {
                            Object v = baseA.get(k), w = baseB.get(k);
                            if (v instanceof int[] arr) assertArrayEquals(arr, (int[]) w, k);
                            else assertEquals(v, w, k);
                        }
                    }
                } finally { a.close(); b.close(); }
            }
            System.out.println("Люк: 2000 историй × 200 тиков; GATHER/FRAG/DOWN/OVER/HELD/CONTAIN/BYPASS=" + Arrays.toString(phases));
            System.out.println("Люк: none=" + Arrays.toString(AiHatchPhasesBase.none) + "; heldWhy=" + Arrays.toString(AiHatchPhasesBase.heldWhy)
                    + "; smokerTicks=" + Arrays.toString(AiHatchPhasesBase.smokerTicks));
            for (int i = 0; i < phases.length; i++) assertTrue(phases[i] > 0, "phase " + i);
        } finally {
            HatchSmokeFixture.counters(AiHatchPhasesBase.class, initial);
            HatchSmokeFixture.counters(OldHatchPhases.class, initialOld);
            HatchSmokeFixture.counters(AiHatchBase.class, initialBase);
        }
    }

    @Test void beginBranchesAndFaultKeepTheirOrder() {
        var initial = HatchSmokeFixture.counters(AiHatchPhasesBase.class);
        var initialOld = HatchSmokeFixture.counters(OldHatchPhases.class);
        var initialBase = HatchSmokeFixture.counters(AiHatchBase.class);
        clearCounters(AiHatchPhasesBase.class);
        clearCounters(OldHatchPhases.class);
        try {
            for (int scenario = 0; scenario < 12; scenario++) {
                var a = new HatchSmokeFixture(3);
                var b = new HatchSmokeFixture(3);
                try {
                    for (var f : new HatchSmokeFixture[] {a, b}) {
                        f.mapMode = scenario == 1 ? 2 : scenario == 2 ? 3 : scenario == 3 ? 4 : scenario == 10 ? 5 : 0;
                        var bot = f.bots.get(0);
                        bot.p.x = 20.5; bot.p.y = 9; bot.p.z = 20.5;
                        if (scenario == 0) f.contact(0).lostY = 9;
                        if (scenario == 3) { bot.p.x = 1.5; bot.p.y = 8; f.contact(0).lostX = 10.5; f.contact(0).lostY = 0; f.contact(0).lostZ = 20.5; }
                        if (scenario == 4) f.state.bypass.put("a", new AiHatchBase.Bypass(1, 10, 10, 0, 7, 1000, 0));
                        if (scenario == 5) f.state.bypass.put("a", new AiHatchBase.Bypass(1, 10, 10, 0, 7, 0, 0));
                        if (scenario >= 6 && scenario < 10) {
                            f.seedOp(AiHatchBase.GATHER, false, 1, 0);
                            f.op().lastStep = 500;
                            f.op().members.forEach(x -> { x.p.x = 14.5; x.p.y = 9; x.p.z = 10.5; });
                            if (scenario == 6) f.failMove = true;
                            if (scenario >= 7) {
                                f.op().phase = AiHatchBase.DOWN;
                                if (scenario == 7) { f.op().sent.put(bot, 400L); bot.p.alive = false; }
                                if (scenario == 8) f.contact(1).state = TargetMemory.State.VISIBLE;
                                if (scenario == 9) { f.op().holder = bot; f.op().downs.add(bot); bot.memory.shot(500); }
                            }
                        }
                        f.journal.clear();
                    }
                    Object x, y;
                    var base = HatchSmokeFixture.counters(AiHatchBase.class);
                    int faults = AiRooms.faults;
                    if (scenario < 6 || scenario >= 10) {
                        x = OldHatchPhases.begin(a, a.state, a.bots.get(0), a.level, "a", a.contact(0), 500);
                        var after = HatchSmokeFixture.counters(AiHatchBase.class);
                        HatchSmokeFixture.counters(AiHatchBase.class, base);
                        y = AiHatchPhasesBase.begin(b, b.state, b.bots.get(0), b.level, "a", b.contact(0), 500);
                        assertEquals(a.value(after), b.value(HatchSmokeFixture.counters(AiHatchBase.class)));
                    } else {
                        x = invoke(true, a, 1, 500);
                        int oldFaults = AiRooms.faults - faults;
                        var after = HatchSmokeFixture.counters(AiHatchBase.class);
                        HatchSmokeFixture.counters(AiHatchBase.class, base);
                        y = invoke(false, b, 1, 500);
                        assertEquals(oldFaults, AiRooms.faults - faults - oldFaults);
                        assertEquals(a.value(after), b.value(HatchSmokeFixture.counters(AiHatchBase.class)));
                        if (scenario == 6) { assertNull(y); assertEquals(AiHatchBase.OVER, b.op().phase); }
                    }
                    compare(a, b, x, y, "scenario " + scenario);
                } finally { a.close(); b.close(); }
            }
            System.out.println("Люк, направленные ветки: none=" + Arrays.toString(AiHatchPhasesBase.none) + "; heldWhy=" + Arrays.toString(AiHatchPhasesBase.heldWhy));
            for (int i = 0; i < 4; i++) assertTrue(AiHatchPhasesBase.none[i] > 0, "none " + i);
            for (int i = 0; i < 3; i++) assertTrue(AiHatchPhasesBase.heldWhy[i] > 0, "heldWhy " + i);
        } finally {
            HatchSmokeFixture.counters(AiHatchPhasesBase.class, initial);
            HatchSmokeFixture.counters(OldHatchPhases.class, initialOld);
            HatchSmokeFixture.counters(AiHatchBase.class, initialBase);
        }
    }
}
