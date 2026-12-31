package acup.ntmarms;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * When the gun in hand fired, for its model's kick. NTM stamps a gun as the shot's animation arrives, whatever the
 * camera, but the gun is drawn in first person only: a stamp first looked at there may be seconds old. So the stamp is
 * looked at every frame and a new one's time is kept. NTM's own clock does not tell a shot's age: it goes by whole
 * ticks, several of them in one slow frame, and a fresh shot would look 50 or 100 ms old. G is the version's gun, by
 * identity; times are the mod's clock (GunClock.nanos).
 */
final class ShotWatch<G> {
    private static final class Seen {
        long stamp;
        // the last new stamp: when it was noticed, in which frame, and whether its kick was given out
        long at, frame;
        boolean played = true;
    }

    private final Map<G, Seen> guns = new IdentityHashMap<>();
    private long frame;

    /** Every frame, drawn or not: the gun in hand and its newest stamp. */
    void frame(G gun, long stamp, long now) {
        frame++;
        Seen s = guns.get(gun);
        if (s == null) {
            // what it fired before it was first seen is not a new shot
            s = new Seen();
            guns.put(gun, s);
        } else if (stamp > s.stamp) {
            s.at = now;
            s.frame = frame;
            s.played = false;
        }
        s.stamp = stamp;
    }

    /**
     * The gun is drawn in first person: how long ago its new shot was, 0 for one of this very frame, -1 for no new shot.
     * Each shot is told once, and only the last of those made meanwhile.
     */
    long age(G gun, long stamp, long now) {
        Seen s = guns.get(gun);
        if (s == null) {
            s = new Seen();
            s.stamp = stamp;
            guns.put(gun, s);
            return -1L;
        }
        // not noticed yet: a gun drawn that is not the one in hand (a slot changed)
        if (stamp > s.stamp) {
            s.stamp = stamp;
            s.played = true;
            return 0L;
        }
        s.stamp = stamp;
        if (s.played) return -1L;
        s.played = true;
        return s.frame == frame ? 0L : Math.max(0L, now - s.at);
    }
}
