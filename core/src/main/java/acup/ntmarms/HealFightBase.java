package acup.ntmarms;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

/**
 * The healing rules (HealRule) as the version asks them: by the one healed and the world's time, and with the balance's
 * door shut each answers as if there were no rule. The version tells of the game's heals, medicines and losses, and
 * shows the player what is left of the pause.
 */
class HealFightBase {
    HealFightBase() {
    }

    // made when first asked: the numbers are read by then
    private static final class Held {
        static final HealRule RULE = new HealRule(HurtNumbers::get);
    }

    static HealRule rule() {
        return Held.RULE;
    }

    // ---------------------------------------------------------------- the fight

    /** {@code who} was hurt lately by a player, a turret or a mine: the healing rules of a fight hold */
    static boolean fighting(UUID who, long now) {
        return HurtDoorBase.on() && rule().fighting(who, now);
    }

    /** {@code who} has lost health by {@code loss} */
    static void lost(HurtDoorBase.Loss loss, UUID who, long now) {
        if (HealRule.fights(loss)) rule().struck(who, now);
        else rule().hurt(who, now);
    }

    /** {@code who} has died and come back */
    static void back(UUID who) {
        if (HurtDoorBase.on()) rule().forget(who);
    }

    /** now and then: those whose fight is long over */
    static void sweep(long now) {
        if (HurtDoorBase.on()) rule().sweep(now);
    }

    /** the server has stopped: another world starts its ticks anew */
    static void clear() {
        if (HurtDoorBase.on()) rule().clear();
    }

    // ---------------------------------------------------------------- medicines

    /** one in a fight takes the table's medicine {@code id} */
    static void take(UUID who, long now, String id) {
        rule().take(who, now, rule().dose(id));
    }

    /** the ticks until {@code who}'s next medicine, 0: now */
    static int waits(UUID who, long now) {
        return HurtDoorBase.on() ? rule().waits(who, now) : 0;
    }

    /** the same as the player is told it, whole seconds */
    static int seconds(int waits) {
        return (waits + 19) / 20;
    }

    /** AWESOME's Resistance by the table: its level from 1 and its ticks; null: as NTM gives it */
    static int @Nullable [] awesome() {
        double[] v = HurtDoorBase.on() ? HurtNumbers.get().row("heal", "awesome") : null;
        return v == null ? null : new int[] {(int) v[0], (int) (v[1] * 20)};
    }

    // ---------------------------------------------------------------- every other heal

    /** What is left now of the game's heal of {@code hp} to one in a fight, by whatever it is of (HealRule.source): a dose's comes later. */
    static float heals(UUID who, long now, float hp) {
        HealRule rule = rule();
        HealRule.Source source = HealRule.source();
        if (source == HealRule.Source.COUNTED) return hp;
        if (source == HealRule.Source.POTION) rule.take(who, now, rule.potion(hp));
        else if (source != HealRule.Source.FOOD && hp >= HealRule.DOSE) rule.take(who, now, rule.unknown(hp));
        else return rule.restored(who, now, hp);
        return 0F;
    }

    /** how much of {@code hp} taken back from the one struck {@code who} gets */
    static float drinks(UUID who, long now, float hp) {
        return HurtDoorBase.on() ? rule().restored(who, now, hp) : hp;
    }

    /** the second's healing of the set {@code name}, asked once a second */
    static float bySet(UUID who, long now, String name) {
        return rule().restored(who, now, rule().regen(name));
    }

    /** the hunger bar heals {@code who} now, if it is hurt at all */
    static boolean feeds(UUID who, long now) {
        return !HurtDoorBase.on() || rule().feeds(who, now);
    }

    /** runs {@code heals}, its healing being {@code source}'s */
    static void from(HealRule.Source source, Runnable heals) {
        var was = HealRule.source(source);
        try {
            heals.run();
        } finally {
            HealRule.source(was);
        }
    }

    public static void fed(Runnable tick) {
        from(HealRule.Source.FOOD, tick);
    }

    public static void potion(Runnable heal) {
        from(HealRule.Source.POTION, heal);
    }

    // ---------------------------------------------------------------- the most of the bonuses

    /** HP that {@code points} of hearts and the like, all added together, give over the body's own */
    static float hearts(double points) {
        return (float) HealRule.eased(points, rule().bonus());
    }
}
