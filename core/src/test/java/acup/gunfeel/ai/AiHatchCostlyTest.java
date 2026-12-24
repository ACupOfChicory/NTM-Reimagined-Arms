package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

// A shaft that cost one going down it (AiHatchBase.PerLevel.costly): none goes down it again for COSTLY_MEMORY but under
// smoke, a new way down begun meanwhile no exception.
class AiHatchCostlyTest {
    private static final long FELL = 1000;
    private final HatchSmokeFixture f = new HatchSmokeFixture(3);

    @AfterEach
    void close() {
        f.close();
    }

    /** a way down the shaft in this phase, begun by a squad that lost none on it; the shaft cost another's soldier at FELL */
    private AiHatchBase.Op<HatchSmokeFixture.Bot, Long> op(int phase, boolean deep, int smokes, boolean cost, long tick) {
        f.seedOp(phase, deep, 0, tick);
        var op = f.op();
        op.phaseAt = tick;
        op.thrower = op.smoker = null;
        op.bypassTried = true;
        if (cost) {
            f.state.held.put(op.shaft.top, FELL);
            f.state.costly.put(op.shaft.top, FELL);
        }
        for (var b : f.bots) {
            b.smokes = smokes;
            // up by the hatch, off it
            b.p.x = 14.5;
            b.p.y = deep ? 62 : 9;
            b.p.z = 10.5;
            b.p.ground = true;
        }
        return op;
    }

    private void step(long tick) {
        var b = f.bots.get(1);
        AiHatchPhasesBase.advance(f, f.op(), b.s, b, f.level, tick);
    }

    @Test
    void aNewWayDownWithoutSmokeHoldsTheHatchTheWholeTerm() {
        var op = op(AiHatchBase.CONTAIN, false, 0, true, FELL + 300);
        op.lastSign = FELL;
        for (long t = FELL + 300; t < FELL + AiHatchPhasesBase.COSTLY_MEMORY; t += 20) {
            step(t);
            assertEquals(AiHatchBase.CONTAIN, op.phase, "after " + (t - FELL));
        }
        step(FELL + AiHatchPhasesBase.COSTLY_MEMORY);
        assertEquals(AiHatchBase.DOWN, op.phase);
    }

    @Test
    void aShaftThatCostNoOneTriedAgainAsBefore() {
        var op = op(AiHatchBase.CONTAIN, false, 0, false, FELL);
        op.lastSign = FELL;
        step(FELL + AiHatchPhasesBase.CONTAIN_MAX - 1);
        assertEquals(AiHatchBase.CONTAIN, op.phase);
        step(FELL + AiHatchPhasesBase.CONTAIN_MAX);
        assertEquals(AiHatchBase.DOWN, op.phase);
        // the grenade down, or none to throw: down
        op = op(AiHatchBase.FRAG, false, 2, false, FELL);
        step(FELL + 1);
        assertEquals(AiHatchBase.DOWN, op.phase);
    }

    @Test
    void withSmokeInHandItGoesDownFirst() {
        // too shallow for smoke first by itself: the grenade's turn over, it would be down the ladder now
        long t = FELL + 800;
        var op = op(AiHatchBase.FRAG, false, 1, true, t);
        step(t + 1);
        assertEquals(AiHatchBase.HELD, op.phase);
        assertNotNull(op.smoker);
        assertTrue(op.sent.isEmpty());
        // down there: they go under it, close one after another
        op.smokeAt = t + 20;
        step(t + 20 + AiHatchPhasesBase.SMOKE_SETTLE);
        assertEquals(AiHatchBase.DOWN, op.phase);
        assertEquals(AiHatchPhasesBase.FAST_SPACING, op.spacing);
    }

    @Test
    void theSmokeNotGotDownNoneGoes() {
        long t = FELL + 800;
        // by the grenade's end, and first of all down a deep one
        for (boolean first : new boolean[] {false, true}) {
            var op = op(first ? AiHatchBase.HELD : AiHatchBase.FRAG, first, 1, true, t);
            op.first = first;
            if (first) op.smoker = f.bots.get(0);
            else step(t + 1);
            assertEquals(AiHatchBase.HELD, op.phase);
            long late = t + 2 + AiHatchPhasesBase.SMOKE_MAX;
            step(late);
            assertEquals(AiHatchBase.CONTAIN, op.phase, "first " + first);
            step(late + AiHatchPhasesBase.CONTAIN_MAX);
            assertEquals(AiHatchBase.CONTAIN, op.phase, "first " + first);
        }
    }

    @Test
    void noneWithSmokeNoneGoes() {
        long t = FELL + 800;
        var op = op(AiHatchBase.FRAG, false, 0, true, t);
        step(t + 1);
        assertEquals(AiHatchBase.CONTAIN, op.phase);
        assertTrue(op.sent.isEmpty());
        step(FELL + AiHatchPhasesBase.COSTLY_MEMORY);
        assertEquals(AiHatchBase.DOWN, op.phase);
    }
}
