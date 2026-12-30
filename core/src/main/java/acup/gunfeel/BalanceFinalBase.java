package acup.gunfeel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.FinalShots;
import acup.gunfeel.host.HurtNow;

/**
 * What BalanceFinal knows without the game: whether the scheme is on, its keys worked out (balance.final.*: the pairs'
 * file, the ladder's parameters, the sets with the kits' pools, the blasts' and the range's rules, the acid) and the stand's
 * questions of them, shot pairs and ordinary hits. BalanceFinal extends it on
 * each version and supplies the live reads and blast callbacks through FinalShots:
 * its callers name these members through it, BalanceFinal.pairs, BalanceFinal.DEFAULT_SETS and so on.
 */
public class BalanceFinalBase {
    BalanceFinalBase() {
    }

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("ntm-gunfeel");
    private static final String PAIRS = "/ntmgunfeel-balance-final-pairs.tsv";

    public static boolean on() {
        return ReaimTimes.flag("balance.final", true) && BalanceArmorBase.on();
    }

    /** What a shot, a grenade or a turret's round is of is written down: the scheme or the one door asks for it. */
    public static boolean marks() {
        return on() || HurtDoorBase.on();
    }

    // ---------------------------------------------------------------- the keys

    /** what the keys say now, worked out again when the settings change */
    record State(Object version, BalanceFinalRule.Params params, Map<String, BalanceFinalRule.Pair> pairs, BalanceFinalRule.Refs refs,
            Map<String, BalanceFinalRule.Armor> sets, double[] weights, double empty,
            Map<CacheKey, Double> cache, BalanceBlastRule.Rule blast, BalanceRangeRule.Rule range, BalanceFinalRule.Acid acid) {
    }

    /** a cell of the cache: the pair and the set it meets */
    record CacheKey(String pair, BalanceFinalRule.Armor armor) {
    }

    private static volatile State state;
    private static List<String> lines;

    static State state() {
        Object v = ReaimTimes.version();
        State s = state;
        if (s != null && s.version().equals(v)) return s;
        synchronized (BalanceFinalBase.class) {
            s = state;
            if (s != null && s.version().equals(v)) return s;
            state = s = build(v);
            return s;
        }
    }

    private static List<String> lines() {
        if (lines == null) {
            try (InputStream in = BalanceFinalBase.class.getResourceAsStream(PAIRS)) {
                lines = in == null ? List.of() : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
            } catch (IOException e) {
                LOGGER.warn("Could not read the balance's final pairs", e);
                lines = List.of();
            }
        }
        return lines;
    }

    private static double num(String key, double def, double min, double max) {
        float v = ReaimTimes.number(key, (float) def);
        return Float.isFinite(v) && v >= min && v <= max ? v : def;
    }

    private static State build(Object version) {
        var d = BalanceFinalRule.Params.DEFAULT;
        String[] ch = ReaimTimes.text("balance.final.character", d.beta() + ":" + d.lo() + ":" + d.hi()).trim().split(":");
        double beta = d.beta(), lo = d.lo(), hi = d.hi();
        try {
            if (ch.length == 3) {
                double b = Double.parseDouble(ch[0]), l = Double.parseDouble(ch[1]), h = Double.parseDouble(ch[2]);
                if (b >= 0 && l > 0 && h >= l) {
                    beta = b;
                    lo = l;
                    hi = h;
                }
            }
        } catch (NumberFormatException ignored) {
            // the defaults
        }
        double ammoK = d.ammoK(), from = d.ammoFrom(), most = d.ammoMax(), jhp = d.jhp();
        for (String e : ReaimTimes.text("balance.final.ammo", "").trim().split("\\s+")) {
            int c = e.indexOf('=');
            if (c <= 0) continue;
            try {
                double x = Double.parseDouble(e.substring(c + 1));
                switch (e.substring(0, c)) {
                    case "pen" -> ammoK = x;
                    case "from" -> from = x;
                    case "max" -> most = x;
                    case "jhp" -> jhp = x;
                    default -> {
                    }
                }
            } catch (NumberFormatException ignored) {
                // left out
            }
        }
        Map<String, Double> roles = new HashMap<>(d.roles());
        roles.putAll(BalanceFinalRule.roles(ReaimTimes.text("balance.final.roles", BalanceFinalRule.Params.ROLES)));
        var params = new BalanceFinalRule.Params(BalanceFinalRule.anchors(ReaimTimes.text("balance.final.ttk", BalanceFinalRule.Params.TTK)),
                num("balance.final.ttk.min", d.tmin(), 0.05, 60), num("balance.final.ttk.max", d.tmax(), 1, 1e6), num("balance.final.ttk.below", d.below(), 1, 100),
                beta, lo, hi, num("balance.final.energy", d.energy(), 0.01, 100), ammoK, from, most, jhp, num("balance.final.ped", d.ped(), -5, 5),
                1.0, num("balance.final.dnsOverFau", d.dnsOverFau(), 0, 100), d.laserTrench(), Map.copyOf(roles),
                num("balance.final.slug.pellets", d.slugPellets(), 0, 1000),
                BalanceFinalRule.MagRule.parse(ReaimTimes.text("balance.final.mag", ""), d.mag()),
                Map.copyOf(BalanceFinalRule.roleOfs(ReaimTimes.text("balance.final.roleOf", BalanceFinalRule.Params.ROLE_OF))),
                Map.copyOf(BalanceFinalRule.roles(ReaimTimes.text("balance.final.roles.fade", BalanceFinalRule.Params.FADE))));
        // the pairs, P the stand's (Fable №2, 1)
        List<String> bad = new ArrayList<>();
        var pairs = BalanceFinalRule.pairs(lines(), bad, true);
        for (String b : bad) LOGGER.warn("The balance's final pairs: a line not read: {}", b);
        // the flamethrowers with each fuel: FlamerRule's (the hand ones' stream, Daybreaker's blast on what it struck)
        for (String gun : new String[] {"flamer", "flamer_topaz", "flamer_daybreaker"})
            for (int f = 0; f < FlamerRule.AMMO.length; f++) pairs.putIfAbsent(gun + "." + FlamerRule.AMMO[f], FlamerRule.pair(gun, f));
        List<BalanceFinalRule.Pair> formula = new ArrayList<>(pairs.values());
        Map<String, BalanceFinalRule.Armor> sets = new HashMap<>();
        DEFAULT_SETS.forEach((name, a) -> {
            var kit = kitOf(name);
            // the kits' pools the scheme counts in (balance.final.pools), whatever the pools' own keys: the stand makes them 0.0001
            sets.put(name, kit == null ? a : new BalanceFinalRule.Armor(a.kind(), a.tier(), a.hours(), a.en(), pools(kit)));
        });
        double[] weights = {3, 8, 6, 3};
        String[] w = ReaimTimes.text("balance.final.armor.weights", "3,8,6,3").split(",");
        if (w.length == 4) try {
            double[] x = new double[4];
            for (int i = 0; i < 4; i++) x[i] = Double.parseDouble(w[i].trim());
            if (x[0] >= 0 && x[1] >= 0 && x[2] >= 0 && x[3] >= 0 && x[0] + x[1] + x[2] + x[3] > 0) weights = x;
        } catch (NumberFormatException ignored) {
            // the defaults
        }
        var blast = new BalanceBlastRule.Rule(ReaimTimes.flag("balance.final.blast", true),
                parsed("balance.final.blast.launchers", BalanceBlastRule.LAUNCHERS, BalanceBlastRule::launchers),
                parsed("balance.final.blast.rounds", BalanceBlastRule.ROUNDS, BalanceBlastRule::tiers),
                parsed("balance.final.blast.grenades", BalanceBlastRule.GRENADES, BalanceBlastRule::tiers),
                num("balance.final.blast.shift", 1, -5, 5), BalanceBlastRule.cap(ReaimTimes.text("balance.final.blast.pair", "cap:2"), 2),
                BalanceBlastRule.hits(ReaimTimes.text("balance.final.blast.hits", ""), BalanceBlastRule.Hits.DEFAULT),
                parsed("balance.final.blast.frags", BalanceBlastRule.FRAGS, BalanceBlastRule::frags));
        var range = new BalanceRangeRule.Rule(parsed("balance.final.range", BalanceRangeRule.LINES, BalanceRangeRule::lines),
                num("balance.final.range.close", 8, 0, 256), Map.copyOf(BalanceFinalRule.roles(ReaimTimes.text("balance.final.range.home", BalanceRangeRule.HOME))),
                parsed("balance.final.range.lineOf", BalanceRangeRule.LINE_OF, BalanceRangeRule::lineOfs));
        return new State(version, params, pairs, BalanceFinalRule.refs(formula), Map.copyOf(sets), weights,
                num("balance.final.armor.empty", 0, 0, 20), new ConcurrentHashMap<>(), blast, range,
                BalanceFinalRule.Acid.parse(ReaimTimes.text("balance.final.acid", ACID), BalanceFinalRule.Acid.DEFAULT));
    }

