package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.Body;

// A bot's answers by its brain (AiBotBase.soldier and on): 26.2's AiBot's as they were, its brain a soldier or not;
// and its senses' tick (sense): a look on its own tick of the period, none between.
class AiBotBrainTest {
    static final class Minded extends AiBotBase {
        @Nullable AiBrainBase<?> brain;
        int primedAsked;

        Minded(Body body) {
            super(body, SensesTest.P);
        }

        @Override public @Nullable AiBrainBase<?> brain() { return brain; }
        @Override protected AiEntryBase.@Nullable Primed primed(long tick) {
            primedAsked++;
            return null;
        }
        @Override public AiRole role() { throw new AssertionError(); }
        @Override public boolean marksman() { throw new AssertionError(); }
        @Override public boolean perched() { throw new AssertionError(); }
        @Override public boolean atPerch() { throw new AssertionError(); }
        @Override public boolean grenadier() { throw new AssertionError(); }
        @Override public @Nullable Object serverLevel() { throw new AssertionError(); }
        @Override public acup.gunfeel.host.@Nullable WorldView world() { throw new AssertionError(); }
        @Override public AiMoverBase mover() { throw new AssertionError(); }
        @Override public AiGunnerBase gunner() { throw new AssertionError(); }
        @Override public AiProneBase prone() { throw new AssertionError(); }
        @Override public AiStoopBase stoop() { throw new AssertionError(); }
        @Override public AiDashBase dash() { throw new AssertionError(); }
    }

    private static String answers(AiBotBase b) {
        return b.soldier() + " " + b.onTheMove() + " " + b.inCover() + " " + b.searching() + " " + b.fallingBack() + " " + b.fightsFallen(7);
    }

    @Test
    void aSoldiersModesAndNoneForAnotherBrain() {
        Minded b = new Minded(AiBotPerceiveTest.body(new SensesBaseTest.Fake(0, 64, 0), 1, true, "own"));
        assertEquals("false false false false false false", answers(b), "no brain");
        b.brain = (AiBrainBase<AiBotBase>) (bot, tick) -> { };
        assertEquals("false false false false false false", answers(b), "not a soldier");
        try (SoldierFixture f = new SoldierFixture(false, 1, 0)) {
            SoldierFixture.Soldier s = f.s;
            b.brain = s;
            s.mode = AiSoldierBase.Mode.IDLE;
            assertEquals("true false false false false false", answers(b));
            s.mode = AiSoldierBase.Mode.SEARCH;
            assertEquals("true true false true false false", answers(b));
            s.mode = AiSoldierBase.Mode.COVER;
            assertEquals("true false false false false false", answers(b), "in its cover with no spot");
            s.spot = new CoverQuery.Spot(PosLong.block(4, 64, 4), 0, 0, false, Long.MIN_VALUE, new long[0]);
            for (AiSoldierBase.Mode m : new AiSoldierBase.Mode[] {AiSoldierBase.Mode.COVER, AiSoldierBase.Mode.PEEK, AiSoldierBase.Mode.HOLD})  {
                s.mode = m;
                assertEquals("true false true false false false", answers(b), m.name());
            }
            s.mode = AiSoldierBase.Mode.TO_COVER;
            assertEquals("true true false false false false", answers(b));
            s.backTo = s.spot.cell();
            assertEquals("true true false false true false", answers(b), "falling back");
            b.fought = new TargetMemory.Contact(7);
            s.why = AiThoughtsBase.Why.FOUGHT;
            assertTrue(b.fightsFallen(7));
            assertFalse(b.fightsFallen(8));
        }
    }

    @Test
    void aLookOnItsOwnTickOfThePeriod() {
        SensesTest.Blocks blocks = new SensesTest.Blocks();
        Body self = AiBotPerceiveTest.body(new SensesBaseTest.Fake(0, 64, 0), 3, true, "own");
        Minded b = new Minded(self);
        Body[] targets = {AiBotPerceiveTest.body(new SensesBaseTest.Fake(10, 64, 0), 9, true, null)};
        int period = SensesTest.P.period();
        int looked = 0;
        for (long t = 0; t < 4L * period; t++) {
            b.sense(blocks, null, SensesBaseTest.UPRIGHT, targets, 1, t);
            if ((t + 3) % period == 0) looked++;
            assertEquals(looked, b.primedAsked, "at " + t);
        }
        assertTrue(looked >= 4);
    }
}
