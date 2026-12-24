package acup.gunfeel;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * NTM's turrets on players in the balance's scheme, without the game: a round is a turret and its ammo. Its time to kill
 * is a gun's ({@link BalanceFinalRule}'s ladder by the ammo's tier against the set's, the character by NTM's damage a
 * second, the ammo's piercing), {@link #SLOW} times as long; a blast's by {@link BalanceBlastRule}, a flame's by
 * {@link FlamerRule}, as many times as long.
 *
 * <p>The tier is the ammo's, the same as in a gun of it; the Maxwell has no ammo and takes its machine's. Not here, so
 * NTM's as they are: the artillery and the HIMARS (siege blasts), Jeremy's nuclear shell, a Maxwell's 5G (an effect of
 * death, no damage).
 */
public final class TurretRule {
    private TurretRule() {
    }

    /**
     * How many times longer a turret takes to kill than a gun of its ammo's tier: the ladder's times count every shot a
     * hit, which a shooter's are not and a turret's on one who stands still are.
     */
    static final double SLOW = 2.0;
    /** NTM's damage a second a turret's character is measured from: the turrets' median, one for all tiers. */
    static final double REF = 50;
    /** The Maxwell's tier: its machine's. */
    static final double MAXWELL_TIER = 6;

    /** NTM's turrets as the rounds here name them. */
    public static final String SENTRY = "turret_sentry", SENTRY_DAMAGED = "turret_sentry_damaged", FRIENDLY = "turret_friendly", CHEKHOV = "turret_chekhov",
            JEREMY = "turret_jeremy", HOWARD = "turret_howard", HOWARD_DAMAGED = "turret_howard_damaged", RICHARD = "turret_richard", FRITZ = "turret_fritz",
            TAUON = "turret_tauon", MAXWELL = "turret_maxwell";

    /** What a round is: a bullet, a beam (true damage in NTM), a blast, a flame. */
    enum Kind {
        BULLET, BEAM, BLAST, FLAME
    }

    /** A turret's round: its pair in the scheme's terms, what it is, a blast's launcher (its rate and magazine). */
    record Round(BalanceFinalRule.Pair pair, Kind kind, BalanceBlastRule.Launcher launcher) {
        String id() {
            return pair.id();
        }
    }

    // the Fritz fires each tick from its tank, no magazine, and on one who stands still hardly misses: not the hand one's P
    private static final FlamerRule.Gun FLAME = new FlamerRule.Gun(FRITZ, 0, 1, Integer.MAX_VALUE, 0, 1);

    private static final Map<String, Round> ROUNDS = new LinkedHashMap<>();
    static {
        // tier, NTM's damage multiplier and piercing of each ammo (piercing: what the scheme's ammo shift reads)
        double[] sp = {1, 1, 0}, fmj = {1, 0.8, 0.1}, jhp = {3, 1.5, -0.25}, ap = {4, 1.25, 0.15}, du = {4, 1.5, 0.25};
        bullets(SENTRY, 5, 10, Map.of("p9_sp", sp, "p9_fmj", fmj, "p9_jhp", jhp, "p9_ap", ap));
        bullets(FRIENDLY, 10, 5, Map.of("r556_sp", sp, "r556_fmj", fmj, "r556_jhp", jhp, "r556_ap", ap));
        bullets(CHEKHOV, 10, 2, Map.of("bmg50_sp", sp, "bmg50_fmj", fmj, "bmg50_jhp", jhp, "bmg50_ap", ap, "bmg50_du", du));
        // every other of its shots has no bullet
        bullets(SENTRY_DAMAGED, 5, 20, Map.of("p9_fmj", fmj));
        // the sabots: no piercing in NTM, armour piercing here as the AP and DU rounds they are kin to
        bullets(JEREMY, 50, 40, Map.of("shell_apfsds_t", new double[] {2, 2, 0.15}, "shell_apfsds_du", new double[] {4, 2.5, 0.25}));
        blast(JEREMY, "shell", 4, 40, 0, 0);
        blast(JEREMY, "shell_explosive", 4, 40, 0, 0);
        // 2 or 3 HP, one time in two (the damaged one's in four)
        put(new Round(pair(HOWARD, "dgk", 1, 0.5, 2, 0, "PHYS", 2.5), Kind.BULLET, null));
        put(new Round(pair(HOWARD_DAMAGED, "none", 1, 0.25, 4, 0, "PHYS", 2.5), Kind.BULLET, null));
        blast(RICHARD, "rocket_he", 1, 10, 17, 100);
        blast(RICHARD, "rocket_heat", 4, 10, 17, 100);
        blast(RICHARD, "rocket_demo", 4, 10, 17, 100);
        blast(RICHARD, "rocket_inc", 3, 10, 17, 100);
        blast(RICHARD, "rocket_phosphorus", 4, 10, 17, 100);
        // any liquid that burns is the diesel's flame, balefire fuel balefire's
        for (int fuel : new int[] {0, 3})
            put(new Round(pair(FRITZ, FlamerRule.AMMO[fuel], FlamerRule.TIER[fuel], 1, 1, 0, "FIRE", 1), Kind.FLAME, null));
        put(new Round(pair(TAUON, "tau_uranium", 4, 1, 5, 0, "PHYS", 35), Kind.BEAM, null));
    }

