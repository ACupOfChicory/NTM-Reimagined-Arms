package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

/**
 * Healing with the balance's door open (HurtDoorBase); its numbers are the lines {@code heal} and {@code med} of
 * {@link HurtNumbers}.
 *
 * <p>A player hurt by another player, a turret or a mine is in the fight for a while. Until it is over:
 * <ul>
 * <li>a medicine, a healing apple or potion gives its HP over some seconds and starts one pause for them all;
 * <li>whatever gives health back little by little (regeneration, food, a set, a vampire's blade) gives no more than a
 * share a second, all of it together, and food only to one not hurt for a while;
 * <li>a revival gives a part of the health, and the next one is refused for minutes; or, by the numbers, none works at all.
 * </ul>
 * Against mobs and out of the fight none of it holds. The hearts, NTM's shield and the yellow hearts together have one
 * most at all times ({@link #bonus}).
 *
 * <p>Times are the game's ticks. The server's thread alone.
 */
final class HealRule {
    /** the allowance not used is kept up to this, HP: a heart of Regeneration I comes whole */
    static final float KEPT = 1F;
    /** a heal of no known medicine from here up is a dose of its own (NTM's drinks), below it is a regeneration's */
    static final float DOSE = 2F;
    /** what the game's Healing II gives, HP: the medicine of the table */
    private static final float HEALING_2 = 8F;

    static final String STIMPAK = "syringe_metal_stimpak", SUPER_STIMPAK = "syringe_metal_super", MED_BAG = "med_bag", IV_BLOOD = "iv_blood",
            APPLE = "golden_apple", ENCHANTED_APPLE = "enchanted_apple", POTION = "potion_heal2";

    /** {@code hp} over {@code ticks}, the next one {@code pause} ticks later */
    record Dose(float hp, int ticks, int pause) {
    }

    /** Where a heal under way comes from; null: nobody has told. */
    enum Source {
        /** counted here already */
        COUNTED,
        /** the hunger bar's */
        FOOD,
        /** the effect of a healing potion */
        POTION
    }

    private static @Nullable Source source;

    static @Nullable Source source() {
        return source;
    }

    /** the source of what heals from now on, on the server's thread; gives the one before, to be put back */
    static @Nullable Source source(@Nullable Source now) {
        Source was = source;
        source = now;
        return was;
    }

    private final HurtNumbers numbers;
    private final int fightTicks, foodTicks, revivePause;
    private final double aTick;
    private final float most, revivedHp;

    private static final class One {
        // ticks no world's clock has: long ago
        private static final long NEVER = Long.MIN_VALUE / 2;

        long fight = NEVER, hurt = NEVER, revived = NEVER, counted, pausedTo = NEVER;
        double left;
        float dose;
        int doseTicks;
    }

    private final Map<UUID, One> all = new HashMap<>();

    HealRule(HurtNumbers numbers) {
        this.numbers = numbers;
        fightTicks = ticks(number("heal", "fight", 0, 15));
        foodTicks = ticks(number("heal", "food", 0, 8));
        revivePause = ticks(number("heal", "revive_pause", 0, 300));
        revivedHp = (float) number("heal", "revive_hp", 0, 10);
        aTick = number("heal", "regen_max", 0, 0.4) / 20;
        most = (float) number("rule", "HP_BONUS", 0, 4);
    }

    private double number(String section, String id, int at, double def) {
        double[] v = numbers.row(section, id);
        return v == null || v.length <= at ? def : v[at];
    }

    private static int ticks(double seconds) {
        return (int) Math.round(seconds * 20);
    }

    // ---------------------------------------------------------------- the fight

    /** the loss puts its target into the fight; one's own folly, mobs, the world and burning do not, nor does a syringe that heals */
    static boolean fights(HurtDoorBase.Loss loss) {
        HurtWhat what = loss.what();
        return switch (loss.by()) {
            case PLAYER -> what == null || what.of() != HurtWhat.Of.BLADE || !what.name().startsWith("syringe_");
            case TURRET -> true;
            case THING -> what != null && what.of() == HurtWhat.Of.ONCE;
            default -> false;
        };
    }

    void struck(UUID who, long now) {
        One one = all.computeIfAbsent(who, k -> new One());
        if (!lasts(one, now)) {
            one.left = 0;
            one.counted = now;
        }
        one.fight = now;
        one.hurt = now;
    }

    /** a hurt of any kind: food does not heal for a while */
    void hurt(UUID who, long now) {
        One one = all.get(who);
        if (one != null) one.hurt = now;
    }

    boolean fighting(UUID who, long now) {
        return fight(who, now) != null;
    }

    private @Nullable One fight(UUID who, long now) {
        One one = all.get(who);
        return one != null && lasts(one, now) ? one : null;
    }

    private boolean lasts(One one, long now) {
        return within(one.fight, now, fightTicks);
    }

    private static boolean within(long since, long now, int ticks) {
        return now >= since && now - since < ticks;
    }

    // ---------------------------------------------------------------- little by little

    /** how much of {@code hp} given back little by little {@code who} gets now: all of it out of the fight */
    float restored(UUID who, long now, float hp) {
        return restored(who, now, hp, 1F);
    }

    /** the same of a source held to {@code share} of the allowance: what it gives counts for more of it */
    float restored(UUID who, long now, float hp, float share) {
        if (!(hp > 0F)) return 0F;
        One one = fight(who, now);
        if (one == null) return hp;
        count(one, now);
        float got = (float) Math.min(hp, one.left * share);
        one.left -= got / share;
        return got;
    }

