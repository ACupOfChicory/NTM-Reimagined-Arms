package acup.ntmarms.shock;

import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Who is shocked (ShockServer in 26.2): each one's shock in game ticks, and the ones whose speed it holds down now. The
 * version answers the game's questions (whether {@code e} is on the client, its level's time, whether it is alive) and
 * sets the slowness; the rules are here. Not synchronized: the version's callers hold one lock round every call.
 *
 * @param <E> a living one of the game's
 */
public abstract class ShockStates<E> extends ShockServerBase {
    /** game ticks: when the shock started, how long at full, until when it lasts (faded out), until when it does not take again */
    public record State(long start, int full, long until, long immuneUntil) {
    }

    private final Map<E, State> state = new WeakHashMap<>();
    // the ones whose speed the shock holds down now
    private final Set<E> slowed = Collections.newSetFromMap(new WeakHashMap<>());

    protected ShockStates() {
    }

    /** {@code e} is null or on the client: no shock there */
    protected abstract boolean client(E e);

    /** the game time of {@code e}'s level */
    protected abstract long time(E e);

    /** {@code e} alive and not removed */
    protected abstract boolean live(E e);

    /** SLOW times {@code k} off {@code e}'s speed (0: none); {@link #slowBy} and {@link #resets} say what */
    protected abstract void slow(E e, float k);

    /** whether a shock holds {@code e} now (on the server) */
    public boolean shocked(E e) {
        if (client(e)) return false;
        State s = state.get(e);
        return s != null && time(e) < s.until;
    }

    /** whether a hit on {@code e} now finds it shocked or immune (and shocks it no more): a repeated hit */
    public boolean repeat(E e) {
        if (!on() || client(e)) return false;
        State s = state.get(e);
        return s != null && time(e) < s.immuneUntil;
    }

    /** the shock's strength on {@code e} now (on the server), 0 to 1: envelope */
    public float strength(E e) {
        if (client(e)) return 0F;
        State s = state.get(e);
        return s == null ? 0F : envelope(time(e) - s.start, s.full);
    }

    /** {@code e}'s shock or immunity at {@code now} (a hit adds nothing then), or null */
    public State immune(E e, long now) {
        State s = state.get(e);
        return s != null && now < s.immuneUntil ? s : null;
    }

    /** shocks {@code e} from {@code now}: shockSeconds at full, the fade, then shockImmunity; slowed from now on */
    public State start(E e, long now) {
        int ticks = Math.round(seconds() * 20F);
        long until = now + ticks + FADE_TICKS;
        State s = new State(now, ticks, until, until + Math.round(immunitySeconds() * 20F));
        state.put(e, s);
        slowed.add(e);
        return s;
    }

    /**
     * {@code e} died: its shock and its immunity end with it. By the dead one, before its next body is known by the same
     * number: the game takes two of one number for the same, and a record left would hold for the new body.
     */
    public void forget(E e) {
        state.remove(e);
        slowed.remove(e);
    }

    /** the stand: {until, immuneUntil} in game ticks, or null */
    public long[] state(E e) {
        State s = state.get(e);
        return s == null ? null : new long[] {s.until, s.immuneUntil};
    }

    /** the stand: no shock nor immunity left on anyone */
    public void clear() {
        for (E e : slowed) slow(e, 0F);
        slowed.clear();
        state.clear();
    }

    /** each server tick: the slowing follows the shock's strength, and goes when it ends (or the shock is turned off) */
    public void tick() {
        if (slowed.isEmpty()) return;
        boolean on = on();
        for (Iterator<E> it = slowed.iterator(); it.hasNext();) {
            E e = it.next();
            float k = live(e) ? strength(e) : 0F;
            // shock = false meanwhile: no slowing, but it comes back if turned on again within the shock
            slow(e, on ? k : 0F);
            if (k <= 0F) it.remove();
        }
    }

    /** the speed's modifier at {@code k} of the shock (above 0) */
    public static double slowBy(float k) {
        return -SLOW * k;
    }

    /** whether a modifier of {@code had} is set anew to {@code v} */
    public static boolean resets(double had, double v) {
        return Math.abs(had - v) > 1e-4;
    }
}
