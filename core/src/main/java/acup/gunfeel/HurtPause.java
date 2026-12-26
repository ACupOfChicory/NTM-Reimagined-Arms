package acup.gunfeel;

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

    static void sweep(long now) {
        LAST.values().removeIf(p -> now < p.at || now - p.at >= p.pause);
    }

    static void forget() {
        LAST.clear();
    }
}
