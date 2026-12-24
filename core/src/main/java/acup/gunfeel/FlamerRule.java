package acup.gunfeel;

import java.util.Map;

/**
 * The hand flamethrowers in the balance's scheme without the game (the owner 2026-11-20; bravo's model,
 * notes/balance/flamers/fl-tiers-report.md, «поправка», and variant C): a pair is a flamethrower and its fuel. Its tier
 * is its fuel's and its gun's step; its damage a hit {@code q} is split in three: the stream's own, the burning it
 * leaves (burnt out evenly over its fuel's {@link #LIFE}) and, balefire's, its radiation (taken down by the set's
 * radiation protection, 10^−rad). {@code q} is found so that holding the trigger kills the set in the ladder's time,
 * the fuel's share of hits {@link #P} counted ({@link #click}: the model's {@code calibrate}, the scheme's mode).
 *
 * <p>The fuel's character: gas quick and easy to hit with, diesel just burns, napalm sticky with damage over time,
 * balefire the top (sticky, more burning, radiation). Daybreaker's direct hit has the head's ×1.75 (variant C).
 */
public final class FlamerRule {
    private FlamerRule() {
    }

    /** The fuels, by FireStreamWidth's numbers: diesel, gas, napalm, balefire; NTM's ammo names. */
    public static final String[] AMMO = {"flame_diesel", "flame_gas", "flame_napalm", "flame_balefire"};
    /** The fuel's step on the ladder. */
    static final double[] TIER = {2, 2, 3, 4};
    /** The fuel's share of hits held on a body (the model's P; the gas's faster stream easier to hit with). */
    static final double[] P = {0.70, 0.82, 0.70, 0.70};
    /** The burning a hit leaves burns out over this many ticks. */
    public static final int[] LIFE = {100, 100, 200, 300};
    /** The fuel's damage: the stream's, the burning's, the radiation's (their sum 1). */
    static final double[][] SHARES = {{0.80, 0.20, 0}, {0.95, 0.05, 0}, {0.55, 0.45, 0}, {0.40, 0.50, 0.10}};
    /**
     * How many times longer than its stream a pair's fire takes to kill: a puddle, a lump on the ground or on the body, all
     * that is left of a stream, whoever's it is. It hurts, but one has to be hit to die.
     */
    static final double STANDING_SLOW = 10;
    /** The ticks without a hit of a stream after which such a fire counts: held on a body, a stream kills as it does alone. */
    static final int STANDING_AFTER = 20;
    /** The head's multiplier (the stream's own damage) and one hit's most there, HP of 20 (the model's 16). */
    public static final double HEAD = 1.75, HEAD_MOST = 16;
    /** The flamethrower whose shot is a blast (its hit: on what it struck), not a stream. */
    public static final String DAYBREAKER = "flamer_daybreaker";

    /** A flamethrower: its step over the fuel's, its ticks a shot, its magazine and reload (the model's GUNS). */
    record Gun(String name, int step, int delay, int mag, int reload, int projectiles) {
    }

    static final Map<String, Gun> GUNS = Map.of("flamer", new Gun("flamer", 0, 1, 300, 90, 1),
            "flamer_topaz", new Gun("flamer_topaz", 1, 1, 500, 90, 2),
            "flamer_daybreaker", new Gun("flamer_daybreaker", 2, 10, 50, 90, 1));

    /** The fuel of an ammo name, -1 for none of them. */
    public static int fuelOf(String ammo) {
        for (int i = 0; i < AMMO.length; i++) if (AMMO[i].equals(ammo)) return i;
        return -1;
    }

    /** Whether {@code gun} is one of the hand flamethrowers here. */
    public static boolean flamer(String gun) {
        return gun != null && GUNS.containsKey(gun);
    }

    /** The scheme's pair of a flamethrower and fuel (a beam's: FIRE, no character, no role), or null. */
    public static BalanceFinalRule.Pair pair(String gun, int fuel) {
        Gun g = gun == null ? null : GUNS.get(gun);
        if (g == null || fuel < 0 || fuel >= AMMO.length) return null;
        return new BalanceFinalRule.Pair(g.name(), AMMO[fuel], TIER[fuel] + g.step(), false, P[fuel], g.delay(), true, g.mag(), g.reload(),
                g.projectiles(), 1, 1, 0, "FIRE", 1, false, "flamer");
    }

    /** The pair's three shares (stream, burning, radiation). */
    public static double[] shares(int fuel) {
        return SHARES[fuel].clone();
    }

