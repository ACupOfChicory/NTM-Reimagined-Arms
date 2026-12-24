package acup.gunfeel.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

import org.junit.jupiter.api.Test;

import acup.gunfeel.guard.Floods.What;
import acup.gunfeel.guard.GuardSettings.Mode;

/** A client that floods the server is cut to what the server can do; an honest one loses nothing. */
class FloodsTest {
    static GuardSettings mode(Mode m) {
        var d = GuardSettings.DEFAULTS;
        return new GuardSettings(m, d.pathMargin(), d.targetMargin(), d.headMargin(), d.maxRewindMs());
    }

    // of a thousand a second for ten seconds
    static int flood(Mode m, What what) {
        var floods = new Floods();
        int n = 0;
        for (int ms = 0; ms < 10_000; ms++) if (floods.allow("liar", what, ms, mode(m))) n++;
        return n;
    }

    @Test
    void aFlood() {
        for (What w : What.values()) {
            assertEquals(10_000, flood(Mode.OFF, w), "as it was");
            assertEquals(10_000, flood(Mode.WATCH, w), "watched only");
            int n = flood(Mode.ON, w);
            assertTrue(n <= w.once + 10 * w.second + 1 && n >= w.once, w + ": " + n);
        }
    }

    @Test
    void anHonestClient() {
        var on = mode(Mode.ON);
        var floods = new Floods();
        // a report each tick, and all those of a wire that stood still for ten seconds at once
        for (int t = 0; t < 2000; t++) assertTrue(floods.allow("a", What.REPORT, t * 50L, on));
        for (int i = 0; i < 200; i++) assertTrue(floods.allow("a", What.REPORT, 110_000, on));
        for (int i = 1; i < 200; i++) assertTrue(floods.allow("a", What.REPORT, 110_000 + i * 50L, on));
        // another's flood is not theirs
        for (int i = 0; i < 5000; i++) floods.allow("liar", What.SELECT, 0, on);
        assertTrue(floods.allow("a", What.SELECT, 0, on));
        // down and up twice a second
        for (int i = 0; i < 100; i++) assertTrue(floods.allow("a", What.LIE, i * 500L, on));
    }

    record Mesh(String player, int n, long cost) {
    }

    // one turn of adding, then ticks till nothing waits: what is done by each
    static List<List<Mesh>> ticks(Turns<String, Mesh> turns, List<Mesh> done, List<Mesh> asked) {
        List<List<Mesh>> out = new ArrayList<>();
        for (Mesh m : asked) turns.add(m.player, m, m.cost, 1);
        do {
            out.add(List.copyOf(done));
            done.clear();
            turns.tick();
        } while (!done.isEmpty());
        return out;
    }

    @Test
    void heavyWorkWaitsItsTurn() {
        List<Mesh> done = new ArrayList<>(), asked = new ArrayList<>();
        var turns = new Turns<String, Mesh>(100, 250, 50, done::add);
        for (int i = 0; i < 60; i++) asked.add(new Mesh("liar", i, 100));
        for (int i = 0; i < 40; i++) asked.add(new Mesh("honest", i, 2));
        var ticks = ticks(turns, done, asked);
        ToIntFunction<List<Mesh>> cost = l -> l.stream().mapToInt(m -> (int) m.cost).sum();
        for (var t : ticks) {
            assertTrue(cost.applyAsInt(t) <= 250);
            assertTrue(t.stream().filter(m -> m.player.equals("liar")).count() <= 1);
        }
        assertEquals(40, ticks.getFirst().stream().filter(m -> m.player.equals("honest")).count(), "the honest one's all at once");
        assertEquals(51, ticks.stream().flatMap(List::stream).filter(m -> m.player.equals("liar")).count(), "past the most that may wait: dropped");
        // each player's in the order they came
        for (String p : List.of("liar", "honest")) {
            var n = ticks.stream().flatMap(List::stream).filter(m -> m.player.equals(p)).map(Mesh::n).toList();
            assertEquals(n.stream().sorted().toList(), n);
        }
        assertEquals(0, turns.waiting());
    }

    @Test
    void nobodyIsLeftForGood() {
        List<Mesh> done = new ArrayList<>(), asked = new ArrayList<>();
        var turns = new Turns<String, Mesh>(100, 250, 50, done::add);
        for (int i = 0; i < 20; i++) for (int p = 0; p < 10; p++) asked.add(new Mesh("p" + p, i, 100));
        var ticks = ticks(turns, done, asked);
        int[] had = new int[10];
        for (int t = 0; t < 50; t++) for (Mesh m : ticks.get(t)) had[m.player.charAt(1) - '0']++;
        for (int n : had) assertTrue(n >= 8 && n <= 12, java.util.Arrays.toString(had));
        assertEquals(200, ticks.stream().mapToInt(List::size).sum());
    }
}
