package acup.ntmarms;

import java.util.Map;

/**
 * The flamers' pairs' state in the game, kept without the game's classes: where on the stream each bullet's hit was
 * ({@code ρ}: the centre burns more, FireTube) and the burning journal (the owner 2026-11-20, «2»: burning a flamer
 * put on, by its stream, a puddle of it or a lump, is the weapon's damage by the scheme; lava and fire of anything
 * else NTM's). A body lit by a pair burns by what its stream's hits left (each its burning share over the fuel's life,
 * the model's kernel) and by the fire it stands in or carries (a puddle, a lump on the ground or on it): of these the
 * strongest alone, and only once the stream has not hit for {@link FlamerRule#STANDING_AFTER} ticks, so the stream's own
 * time to kill stays what it is. The burning is dealt in {@link #BATCH} ticks' lumps (or at once when it is enough to
 * kill) and is put out with NTM's burning.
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
        return r == null ? 1.0 : acup.ntmarms.fire.FireTube.share(r);
    }

    // ---------------------------------------------------------------- the burning journal

    /** A pair's fire on a body: the pair, who lit it (an id, -1 for none), HP a tick, the last tick it burns. */
    private static final class Fire {
        String pair;
        int shooter = -1;
        double rate;
        long until = Long.MIN_VALUE;

        void of(String pair, int shooter) {
            this.pair = pair;
            this.shooter = shooter;
        }

        boolean on(long now) {
            return pair != null && now <= until;
        }

        void out() {
            pair = null;
            rate = 0;
            until = Long.MIN_VALUE;
        }
    }

    /** A body's burning: what the stream's hits left, HP a tick now and as each hit's ends, and the fire it stands in. */
    private static final class Burn {
        // the very body: the game's are equal by their id, and a player respawned has the dead one's
        final java.lang.ref.WeakReference<Object> body;
        final Fire stream = new Fire(), standing = new Fire();
        // the one of the two that burnt last: its pair, its shooter are the hurt's
        Fire last = stream;
        double pending;
        // HP a tick a hit's burning adds as it starts (the tick after the hit) and takes as it ends, by tick
        final double[] delta = new double[RING];
        long tick, dealt, hit = Long.MIN_VALUE;

        Burn(Object body, long now) {
            this.body = new java.lang.ref.WeakReference<>(body);
            tick = dealt = now;
        }

        void streamOut() {
            java.util.Arrays.fill(delta, 0);
            stream.out();
        }
    }

    private static final Map<Object, Burn> BURNS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    // the body's own burning, or null: another body's of the same id is not its
    private static Burn of(Object body) {
        Burn b = BURNS.get(body);
        return b != null && b.body.get() == body ? b : null;
    }

    private static Burn lit(Object body, long now) {
        Burn b = of(body);
        if (b == null) {
            // (out first: put alone would keep the other body as the key)
            BURNS.remove(body);
            BURNS.put(body, b = new Burn(body, now));
        }
        return b;
    }

    /**
     * A hit of {@code pair}'s stream by {@code shooter} (its id) on {@code body} at {@code now} leaves {@code rate} HP a
     * tick for {@code life} ticks.
     */
    public static void hit(Object body, String pair, int shooter, double rate, int life, long now) {
        if (!(rate > 0) || life <= 0) return;
        Burn b = lit(body, now);
        b.hit = now;
        b.stream.of(pair, shooter);
        // burning from the next tick on, life ticks (the model's kernel: a shot's 1/life a tick after it), whether the
        // body's tick of this one came before the hit or after
        long end = now + Math.min(life, RING - 2) + 1;
        b.delta[(int) Math.floorMod(now + 1, (long) RING)] += rate;
        b.delta[(int) Math.floorMod(end, (long) RING)] -= rate;
        b.stream.until = Math.max(b.stream.until, end);
    }

    /** Ticks a hit's burning on {@code body} still has to go at {@code now} (NTM's burning kept on as long), 0: none. */
    public static long left(Object body, long now) {
        Burn b = of(body);
        return b == null || b.stream.pair == null ? 0 : Math.max(0, b.stream.until - now);
    }

    /**
     * {@code body} is in a fire of {@code pair} that {@code shooter} lit (a puddle, a lump on the ground or on it): it
     * burns at {@code rate} HP a tick for {@code hold} ticks more. Fires do not add up: a stronger one takes the place of
     * the one before, a weaker or a like one of another's waits until that has burnt out.
     */
    public static void stand(Object body, String pair, int shooter, double rate, int hold, long now) {
        if (!(rate > 0) || hold <= 0) return;
        Burn b = lit(body, now);
        Fire f = b.standing;
        boolean same = f.shooter == shooter && pair.equals(f.pair), on = f.on(now);
        if (on && !same && !(rate > f.rate)) return;
        f.until = on && same ? Math.max(f.until, now + hold) : now + hold;
        f.of(pair, shooter);
        f.rate = rate;
    }

    /** Whether a pair's burning is on {@code body}. */
    public static boolean journaled(Object body) {
        return of(body) != null;
    }

    /**
     * Whether NTM's own hurts of the burning on {@code body} are left out for a pair's. The balance NTM's from now on
     * ({@code on}): the journal lets the body go, and what NTM's fire is still on it is NTM's again.
     */
    public static boolean ours(Object body, java.util.function.BooleanSupplier on) {
        if (of(body) == null) return false;
        if (on.getAsBoolean()) return true;
        BURNS.remove(body);
        return false;
    }

    /** The pair whose stream's hits burn on {@code body}, or null. */
    public static String streamOn(Object body) {
        Burn b = of(body);
        return b == null ? null : b.stream.pair;
    }

    /** The pair whose puddle or lump burns {@code body}, or null. */
    public static String standingOn(Object body) {
        Burn b = of(body);
        return b == null ? null : b.standing.pair;
    }

    /** A burning's hurt to deal: HP of the body's health, the pair and who lit it (an id, -1 for none). */
    public record Hurt(double hp, String pair, int shooter) {
    }

    /**
     * The body's tick at {@code now}: its burning's hurt to deal now, or null (none yet). {@code stream}, {@code standing}:
     * whether NTM's burning of that fire's fuel is on it (off: it is put out); {@code health}: what it has left. Its fires
     * burnt out or put out, the journal forgets it: any burning NTM still has on it is another's.
     */
    public static Hurt tick(Object body, boolean stream, boolean standing, boolean alive, double health, long now) {
        Burn b = of(body);
        if (b == null) return null;
        if (!alive) {
            BURNS.remove(body);
            return null;
        }
        // the body unticked for longer than the ring (unloaded): its hits' burning is over
        if (now - b.tick > RING) {
            b.streamOut();
            b.tick = now - 1;
        }
        if (!stream) b.streamOut();
        if (!standing) b.standing.out();
        // the ticks since its last (a tick each, a body's tick missed: each of them)
        for (long t = b.tick + 1; t <= now; t++) {
            int i = (int) Math.floorMod(t, (long) RING);
            b.stream.rate += b.delta[i];
            if (b.stream.rate < 1e-12) b.stream.rate = 0;
            b.delta[i] = 0;
            boolean waits = b.hit != Long.MIN_VALUE && t - b.hit <= FlamerRule.STANDING_AFTER;
            Fire f = !waits && b.standing.on(t) && b.standing.rate > b.stream.rate ? b.standing : b.stream;
            if (f.rate > 0) b.last = f;
            b.pending += f.rate;
        }
        b.tick = now;
        boolean over = (b.stream.pair == null || now >= b.stream.until) && (b.standing.pair == null || now >= b.standing.until);
        if (over) BURNS.remove(body);
        if (!(b.pending > 0) || !over && now - b.dealt < BATCH && b.pending < health) return null;
        var hurt = new Hurt(b.pending, b.last.pair, b.last.shooter);
        b.pending = 0;
        b.dealt = now;
        return hurt;
    }

    /** The body leaves the journal (dead, gone). */
    public static void forget(Object body) {
        if (of(body) != null) BURNS.remove(body);
    }

    /** The stand: bodies in the journal now. */
    public static int burning() {
        return BURNS.size();
    }

    // ---------------------------------------------------------------- a turret's fire on a mob

    // the mobs a turret's flame, puddle or lump set alight, and the tick NTM's burning of it is over by
    private static final Map<Object, Long> TURRET_LIT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** A turret's fire at {@code now} keeps NTM's burning on {@code body}, no player's, for {@code hold} ticks. */
    public static void turretLit(Object body, int hold, long now) {
        TURRET_LIT.merge(body, now + hold, Math::max);
    }

    /**
     * Whether NTM's burning on {@code body} is a turret's: NTM's hurts of it name nobody, and it burns for as long as the
     * last of what lit it says.
     */
    public static boolean turretBurns(Object body, long now) {
        Long until = TURRET_LIT.isEmpty() ? null : TURRET_LIT.get(body);
        if (until == null) return false;
        if (now <= until) return true;
        TURRET_LIT.remove(body);
        return false;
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
