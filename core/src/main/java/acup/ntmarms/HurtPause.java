package acup.ntmarms;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The guns that let the whole magazine go in one press (a rocket launcher, a double barrel, the nuclear .50): the balance's
 * table counts two seconds between two such presses, of one gun or of several. NTM holds each gun by its own reload alone,
 * so a belt of loaded launchers would fire as fast as one can draw them.
 */
final class HurtPause {
    private HurtPause() {
    }

    /** the least pause, in ticks, that makes a press one of these */
    static final int LONE = 40;

    private record Press(long at, int pause) {
    }

    private static final Map<UUID, Press> LAST = new ConcurrentHashMap<>();

    /** a press of the least pause {@code delay} has to wait for the one before; the shots of one press do not */
    static boolean held(UUID owner, int delay, long now) {
        if (delay < LONE) return false;
        Press last = LAST.get(owner);
        return last != null && now > last.at && now - last.at < last.pause;
    }

    static void fired(UUID owner, int delay, long now) {
        if (delay >= LONE) LAST.put(owner, new Press(now, delay));
    }

    /** ticks between the NCRPA suit's rockets: NTM's ten make it eight times the table's */
    static final int SHOULDER = 80;

    // the owner's, not the held gun's as NTM has it: another gun in the hand does not reload the suit
    private static final Map<UUID, Long> ROCKETS = new ConcurrentHashMap<>();

    static boolean shoulderHeld(UUID owner, long now) {
        Long last = ROCKETS.get(owner);
        return last != null && now >= last && now - last < SHOULDER;
    }

    static void shoulderFired(UUID owner, long now) {
        ROCKETS.put(owner, now);
    }

    static void sweep(long now) {
        ROCKETS.values().removeIf(at -> now < at || now - at >= SHOULDER);
        LAST.values().removeIf(p -> now < p.at || now - p.at >= p.pause);
    }

    static void forget() {
        LAST.clear();
        ROCKETS.clear();
    }
}