    private void count(One one, long now) {
        one.left = Math.min(KEPT, one.left + Math.max(0, now - one.counted) * aTick);
        one.counted = now;
    }

    /** food heals {@code who} now: in the fight only one not hurt for a while, and only a whole HP at once, so no hunger is spent in vain */
    boolean feeds(UUID who, long now) {
        One one = fight(who, now);
        if (one == null) return true;
        if (within(one.hurt, now, foodTicks)) return false;
        count(one, now);
        return one.left >= KEPT;
    }

    /** the share of the allowance the regeneration of the set {@code name} may take */
    float share(String name) {
        double regen = numbers.set(name, null).regen();
        return regen > 0 ? (float) Math.min(1, regen / 20 / aTick) : 1F;
    }

    // ---------------------------------------------------------------- medicines

    /** the table's line of a medicine */
    Dose dose(String id) {
        double[] v = numbers.row("med", id);
        return v == null || v.length < 3 ? new Dose(0F, 1, 0) : new Dose((float) v[0], Math.max(1, ticks(v[1])), ticks(v[2]));
    }

    /** a heal of {@code hp} by nothing of the table: no better than a stimpak */
    Dose unknown(float hp) {
        Dose d = dose(STIMPAK);
        return new Dose(Math.min(hp, d.hp()), d.ticks(), d.pause());
    }

    /** a potion of healing that gives {@code hp} in the game */
    Dose potion(float hp) {
        Dose d = dose(POTION);
        return new Dose(d.hp() * Math.min(1F, hp / HEALING_2), d.ticks(), d.pause());
    }

    /** the ticks until {@code who}'s next medicine, 0: now */
    int waits(UUID who, long now) {
        One one = fight(who, now);
        return one == null ? 0 : (int) Math.max(0, one.pausedTo - now);
    }

    /** {@code who} takes {@code dose} in the fight: false, and nothing of it, while the pause of the one before lasts */
    boolean take(UUID who, long now, Dose dose) {
        One one = fight(who, now);
        if (one == null || one.pausedTo > now) return false;
        one.pausedTo = now + dose.pause();
        one.dose = dose.hp();
        one.doseTicks = dose.ticks();
        return true;
    }

    /** a tick of the medicine taken, HP; it goes on when the fight is over */
    float step(UUID who) {
        One one = all.get(who);
        if (one == null || one.doseTicks <= 0) return 0F;
        float now = one.dose / one.doseTicks;
        one.dose -= now;
        one.doseTicks--;
        return now;
    }

    // ---------------------------------------------------------------- revivals

    /** a totem or NTM's revival works for {@code who} now; in a fight never with {@code revive_hp} 0 */
    boolean revives(UUID who, long now) {
        One one = fight(who, now);
        return one == null || revivedHp > 0F && !within(one.revived, now, revivePause);
    }

    /** what one revived in a fight has, HP */
    float revivedHp() {
        return revivedHp;
    }

    void revived(UUID who, long now) {
        One one = fight(who, now);
        if (one == null) return;
        one.revived = now;
        one.doseTicks = 0;
    }

    // ---------------------------------------------------------------- the most of the bonuses

    /** HP over a body's own, by hearts, NTM's shield and the yellow hearts together */
    float bonus() {
        return most;
    }

    /** the most the shield holds with {@code hearts} HP added to the body */
    float shield(float hearts, float shield) {
        return Math.min(Math.max(0F, most - Math.max(0F, hearts)), shield);
    }

    /** the most yellow hearts with both */
    float yellow(float hearts, float shield) {
        return Math.max(0F, most - Math.max(0F, hearts) - Math.max(0F, shield));
    }

    // ---------------------------------------------------------------- the game's shield

    /**
     * The share of a hurt with {@code what} a raised shield of the game holds: as armour of iron's labor against the
     * weapon's. null: nothing the table has, the shield holds as in the game.
     */
    static @Nullable Float blocks(HurtNumbers n, @Nullable HurtWhat what) {
        HurtNumbers.Force f = what == null ? null : force(n, what);
        if (f == null || !(f.labor() > 0)) return null;
        double x = n.set("iron", null).labor() / (f.pen() * f.labor());
        return (float) Math.min(1, Math.pow(x, n.q));
    }

    private static HurtNumbers.@Nullable Force force(HurtNumbers n, HurtWhat what) {
        return switch (what.of()) {
            case SHOT -> force(n.shot(what.name(), what.ammo(), null), what.blast());
            case TURRET -> force(n.turret(what.name(), what.ammo(), null), what.blast());
            case BLADE -> n.blade(what.name(), null).force();
            case ONCE -> n.once(what.name(), null).force();
            case MAGIC -> n.magic(what.name(), null);
            case MOB -> n.mob(what.name()).force(1, HurtKind.MELEE);
            default -> null;
        };
    }

    private static HurtNumbers.Force force(HurtNumbers.Shot shot, boolean blast) {
        return shot.hit() == null || blast && shot.blast() != null ? shot.blast() : shot.hit();
    }

    // ---------------------------------------------------------------- the end

    /** died and came back: the fight is over, the pause between revivals is not */
    void forget(UUID who) {
        One one = all.get(who);
        if (one == null) return;
        long revived = one.revived;
        One anew = new One();
        anew.revived = revived;
        all.put(who, anew);
    }

    void sweep(long now) {
        all.values().removeIf(one -> !lasts(one, now) && one.pausedTo <= now && one.doseTicks <= 0 && !within(one.revived, now, revivePause));
    }

    void clear() {
        all.clear();
    }
}
