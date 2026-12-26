package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;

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

    /** where a hurt of a player goes */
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
     * are checked against NTM by a test.
     */
    static final Set<String> PAST = Set.of("minecraft:starve", "minecraft:drown", "minecraft:out_of_world", "minecraft:generic_kill",
            "hbm:cloud", "hbm:pink_cloud", "hbm:radiation", "hbm:digamma", "hbm:mku", "hbm:asbestos", "hbm:blacklung", "hbm:lead",
            "hbm:monoxide", "hbm:vacuum", "hbm:overdose", "hbm:enervation");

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
     * {@code share}: of a burning, the seconds each of its hurts stands for.
     */
    record Strike(@Nullable HurtWhat what, boolean attack, double share) {
        Strike(@Nullable HurtWhat what, boolean attack) {
            this(what, attack, 1);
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

    private static void set(@Nullable Strike strike) {
        if (strike == null) STRIKE.remove();
        else STRIKE.set(strike);
    }

    // ---------------------------------------------------------------- the rule and the mark

    /** The health a hurt takes, everything of the target's counted. */
    interface Rule {
        /** {@code arrived}: NTM's damage, before any armour; {@code part}: the part of the body a shot has hit */
        float health(Body target, Object hurt, float arrived, HurtNumbers.Part part, @Nullable Strike strike);

        /** the hurt takes the abilities of a set away for a while */
        default boolean shocks(Object hurt, @Nullable Strike strike) {
            return false;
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
        final boolean capped, shocks;
        /** what NTM's shield took of it */
        private float shield;

        Mark(boolean capped, boolean shocks) {
            this.capped = capped;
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
        float health = rule.health(target, hurt, arrived, part, strike);
        // the game takes no negative damage and makes one without a number the greatest there is
        return new Entered(new Mark(way == Way.CAPPED, health > 0F && rule.shocks(hurt, strike)), health > 0F ? health : 0F);
    }

    // ---------------------------------------------------------------- the common cap

    // a class of its own: a version without the door asks on() and may not have the numbers' file
    private static final class Caps {
        /** from everyone together */
        static final HurtCapRule.Cap ALL = new HurtCapRule.Cap(HurtNumbers.get().capHp(), HurtNumbers.get().capTicks());
    }

    /** the longest window asked of a ledger */
    static final int KEEP = 60;

    // one a target; the server's thread alone
    private static final Map<UUID, HurtCapRule.Ledger> LEDGERS = new HashMap<>();

    /**
     * The marked hurt about to be taken off absorption and health: what is left of it, and the shield to give back.
     * {@code own}: the stricter cap of the target's set, or null.
     */
    static HurtCapRule.Cut leave(Mark mark, UUID target, HurtCapRule.@Nullable Cap own, long now, float damage) {
        var ledger = LEDGERS.computeIfAbsent(target, k -> new HurtCapRule.Ledger(KEEP));
        if (mark.capped) return HurtCapRule.take(ledger, Caps.ALL, own, now, mark.shield(), damage);
        HurtCapRule.pass(ledger, now, mark.shield(), damage);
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
    }

    static void forgetLedgers() {
        LEDGERS.clear();
    }
}
