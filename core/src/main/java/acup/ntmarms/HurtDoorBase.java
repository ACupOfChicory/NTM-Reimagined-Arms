package acup.ntmarms;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.ammo.RubberRule;
import acup.ntmarms.host.Body;

/**
 * The one door of the balance: every hurt of a player goes through one rule, whoever deals it, and only once.
 *
 * <p>The version calls {@link #enter} when a hurt has come to a player and before anything is taken off it. It gives the
 * health the hurt takes, armour, set, inserts and part of the body counted, and a {@link Mark} the version keeps with
 * that very hurt. A marked hurt is not lessened again by NTM's armour, the game's, enchantments or effects; only NTM's
 * shield still takes its share. {@link #leave} then holds the common cap (HurtCapRule) over what is left.
 *
 * <p>A hurt with no mark is as it was without the door: a mob's, one of {@link #PAST}, any at all with the balance
 * left to NTM.
 */
class HurtDoorBase {
    HurtDoorBase() {
    }

    /** the switch: the door is of our balance, never of NTM's (BalanceKeys) */
    static final String KEY = "balance.door";

    // whether the balance is ours, by the version that has all of the door's hooks; null: no door here, a hurt would be
    // lessened twice
    private static volatile @Nullable BooleanSupplier balance;

    static void open(@Nullable BooleanSupplier balanceOn) {
        balance = balanceOn;
    }

    /** Hurts of players go through the door: what the older balance does to them is left out. */
    static boolean on() {
        BooleanSupplier ours = balance;
        return ours != null && ours.getAsBoolean() && ReaimTimes.flag(KEY, false);
    }

    /** a blast takes {@code target} whole: a line of the table times NTM's own share by distance and cover, no part of the body's */
    static boolean wholeBlast(Body target) {
        return on() && person(target);
    }

    // who besides the players is hurt as one: told by the version
    private static volatile java.util.function.Predicate<Body> soldiers = b -> false;

    static void soldiers(java.util.function.Predicate<Body> are) {
        soldiers = are;
    }

    /** hurt by the door's rule and not as a mob: a player, and with the door open a soldier of the mob AI */
    static boolean person(Body b) {
        return b.player() || on() && soldiers.test(b);
    }

    /** where a hurt of a person goes */
    enum Way {
        /** not through the door: as without it */
        PAST,
        /** through the rule, but no cap holds it: a fall, a machine, a meteorite, one's own folly */
        FREE,
        /** through the rule and under the cap: a person, a turret, a mine or a mob strikes */
        CAPPED
    }

    /**
     * What no armour is for: gas, radiation, hunger, drowning, the void, /kill and the illnesses from within. NTM's names
     * are checked against NTM by a test. The blood given for a blood bag as well: it is the price of the healing in the
     * bag, and armour that spared it would make healing of nothing.
     */
    static final Set<String> PAST = Set.of("minecraft:starve", "minecraft:drown", "minecraft:out_of_world", "minecraft:generic_kill",
            "hbm:cloud", "hbm:pink_cloud", "hbm:radiation", "hbm:digamma", "hbm:mku", "hbm:asbestos", "hbm:blacklung", "hbm:lead",
            "hbm:monoxide", "hbm:vacuum", "hbm:overdose", "hbm:enervation", "hbm:blood_loss");

    /** NTM's ways to kill oneself: the player is behind them, yet nobody strikes */
    static final Set<String> SELF = Set.of("hbm:bang", "hbm:tau_blast", "hbm:suicide", "hbm:euthanized_self", "hbm:euthanized_self_2");

    /** The hurt as the way needs it, each asked at most once and only when it matters. */
    interface Asked {
        /** the damage type's name, "namespace:path", or null */
        @Nullable String type();

        /** the hurt under way is our gas's */
        boolean gas();

        /** a turret's bullet, shell, beam or fire (NTM names nobody behind them) */
        boolean turret();

        /** a blast */
        boolean blast();

        /** who dealt it directly */
        @Nullable Body directBody();

        /** the living one behind it: the shooter, the thrower, the biter */
        @Nullable Body strikerBody();
    }

    /** {@code target}'s hurt; {@code strike}: what is known of it by where it comes from ({@link #during}), or null */
    static Way way(Asked hurt, Body target, @Nullable Strike strike) {
        // told by its place in the code: NTM's source of it may name nobody, or a kind that is past the door elsewhere
        if (strike != null) return strike.attack() ? Way.CAPPED : Way.FREE;
        String type = hurt.type();
        if (hurt.gas() || (type != null && PAST.contains(type))) return Way.PAST;
        if (type != null && SELF.contains(type)) return Way.FREE;
        if (hurt.turret()) return Way.CAPPED;
        Body striker = hurt.strikerBody();
        if (striker == null) return Way.FREE;
        // a gun that kills the one who holds it (NTM's Uzi) names them as both; their own rocket or grenade is a blast or
        // comes by a projectile, and the cap holds it
        if (striker == target && hurt.directBody() == target && !hurt.blast()) return Way.FREE;
        return Way.CAPPED;
    }

