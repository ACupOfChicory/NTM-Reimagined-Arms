package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;

import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

// A hold off the game (AiHoldBase): fresh a tick after, its first SETTLE ticks no move, then its speed against 0.05.
class AiHoldBaseTest {
    /** a bot whose body moves at (mx, mz) */
    static AiBotBase bot(double mx, double mz) {
        Body b = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            if (!m.getName().equals("motion")) throw new AssertionError(m.getName());
            double[] o = (double[]) a[0];
            o[0] = mx;
            o[1] = 9;
            o[2] = mz;
            return null;
        });
        return AiBotBaseTest.bot(b);
    }

    @Test
    void aHoldIsFreshATickAfterAndBeginsAnewAfterAGap() {
        AiBotBase b = bot(0, 0);
        AiHoldBase.held(b, 100);
        assertEquals(100, b.holdSince);
        AiHoldBase.held(b, 101);
        assertEquals(100, b.holdSince, "a tick after: the same hold");
        assertTrue(AiHoldBase.holds(b, 102));
        assertFalse(AiHoldBase.holds(b, 103));
        AiHoldBase.held(b, 103);
        assertEquals(103, b.holdSince, "two ticks after: a new one");
    }

    @Test
    void movingNotInAHoldsFirstTicksThenBySpeed() {
        AiBotBase run = bot(0.03, 0.04), slow = bot(0.03, Math.nextDown(0.04));
        // held every tick, as a soldier holds
        for (long t = 100; t < 100 + AiHoldBase.SETTLE; t++) AiHoldBase.held(run, t);
        assertFalse(AiHoldBase.moving(run, 100 + AiHoldBase.SETTLE - 1), "still slowing from its run");
        AiHoldBase.held(run, 100 + AiHoldBase.SETTLE);
        assertTrue(AiHoldBase.moving(run, 100 + AiHoldBase.SETTLE), "0.05 itself is a move");
        assertFalse(AiHoldBase.moving(slow, 0));
        // out of a hold: by its speed at once
        assertTrue(AiHoldBase.moving(run, 1000));
    }

    /** a bot of this team (null: none) */
    static AiBotBase of(String team) {
        Body b = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            if (!m.getName().equals("team")) throw new AssertionError(m.getName());
            return team;
        });
        return AiBotBaseTest.bot(b);
    }

    @Test
    void ofTwoOfASideOnlyTheOneHoldingIsShielded() {
        AiBotBase x = of("red"), y = of("red"), z = of("blue");
        assertEquals(null, AiHoldBase.shielded(x, y, 100), "neither holds");
        AiHoldBase.held(x, 100);
        assertEquals(x, AiHoldBase.shielded(x, y, 100));
        assertEquals(x, AiHoldBase.shielded(y, x, 100));
        assertEquals(null, AiHoldBase.shielded(x, z, 100), "another side");
        AiHoldBase.held(y, 100);
        assertEquals(null, AiHoldBase.shielded(x, y, 100), "both hold");
        // no team is one side, "" as the game's none
        AiBotBase w = of(null), v = of("");
        AiHoldBase.held(w, 100);
        assertEquals(w, AiHoldBase.shielded(v, w, 100));
    }
}