    /** the kit of a full set of {@code name} (NTM's name), or null */
    private static EuphImmunityBase.Kit kitOf(String name) {
        for (var k : EuphImmunityBase.Kit.values()) if (k.set.equals(name)) return k;
        return null;
    }

    /** balance.final.pools: the pools of DNS, FAU and euphemium the scheme counts in, "dns:45 fau:40 euph:150" */
    public static final String POOLS = "dns:45 fau:40 euph:150";

    /** the pool of {@code kit} by balance.final.pools (Fable 2.6: DNS 45, FAU 40; X912: dns:40 fau:45) */
    static double pools(EuphImmunityBase.Kit kit) {
        String name = kit == EuphImmunityBase.Kit.EUPHEMIUM ? "euph" : kit.set;
        var byKey = BalanceFinalRule.roles(ReaimTimes.text("balance.final.pools", POOLS));
        Double v = byKey.get(name);
        if (v == null) v = BalanceFinalRule.roles(POOLS).get(name);
        return v == null ? kit.size : v;
    }

    /** the size of a kit's pool when its key balance.immune*.pool is not set: balance.final.pools with the scheme on, the kit's own off */
    static float poolOf(EuphImmunityBase.Kit kit) {
        try {
            return on() ? (float) pools(kit) : kit.size;
        } catch (RuntimeException e) {
            return kit.size;
        }
    }

    private static BalanceFinalRule.Armor a(String kind, double t, double h, double en, double pool) {
        return new BalanceFinalRule.Armor(kind, t, h, en, pool);
    }

    /**
     * the scheme's sets by NTM's names (the items' names before _helmet and the rest): tier, tier by the hours, beam
     * shift, the pool of a full set (the kits' own sizes, whatever the pools' keys: the stand makes them 0.0001; a player's kit in the mode pool alone has one, armorOf)
     */
    static final Map<String, BalanceFinalRule.Armor> DEFAULT_SETS = Map.ofEntries(Map.entry("steel", a("steel", 1, 1, 0, 0)),
            Map.entry("cobalt", a("cobalt", 1, 1, 0, 0)), Map.entry("alloy", a("alloy", 1, 1, 0, 0)), Map.entry("titanium", a("titanium", 1, 1, 0, 0)),
            Map.entry("taurun", a("taurun", 1, 1, 0, 0)), Map.entry("dieselsuit", a("dieselsuit", 2, 2, 0, 0)), Map.entry("t51", a("t51", 3, 3, 0, 0)),
            Map.entry("steamsuit", a("steamsuit", 2.5, 4, 0, 0)), Map.entry("security", a("security", 2.5, 4, 0, 0)), Map.entry("hev", a("hev", 4, 4, 0, 0)),
            Map.entry("ajr", a("ajr", 4, 4, 0, 0)), Map.entry("ajro", a("ajro", 4, 4, 0, 0)), Map.entry("envsuit", a("envsuit", 4, 4, 0, 0)),
            Map.entry("trenchmaster", a("trench", 6, 6, 0, 0)), Map.entry("bismuth", a("bismuth", 6, 6, 0, 0)), Map.entry("starmetal", a("starmetal", 6, 6, 0, 0)),
            Map.entry("bj", a("bj", 6, 6, 0, 0)), Map.entry("ncrpa", a("ncrpa", 6, 6, 0, 0)), Map.entry("cmb", a("cmb", 7, 7, 0, 0)),
            Map.entry("schrabidium", a("schrabidium", 7, 7, 0, 0)), Map.entry("rpa", a("rpa", 7, 7, 0, 0)),
            Map.entry("fau", a("fau", 8, 8, 0, EuphImmunityBase.Kit.FAU.size)), Map.entry("dns", a("dns", 9, 8, 0, EuphImmunityBase.Kit.DNS.size)),
            Map.entry("euphemium", a("euph", 9, 9, 0, EuphImmunityBase.Kit.EUPHEMIUM.size)));

    /** balance.final.acid by default (off: X922) */
    public static final String ACID = "tiers=1.0 tier=4 full=+1 fade=3";

    /** a key's entries; a value of which nothing reads (not empty, not "off") is the default's, not none */
    private static <T> Map<String, T> parsed(String key, String def, java.util.function.Function<String, Map<String, T>> parse) {
        String text = ReaimTimes.text(key, def);
        Map<String, T> out = parse.apply(text);
        if (out.isEmpty() && text != null && !text.isBlank() && !text.trim().equalsIgnoreCase("off")) out = parse.apply(def);
        return Map.copyOf(out);
    }

    /** the stand: the scheme's pairs by id (gun.ammo) */
    static Map<String, BalanceFinalRule.Pair> pairs() {
        return state().pairs();
    }

    /** the stand: the hit clicks of a pair on a set by the model's or NTM's names (NaN: no such pair or set) */
    static double hitClicks(String pair, String set) {
        State s = state();
        var pr = s.pairs().get(pair);
        var a = s.sets().get(set);
        if (a == null) a = BalanceFinalRule.MODEL_SETS.get(set);
        if (pr == null || a == null) return Double.NaN;
        return BalanceFinalRule.HP / BalanceFinalRule.clickDamage(pr, a, s.sets().get("fau"), s.refs(), s.params());
    }

    /** the stand: the same on the set with its tier {@code tier} (NaN: no such pair or set) */
    static double hitClicksAt(String pair, String set, double tier) {
        State s = state();
        var pr = s.pairs().get(pair);
        var a = s.sets().get(set);
        if (a == null) a = BalanceFinalRule.MODEL_SETS.get(set);
        if (pr == null || a == null) return Double.NaN;
        var at = new BalanceFinalRule.Armor(a.kind(), tier, a.hours(), a.en(), a.pool());
        return BalanceFinalRule.HP / BalanceFinalRule.clickDamage(pr, at, s.sets().get("fau"), s.refs(), s.params());
    }

    /** the stand: the set's tier by the acid's rule at corrosion {@code k} (NaN: no such set) */
    static double acidTier(String set, float k) {
        State s = state();
        var a = s.sets().get(set);
        if (a == null) a = BalanceFinalRule.MODEL_SETS.get(set);
        return a == null ? Double.NaN : s.acid().on() ? s.acid().tierOf(a.tier(), k) : a.tier();
    }

    // ---------------------------------------------------------------- the set worn

    /**
     * The table's hits add up to exactly the health and the pool, the game's floats to a hair less (six hits of 20/6 leave
     * half a millionth), and that hair was one more shot. A hit takes this much more: above what the floats lose, far below
     * what would spare a shot. Not a flame's: it kills by its burning too, there are no even hits to it.
     */
    static final double LAST_HIT = 1.00002;

