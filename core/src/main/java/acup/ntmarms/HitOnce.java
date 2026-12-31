package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * The creatures a bullet that goes through them has hit: each is hit once. NTM looks where a tick's way enters a box and
 * so meets a creature in one tick only; the mod counts a way begun inside one too (a shot point-blank), and a slow bolt
 * takes several ticks through a body. By identity; a few at most, so a list.
 */
public final class HitOnce<E> {
    private final List<E> hit = new ArrayList<>(4);

    public boolean had(E target) {
        for (int i = 0; i < hit.size(); i++) if (hit.get(i) == target) return true;
        return false;
    }

    /** the bullet meets this one: true the first time */
    public boolean first(E target) {
        if (had(target)) return false;
        hit.add(target);
        return true;
    }

    /** it was turned back (a ricochet): the ones it is no longer {@code inside} of it may meet again */
    public void turned(Predicate<E> inside) {
        hit.removeIf(inside.negate());
    }
}
