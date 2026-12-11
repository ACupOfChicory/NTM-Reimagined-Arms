package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

// Tracers' choice of shots as it was (main fd26003: handle's checks, traced, replaces) against TracerChoice, on every
// mix of speed, colours, shell and switches: the answer and which of the game's answers were asked, in what order.
class TracerChoiceSameTest {
    record Round(float velocity, boolean colored, boolean shell) {
    }

    static final List<String> ASKED = new ArrayList<>();
    static final int[] NONE = new int[0], UNDRAWN = {0, 0}, COLORS = {1, 2};

    static int[] colors(Round r) {
        ASKED.add("colors");
        return r.colored ? COLORS : NONE;
    }

    static boolean shell(Round r) {
        ASKED.add("shell");
        return r.shell;
    }

    static float velocity(Round r) {
        ASKED.add("velocity");
        return r.velocity;
    }

    static final TracerChoice<Round> CHOICE = new TracerChoice<>(new TracerChoice.Staff<>() {
        public float velocity(Round r) { return TracerChoiceSameTest.velocity(r); }
        public boolean colored(Round r) { return colors(r) != NONE; }
        public boolean shell(Round r) { return TracerChoiceSameTest.shell(r); }
    });

    // handle as it was, from the switches on: "off" (untracked), "slow", "untracked", or the colours taken
    static String oldHandle(boolean tracers, boolean holes, boolean fx, Round config) {
        if (!tracers && !holes && !fx) return "off";
        if (velocity(config) < 5F) return "slow";
        int[] c = colors(config);
        if (c == NONE && shell(config)) c = UNDRAWN;
        if (c == NONE) return "untracked";
        return c == UNDRAWN ? "undrawn" : "drawn";
    }

    static String newHandle(boolean tracers, boolean holes, boolean fx, Round config) {
        if (!TracerChoice.anyOn(tracers, holes, fx)) return "off";
        switch (CHOICE.kind(config)) {
            case SLOW: return "slow";
            case NONE: return "untracked";
            case UNDRAWN: return "undrawn";
            default:
                colors(config);
                return "drawn";
        }
    }

    static boolean oldTraced(Round config) {
        return velocity(config) >= 5F && (colors(config) != NONE || shell(config));
    }

    static boolean oldReplaces(boolean announces, boolean tracers, Round config) {
        return announces && tracers && config != null && velocity(config) >= 5F && colors(config) != NONE;
    }

    @Test
    void sameAnswersSameAsks() {
        float[] speeds = {Float.NaN, Float.NEGATIVE_INFINITY, -5F, 0F, 4.9999995F, 5F, Math.nextUp(5F), 30F, Float.POSITIVE_INFINITY};
        boolean[] tf = {false, true};
        for (float v : speeds) for (boolean colored : tf) for (boolean shell : tf) {
            Round r = new Round(v, colored, shell);
            for (boolean a : tf) for (boolean b : tf) for (boolean c : tf) {
                String where = r + " " + a + b + c;
                ASKED.clear();
                String old = oldHandle(a, b, c, r);
                List<String> oldAsked = new ArrayList<>(ASKED);
                ASKED.clear();
                assertEquals(old, newHandle(a, b, c, r), where);
                // the new handle asks the colours once more for a drawn round (the cache's map lookup, no draw)
                List<String> want = new ArrayList<>(oldAsked);
                if (old.equals("drawn")) want.add("colors");
                assertEquals(want, ASKED, where);
            }
            ASKED.clear();
            boolean ot = oldTraced(r);
            List<String> oldAsked = new ArrayList<>(ASKED);
            ASKED.clear();
            assertEquals(ot, CHOICE.traced(r), r.toString());
            assertEquals(oldAsked, ASKED, r.toString());
            for (boolean announces : tf) for (boolean tracers : tf) for (Round x : new Round[] {r, null}) {
                ASKED.clear();
                boolean or = oldReplaces(announces, tracers, x);
                oldAsked = new ArrayList<>(ASKED);
                ASKED.clear();
                assertEquals(or, CHOICE.replaces(announces, tracers, x), x + " " + announces + tracers);
                assertEquals(oldAsked, ASKED, x + " " + announces + tracers);
            }
        }
    }
}
