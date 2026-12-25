package acup.gunfeel;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * A receiver's numbers as the balance's gun lines have them, for an NTM whose receivers cannot be written to (NEXT
 * 1.0.5). They stand in for the receiver's own before the gun's weapon mods work on them, as a number written into the
 * receiver did. NTM keeps what it worked out for each set of mods for good: the changed ones are kept here instead, so
 * NTM's stay its own and a change of the balance is seen at once.
 */
public final class ReceiverChange {
    /** null: the receiver's own */
    public record Numbers(Integer delay, Boolean auto, Float damage) {
        static final Numbers NONE = new Numbers(null, null, null);
    }

    private record Made(Numbers numbers, ConcurrentHashMap<Object, Object> values) {
    }

    // sets of mods a server's players can have on one gun at a time; NTM's own store of them starts anew as well
    private static final int KEPT = 1024;
    private static final ThreadLocal<Numbers> WORKING = new ThreadLocal<>();

    private volatile Made made;

    /** the numbers of the receiver being worked out on this thread, none while NTM works out its own */
    public static Numbers working() {
        Numbers now = WORKING.get();
        return now == null ? Numbers.NONE : now;
    }

    /** what {@code read} reads of a receiver with nothing of it changed */
    public static <V> V own(Supplier<V> read) {
        WORKING.set(Numbers.NONE);
        try {
            return read.get();
        } finally {
            WORKING.remove();
        }
    }

    public void delay(int own, int value) {
        Numbers n = numbers();
        set(new Numbers(value == own ? null : value, n.auto, n.damage));
    }

    public void auto(boolean own, boolean value) {
        Numbers n = numbers();
        set(new Numbers(n.delay, value == own ? null : value, n.damage));
    }

    public void damage(float own, float value) {
        Numbers n = numbers();
        set(new Numbers(n.delay, n.auto, value == own ? null : value));
    }

    /**
     * the damage the weapon mods start from where NTM works it out by itself, from its data, outside {@link #values}:
     * {@code own}, NTM's, unless the balance has one for the receiver
     */
    public float damage(float own) {
        Float now = WORKING.get() != null ? null : numbers().damage;
        return now == null ? own : now;
    }

    /** the receiver's own numbers again, whatever they are by now */
    public void clear() {
        made = null;
    }

    public Numbers numbers() {
        Made now = made;
        return now == null ? Numbers.NONE : now.numbers;
    }

    private void set(Numbers n) {
        made = n.equals(Numbers.NONE) ? null : new Made(n, new ConcurrentHashMap<>());
    }

    /**
     * the receiver's values with the weapon mods {@code mods} on: {@code own}, NTM's, while nothing is changed, else
     * {@code work}'s, which reads {@link #working}
     */
    @SuppressWarnings("unchecked")
    public <V> V values(Object mods, Supplier<V> own, Supplier<V> work) {
        Made now = made;
        if (now == null || WORKING.get() != null) return own.get();
        Object got = now.values.get(mods);
        if (got == null) {
            WORKING.set(now.numbers);
            try {
                got = work.get();
            } finally {
                WORKING.remove();
            }
            if (now.values.size() >= KEPT) now.values.clear();
            now.values.put(mods, got);
        }
        return (V) got;
    }
}
