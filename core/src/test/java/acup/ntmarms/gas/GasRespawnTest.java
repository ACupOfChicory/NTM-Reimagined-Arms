package acup.ntmarms.gas;

import static acup.ntmarms.gas.GasServerBaseTest.count;
import static acup.ntmarms.gas.GasServerBaseTest.enter;
import static acup.ntmarms.gas.GasServerBaseTest.game;
import static acup.ntmarms.gas.GasServerBaseTest.ticks;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import acup.ntmarms.gas.GasServerBaseTest.Game;
import acup.ntmarms.gas.GasServerBaseTest.Mob;
import acup.ntmarms.gas.GasServerBaseTest.Port;

// What a player's client is told of its dose when the player gets another body or another level: it keeps the last numbers
// sent, the ban on sprinting with them
class GasRespawnTest {
    private static String lastState(Game g) {
        for (int i = g.log.size() - 1; i >= 0; i--) if (g.log.get(i).startsWith("State ")) return g.log.get(i);
        return "none";
    }

    @Test
    void theOneRespawnedIsToldItIsClean() {
        Object level = new Object();
        // the new body: another object, the same player
        Mob old = new Mob(7), fresh = new Mob(7);
        Game g = game(level, old);
        Port p = new Port(g);
        old.f.serverPlayer = true;
        old.f.state = new GasState();
        old.f.state.dose[GasState.CHLORINE] = 3F;
        GasServerBase.joined(level, old.body, p);
        ticks(g, p, 5, level);
        assertTrue(lastState(g).endsWith(" true"), "it may not run: " + lastState(g));
        old.f.alive = false;
        ticks(g, p, 20, level);
        g.mobs.clear();
        enter(g, level, fresh);
        fresh.f.serverPlayer = true;
        int told = count(g.log, "State ");
        GasServerBase.respawned(fresh.body, p);
        ticks(g, p, 20, level);
        assertEquals(told + 1, count(g.log, "State "), "told once");
        assertEquals("State 7 [0.0, 0.0, 0.0, 0.0] 0.0 false", lastState(g));
        // one that had nothing in it is told nothing
        GasServerBase.respawned(fresh.body, p);
        assertEquals(told + 1, count(g.log, "State "));
        GasServerBase.forget(level);
    }

    @Test
    void aLiveDoseIsToldAgainInTheNextLevel() {
        Object a = new Object(), b = new Object();
        Mob m = new Mob(8);
        Game g = game(a, m);
        Port p = new Port(g);
        m.f.serverPlayer = true;
        m.f.state = new GasState();
        m.f.state.dose[GasState.CHLORINE] = 3F;
        GasServerBase.joined(a, m.body, p);
        ticks(g, p, 1, a, b);
        assertEquals(1, count(g.log, "State "));
        // through a portal at once: its numbers went out a tick ago, and go out again
        m.f.level = b;
        GasServerBase.joined(b, m.body, p);
        ticks(g, p, 1, a, b);
        assertEquals(2, count(g.log, "State "), "the live dose again");
        assertTrue(lastState(g).endsWith(" true"), lastState(g));
        // back from the End the game makes a new body with the dose in it: not told it is clean
        GasServerBase.respawned(m.body, p);
        assertEquals(2, count(g.log, "State "));
        GasServerBase.forget(a);
        GasServerBase.forget(b);
        GasServerBase.forgetPlayer(m.f.uuid);
    }
}
