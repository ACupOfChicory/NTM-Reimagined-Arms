package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

/**
 * One grenade of the GL-54 bursting: its fragments are its whole blast, so however many of them meet a person, together
 * they take no more than the round's line of the table (HurtDoorRule). A hurt is even in its share of the line, armour
 * or none, so the shares are what is counted. Mobs do not come to the door: theirs are NTM's.
 */
public final class HurtBurst {
    private HurtBurst() {
    }

    // what each one has had of the line, while the burst under way flies; a burst takes one call, on the server's thread
    private static final ThreadLocal<Map<Object, Double>> HAD = new ThreadLocal<>();

    /** all the fragments of one burst fly within {@code fragments}; one set off by them counts for itself */
    public static void of(Runnable fragments) {
        Map<Object, Double> was = HAD.get();
        HAD.set(new HashMap<>());
        try {
            fragments.run();
        } finally {
            if (was == null) HAD.remove();
            else HAD.set(was);
        }
    }

    /** what a fragment that brings {@code share} of the line still brings to {@code target}: all of it outside a burst */
    static double left(Object target, double share) {
        Map<Object, Double> had = HAD.get();
        if (had == null) return share;
        double before = had.getOrDefault(target, 0.0), now = Math.max(0, Math.min(share, 1 - before));
        had.put(target, before + now);
        return now;
    }
}
