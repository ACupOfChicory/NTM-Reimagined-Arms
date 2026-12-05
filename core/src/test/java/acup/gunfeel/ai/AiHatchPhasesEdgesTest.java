package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AiHatchPhasesEdgesTest {
    @Test void deepBypassWaitAndSmokeAtTheRim() {
        var initial = HatchSmokeFixture.counters(AiHatchPhasesBase.class);
        var initialOld = HatchSmokeFixture.counters(OldHatchPhases.class);
        var initialBase = HatchSmokeFixture.counters(AiHatchBase.class);
        AiHatchPhasesParityTest.clearCounters(AiHatchPhasesBase.class);
        AiHatchPhasesParityTest.clearCounters(OldHatchPhases.class);
        int incomplete = 0, smokeDrops = 0;
        try {
            for (int scenario = 0; scenario < 10; scenario++) {
                var a = new HatchSmokeFixture(3);
                var b = new HatchSmokeFixture(3);
                try {
                    for (var f : new HatchSmokeFixture[] {a, b}) {
                        f.seedOp(scenario < 6 ? AiHatchBase.GATHER : AiHatchBase.HELD, true, scenario == 7 ? 0 : 1, 500);
                        var op = f.op();
                        op.lastStep = 500;
                        op.goal = HatchSmokeFixture.cell(13, 0, 13);
                        if (scenario < 6) {
                            // The map about the rim is shallow; the operation's shaft is deep.
                            var sh = op.shaft;
                            var shaft = new AiHatchBase.Shaft(HatchSmokeFixture.cell(20, 9, 20), sh.top, sh.foot, sh.out, sh.hatch, sh.rungs, HatchSmokeFixture.cell(20, 9, 20));
                            op = new AiHatchBase.Op<>("a", shaft, op.hatch, op.members, op.guard, 500);
                            op.goal = HatchSmokeFixture.cell(13, 0, 13);
                            op.through = 30;
                            op.bypassFirst = scenario == 1 ? 0 : Long.MIN_VALUE;
                            op.bypassNext = scenario == 4 ? 501 : Long.MIN_VALUE;
                            f.state.ops.put("a", op);
                            f.track(op);
                            for (var bot : f.bots) { bot.p.x = 20.5; bot.p.y = 9; bot.p.z = 20.5; }
                            f.mapMode = scenario == 2 ? 3 : 5;
                            if (scenario == 3) {
                                f.mapMode = 0;
                                for (var bot : f.bots) { bot.p.x = 13.5; bot.p.y = 0; bot.p.z = 13.5; }
                                // Gather expiry permits looking from the floor, away from the column.
                                op.phaseAt = 0;
                            }
                            if (scenario == 5) { f.mapMode = 3; f.smokeReady = false; }
                        } else {
                            for (var bot : f.bots) { bot.p.x = 14.5; bot.p.y = 62; bot.p.z = 10.5; }
                            var bot = f.bots.get(0);
                            bot.p.x = 12.5;
                            f.unlock = scenario != 6;
                            f.hatchOpen = scenario == 8;
                            if (scenario == 9) { op.first = true; op.phaseAt = 0; }
                        }
                        f.journal.clear();
                    }
                    var before = HatchSmokeFixture.counters(AiHatchBase.class);
                    Object x = OldHatchPhases.advance(a, a.op(), a.bots.get(0).s, a.bots.get(0), a.level, 500);
                    var after = HatchSmokeFixture.counters(AiHatchBase.class);
                    HatchSmokeFixture.counters(AiHatchBase.class, before);
                    Object y = AiHatchPhasesBase.advance(b, b.op(), b.bots.get(0).s, b.bots.get(0), b.level, 500);
                    assertEquals(a.value(after), b.value(HatchSmokeFixture.counters(AiHatchBase.class)));
                    AiHatchPhasesParityTest.compare(a, b, x, y, "edge " + scenario);
                    if (scenario == 0) {
                        assertEquals(AiHatchBase.GATHER, b.op().phase);
                        assertEquals(520, b.op().bypassNext);
                        assertFalse(b.op().bypassTried);
                        assertTrue((Integer) after.get("bypassMissing") > (Integer) before.get("bypassMissing"));
                        incomplete++;
                    }
                    if (scenario == 3) assertEquals(AiHatchBase.BYPASS, b.op().phase);
                    if (scenario == 6) assertEquals(1, AiHatchPhasesBase.smokerTicks[3]);
                    if (scenario == 7 || scenario == 8) { assertEquals(500, b.op().smokeAt); smokeDrops++; }
                    if (scenario == 9) { assertEquals(AiHatchBase.DOWN, b.op().phase); assertFalse(b.op().first); }
                } finally { a.close(); b.close(); }
            }
            System.out.println("Люк: ожидание недостроенного обхода=" + incomplete + "; направленные сбросы дыма=" + smokeDrops);
        } finally {
            HatchSmokeFixture.counters(AiHatchPhasesBase.class, initial);
            HatchSmokeFixture.counters(OldHatchPhases.class, initialOld);
            HatchSmokeFixture.counters(AiHatchBase.class, initialBase);
        }
    }
}