    /** the scheme's view of one hit: its pair, the set it meets and what is left of the shot here ({@link #left}) */
    record Hit(BalanceFinalRule.Pair pair, BalanceFinalRule.Armor armor, double clickDamage, float left) {
        /** a whole shot's */
        Hit(BalanceFinalRule.Pair pair, BalanceFinalRule.Armor armor, double clickDamage) {
            this(pair, armor, clickDamage, 1F);
        }

        /** the damage of one projectile on the body (before the part hit's multiplier) */
        float projectile() {
            double one = clickDamage / pair.projectiles();
            return (float) (FlamerRule.flamer(pair.gun()) || TurretRule.FRITZ.equals(pair.gun()) ? one : one * LAST_HIT);
        }
    }

    /** the stand's words for a hit, null outside the scheme */
    static String describeOf(Hit h) {
        return h == null ? null : String.format(Locale.ROOT, "%s.%s on %s, %.3f a click", h.pair().gun(), h.pair().ammo(), h.armor().kind(), h.clickDamage());
    }

    static BalanceFinalRule.Armor armorOf(Body b, State s, HurtNow now, BooleanSupplier on) {
        return armorOf(b, s, now, on, BalanceArmorBase::setOfWorn);
    }

    /** the same with the worn items' port given (core's tests) */
    static BalanceFinalRule.Armor armorOf(Body b, State s, HurtNow now, BooleanSupplier on,
            BiFunction<Body, Integer, String> worn) {
        var a = armorOfWorn(b, s, on, worn);
        if (a == null || !s.acid().on()) return a;
        // the acid's corrosion takes the set's tier down (balance.final.acid; Fable №2, 2.4)
        float k = now.corrosion(b);
        if (!(k > 0F)) return a;
        double t = s.acid().tierOf(a.tier(), k);
        return t == a.tier() ? a : new BalanceFinalRule.Armor(a.kind(), t, a.hours(), a.en(), a.pool());
    }

    static float clickOn(Body b, String id, BooleanSupplier on) {
        return clickOn(b, id, state(), EuphImmunityBase.NowPort.NOW, on, BalanceArmorBase::setOfWorn);
    }

    static float clickOn(Body b, String id, State s, HurtNow now, BooleanSupplier on,
            BiFunction<Body, Integer, String> worn) {
        var pr = s.pairs().get(id);
        var armor = pr == null ? null : armorOf(b, s, now, on, worn);
        if (armor == null) return Float.NaN;
        double click = BalanceFinalRule.clickDamage(pr, armor, s.sets().get("fau"), s.refs(), s.params());
        return (float) (click / pr.projectiles()) * b.maxHealth() / (float) BalanceFinalRule.HP;
    }

    /**
     * the set the scheme takes on {@code b} as the slots have it (BalanceFinal.armorOf before the acid): a full set of
     * one kind its own (with its pool), a mixed or incomplete one by the slots' weights (no pool), nothing of the table:
     * bare (players only); null when not the scheme's. {@code balanceOn}: the balance's feature is on (the version's),
     * asked where the old code asked it, only for a player's full set of a kit's
     */
    static BalanceFinalRule.Armor armorOfWorn(acup.gunfeel.host.Body b, State s, java.util.function.BooleanSupplier balanceOn) {
        return armorOfWorn(b, s, balanceOn, BalanceArmorBase::setOfWorn);
    }

    static BalanceFinalRule.Armor armorOfWorn(Body b, State s, BooleanSupplier balanceOn,
            BiFunction<Body, Integer, String> worn) {
        // the one door: a mob in a set is NTM's, its set's own numbers with it
        if (HurtDoorBase.on() && !b.player()) return null;
        BalanceFinalRule.Armor[] slots = new BalanceFinalRule.Armor[4];
        String first = null;
        boolean same = true, any = false;
        for (int i = 0; i < 4; i++) {
            String set = worn.apply(b, i);
            var a = set == null ? null : s.sets().get(set);
            slots[i] = a;
            if (a != null) any = true;
            if (i == 0) first = set;
            if (a == null || set == null || !set.equals(first)) same = false;
        }
        if (!any) return b.player() ? BalanceFinalRule.MODEL_SETS.get("none") : null;
        if (same) return slots[0].pool() > 0 && !pooledOf(b, first, balanceOn) ? new BalanceFinalRule.Armor(slots[0].kind(), slots[0].tier(), slots[0].hours(), slots[0].en(), 0) : slots[0];
        return BalanceFinalRule.mix(slots, s.weights(), s.empty());
    }

    /** the full set's pool is there: a player's, its kit in the mode pool (balance.immune*.mode) with the balance on */
    static boolean pooledOf(acup.gunfeel.host.Body b, String set, java.util.function.BooleanSupplier balanceOn) {
        if (!b.player()) return false;
        for (var kit : EuphImmunityBase.Kit.values()) if (kit.set.equals(set)) return balanceOn.getAsBoolean() && kit.mode().equals("pool");
        return false;
    }

    // ---------------------------------------------------------------- the shot's pair

    private static final Map<Object, String> PAIR = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final Map<Object, Float> SHARE = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private record Last(String pair, long tick) {}
    private static final Map<Object, Last> LAST = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final Map<Object, Boolean> IR_SUBS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    // the damage a pair's projectile was fired with, in the units its damage has now: the scheme's click is a whole
    // shot's, and a shot past a block, water or a body is not whole
    private static final Map<Object, Float> FIRED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    // the projectile of the shooter's shot in LAST (weakly: the shooter outlives it)
    private static final Map<Object, java.lang.ref.WeakReference<Object>> LAST_SHOT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static Object lastShot(Object shooter) {
        var shot = LAST_SHOT.get(shooter);
        return shot == null ? null : shot.get();
    }

    /** {@code projectile} leaves its gun with {@code damage} (the gun table's in it); of no pair: nothing is kept */
    static void firedWith(Object projectile, float damage) {
        if (projectile != null && damage > 0F && PAIR.containsKey(projectile)) FIRED.put(projectile, damage);
    }

    /**
     * What is left of a shot where it hits, 0..1 of what it was fired with: a block it pierced, water and a body it went
     * through take of its damage, and the scheme's hit (health and pool) is less by the same share. 1 for a shot whose
     * damage at the start or now is not known.
     */
    static float left(Object projectile, FinalShots reads) {
        Float was = projectile == null ? null : FIRED.get(projectile);
        if (was == null || !(was > 0F)) return 1F;
        float now = reads.shotDamage(projectile);
        return Float.isNaN(now) ? 1F : Math.max(0F, Math.min(1F, now / was));
    }

    /**
     * a hit's own weight {@code k} its caller is about to multiply the projectile's damage by (a Duplex bullet's share, the
     * shock shell's repeat): share() counts it, so what the projectile was fired with takes it too, or left() would
     * count it again
     */
    private static float weighed(Object projectile, float k) {
        if (projectile != null) FIRED.computeIfPresent(projectile, (p, was) -> was * k);
        return k;
    }

    /**
     * what a shot splits into (the Shredder's plasma, the Tesla Cannon's infrared arcs) is made of what was left of it:
     * its start is the whole shot's, so the loss before the split stays with it
     */
    private static void split(Object sub, Object thrower, FinalShots reads) {
        float left = left(lastShot(thrower), reads), now = reads.shotDamage(sub);
        if (left > 0F && now > 0F) FIRED.put(sub, now / left);
    }

    static final class ShotsPort {
        static final FinalShots READS = CoreServices.load(FinalShots.class, FinalShots.MISSING);
    }

