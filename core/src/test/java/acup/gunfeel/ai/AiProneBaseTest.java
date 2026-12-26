package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import acup.gunfeel.host.Body;

import org.junit.jupiter.api.Test;

// A mob lying down, off the game: the terms it may lie on, read in the game's order and no further than the first
// that fails; the shooter of a near miss told once.
class AiProneBaseTest {
    /** a Body answering these reads, each read written down */
    private static Body body(Map<String, Object> answers, List<String> read) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
            read.add(m.getName());
            Object v = answers.get(m.getName());
            if (v == null) throw new UnsupportedOperationException(m.getName());
            return v;
        });
    }

    private static Map<String, Object> standing() {
        return Map.of("alive", true, "onGround", true, "inWater", false, "passenger", false, "sleeping", false, "stance", Stance.STAND);
    }

    @Test
    void itMayLieOnAPlayersTermsReadInTheGamesOrder() {
        List<String> read = new ArrayList<>();
        assertFalse(AiProneBase.may(body(standing(), read), false));
        assertEquals(List.of(), read, "the prone key off: nothing of the mob read");
        assertTrue(AiProneBase.may(body(standing(), read), true));
        assertEquals(List.of("alive", "onGround", "inWater", "passenger", "sleeping"), read);
        read.clear();
        Map<String, Object> wet = new java.util.HashMap<>(standing());
        wet.put("inWater", true);
        assertFalse(AiProneBase.may(body(wet, read), true));
        assertEquals(List.of("alive", "onGround", "inWater"), read);
    }

    @Test
    void theShooterOfANearMissToldOnce() {
        List<String> read = new ArrayList<>();
        AiProneBase p = new AiProneBase(body(standing(), read), () -> true);
        Body shooter = body(standing(), new ArrayList<>());
        p.pass(shooter, 1.0, 3.0, false, 100);
        p.pass(null, 1.5, 3.0, false, 100);
        assertSame(shooter, p.watchShots(100));
        assertNull(p.watchShots(101));
        p.pass(shooter, AiProneBase.NEAR + 0.5, 3.0, false, 102);
        assertNull(p.watchShots(102), "past NEAR: no near miss");
        assertEquals(2, p.nearMisses);
        assertFalse(p.lying());
    }

    /** a mob whose stance is what it was last told to take */
    private static final class Fallen {
        final Map<String, Object> is = new java.util.HashMap<>(standing());
        boolean room = true, runs;
        final List<String> free = new ArrayList<>();
        final Body mob = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) ->
                m.getName().equals("typeBox") ? null : is.get(m.getName()));
        final acup.gunfeel.host.WorldView level = (acup.gunfeel.host.WorldView) Proxy.newProxyInstance(Body.class.getClassLoader(),
                new Class<?>[] {acup.gunfeel.host.WorldView.class}, (p, m, a) -> room);
        final Stride mover = (Stride) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Stride.class}, (p, m, a) ->
                m.getReturnType() == boolean.class ? (Object) runs : null);
        final AiDashBase dash = new AiDashBase();
        final AiProneBase prone = new AiProneBase(mob, () -> false, (b, s) -> is.put("stance", s));
        long tick = 1000;

        boolean lies() {
            prone.tick(level, mover, tick++, false, dash);
            return prone.lying();
        }
    }

    @Test
    void thrownDownItLiesForTheTicksWhateverItsMindWantsAndGetsUpAtOnce() {
        Fallen f = new Fallen();
        f.runs = true;
        // in the air of the push, with the prone key off, out of a roll
        f.is.put("onGround", false);
        f.dash.begin(PoseAction.ROLL, f.tick);
        assertTrue(f.prone.knockDown(20));
        for (int i = 0; i < 20; i++) assertTrue(f.lies(), "tick " + i);
        assertFalse(f.dash.on(f.tick));
        assertFalse(f.lies());
        assertEquals(0, f.prone.shortLies + f.prone.briefLies);
    }

    @Test
    void itFallsNotWhenItLiesOrRidesOrSwims() {
        Fallen f = new Fallen();
        assertTrue(f.prone.knockDown(20));
        f.lies();
        assertFalse(f.prone.knockDown(20), "it lies");
        for (String no : List.of("passenger", "inWater", "sleeping")) {
            Fallen g = new Fallen();
            g.is.put(no, true);
            assertFalse(g.prone.knockDown(20), no);
        }
    }

    @Test
    void waterOrARideEndsTheFall() {
        for (String no : List.of("passenger", "inWater")) {
            Fallen f = new Fallen();
            f.prone.knockDown(20);
            assertTrue(f.lies());
            f.is.put(no, true);
            assertFalse(f.lies(), no);
            f.is.put(no, false);
            assertFalse(f.lies(), no + ": over for good");
        }
    }

    @Test
    void underALowRoofItGetsUpWhenThereIsRoom() {
        Fallen f = new Fallen();
        f.prone.knockDown(2);
        f.lies();
        f.lies();
        f.room = false;
        assertTrue(f.lies());
        f.room = true;
        assertFalse(f.lies());
    }
}
