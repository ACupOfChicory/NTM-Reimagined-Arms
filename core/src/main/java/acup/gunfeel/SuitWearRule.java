package acup.gunfeel;

/**
 * What a loss costs the armour worn: a share of every piece's durability, charge or fuel for each HP lost, the same with
 * whatever took it. A hit that takes nothing off its wearer wears nothing. The sets made to last lose a smaller share.
 */
final class SuitWearRule {
    private SuitWearRule() {
    }

    /** the share of {@code item}'s whole durability, charge or fuel that {@code hp} lost by its wearer costs it; {@code item}: its name without the namespace */
    static double share(HurtNumbers n, String item, double hp) {
        double[] rule = n.row("rule", "WEAR");
        if (rule == null || !(hp > 0)) return 0;
        String set = HurtDoorRule.setName(item);
        double lasts = set == null ? 1 : n.set(set, null).wear();
        return lasts > 0 ? Math.min(1, hp * rule[0] / lasts) : 0;
    }

    /**
     * {@code share} of {@code whole} in whole units. {@code roll}, 0..1 by chance, stands for the part of a unit: a helmet of
     * a hundred and a half loses less than one to a pistol's bullet, and many of them cost it what one big hit does.
     */
    static long units(double share, long whole, double roll) {
        return Math.min(whole, (long) Math.floor(share * whole + roll));
    }
}