    static float hitAs(Object projectile, Body shooter, Object from, Object as,
            float share, FinalShots reads, BooleanSupplier enabled) {
        if (projectile == null || shooter == null || reads.client(shooter) || !reads.gunsOn()) return 1F;
        Object gunItem = reads.gunOf(shooter);
        if (gunItem == null) return 1F;
        try {
            String gun = reads.gunName(shooter, gunItem);
            String id = gun + "." + reads.ammoName(as);
            if (enabled.getAsBoolean() && gun != null && (HurtDoorBase.on() || state().pairs().containsKey(id))) {
                PAIR.put(projectile, id);
                SHARE.put(projectile, share);
            }
            return weighed(projectile, share * reads.as(gunItem, from, as));
        } catch (RuntimeException | LinkageError e) {
            // a hit must never fail over the tables: the shell's own damage
            return 1F;
        }
    }

    static float shareOf(Object projectile, Body shooter, Object from,
            Object as, float share, FinalShots reads, BooleanSupplier enabled) {
        if (projectile == null || shooter == null || reads.client(shooter) || !reads.gunsOn()) return weighed(projectile, share);
        Object gunItem = reads.gunOf(shooter);
        if (gunItem == null) return weighed(projectile, share);
        // hitAs's own, but a table failing leaves the share (hitAs would give the whole damage: two bullets of a full SP)
        try {
            String gun = reads.gunName(shooter, gunItem);
            // the one balance's table has a line for the round itself, its strength and its bite
            String id = gun + "." + reads.ammoName(HurtDoorBase.on() ? from : as);
            if (enabled.getAsBoolean() && gun != null && (HurtDoorBase.on() || state().pairs().containsKey(id))) {
                PAIR.put(projectile, id);
                SHARE.put(projectile, share);
            }
            return weighed(projectile, share * reads.as(gunItem, from, as));
        } catch (RuntimeException | LinkageError e) {
            return weighed(projectile, share);
        }
    }

    static float share(Object source, FinalShots reads) {
        Float k = SHARE.get(reads.direct(source));
        return k == null ? 1F : k;
    }

    static void fired(Object projectile, Body shooter, Object gunItem, Object ammo, FinalShots reads, BooleanSupplier enabled) {
        if (projectile == null || shooter == null || reads.client(shooter) || !enabled.getAsBoolean()) return;
        try {
            fired0(projectile, shooter, gunItem, ammo, reads);
        } catch (RuntimeException | LinkageError e) {
            // the shot goes on without a pair: NTM's machine takes it
        }
    }

    /** the Tau Cannon's charged shot: it is not the round the magazine has loaded */
    static final String CHARGED = "tau_uranium_charge";

    static void fired0(Object projectile, Body shooter, Object gunItem, Object ammo, FinalShots reads) {
        String gun = reads.gunName(shooter, gunItem);
        if (gun == null || ammo == null) return;
        String id = gun + "." + reads.ammoName(ammo);
        // the one balance has a line for each round, or takes the nearest: the round loaded may be the other barrel's
        if (!HurtDoorBase.on() && !state().pairs().containsKey(id) && !id.endsWith("." + CHARGED)) {
            String loaded = reads.loadedAmmo(shooter, gunItem);
            if (loaded != null && state().pairs().containsKey(gun + "." + loaded)) id = gun + "." + loaded;
        }
        PAIR.put(projectile, id);
        LAST.put(reads.raw(shooter), new Last(id, reads.time(reads.raw(shooter))));
        LAST_SHOT.put(reads.raw(shooter), new java.lang.ref.WeakReference<>(projectile));
        reads.countShot(shooter);
        if (reads.logOn()) reads.logShot(projectile, shooter, gunItem);
    }

    static void submunition(Object projectile, Body thrower, FinalShots reads, BooleanSupplier enabled) {
        if (projectile == null || thrower == null || reads.client(thrower) || !enabled.getAsBoolean() || PAIR.containsKey(projectile)) return;
        Last l = LAST.get(reads.raw(thrower));
        if (l == null || reads.time(reads.raw(thrower)) - l.tick() > 2) return;
        PAIR.put(projectile, l.pair());
        split(projectile, reads.raw(thrower), reads);
    }

    static void beamSub(Object beam, Body thrower, Object config, FinalShots reads, BooleanSupplier enabled) {
        if (beam == null || thrower == null || reads.client(thrower) || !enabled.getAsBoolean()) return;
        try {
            if (!reads.irConfig(config)) return;
        } catch (RuntimeException | LinkageError e) {
            return;
        }
        Last l = LAST.get(reads.raw(thrower));
        if (l == null || reads.time(reads.raw(thrower)) - l.tick() > 2) return;
        PAIR.put(beam, l.pair());
        split(beam, reads.raw(thrower), reads);
        IR_SUBS.put(beam, Boolean.TRUE);
    }

    static String blastPair(Object source, FinalShots reads) {
        BlastShot b = blastShot(source, reads);
        return b == null ? null : b.pair();
    }

    /** the shot whose blast is under way: its pair, the projectile itself (null: gone) */
    private record BlastShot(String pair, Object projectile) {
    }

    private static BlastShot blastShot(Object source, FinalShots reads) {
        Object shooter = reads.entity(source);
        Last l = shooter == null ? null : LAST.get(shooter);
        if (l == null || reads.time(shooter) - l.tick() > 5) return null;
        // a beam's pair alone: an NTM blast after a bullet's shot (a fire's, a launcher's) is not the pair's
        var pr = state().pairs().get(l.pair());
        return pr != null && !pr.cat().equals("PHYS") ? new BlastShot(l.pair(), lastShot(shooter)) : null;
    }

    /**
     * The pair of whatever {@code source}'s hurt under way is of: its projectile's or beam's; a blast's, on whoever stands
     * in it: the round's whose impact is being dealt, or the beam's just fired. null: of no gun's.
     */
    static String firedAs(Object source, FinalShots reads) {
        String id = pairOf(reads.direct(source));
        if (id == null) id = pairOf(reads.bulletNow());
        return id != null || !reads.vnt() ? id : blastPair(source, reads);
    }

    /**
     * The same of a turret: its round's id, or null. By its name first, for the rounds TurretRule has no line of (Jeremy's
     * nuclear shell); a beam has no projectile to be named by, only its hit.
     */
    static String turretFiredAs(Object source, FinalShots reads) {
        String name = turretNamed(source);
        if (name == null && !TURRET_NAMES.isEmpty()) name = turretNamed(reads.bulletNow());
        if (name != null) return name;
        TurretHit hit = turretHit(source);
        if (hit != null) return hit.round.id();
        Object bullet = TURRET_SHOTS.isEmpty() ? null : reads.bulletNow();
        var round = bullet == null ? null : TURRET_SHOTS.get(bullet);
        return round == null ? null : round.id();
    }

    /** the filling of the hand grenade going off, not of one inside a shot's impact, or null */
    static String grenadeNow(FinalShots reads) {
        String filling = GRENADE.get();
        return filling == null || reads.currentImpact() != null ? null : filling;
    }

    static boolean irSub(Object source, FinalShots reads) {
        return reads.direct(source) != null && IR_SUBS.containsKey(reads.direct(source));
    }

    static String pairOf(Object projectile) {
        return projectile == null ? null : PAIR.get(projectile);
    }

    // ---------------------------------------------------------------- the turrets (TurretRule), on players

    /** a turret's hit on a player: its round, its projectile (null: a beam), whether the pool has taken it already */
    private static final class TurretHit {
        final TurretRule.Round round;
        final Object projectile;
        boolean drained;

        TurretHit(TurretRule.Round round, Object projectile) {
            this.round = round;
            this.projectile = projectile;
        }
    }