    // ---------------------------------------------------------------- what a hurt is of, told by its place

    /**
     * What deals the hurts of a piece of NTM's code: {@code what} by the balance's names, or null when only
     * {@code attack} is known; {@code attack}: a person, a turret, a mine or a mob strikes, so the cap holds it;
     * {@code share}: of a burning, the seconds each of its hurts stands for; {@code met}: of a wave that hurts every tick,
     * those it has hurt already, each of them once, or null; {@code behind}: whoever has set it off where NTM's source
     * does not say, or null.
     */
    record Strike(@Nullable HurtWhat what, boolean attack, double share, java.util.@Nullable Set<Object> met, HurtFires.@Nullable Behind behind) {
        Strike(@Nullable HurtWhat what, boolean attack) {
            this(what, attack, 1);
        }

        Strike(@Nullable HurtWhat what, boolean attack, double share) {
            this(what, attack, share, null, null);
        }

        /** the target is hurt by it for the first time, or it is no wave */
        boolean meets(Object target) {
            return met == null || met.add(target);
        }
    }

    private static final ThreadLocal<Strike> STRIKE = new ThreadLocal<>();

    /**
     * Runs {@code hurts}, everything it hurts being {@code strike}'s: a blast of NTM's does not remember what went off, a
     * mine, a Tesla coil or a RAD Beast name nobody. Whatever is set off within it and has a name of its own is told by a
     * call of its own; null: of nothing known.
     */
    static void during(@Nullable Strike strike, Runnable hurts) {
        Strike was = STRIKE.get();
        set(strike);
        try {
            hurts.run();
        } finally {
            set(was);
        }
    }

    static @Nullable Strike strikeNow() {
        return STRIKE.get();
    }

