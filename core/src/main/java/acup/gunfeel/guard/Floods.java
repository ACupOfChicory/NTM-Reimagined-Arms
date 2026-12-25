package acup.gunfeel.guard;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How often a player's client may say one thing. An honest client never comes near: these are for one that floods the
 * server with work. What is over is dropped, and nobody is thrown out: the server decides such a bullet's hits itself,
 * and the player who lies down too often stays up.
 */
public final class Floods {
    /** so many a second, and so many at once: a connection that stood still delivers all it held back together */
    public enum What {
        /** the hits of its bullets, one a tick */
        REPORT(40, 400),
        /** the round to load next, the lock on it */
        SELECT(10, 10),
        /** lying down; getting up is always let */
        LIE(2, 3);

        final double second, once;

        What(double second, double once) {
            this.second = second;
            this.once = once;
        }
    }

    // what is left at a time
    private static final class Left {
        double n;
        long at;
    }

    /** how many were over */
    public static final Map<What, Integer> OVER = new ConcurrentHashMap<>();

    private final Map<Object, Map<What, Left>> players = new WeakHashMap<>();

    /** {@code now}: ms. true: the server goes on with it */
    public synchronized boolean allow(Object player, What what, long now, GuardSettings guard) {
        if (!guard.checks()) return true;
        Left left = players.computeIfAbsent(player, k -> new EnumMap<>(What.class)).computeIfAbsent(what, k -> {
            Left l = new Left();
            l.n = what.once;
            l.at = now;
            return l;
        });
        left.n = Math.min(what.once, left.n + Math.max(0, now - left.at) * what.second / 1000);
        left.at = now;
        if (left.n >= 1) {
            left.n--;
            return true;
        }
        OVER.merge(what, 1, Integer::sum);
        return !guard.refuses();
    }
}