    /**
     * The damage of one shot all of whose projectiles hit, HP of 20, on the set {@code a} whose radiation protection
     * is {@code rad}: the stream's, the burning's and the radiation's together ({@code q}); the shares split it.
     */
    public static double click(BalanceFinalRule.Pair pr, BalanceFinalRule.Armor a, BalanceFinalRule.Armor fau, double rad, BalanceFinalRule.Params p) {
        int fuel = fuelOf(pr.ammo());
        return click(GUNS.get(pr.gun()), fuel, P[fuel], a, BalanceFinalRule.target(pr, a, fau, null, p), rad, p);
    }

    /** The same for any flame of {@code fuel}: {@code pe} of the shots hitting, the set killed in {@code target} s. */
    static double click(Gun g, int fuel, double pe, BalanceFinalRule.Armor a, double target, double rad, BalanceFinalRule.Params p) {
        int tick = Math.max((int) Math.round(p.tmin() * 20), (int) Math.round(target * 20));
        double hp = BalanceFinalRule.HP + a.pool();
        double[] s = SHARES[fuel];
        long shots = shotsBy(g, tick);
        double burnt = burntBy(g, LIFE[fuel], tick);
        // what q = 1 does by the target's tick, the share of hits counted
        double per = shots * s[0] * pe + s[1] * pe * burnt + s[2] * pe * Math.pow(10, -rad) * burnt;
        return hp / per;
    }

    /** What a fire of the pair takes of the set {@code a}'s 20 HP and pool in a tick, by {@link #STANDING_SLOW}. */
    static double standing(BalanceFinalRule.Pair pr, BalanceFinalRule.Armor a, BalanceFinalRule.Armor fau, BalanceFinalRule.Params p) {
        return (BalanceFinalRule.HP + a.pool()) / (STANDING_SLOW * BalanceFinalRule.target(pr, a, fau, null, p) * 20);
    }

    /** One projectile's share of the shot's (Topaz: two). */
    public static double projectile(BalanceFinalRule.Pair pr, double click) {
        return click / pr.projectiles();
    }

    // shots fired by tick t (from tick 0 on, the trigger held: its pause, its magazine's reload)
    static long shotsBy(Gun g, int t) {
        long n = 0;
        int next = 0;
        while (next <= t) {
            n++;
            next += g.delay() + (n % g.mag() == 0 ? g.reload() : 0);
        }
        return n;
    }

    // the shots' burning burnt by tick t, of one shot's whole (each burns out evenly over life ticks)
    static double burntBy(Gun g, int life, int t) {
        double k = 0;
        long n = 0;
        int next = 0;
        while (next <= t) {
            k += Math.min(1.0, (t - next) / (double) life);
            n++;
            next += g.delay() + (n % g.mag() == 0 ? g.reload() : 0);
        }
        return k;
    }

    /**
     * The time the pair kills the set in, s, its stream's hits {@code direct} of q each (the head's, the centre's),
     * {@code pe} of the shots hitting, the trigger held, the floor's 0.7 s; infinite past 1200 s.
     */
    public static double ttk(BalanceFinalRule.Pair pr, BalanceFinalRule.Armor a, double q, double direct, double pe, double rad, BalanceFinalRule.Params p) {
        return ttk(GUNS.get(pr.gun()), fuelOf(pr.ammo()), a, q, direct, pe, rad, p);
    }

    /** The same for any flame of {@code fuel}. */
    static double ttk(Gun g, int fuel, BalanceFinalRule.Armor a, double q, double direct, double pe, double rad, BalanceFinalRule.Params p) {
        double hp = BalanceFinalRule.HP + a.pool(), hit = Math.min(HEAD_MOST, q * SHARES[fuel][0] * direct);
        double burn = q * (SHARES[fuel][1] + SHARES[fuel][2] * Math.pow(10, -rad)) * pe;
        int life = LIFE[fuel];
        double done = 0;
        long n = 0;
        int next = 0;
        // the shots burning now: their ticks
        java.util.ArrayDeque<Integer> lit = new java.util.ArrayDeque<>();
        for (int t = 0; t <= 24000; t++) {
            // the burning of this tick: each lit shot's 1/life
            while (!lit.isEmpty() && t - lit.peekFirst() > life) lit.pollFirst();
            done += burn * lit.size() / life;
            if (t == next) {
                done += hit * pe;
                lit.addLast(t);
                n++;
                next += g.delay() + (n % g.mag() == 0 ? g.reload() : 0);
            }
            if (done >= hp - 1e-8) return Math.max(p.tmin() * 20, t) / 20.0;
        }
        return Double.POSITIVE_INFINITY;
    }
}