    // the fragments, the bomblets and the wave a strike has let out, each for as long as it is in the world
    private static final Map<Object, Strike> LET_OUT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code thing} has come into the world: let out by the strike under way, it hurts by that one's name later */
    static void letOut(Object thing, boolean wave) {
        Strike strike = STRIKE.get();
        if (strike == null || strike.what() == null) return;
        LET_OUT.put(thing, wave ? new Strike(strike.what(), strike.attack(), 1, new java.util.HashSet<>(), strike.behind())
                : new Strike(strike.what().piece(), strike.attack(), 1, null, strike.behind()));
    }

    /** the strike that has let {@code thing} out, or null */
    static @Nullable Strike strikeOf(@Nullable Object thing) {
        return thing == null || LET_OUT.isEmpty() ? null : LET_OUT.get(thing);
    }

    /** the strike of a hurt {@code direct} deals: by its place in the code, else by what has let out the thing or the bullet going off now */
    static @Nullable Strike strikeBy(@Nullable Object direct) {
        Strike strike = STRIKE.get();
        if (strike == null) strike = strikeOf(direct);
        return strike != null ? strike : strikeOf(ExplosiveDamageBase.bulletNow());
    }

    private static void set(@Nullable Strike strike) {
        if (strike == null) STRIKE.remove();
        else STRIKE.set(strike);
    }

    /** a round is the Tau Cannon's charged shot: told by the version that has the door, nobody else asks */
    private static volatile java.util.function.Predicate<Object> charged = round -> false;

    static void charged(java.util.function.Predicate<Object> is) {
        charged = is;
    }

    static boolean isCharged(@Nullable Object round) {
        return round != null && charged.test(round);
    }

    // ---------------------------------------------------------------- the rule and the mark

    /** The health a hurt takes, everything of the target's counted. */
    interface Rule {
        /** {@code arrived}: NTM's damage, before any armour; {@code part}: the part of the body a shot has hit */
        float health(Body target, Object hurt, float arrived, HurtNumbers.Part part, @Nullable Strike strike);

        /** what has dealt the hurt by the balance's names, or null: the rule does not ask */
        default @Nullable HurtWhat what(Object hurt, @Nullable Strike strike) {
            return null;
        }

        /** whether the weapon has the power it strikes with: a dry one gives no shock */
        default boolean powered(Object hurt) {
            return true;
        }

        /** the target has lost something to a marked hurt; {@code attack}: the common cap holds it */
        default void struck(Body target, boolean shocks, boolean attack) {
        }

        /** the stricter cap on losses the target's set has of its own, or null */
        default HurtCapRule.@Nullable Cap own(Body target) {
            return null;
        }
    }

    /** no rule: what has come */
    static final Rule ARRIVED = (target, hurt, arrived, part, strike) -> arrived;

    /** One hurt that went through the door, kept with it by the version. */
    static final class Mark {
        /** {@code shocks}: it takes the abilities of a set away for a while */
        final boolean capped, shocks;
        final @Nullable HurtWhat what;
        final HurtFires.@Nullable Behind behind;
        /** what NTM's shield took of it */
        private float shield;

        /** what the shield was given back of it: over the cap */
        private float spared;

        Mark(boolean capped, @Nullable HurtWhat what, boolean shocks) {
            this(capped, what, shocks, null);
        }

        Mark(boolean capped, @Nullable HurtWhat what, boolean shocks, HurtFires.@Nullable Behind behind) {
            this.behind = behind;
            this.capped = capped;
            this.what = what;
            this.shocks = shocks;
        }

        /** NTM's shield has left {@code after} of {@code before} */
        void shielded(float before, float after) {
            shield += Math.max(0F, before - after);
        }

        float shield() {
            return shield;
        }
    }

    record Entered(Mark mark, float health) {
    }

    /** The hurt at the door: null, not a thing changed, when it goes past. */
    static @Nullable Entered enter(Way way, Rule rule, Body target, Object hurt, float arrived, HurtNumbers.Part part, @Nullable Strike strike) {
        if (way == Way.PAST) return null;
        float health = strike == null || strike.meets(target) ? rule.health(target, hurt, arrived, part, strike) : 0F;
        HurtWhat what = rule.what(hurt, strike);
        // the game takes no negative damage and makes one without a number the greatest there is
        return new Entered(new Mark(way == Way.CAPPED && !uncapped(what, part, arrived), what, health > 0F && what != null && what.shocks() && rule.powered(hurt), strike == null ? null : strike.behind()), health > 0F ? health : 0F);
    }

    // ---------------------------------------------------------------- the common cap

    /** Folly's silver bullet: it kills whoever it hits, wherever it hits */
    private static final String SILVER = "secret_folly_sm";

    /** the rounds with a nuclear charge: the middle of their blast is death */
    private static final Set<String> NUKES = Set.of("nuke_standard", "nuke_demo", "nuke_high", "nuke_tots", "nuke_balefire", "secret_folly_nuke");

    /** where the middle of a nuclear blast ends: NTM's damage there against that of the very middle */
    private static final double MIDDLE = 0.8;

    /**
     * whether no cap holds the hit, not the set's own either: a player's shot in the head, the silver bullet, a rocket with a
     * shaped charge and the middle of a nuclear blast. {@code arrived}: NTM's damage of it
     */
    static boolean uncapped(@Nullable HurtWhat what, HurtNumbers.Part part, float arrived) {
        if (what == null || what.of() != HurtWhat.Of.SHOT || what.mob()) return false;
        if (shaped(what.ammo())) return true;
        if (!what.blast()) return part == HurtNumbers.Part.HEAD || SILVER.equals(what.ammo());
        if (what.ammo() == null || !NUKES.contains(what.ammo())) return false;
        HurtNumbers.Shot shot = HurtNumbers.get().shot(what.name(), what.ammo(), new HurtNumbers.Facts(null, arrived, 0));
        return shot != null && shot.blast() != null && arrived * shot.blasts() >= MIDDLE * shot.blast().ntm();
    }

    private static boolean shaped(@Nullable String ammo) {
        return ammo != null && ammo.startsWith("rocket") && ammo.endsWith("_heat");
    }

    /** a round no cap is told of, not the set's own either ({@link #uncapped}): the silver bullet, a shaped charge, a nuclear one */
    static boolean free(@Nullable String ammo) {
        return SILVER.equals(ammo) || shaped(ammo) || ammo != null && NUKES.contains(ammo);
    }

    /** the setting: off, the common cap holds nothing; the one a set has of its own is the set's and stays */
    static final String CAP = "damageCap";

    /** the common cap on what a shot of {@code ammo} takes off the body, null: any other strike */
    static HurtCapRule.Grows cap(HurtNumbers n, @Nullable String ammo) {
        if (!ReaimTimes.flag(CAP, true) || free(ammo)) return HurtCapRule.Grows.NONE;
        // rubber is there not to kill: no overkill of it
        return RubberRule.ROUND.equals(ammo) ? HurtCapRule.Grows.flat(RubberRule.cap(n.cap().from(), ammo)) : n.cap();
    }

    /** what the common cap leaves of a strike of {@code hp} on one who has lost nothing lately */
    static double capped(HurtNumbers n, @Nullable String ammo, double hp) {
        return Math.min(hp, cap(n, ammo).of(hp));
    }

    /** the longest window asked of a ledger */
    static final int KEEP = 60;

    // one a target; the server's thread alone
    private static final Map<UUID, HurtCapRule.Ledger> LEDGERS = new HashMap<>();

    /**
     * The marked hurt about to be taken off absorption and health: what is left of it, and the shield to give back.
     * {@code own}: the stricter cap of the target's set, or null; {@code press}: whose pellet or rocket it is of, or null
     * for a strike of its own. The numbers are asked at a hit only: a version without the door may not have their file.
     */
    static HurtCapRule.Cut leave(Mark mark, UUID target, HurtCapRule.@Nullable Cap own, HurtCapRule.@Nullable Press press, long now, float damage) {
        var ledger = LEDGERS.computeIfAbsent(target, k -> new HurtCapRule.Ledger(KEEP));
        if (mark.capped) {
            HurtNumbers n = HurtNumbers.get();
            var cut = HurtCapRule.take(ledger, cap(n, mark.what == null ? null : mark.what.ammo()), n.capTicks(), own, press, now, mark.shield(), damage);
            mark.spared = cut.shield();
            return cut;
        }
        HurtCapRule.pass(ledger, press, now, mark.shield(), damage);
        return new HurtCapRule.Cut(damage, 0F);
    }

    /** what a target lost in the {@code ticks} ticks up to {@code now} through the door */
    static double lately(UUID target, long now, int ticks) {
        var ledger = LEDGERS.get(target);
        return ledger == null ? 0 : ledger.lately(now, ticks);
    }

    /** those who lost nothing lately are forgotten */
    static void sweepLedgers(long now) {
        LEDGERS.values().removeIf(l -> l.idle(now));
        HurtFires.sweep(now);
        HurtPause.sweep(now);
    }

    static void forgetLedgers() {
        LEDGERS.clear();
        HurtFires.forget();
        HurtPause.forget();
    }

    // ---------------------------------------------------------------- what was lost, for the rest of the balance

    /**
     * Who is behind a hurt. {@code SELF}: the target, their own rocket too; {@code THING}: something that strikes and names
     * nobody (a mine, a coil); {@code WORLD}: a fall, a machine, acid.
     */
    enum By {
        PLAYER, TURRET, MOB, SELF, THING, WORLD
    }

    /**
     * What {@code target}, a player, has lost to one hurt through the door, after the caps and all else: of their health, of
     * the yellow hearts, of NTM's shield. {@code striker}: whoever is behind it, or null; {@code what}: by the balance's
     * names, or null; {@code capped}: somebody or something strikes, the common cap holds it. The target may be dead of it.
     */
    record Loss(Body target, By by, @Nullable Body striker, @Nullable HurtWhat what, boolean capped, float health, float yellow, float shield) {
    }

    private static final java.util.List<java.util.function.Consumer<Loss>> LOSSES = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** {@code told} hears of every loss, on the server's thread; nothing comes with the door shut */
    static void onLoss(java.util.function.Consumer<Loss> told) {
        LOSSES.add(told);
    }

    /** The marked hurt is over: {@code health} and {@code yellow} gone to it. */
    static void lost(Mark mark, Asked hurt, Body target, float health, float yellow) {
        float shield = Math.max(0F, mark.shield - mark.spared);
        if (LOSSES.isEmpty() || !(health > 0F || yellow > 0F || shield > 0F)) return;
        Loss loss = new Loss(target, by(mark, hurt, target), striker(mark, hurt), mark.what, mark.capped, health, yellow, shield);
        for (var told : LOSSES) told.accept(loss);
    }

    private static @Nullable Body striker(Mark mark, Asked hurt) {
        Body named = hurt.strikerBody();
        return named != null || mark.behind == null ? named : mark.behind.body();
    }

    static By by(Mark mark, Asked hurt, Body target) {
        HurtWhat.Of of = mark.what == null ? null : mark.what.of();
        if (hurt.turret() || of == HurtWhat.Of.TURRET) return By.TURRET;
        Body striker = hurt.strikerBody();
        if (striker != null) return striker == target ? By.SELF : striker.player() ? By.PLAYER : By.MOB;
        if (mark.behind != null) return mark.behind.to(target);
        if (of == HurtWhat.Of.MOB) return By.MOB;
        return mark.capped ? By.THING : By.WORLD;
    }
}
