package acup.gunfeel;

import java.util.Map;

/**
 * The flamers' pairs' state in the game, kept without the game's classes: where on the stream each bullet's hit was
 * ({@code ρ}: the centre burns more, FireTube) and the burning journal (the owner 2026-11-20, «2»: burning a flamer
 * put on, by its stream, a puddle of it or a lump, is the weapon's damage by the scheme; lava and fire of anything
 * else NTM's). A body lit by a pair burns by what its hits left (each its burning share over the fuel's life, the
 * model's kernel), at least at one hit's rate while NTM's burning on it is kept going (a puddle, a lump), dealt in
 * {@link #BATCH} ticks' lumps (or at once when it is enough to kill), and is put out with NTM's burning.
 *
 * <p>Keyed by the bullets and bodies themselves, weakly; a value holds no game object (the shooter by its id). A body
 * dead or no more burning leaves the journal.
 */
public final class FlamerScheme {
    private FlamerScheme() {
    }

    /** Ticks a body's burning is dealt in at most (NTM's fire hurts each 40, balefire each 20). */
    public static final int BATCH = 10;
    // a ring of ticks long enough for the longest life
    private static final int RING = 512;

    // ---------------------------------------------------------------- where on the stream

    private static final Map<Object, Double> RHO = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** The bullet's hit now is {@code rho} off the stream's axis (0..1). */
    public static void rho(Object bullet, double rho) {
        RHO.put(bullet, rho);
    }

    /** The share of the pair's stream damage the bullet's hit takes (FireTube.share), 1 when not known. */
    public static double share(Object bullet) {
        Double r = bullet == null ? null : RHO.get(bullet);
        return r == null ? 1.0 : acup.gunfeel.fire.FireTube.share(r);
    }

    // ---------------------------------------------------------------- the burning journal

    /** A body's burning by a pair: the pair, who lit it, HP a tick now and as each hit's burning ends. */
    static final class Burn {
        // the very body: the game's are equal by their id, and a player respawned has the dead one's
        final java.lang.ref.WeakReference<Object> body;
        String pair;
        int shooter = -1;
        double rate, least, pending;
        // HP a tick a hit's burning adds as it starts (the tick after the hit) and takes as it ends, by tick
        final double[] delta = new double[RING];
        long tick = Long.MIN_VALUE, dealt = Long.MIN_VALUE, until = Long.MIN_VALUE;

        Burn(Object body) {
            this.body = new java.lang.ref.WeakReference<>(body);
        }
    }

    private static final Map<Object, Burn> BURNS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    // the body's own burning, or null: another body's of the same id is not its
    private static Burn of(Object body) {
        Burn b = BURNS.get(body);
        return b != null && b.body.get() == body ? b : null;
    }

    /**
     * A hit of {@code pair} by {@code shooter} (its id) on {@code body} at {@code now} leaves {@code rate} HP a tick for
     * {@code life} ticks.
     */
    public static void hit(Object body, String pair, int shooter, double rate, int life, long now) {
        if (!(rate > 0) || life <= 0) return;
        Burn b = lit(body, pair, shooter, rate, now);
        // burning from the next tick on, life ticks (the model's kernel: a shot's 1/life a tick after it), whether the
        // body's tick of this one came before the hit or after
        long end = now + Math.min(life, RING - 2) + 1;
        b.delta[(int) Math.floorMod(now + 1, (long) RING)] += rate;
        b.delta[(int) Math.floorMod(end, (long) RING)] -= rate;
        b.until = Math.max(b.until, end);
    }

    /** Ticks a hit's burning on {@code body} still has to go at {@code now} (NTM's burning kept on as long), 0: none. */
    public static long left(Object body, long now) {
        Burn b = of(body);
        return b == null || b.until == Long.MIN_VALUE ? 0 : Math.max(0, b.until - now);
    }

    /**
     * {@code body} is lit by a pair's puddle or lump (or its hit): it burns at least at one hit's {@code rate} while
     * NTM's burning goes on.
     */
    public static Burn lit(Object body, String pair, int shooter, double rate, long now) {
        Burn b = of(body);
        if (b == null) {
            // (out first: put alone would keep the other body as the key)
            BURNS.remove(body);
            BURNS.put(body, b = new Burn(body));
        }
        if (b.tick == Long.MIN_VALUE) b.tick = now;
        if (b.dealt == Long.MIN_VALUE) b.dealt = now;
        b.pair = pair;
        b.shooter = shooter;
        b.least = rate;
        return b;
    }

    /** Whether a pair's burning is on {@code body} (NTM's own hurts of it are not dealt then). */
    public static boolean journaled(Object body) {
        return of(body) != null;
    }

    /** The pair whose burning is on {@code body}, or null. */
    public static String pairOn(Object body) {
        Burn b = of(body);
        return b == null ? null : b.pair;
    }

    /** Who lit {@code body} (an id), -1 for none. */
    public static int shooterOn(Object body) {
        Burn b = of(body);
        return b == null ? -1 : b.shooter;
    }

    /**
     * The body's tick at {@code now}: its burning's HP to deal now (0: none yet). {@code burning}: NTM's burning of the
     * fuel is on it (off: it is put out, the journal forgets it); {@code health}: what it has left.
     */
    public static double tick(Object body, boolean burning, boolean alive, double health, long now) {
        Burn b = of(body);
        if (b == null) return 0;
        if (!burning || !alive) {
            BURNS.remove(body);
            return 0;
        }
        // the body unticked for longer than the ring (unloaded): its hits' burning is over
        if (now - b.tick > RING) {
            java.util.Arrays.fill(b.delta, 0);
            b.rate = 0;
            b.tick = now - 1;
        }
        // the ticks since its last (a tick each, a body's tick missed: each of them)
        for (long t = b.tick + 1; t <= now && t - b.tick <= RING; t++) {
            int i = (int) Math.floorMod(t, (long) RING);
            b.rate += b.delta[i];
            if (b.rate < 1e-12) b.rate = 0;
            b.delta[i] = 0;
            b.pending += Math.max(b.rate, b.least);
        }
        b.tick = now;
        if (b.pending > 0 && (now - b.dealt >= BATCH || b.pending >= health)) {
            double out = b.pending;
            b.pending = 0;
            b.dealt = now;
            return out;
        }
        return 0;
    }

    /** The body leaves the journal (dead, gone). */
    public static void forget(Object body) {
        if (of(body) != null) BURNS.remove(body);
    }

    /** The stand: bodies in the journal now. */
    public static int burning() {
        return BURNS.size();
    }

    // ---------------------------------------------------------------- a burning's hurt under way

    private static final ThreadLocal<Object> BURN_NOW = new ThreadLocal<>();

    /** Runs the pair's burning's hurt on {@code body}: the scheme takes it as it is (its armour in it already). */
    public static <T> T burnNow(Object body, java.util.function.Supplier<T> hurt) {
        Object was = BURN_NOW.get();
        BURN_NOW.set(body);
        try {
            return hurt.get();
        } finally {
            if (was != null) BURN_NOW.set(was);
            else BURN_NOW.remove();
        }
    }

    /** A pair's burning's hurt is under way on {@code body}. */
    public static boolean burningNow(Object body) {
        Object b = BURN_NOW.get();
        return b != null && b == body;
    }

    /** A pair's burning's hurt is under way (on whom: {@link #burningNow}). */
    public static boolean burningNow() {
        return BURN_NOW.get() != null;
    }
}
