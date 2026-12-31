package acup.ntmarms;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtNumbers.Facts;
import acup.ntmarms.HurtNumbers.Shot;

/**
 * What the one balance says of a shot of a gun as it is, with its mods and its wear: for its tooltip (BalanceTips) and for
 * the ammo menu (RadialMenu). A version reads the gun and the round (ShotTips).
 */
class ShotTipsBase {
    ShotTipsBase() {
    }

    /**
     * {@code shot}: the balance's line, null for a round that hurts nobody by itself (smoke, gas, what only calls something
     * down); {@code strong}, {@code count}, {@code piece} as HurtTips.press has them
     */
    record Told(@Nullable Shot shot, double strong, int count, double piece) {
        static final Told NONE = new Told(null, 0, 0, 0);
    }

    /**
     * A gun's receiver. {@code name}: the table's of the gun, null: it has none; {@code damage}, {@code split}: NTM's as the
     * gun is, {@code madeDamage}, {@code madeSplit}: as it is made; {@code wear}: what is left of the damage by the wear;
     * {@code byData}: how many times NTM's own damage the world's data gives it, 1 for none.
     */
    record Barrel(@Nullable String name, float damage, float split, float madeDamage, float madeSplit, float wear, double byData) {
    }

    /**
     * {@code times}: of the gun's damage; {@code harmless}: smoke and gas, which have no blast; {@code drops}: how many
     * pieces it bursts into where these hurt and not itself, 0 for none, each of {@code piece} of its damage.
     */
    record Round(String name, float times, boolean harmless, int drops, double piece) {
    }

    /** null: nothing is known of the gun, NTM's own numbers stay */
    static @Nullable Told told(HurtNumbers n, Barrel b, Round round) {
        if (b.name() == null || !(b.madeDamage() > 0) || !(b.madeSplit() > 0)) return null;
        HurtWhat what = HurtWhat.shot(b.name() + "." + round.name(), false, false);
        boolean line = n.has(what.name(), what.ammo());
        // a nuclear round has no damage of its own, its blast is in the table
        if (!(round.times() > 0) && !line || round.harmless()) return Told.NONE;
        // the table's line is of the gun as it is made: its mods, its wear and the world's data are what is left to count
        double strong = b.damage() / b.madeDamage() * (b.split() / b.madeSplit());
        strong *= b.wear();
        if (line) strong *= b.byData();
        return new Told(n.shot(what.name(), what.ammo(), new Facts(null, b.madeDamage() * round.times(), 0)), strong, round.drops(), round.piece());
    }

    /**
     * The ammo menu's figures of a round: {@code ntm}, NTM's own (null: it has none), with what the shot {@code told} of takes
     * off a player in T-51. {@code grenade}: the GL-54's, {@code perShot} its own figure, NaN for none.
     */
    static @Nullable AmmoStats figures(HurtNumbers n, @Nullable Told told, @Nullable AmmoStats ntm, boolean grenade, float perShot) {
        if (told == null) return ntm;
        float armored = told.shot() != null ? (float) HurtTips.armored(n, told.shot(), told.strong(), told.count(), told.piece()) : grenade ? Float.NaN : 0F;
        if (ntm != null) return ntm.armored(armored);
        return grenade && !Float.isNaN(perShot) ? new AmmoStats(perShot, 1F, 1F, 0F, 0F, armored) : null;
    }
}
