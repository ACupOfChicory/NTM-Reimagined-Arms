package acup.gunfeel;

import java.util.Set;

/**
 * NTM's turrets by the names of the one balance's table. A turret is named by its block, {@code turret_sentry}, a shot of
 * it by the turret and NTM's name of the round, {@code turret_sentry.p9_ap}, {@code turret_arty.arty_he}. Whether the table has a line for the round is
 * the table's matter ({@link HurtNumbers#turret} takes the turret's nearest): a round is never nameless here, or its hit
 * would be nobody's.
 */
public final class TurretNames {
    private TurretNames() {
    }

    private static final Set<String> KNOWN = Set.of("sentry", "friendly", "chekhov", "jeremy", "richard", "fritz", "howard", "tauon", "maxwell", "arty", "himars");
    private static final Set<String> ROUNDLESS = Set.of("fritz", "howard", "tauon", "maxwell");
    private static final String BLOCK = "turret_", RUIN = "_damaged", ITEM = "ammo_", CLUSTER = "_multi";

    /** the block's name in the table, a ruin's its own */
    static String block(String turret) {
        return turret.startsWith(BLOCK) ? turret.substring(BLOCK.length()) : turret;
    }

    /** the name its shots have in the table: a ruin's is its whole one's */
    static String plain(String turret) {
        String name = block(turret);
        return ruin(name) ? name.substring(0, name.length() - RUIN.length()) : name;
    }

    /** one of the damaged ones that stand in the world */
    static boolean ruin(String turret) {
        return turret.endsWith(RUIN);
    }

    /** one of NTM's; another mod's built on NTM's base is not */
    static boolean known(String turret) {
        return turret != null && KNOWN.contains(plain(turret));
    }

    /**
     * The shot's name; {@code ammo}: the round's name or its item's ({@code ammo_arty_he}, the siege turrets' shells are
     * named by it), null: a turret without rounds. null: no turret of NTM's.
     */
    public static String shot(String turret, String ammo) {
        if (!known(turret)) return null;
        if (ammo == null || ammo.isEmpty()) return turret + ".-";
        String round = ammo.startsWith(ITEM) ? ammo.substring(ITEM.length()) : ammo;
        // a cluster shell that lands before it opens goes off as one of what it carries
        return turret + "." + (round.endsWith(CLUSTER) ? round.substring(0, round.length() - CLUSTER.length()) : round);
    }

    // a warhead that is the bomb's own matter, and a crate
    private static final Set<String> NO_SHELLS = Set.of("arty_nuke", "arty_cargo");

    /** the name of what goes off where a siege turret's shell {@code ammo} lands; null: none of the balance's */
    public static String siege(String turret, String ammo) {
        String name = shot(turret, ammo);
        return name == null || NO_SHELLS.contains(name.substring(name.indexOf('.') + 1)) ? null : name;
    }

    /** the round in the table: the turrets that burn, shock or fire one thing only have none, whatever fuel or upgrade is in */
    static String round(String turret, String ammo) {
        return ammo == null || ROUNDLESS.contains(plain(turret)) ? "-" : ammo;
    }

    // the two whose damage is no round's: a Maxwell's hangs on its upgrades, a Fritz's on its fuel
    private static final Set<String> CAPPED = Set.of("maxwell", "fritz");

    /**
     * What of {@code arrived} NTM damage counts on a player. NTM's Maxwell does eleven times as much with its first
     * Overdrive and near three hundred with nine of the best, its Fritz near twenty times as much with Nitan as with
     * diesel. The table's strength (one Overdrive's, a fuel's of 2 damage) is their most; what is weaker brings its share.
     * Never more than {@code arrived}.
     */
    static float counted(HurtNumbers numbers, String turret, float arrived) {
        String name = plain(turret);
        if (!CAPPED.contains(name)) return arrived;
        HurtNumbers.Force hit = numbers.turret(name, "-", null).hit();
        return hit == null ? arrived : Math.min(arrived, (float) hit.ntm());
    }
}
