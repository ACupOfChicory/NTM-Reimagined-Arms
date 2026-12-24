package acup.gunfeel.gas;

import static acup.gunfeel.gas.GasServerBaseTest.game;
import static acup.gunfeel.gas.GasServerBaseTest.state;
import static acup.gunfeel.gas.GasServerBaseTest.ticks;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gas.GasServerBaseTest.Game;
import acup.gunfeel.gas.GasServerBaseTest.Mob;
import acup.gunfeel.gas.GasServerBaseTest.Port;

// A dose taken through a portal: the level left behind lets go of it
class GasPortalTest {
    // a dose for ten seconds and some, in one level or with a portal on the way (the game keeps the player's object)
    private static String dosed(boolean portal) throws Exception {
        Object a = new Object(), b = new Object();
        Mob m = new Mob(9);
        Game g = game(a, m);
        Port p = new Port(g);
        m.f.state = new GasState();
        m.f.state.dose[GasState.MUSTARD] = 10F;
        GasServerBase.joined(a, m.body, p);
        ticks(g, p, 50, a, b);
        if (portal) {
            m.f.level = b;
            GasServerBase.joined(b, m.body, p);
        }
        ticks(g, p, 200, a, b);
        assertEquals(portal, !GasServerBase.afflictedNow(a).contains(m.body), "looked at where it is only");
        GasServerBase.forget(a);
        GasServerBase.forget(b);
        return state(m.f.state) + " hurt " + g.log.stream().filter(s -> s.startsWith("hurtServer ")).toList();
    }

    @Test
    void throughAPortalTheDoseCountsOnce() throws Exception {
        assertEquals(dosed(false), dosed(true));
    }
}