    // the turrets' projectiles by their rounds: NTM gives them no shooter, and their hits' sources name nobody at all, so
    // a hit is known by its source itself, from where NTM makes it to where it lands
    private static final Map<Object, TurretRule.Round> TURRET_SHOTS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final Map<Object, TurretHit> TURRET_HITS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    // the name of every shot of NTM's turrets (TurretNames), by its projectile and by its hits' sources. Only names: the
    // door asks them of a player's hurt, nothing is counted by them
    private static final Map<Object, String> TURRET_NAMES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    // what any turret has fired (of a round of the table or not: the nuclear shell too) and the sources of any turret's hits
    private static final java.util.Set<Object> OF_TURRET = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));
    // an artillery turret's shell or rocket is going off (no bullet of NTM's guns, so no bulletNow), or a turret's fire burns
    private static final ThreadLocal<Boolean> SHELL_NOW = ThreadLocal.withInitial(() -> false);
    // what blocks and water left of a turret's beam, by its hit's source (1 when not here)
    private static final Map<Object, Float> BEAM_LEFT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code turret} (TurretRule's name) has fired {@code projectile} with {@code ammo}; of no round of the table: NTM's */
    static void turretFired(Object projectile, String turret, String ammo, FinalShots reads) {
        // whatever the balance now: it is asked where the shot lands
        if (projectile != null) {
            OF_TURRET.add(projectile);
            String name = TurretNames.shot(turret, ammo);
            if (name != null) TURRET_NAMES.put(projectile, name);
        }
        var round = projectile == null || turret == null ? null : TurretRule.of(turret, ammo);
        if (round == null) return;
        TURRET_SHOTS.put(projectile, round);
        float damage = reads.shotDamage(projectile);
        if (damage > 0F) FIRED.put(projectile, damage);
    }

    /** NTM has made {@code source} for a hit of {@code projectile} */
    static void turretSource(Object projectile, Object source) {
        if (projectile == null || source == null || !ofTurret(projectile)) return;
        OF_TURRET.add(source);
        nameAs(projectile, source);
        var round = TURRET_SHOTS.get(projectile);
        if (round != null) TURRET_HITS.put(source, new TurretHit(round, projectile));
    }

    /** a turret's beam of {@code round} is to hurt a player by {@code source} */
    static void turretBeam(TurretRule.Round round, Object source) {
        if (round != null && source != null) TURRET_HITS.put(source, new TurretHit(round, null));
    }

    /** a turret's beam is to hurt anything but a player by {@code source} */
    static void turretBeamOnMob(Object source) {
        if (source != null) OF_TURRET.add(source);
    }

    /** an artillery turret's shell or rocket goes off, or the fire a turret lit burns, in {@code impact}: a turret hurts */
    static void turretShell(Runnable impact) {
        boolean was = SHELL_NOW.get();
        SHELL_NOW.set(true);
        try {
            impact.run();
        } finally {
            SHELL_NOW.set(was);
        }
    }

    /** a turret fired {@code projectile} */
    static boolean ofTurret(Object projectile) {
        return projectile != null && !OF_TURRET.isEmpty() && OF_TURRET.contains(projectile);
    }

    /**
     * A turret's hit on a mob, not on a person (HurtDoorBase.person), is NTM's from end to end: its threshold and resistance, then vanilla's
     * armour, no pool of a set's. Known by who fired it, not by the damage's type: a bullet's or a beam's hit by its source,
     * a blast by the round whose impact is under way and a burning by who lit it (their sources name nobody).
     */
    static boolean turretOnMob(Body target, Object source) {
        return target != null && (SHELL_NOW.get() || ofTurret(source) || ofTurret(ExplosiveDamageBase.bulletNow())) && !HurtDoorBase.person(target);
    }

    /**
     * The hurt under way of {@code source} is a turret's, of a round of the table or not, on anyone: its bullet, its beam,
     * its shell or rocket going off, its fire.
     */
    /** a turret's shell goes off, or {@code bullet} is a turret's */
    static boolean turretsNow(@org.jspecify.annotations.Nullable Object bullet) {
        return SHELL_NOW.get() || bullet != null && ofTurret(bullet);
    }

    static boolean turretStrikes(Object source) {
        return SHELL_NOW.get() || turretHit(source) != null || ofTurret(source) || ofTurret(ExplosiveDamageBase.bulletNow());
    }

    /** the points the game reads off a wearer whose own are {@code left} and whose set's {@code back} are given back: whole, 30 at most */
    static int armorWhole(double left, double back) {
        return (int) Math.floor(Math.max(0, Math.min(30, left + back)));
    }

    /** {@code source}'s hurt is not a player's: a mob takes a turret's shot by NTM's numbers (what it is called stays) */
    static void turretNotPlayer(Object source) {
        if (!TURRET_HITS.isEmpty()) TURRET_HITS.remove(source);
    }

    /** {@code share} (0..1) of a turret's beam has got to its target */
    static void beamLeft(Object source, float share) {
        if (source != null && share < 1F) BEAM_LEFT.put(source, Math.max(0F, share));
    }

    /**
     * How fast a hit of NTM's knockback {@code multiplier} throws a body on the ground up: {@code lift} is half its own
     * speed up and the hit's 0.4 x multiplier, {@code limited} what the game makes of it (0.4 at the most). The balance
     * keeps the limit its numbers were made with, 0.2 x multiplier past 0.2. NaN: a hit without NTM's knockback.
     */
    public static double knockLift(double lift, double limited, double multiplier) {
        if (Double.isNaN(multiplier) || !on()) return limited;
        return lift > 0.2 ? 0.2 * multiplier : lift;
    }

    /** NTM hurts by {@code to}, made of {@code from}: what is known of a turret's hit goes with it, the same hit still */
    static void turretCarry(Object from, Object to) {
        if (from == null || to == null || from == to) return;
        if (ofTurret(from)) OF_TURRET.add(to);
        nameAs(from, to);
        TurretHit hit = turretHit(from);
        if (hit != null) TURRET_HITS.put(to, hit);
        Float left = BEAM_LEFT.isEmpty() ? null : BEAM_LEFT.get(from);
        if (left != null) BEAM_LEFT.put(to, left);
    }

    private static void nameAs(Object from, Object to) {
        String name = turretNamed(from);
        if (name != null) TURRET_NAMES.put(to, name);
    }

    private static String turretNamed(Object shot) {
        return shot == null || TURRET_NAMES.isEmpty() ? null : TURRET_NAMES.get(shot);
    }

    private static TurretHit turretHit(Object source) {
        return source == null || TURRET_HITS.isEmpty() ? null : TURRET_HITS.get(source);
    }

    /** the fire round of a turret's projectile, or null */
    static String turretFlameOf(Object projectile) {
        var round = projectile == null || TURRET_SHOTS.isEmpty() ? null : TURRET_SHOTS.get(projectile);
        return round != null && round.kind() == TurretRule.Kind.FLAME ? round.id() : null;
    }

    /** the pair whose burning a flamer's bullet leaves on what it hits: a hand flamer's, the Fritz's round, or null */
    static String flamePairOf(Object projectile) {
        String pair = pairOf(projectile);
        return pair != null ? pair : turretFlameOf(projectile);
    }

    /** the pair the puddles of a turret's flame are of: the hand flamer's of its fuel, or null */
    static String turretPuddleOf(Object projectile) {
        String id = turretFlameOf(projectile);
        return id == null ? null : "flamer" + id.substring(id.indexOf('.'));
    }

    private static boolean blastsOn(State s) {
        return s.blast().on() && ReaimTimes.flag("balanceArmorBlasts", true);
    }

    private static Hit turretHitOn(Body target, Object source, TurretHit t, FinalShots reads, HurtNow now) {
        if (!target.player()) return null;
        State s = state();
        var round = t.round;
        // a round that bursts is its blast (blastOf): what NTM hurts the one it struck with besides (HEAT) is in it
        boolean blast = round.kind() == TurretRule.Kind.BLAST;
        if (blast && !blastsOn(s)) return null;
        var armor = armorOf(target, s, now, reads::balanceOn, reads::worn);
        if (armor == null) return null;
        if (blast) return new Hit(round.pair(), armor, 0);
        double click = turretClick(round, target, armor, s, reads);
        // the flame's own; the rest of its q burns (flamerBurnOf)
        if (round.kind() == TurretRule.Kind.FLAME) click *= FlamerRule.SHARES[FlamerRule.fuelOf(round.pair().ammo())][0];
        Float beam = t.projectile == null ? BEAM_LEFT.get(source) : null;
        return new Hit(round.pair(), armor, click, t.projectile != null ? left(t.projectile, reads) : beam == null ? 1F : beam);
    }

    private static double turretClick(TurretRule.Round round, Body target, BalanceFinalRule.Armor armor, State s, FinalShots reads) {
        // only a flame's radiation asks the set's protection
        double rad = round.kind() == TurretRule.Kind.FLAME ? Math.max(0, reads.radResistance(target)) : 0;
        return s.cache().computeIfAbsent(new CacheKey(round.id() + " rad " + Math.round(rad * 1000), armor),
                k -> TurretRule.click(round, armor, s.sets().get("fau"), rad, s.params()));
    }

    static Hit hit(Body target, Object source, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        if (reads.client(target) || !enabled.getAsBoolean()) return null;
        String cat = reads.category(source);
        if (cat == null) return null;
        TurretHit turret = turretHit(source);
        if (turret != null) return turretHitOn(target, source, turret, reads, now);
        State s = state();
        Object projectile;
        if (BalanceArmorBase.CAT_EXPLOSION.equals(cat)) {
            if (!reads.bulletBlast() || reads.struckNow() != reads.raw(target)) return null;
            projectile = reads.bulletNow();
        } else projectile = reads.direct(source);
        String id = pairOf(projectile);
        BlastShot blast = id == null && reads.vnt() && !BalanceArmorBase.CAT_EXPLOSION.equals(cat) ? blastShot(source, reads) : null;
        if (blast != null) {
            // the hurt names no projectile: the beam its shooter has just fired
            id = blast.pair();
            projectile = blast.projectile();
        }
        if (id == null) return null;
        var pr = s.pairs().get(id);
        if (pr == null) return null;
        var armor = armorOf(target, s, now, reads::balanceOn, reads::worn);
        if (armor == null) return null;
        float left = left(projectile, reads);
        BalanceFinalRule.Armor fau = s.sets().get("fau");
        if (FlamerRule.flamer(pr.gun())) {
            // a flamer's: its stream's, burning's and radiation's q, by the set's radiation protection too
            double rad = Math.max(0, reads.radResistance(target));
            String key = id + " rad " + Math.round(rad * 1000);
            return new Hit(pr, armor, s.cache().computeIfAbsent(new CacheKey(key, armor), k -> FlamerRule.click(pr, armor, fau, rad, s.params())), left);
        }
        double click = s.cache().computeIfAbsent(new CacheKey(id, armor), k -> BalanceFinalRule.clickDamage(pr, armor, fau, s.refs(), s.params()));
        return new Hit(pr, armor, click, left);
    }

    static float damage(Body target, Object source, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        float b = blastOrFrag(target, source, reads, enabled, now);
        if (!Float.isNaN(b)) return b * target.maxHealth() / (float) BalanceFinalRule.HP;
        Hit h = hit(target, source, reads, enabled, now);
        if (h == null) return Float.NaN;
        if (againThisTick(target, source, reads)) return 0F;
        if (reads.logOn()) reads.logHit(target, source, h.pair().id(), h.pair().tier(), now.onHead(target));
        float scale = target.maxHealth() / (float) BalanceFinalRule.HP;
        return h.projectile() * scale * range(target, source, h, reads) * share(source, reads) * stream(target, h, source, reads) * h.left();
    }

    /**
     * a flamer's stream's share of its q: the fuel's stream share, more at the stream's centre, less at its edge
     * (FlamerScheme.share); 1 for any other pair
     */
    static float stream(Body target, Hit h, Object source, FinalShots reads) {
        if (!FlamerRule.flamer(h.pair().gun())) return 1F;
        int fuel = FlamerRule.fuelOf(h.pair().ammo());
        double s = FlamerRule.SHARES[fuel][0] * FlamerScheme.share(reads.direct(source));
        if (!FlamerRule.DAYBREAKER.equals(h.pair().gun())) return (float) s;
        // Daybreaker: its blast on the body it struck, the head x1.75 there (the owner's variant C), a hit's most
        // HEAD_MOST of 20 HP (the model's)
        if (reads.struckHead(target)) s *= FlamerRule.HEAD;
        return (float) Math.min(s, FlamerRule.HEAD_MOST / Math.max(1e-9, h.projectile()));
    }

    static float range(Body target, Object source, Hit h, FinalShots reads) {
        // a flamer's stream: its reach is the stream's own
        if (FlamerRule.flamer(h.pair().gun())) return 1F;
        var r = state().range();
        String role = BalanceFinalRule.roleOf(h.pair(), state().params());
        boolean own = r.lineOf().containsKey(h.pair().gun());
        // an explosive shell's direct hit takes the shell's line, or its role's (Fable №2, 2.1; №3); other blasts none
        boolean shell = !own && BalanceArmorBase.CAT_EXPLOSION.equals(reads.category(source)) && h.pair().explosive() && (role.equals("shotgun") || role.equals("slug"));
        // the IR arc's beam: no range, like the arc (Fable's answer 6, 5)
        // the shell's direct hit comes in NTM's blast (vntBlastNow): the shell's line all the same; so does a drop's blast of a gun's own line
        if (!r.on() || (reads.vnt() || BalanceArmorBase.CAT_EXPLOSION.equals(reads.category(source))) && !shell && !(own && BalanceArmorBase.CAT_EXPLOSION.equals(reads.category(source))) || irSub(source, reads) || reads.entity(source) == null) return 1F;
        double d = reads.distance(target, source);
        // the gun's own line; the shell's (Fable №3), or its role's when the rule has none (X942)
        return (float) BalanceRangeRule.hit(r, h.pair().gun(), role, shell, d);
    }

    static float drain(Body target, Object source, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        float b = blastOrFrag(target, source, reads, enabled, now);
        if (!Float.isNaN(b)) return b;
        Hit h = hit(target, source, reads, enabled, now);
        if (h == null) return Float.NaN;
        if (againThisTick(target, source, reads)) return 0F;
        TurretHit turret = turretHit(source);
        if (turret != null) {
            // NTM's hurt past the cooldown hurts again when the first is called off, and the pool calls it off
            if (turret.drained) return 0F;
            turret.drained = true;
        }
        boolean head = now.onHead(target);
        if (reads.logOn()) reads.logHit(target, source, h.pair().id(), h.pair().tier(), head);
        float d = h.projectile() * range(target, source, h, reads) * share(source, reads) * stream(target, h, source, reads) * h.left();
        return head ? Math.min(d * now.headMultiplier(), reads.headCap() * (float) BalanceFinalRule.HP) : d;
    }

    static boolean ntmShot(Body target, Object source, FinalShots reads, BooleanSupplier enabled) {
        if (!enabled.getAsBoolean()) return false;
        String cat = reads.category(source);
        if (cat == null || BalanceArmorBase.CAT_EXPLOSION.equals(cat)) return false;
        // a player's shot of no pair (a launcher's submunition, another game's gun) keeps X908's machine
        if (!reads.mobShooter(source)) return false;
        String id = pairOf(reads.direct(source));
        // a flamer pair's burning a mob lit (FlamerHits.burn) has no projectile to know the pair by: its amount is the
        // scheme's with the set's armour in it, vanilla's points must not be met on top
        if (id == null && FlamerScheme.burningNow()) return false;
        if (id == null) id = reads.vnt() && !BalanceArmorBase.CAT_EXPLOSION.equals(cat) ? blastPair(source, reads) : null;
        if (id == null) return true;
        State s = state();
        // a GL-54 fragment grenade's (BalanceFinal.frag): the scheme's, like a pair's
        if (s.blast().on() && id.startsWith("gl54.") && s.blast().frags().containsKey(id.substring(5))) return false;
        return !s.pairs().containsKey(id);
    }

    static boolean againThisTick(Body target, Object source, FinalShots reads) {
        boolean irSub = irSub(source, reads);
        // the Tesla Cannon's arc (a beam's class, not an explosion): an explosive shell's pellets each have their own blast
        if (!(reads.vnt() || irSub) || reads.explosion(source)
                || BalanceArmorBase.CAT_EXPLOSION.equals(reads.category(source))) return false;
        long now = reads.time(reads.raw(target));
        BlastHit was = BLAST_HITS.get(reads.raw(target));
        int id = System.identityHashCode(source);
        int shooter = reads.entity(source) == null ? Integer.MIN_VALUE : reads.entityId(reads.entity(source));
        if (was != null && was.tick() == now && was.shooter() == shooter && was.source() != id) return true;
        BLAST_HITS.put(reads.raw(target), new BlastHit(id, shooter, now));
        return false;
    }

    private record BlastHit(int source, int shooter, long tick) {}
    private static final Map<Object, BlastHit> BLAST_HITS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** a blast of the ladder's under way on one target: what one hit of it takes (of 20 HP and the pool), its pair */
    private record BlastNow(Object target, double take, String id, double tier, Object projectile) {
    }

    private static final ThreadLocal<BlastNow> BLAST_NOW = new ThreadLocal<>();

    /** a hand grenade going off (ItemGrenadeFilling.explode): its filling's name */
    private static final ThreadLocal<String> GRENADE = new ThreadLocal<>();

    /** a hand grenade goes off: its blasts are dealt with its filling known */
    public static void grenade(Object grenade, Runnable explode, FinalShots reads, BooleanSupplier enabled) {
        if (reads.rawClient(grenade) || !enabled.getAsBoolean()) {
            explode.run();
            return;
        }
        String was = GRENADE.get(), filling;
        try {
            filling = reads.grenadeFilling(grenade);
        } catch (RuntimeException e) {
            filling = null;
        }
        if (filling != null) GRENADE.set(filling);
        else GRENADE.remove();
        try {
            explode.run();
        } finally {
            if (was != null) GRENADE.set(was);
            else GRENADE.remove();
        }
    }

    /** Runs a blast hit with the scheme context. */
    public static boolean blastAt(Object explosion, Object blast, Body target, boolean struck,
            boolean explosive, java.util.function.Supplier<Boolean> hurt, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        if (!explosive || explosion == null || target == null || reads.client(target) || !enabled.getAsBoolean()) return hurt.get();
        BlastNow b;
        try {
            b = blastOf(explosion, blast, target, struck, reads, enabled, now);
        } catch (RuntimeException e) {
            b = null;
        }
        if (b == null) return hurt.get();
        BlastNow was = BLAST_NOW.get();
        BLAST_NOW.set(b);
        try {
            return hurt.get();
        } finally {
            if (was != null) BLAST_NOW.set(was);
            else BLAST_NOW.remove();
        }
    }

    /** the blast's hurt under way on {@code target} is the ladder's (no part's multiplier on it, NTM's early check passed) */
    public static boolean blastNow(Body target, FinalShots reads) {
        BlastNow b = BLAST_NOW.get();
        return b != null && b.target() == reads.raw(target);
    }

    /** a hit the scheme takes, a blast's or a GL-54 fragment's among them (BalanceArmor.covers) */
    static boolean takes(Body target, Object source, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        if (FlamerScheme.burningNow() && FlamerScheme.burningNow(reads.raw(target))) return true;
        return hit(target, source, reads, enabled, now) != null || blastNow(target, reads) && expl(source, reads) || !Float.isNaN(frag(target, source, false, reads, enabled, now));
    }

    private static boolean expl(Object source, FinalShots reads) {
        return BalanceArmorBase.CAT_EXPLOSION.equals(reads.category(source));
    }

    private static BlastNow blastOf(Object explosion, Object blast, Body target, boolean struck, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        State s = state();
        var r = s.blast();
        // balanceArmorBlasts off: the blast is NTM's (BalanceArmor.category), so not the ladder's either
        if (!r.on() || !ReaimTimes.flag("balanceArmorBlasts", true)) return null;
        var armor = armorOf(target, s, now, reads::balanceOn, reads::worn);
        if (armor == null) return null;
        String id;
        double tier, near;
        Object owner, projectile;
        if (blast != null) {
            // a launcher's round (its gun in balance.final.blast.launchers): its pair by the shot
            var bullet = reads.boundBullet(blast);
            var turret = bullet == null || TURRET_SHOTS.isEmpty() ? null : TURRET_SHOTS.get(bullet);
            if (turret != null) return turretBlastOf(explosion, bullet, turret, target, armor, struck, s, reads);
            id = pairOf(bullet);
            int dot = id == null ? -1 : id.indexOf('.');
            if (dot <= 0) return null;
            var l = r.launchers().get(id.substring(0, dot));
            Double round = r.rounds().get(id.substring(dot + 1));
            if (l == null || round == null) return null;
            tier = BalanceBlastRule.pairTier(l, round, r.cap());
            double t = tier;
            near = s.cache().computeIfAbsent(new CacheKey("blast " + id, armor), k -> (double) BalanceBlastRule.nearLauncher(l, BalanceBlastRule.target(t, armor, s.params(), r)));
            owner = reads.projectileOwner(bullet);
            projectile = bullet;
        } else {
            // a hand grenade (its filling in balance.final.blast.grenades), not inside a shot's impact
            String filling = GRENADE.get();
            Double t = filling == null || reads.currentImpact() != null ? null : r.grenades().get(filling);
            if (t == null) return null;
            id = "grenade." + filling;
            tier = t;
            near = s.cache().computeIfAbsent(new CacheKey("blast " + id, armor), k -> BalanceBlastRule.nearGrenade(BalanceBlastRule.target(t, armor, s.params(), r), s.params(), r));
            owner = reads.exploder(explosion);
            // a mob's or a machine's grenade: NTM's numbers, as their shots
            if (owner != null && !reads.playerEntity(owner)) return null;
            projectile = null;
        }
        // where the target is: struck, or its box's distance from the blast against NTM's reach (twice the size)
        double where = BalanceBlastRule.where(struck, reads.boxDistance(target, explosion), 2.0 * reads.blastSize(explosion), r.hits());
        double share = BalanceBlastRule.share(near, where);
        // one's own blast: half
        if (owner == reads.raw(target)) share *= 0.5;
        return new BlastNow(reads.raw(target), share * (BalanceFinalRule.HP + armor.pool()) * LAST_HIT, id, tier, projectile);
    }

    // a turret's round's blast on a player: a launcher's of the round's own tier
    private static BlastNow turretBlastOf(Object explosion, Object bullet, TurretRule.Round round, Body target, BalanceFinalRule.Armor armor, boolean struck, State s, FinalShots reads) {
        if (round.kind() != TurretRule.Kind.BLAST || !target.player()) return null;
        var r = s.blast();
        double near = s.cache().computeIfAbsent(new CacheKey("blast " + round.id(), armor), k -> (double) TurretRule.near(round, armor, s.params(), r));
        double share = BalanceBlastRule.share(near, BalanceBlastRule.where(struck, reads.boxDistance(target, explosion), 2.0 * reads.blastSize(explosion), r.hits()));
        return new BlastNow(reads.raw(target), share * (BalanceFinalRule.HP + armor.pool()) * LAST_HIT, round.id(), round.pair().tier(), bullet);
    }

    /** Removes the mob's own base armor and FBI modifier from scheme hits. */
    public static float[] mobOwnArmor(Body target, Object source, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        if (target.player() || reads.client(target) || reads.category(source) == null || !enabled.getAsBoolean()
                || !ReaimTimes.text("balance.final.mobArmor", "player").trim().equalsIgnoreCase("player"))
            return NO_OWN;
        try {
            if (!takes(target, source, reads, enabled, now)) return NO_OWN;
        } catch (RuntimeException e) {
            return NO_OWN;
        }
        return new float[] {own(target, 0, reads),
                own(target, 1, reads)};
    }

    private static final float[] NO_OWN = {0F, 0F};

    /** the mob's own share of an attribute: its base and balance.fbiArmor's modifier */
    private static float own(Body target, int attribute, FinalShots reads) {
        var a = reads.ownAttribute(target, attribute);
        if (a == null) return 0F;
        var fbi = reads.ownModifier(a);
        return (float) Math.max(0, reads.attributeBase(a) + (fbi == null ? 0 : reads.modifierAmount(fbi)));
    }

    /** a blast's or a GL-54 fragment's take of 20 HP and the pool, or NaN when the hit is neither (the log counts it) */
    private static float blastOrFrag(Body target, Object source, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        BlastNow b = BLAST_NOW.get();
        if (b != null && b.target() == reads.raw(target) && expl(source, reads)) {
            if (reads.logOn()) reads.logBlastHit(target, source, b.projectile(), b.id(), b.tier(), false);
            return (float) b.take();
        }
        return frag(target, source, true, reads, enabled, now);
    }

    /** One fragment's share of a full cone burst, without a head multiplier. */
    private static float frag(Body target, Object source, boolean log, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        if (reads.client(target) || !enabled.getAsBoolean()) return Float.NaN;
        String cat = reads.category(source);
        if (cat == null || BalanceArmorBase.CAT_EXPLOSION.equals(cat)) return Float.NaN;
        Object projectile = reads.direct(source);
        String id = pairOf(projectile);
        if (id == null || !id.startsWith("gl54.")) return Float.NaN;
        State s = state();
        var r = s.blast();
        String kind = id.substring(5);
        var f = r.frags().get(kind);
        var l = r.launchers().get("gl54");
        Double round = r.rounds().get(kind);
        var spec = acup.gunfeel.gl54.frag.FragSpec.of(acup.gunfeel.gl54.GrenadeKind.of(kind));
        if (!r.on() || f == null || l == null || round == null || spec == null) return Float.NaN;
        var armor = armorOf(target, s, now, reads::balanceOn, reads::worn);
        if (armor == null) return Float.NaN;
        double tier = BalanceBlastRule.pairTier(l, round, r.cap());
        double role = s.params().roles().getOrDefault("airburst", 1.2);
        double click = s.cache().computeIfAbsent(new CacheKey("frag " + id, armor), k -> BalanceBlastRule.fragClick(l, f, tier, armor, s.params(), role));
        if (log && reads.logOn()) reads.logBlastHit(target, source, projectile, id, tier, false);
        // the click is a burst whose cone all hits (the ring's fragments are the side spray, each the same)
        return (float) (click / Math.max(1, spec.cone()));
    }

    // ---------------------------------------------------------------- the flamers' burning

    /**
     * a flamer's pair's projectile ({@code projectile}'s pair one of FlamerRule's), the scheme on: what its hit on
     * {@code target} leaves burning, HP a tick of the body's health (its burning's and radiation's shares of q over
     * the fuel's life) and the life, ticks; null when not the scheme's
     */
    static double[] flamerBurn(Body target, Object projectile, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        return flamerBurnOf(target, flamePairOf(projectile), reads, enabled, now);
    }

    /** the same for the pair {@code id} of its bullet */
    static double[] flamerBurnOf(Body target, String id, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        if (id == null || reads.client(target) || !enabled.getAsBoolean()) return null;
        State s = state();
        var turret = TurretRule.byId(id);
        if (turret != null) return turretBurnOf(target, turret, s, reads, now);
        var pr = s.pairs().get(id);
        if (pr == null || !FlamerRule.flamer(pr.gun())) return null;
        var armor = armorOf(target, s, now, reads::balanceOn, reads::worn);
        if (armor == null) return null;
        BalanceFinalRule.Armor fau = s.sets().get("fau");
        double rad = Math.max(0, reads.radResistance(target));
        double q = s.cache().computeIfAbsent(new CacheKey(id + " rad " + Math.round(rad * 1000), armor), k -> FlamerRule.click(pr, armor, fau, rad, s.params()));
        return burnt(q / pr.projectiles(), FlamerRule.fuelOf(pr.ammo()), rad, target);
    }

    /**
     * a fire of the pair {@code id} (a puddle, a lump) on {@code target}: HP a tick of its health, 0 when it is not the
     * scheme's (no pair, a mob in no set of the table, a turret's fire on a mob, NTM's balance): NTM's burning then.
     * {@code shooter}: who lit it (an id, -1 for none: a turret)
     */
    static double flamerStanding(Body target, String id, int shooter, FinalShots reads, BooleanSupplier enabled, HurtNow now) {
        if (id == null || shooter < 0 && !target.player() || reads.client(target) || !enabled.getAsBoolean()) return 0;
        State s = state();
        var pr = s.pairs().get(id);
        if (pr == null || !FlamerRule.flamer(pr.gun())) return 0;
        var armor = armorOf(target, s, now, reads::balanceOn, reads::worn);
        if (armor == null) return 0;
        return s.cache().computeIfAbsent(new CacheKey(id + " standing", armor), k -> FlamerRule.standing(pr, armor, s.sets().get("fau"), s.params()))
                * target.maxHealth() / BalanceFinalRule.HP;
    }

    // what a hit of q HP of 20 leaves burning: HP a tick of the body's health, the ticks
    private static double[] burnt(double q, int fuel, double rad, Body target) {
        int life = FlamerRule.LIFE[fuel];
        double[] sh = FlamerRule.SHARES[fuel];
        return new double[] {q * (sh[1] + sh[2] * Math.pow(10, -rad)) * target.maxHealth() / BalanceFinalRule.HP / life, life};
    }

    // a turret's flame's, on players
    private static double[] turretBurnOf(Body target, TurretRule.Round round, State s, FinalShots reads, HurtNow now) {
        if (round.kind() != TurretRule.Kind.FLAME || !target.player()) return null;
        var armor = armorOf(target, s, now, reads::balanceOn, reads::worn);
        return armor == null ? null : burnt(turretClick(round, target, armor, s, reads), FlamerRule.fuelOf(round.pair().ammo()), Math.max(0, reads.radResistance(target)), target);
    }

    /**
     * the category of a hurt the scheme takes though NTM's says nothing of it: a flamer pair's (fire), a turret's beam
     * (NTM lets it through any armour) or flame; null for any other
     */
    static String schemeCategory(Object source, FinalShots reads) {
        TurretHit t = turretHit(source);
        if (t != null && on()) return switch (t.round.kind()) {
            case FLAME -> BalanceArmorBase.CAT_FIRE;
            case BEAM -> BalanceArmorBase.CAT_ENERGY;
            case BULLET -> BalanceArmorBase.CAT_PHYSICAL;
            case BLAST -> null;
        };
        return flamerHurt(source, reads) ? BalanceArmorBase.CAT_FIRE : null;
    }

    /** a flamer pair's shot (the hurt's direct one is), or a pair's burning under way: NTM's fire class is the scheme's */
    static boolean flamerHurt(Object source, FinalShots reads) {
        if (FlamerScheme.burningNow()) return true;
        if (PAIR.isEmpty()) return false;
        try {
            String id = pairOf(reads.direct(source));
            var pr = id == null ? null : state().pairs().get(id);
            return pr != null && FlamerRule.flamer(pr.gun());
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

}
