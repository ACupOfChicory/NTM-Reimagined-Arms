package acup.gunfeel;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.HurtDoorRule.Worn;

/**
 * The one balance on the other side of the door: a mob that is hurt, and how much health it has. A mob's hurt is NTM's
 * (its threshold and resistance, the game's armour), but a person or a gun in a mob's hands always gets a share of it
 * through, or an early gun would do nothing to a late mob; a turret's is NTM's alone. The strongest sets make their
 * owner's gun and blade stronger here too.
 */
final class MobHurtRule {
    private MobHurtRule() {
    }

    /** NTM's helicopter lets in what is made against it and nothing else: that is its fight */
    private static final String CHOPPER = "entity_mob_hunter_chopper";

    /**
     * What has more health for every player who came to fight it. NTM's UFO has not: it takes one hurt in five ticks,
     * whoever deals it, so more players do it no more harm. Nor have the RAD Beasts: ten of them come at once, and each
     * would have it. Nor has Big Man Johnson (entity_glyphid_nuclear): his health in the table is reckoned for a party
     * without it.
     */
    static final Set<String> CROWDED = Set.of("warden", "wither", "ender_dragon", "entity_glyphid_behemoth", "entity_glyphid_brenda",
            "entity_mob_mask_man", CHOPPER, "entity_balls_o_tron");

    /** how near to a boss a player counts as one who fights it, blocks */
    static final double NEAR = 100;

    /** A hurt of {@code victim} gets its least share through: a player's by whatever means, a gun's in a mob's hands. */
    static boolean floored(String victim, HurtWhat what, boolean byPlayer) {
        if (victim.equals(CHOPPER)) return false;
        return switch (what.of()) {
            case SHOT -> true;
            case TURRET, WORLD, MOB -> false;
            default -> byPlayer;
        };
    }

    /** How many times stronger the set of the player behind it makes the hurt: of the gun or the blade in their hands alone. */
    static double boost(HurtNumbers n, HurtWhat what, @Nullable Worn owner, boolean shocked) {
        boolean blade = what.of() == HurtWhat.Of.BLADE;
        if (owner == null || !owner.whole() || what.mob() || !blade && what.of() != HurtWhat.Of.SHOT) return 1;
        return HurtRule.boost(HurtDoorRule.set(n, owner), owner.on(), shocked, blade);
    }

    /** the balance has a health of its own for a mob of {@code type}, always or with more players near it */
    static boolean keeps(HurtNumbers n, String type) {
        return CROWDED.contains(type) || n.mob(type).health() != 1;
    }

    /** the health of a mob of {@code type} against NTM's, {@code players} of them near it */
    static double health(HurtNumbers n, String type, int players) {
        double[] crowd = n.row("rule", "MOB_CROWD");
        double more = crowd == null || !CROWDED.contains(type) ? 0 : crowd[0] * Math.max(0, players - 1);
        return n.mob(type).health() * (1 + more);
    }

    /** a RAD Beast that does not see its prey reaches it with this share of its blow and of its radiation */
    static final double WALL = 1 / 3.0;

    /** the most radiation RAD Beasts leave in one place, RAD a second: more of them do not add up over it */
    static final double MOST_RAD = 100;
}
