package acup.ntmarms.ai;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.PosLong;
import acup.ntmarms.ai.AiThoughtsBase.Why;

// One that knows of no foe and has no order, swimming (AiSoldierBase.idle): out of the water to the nearest bank, not
// left hanging where it forgot its foe.
class AiSoldierWaterTest {
    private final SoldierFixture f = new SoldierFixture(false, 1, 5);
    private final SoldierFixture.Bot bot = f.bots.get(0);

    @AfterEach
    void close() {
        f.close();
        AiSkill.override = null;
    }

    /** a tick with no foe, no noise, no order; swimming or not, a bank about it (the fixture's flat ground) or none */
    private void idle(int t, boolean water, boolean bank) {
        f.prepare(1, t);
        f.scenario = 0;
        f.populated = bank;
        f.water = water;
        f.climb = false;
        f.lying = false;
        f.arrived = false;
        f.failed = f.noWay = false;
        bot.memory.contacts().clear();
        bot.memory.quiet();
        if (t == 1) {
            f.s.mode = AiSoldierBase.Mode.IDLE;
            f.s.why = Why.IDLE;
            bot.mover.goal = Long.MIN_VALUE;
        }
        f.journal.clear();
        f.s.idle(bot, f.tick);
    }

    @Test
    void swimmingItMakesForTheBankAndKeepsToIt() {
        idle(1, true, true);
        long to = bot.mover.goal;
        assertNotEquals(Long.MIN_VALUE, to);
        assertEquals(4, PosLong.blockY(to));
        assertEquals(Why.ASHORE, f.s.why);
        assertEquals(AiSoldierBase.Mode.IDLE, f.s.mode);
        // on its way: the same place, its legs not stopped
        idle(2, true, true);
        assertEquals(to, bot.mover.goal);
        assertFalse(f.journal.stream().anyMatch(s -> s.startsWith("stop")), f.journal.toString());
        // out of the water: it stands
        idle(3, false, true);
        assertEquals(Long.MIN_VALUE, bot.mover.goal);
        assertTrue(f.s.why == Why.IDLE || f.s.why == Why.SENTRY, f.s.why.toString());
    }

    @Test
    void aBankItCannotGetToLeftForAnother() {
        idle(1, true, true);
        long to = bot.mover.goal;
        f.prepare(1, 2);
        f.scenario = 0;
        f.populated = f.water = f.failed = true;
        f.climb = f.lying = f.arrived = f.noWay = false;
        bot.memory.contacts().clear();
        bot.memory.quiet();
        f.s.idle(bot, f.tick);
        assertNotEquals(to, bot.mover.goal);
        assertNotEquals(Long.MIN_VALUE, bot.mover.goal);
    }

    @Test
    void noBankNearOrOnDryLandItStaysAsBefore() {
        idle(1, true, false);
        assertEquals(Long.MIN_VALUE, bot.mover.goal);
        assertEquals(Why.IDLE, f.s.why);
        idle(2, false, true);
        assertEquals(Long.MIN_VALUE, bot.mover.goal);
    }
}
