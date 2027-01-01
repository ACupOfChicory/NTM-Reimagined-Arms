package acup.ntmarms;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * What comes apart and is one line of the table all the same (HurtDoorRule): a shot of the Shredder, whose beam lets
 * shells out where it strikes. However many of the pieces meet a person, together they take no more than the line. A hurt
 * is even in its share of the line, armour or none, so the shares are what is counted. Mobs do not come to the door:
 * theirs are NTM's.
 */
public final class HurtBurst {
    private HurtBurst() {
    }

    // a beam and the shells it has let out have one count, for as long as any of them is in the world
    private static final Map<Object, Map<Object, Double>> SHOTS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code beam} has let {@code shell} out */
    static void sheds(Object beam, Object shell) {
        SHOTS.put(shell, SHOTS.computeIfAbsent(beam, b -> new HashMap<>()));
    }

    /** what a hurt of {@code round}, a beam or a shell, that brings {@code share} of the line still brings to {@code target} */
    static double left(@Nullable Object round, Object target, double share) {
        return round == null ? share : left(SHOTS.computeIfAbsent(round, r -> new HashMap<>()), target, share);
    }

    private static double left(Map<Object, Double> had, Object target, double share) {
        double before = had.getOrDefault(target, 0.0), now = Math.max(0, Math.min(share, 1 - before));
        had.put(target, before + now);
        return now;
    }
}