    private static void bullets(String turret, double base, int delay, Map<String, double[]> ammo) {
        ammo.forEach((name, a) -> put(new Round(pair(turret, name, a[0], 1, delay, a[2], "PHYS", base * a[1]), Kind.BULLET, null)));
    }

    private static void blast(String turret, String ammo, double tier, int delay, int mag, int reload) {
        put(new Round(pair(turret, ammo, tier, 1, delay, 0, "PHYS", 1), Kind.BLAST, new BalanceBlastRule.Launcher(tier, delay / 20.0, mag, reload / 20.0)));
    }

    // a beam's character counts too, so it is PHYS here with no piercing
    private static BalanceFinalRule.Pair pair(String turret, String ammo, double tier, double p, int delay, double pen, String cat, double raw) {
        return new BalanceFinalRule.Pair(turret, ammo, tier, false, p, delay, true, -1, 0, 1, 1, 1, pen, cat, raw, false, "turret");
    }

    private static void put(Round r) {
        ROUNDS.put(r.id(), r);
    }

    /** The round of {@code turret} with {@code ammo} (NTM's ammo name), or null: NTM's numbers. */
    static Round of(String turret, String ammo) {
        return byId(turret + "." + ammo);
    }

    static Round byId(String id) {
        return id == null ? null : ROUNDS.get(id);
    }

    /** A Maxwell's beam a tick by its upgrades' levels: speed and overdrive are NTM's damage, so the character here. */
    static Round maxwell(int red, int black) {
        return new Round(pair(MAXWELL, "red" + red + "_black" + black, MAXWELL_TIER, 1, 1, 0, "PHYS", 0.25 * (1 + red + 10.0 * black)), Kind.BEAM, null);
    }

    /** The rounds of the table (a Maxwell's are by its upgrades: {@link #maxwell}). */
    static Map<String, Round> rounds() {
        return java.util.Collections.unmodifiableMap(ROUNDS);
    }

    private static final BalanceFinalRule.Refs REFS;
    static {
        Map<Double, Double> by = new HashMap<>();
        for (Round r : ROUNDS.values()) by.put(r.pair().tier(), REF);
        by.put(MAXWELL_TIER, REF);
        REFS = new BalanceFinalRule.Refs(Map.copyOf(by));
    }

    // the scheme's parameters with the turrets' share of the ladder
    private static BalanceFinalRule.Params slow(BalanceFinalRule.Params p) {
        Map<String, Double> roles = new HashMap<>(p.roles());
        roles.put("turret", SLOW);
        return new BalanceFinalRule.Params(p.anchors(), p.tmin(), p.tmax(), p.below(), p.beta(), p.lo(), p.hi(), p.energy(), p.ammoK(), p.ammoFrom(), p.ammoMax(),
                p.jhp(), p.ped(), p.explShift(), p.dnsOverFau(), p.laserTrench(), roles, p.slugPellets(), p.mag(), p.roleOf(), p.fade());
    }

    /**
     * What one hit of the round takes of a player's 20 HP and pool in the set {@code a}: a bullet's or a beam's on the
     * body; a flame's whole {@code q}, its stream, burning and radiation together ({@link FlamerRule#SHARES}).
     */
    static double click(Round r, BalanceFinalRule.Armor a, BalanceFinalRule.Armor fau, double rad, BalanceFinalRule.Params p) {
        var slow = slow(p);
        if (r.kind() == Kind.FLAME)
            return FlamerRule.click(FLAME, FlamerRule.fuelOf(r.pair().ammo()), 1, a, BalanceFinalRule.target(r.pair(), a, fau, null, slow), rad, slow);
        return BalanceFinalRule.clickDamage(r.pair(), a, fau, REFS, slow);
    }

    /** The near blasts of the round that kill the set. */
    static int near(Round r, BalanceFinalRule.Armor a, BalanceFinalRule.Params p, BalanceBlastRule.Rule blast) {
        return BalanceBlastRule.nearLauncher(r.launcher(), SLOW * BalanceBlastRule.target(r.pair().tier(), a, p, blast));
    }

    /** The time the flame of {@code q} a hit kills the set in, every hit landing, s. */
    static double flameTtk(Round r, BalanceFinalRule.Armor a, double q, double rad, BalanceFinalRule.Params p) {
        return FlamerRule.ttk(FLAME, FlamerRule.fuelOf(r.pair().ammo()), a, q, 1, 1, rad, p);
    }
}
