package acup.gunfeel;

import java.util.Set;

/**
 * NTM's turrets by the names of the one balance's table. A turret is named by its block, {@code turret_sentry}, a shot of
 * it by the turret and NTM's name of the round, {@code turret_sentry.p9_ap}. Whether the table has a line for the round is
 * the table's matter ({@link HurtNumbers#turret} takes the turret's nearest): a round is never nameless here, or its hit
 * would be nobody's.
 */
public final class TurretNames {
    private TurretNames() {
    }

    private static final Set<String> KNOWN = Set.of("sentry", "friendly", "chekhov", "jeremy", "richard", "fritz", "howard", "tauon", "maxwell", "arty", "himars");
    private static final Set<String> ROUNDLESS = Set.of("fritz", "howard", "tauon", "maxwell");
    private static final String BLOCK = "turret_", RUIN = "_damaged";

    /** the table's name: a ruin's is its whole one's */
    static String plain(String turret) {
        String name = turret.startsWith(BLOCK) ? turret.substring(BLOCK.length()) : turret;
        return name.endsWith(RUIN) ? name.substring(0, name.length() - RUIN.length()) : name;
    }

    /** one of NTM's; another mod's built on NTM's base is not */
    static boolean known(String turret) {
        return turret != null && KNOWN.contains(plain(turret));
    }

    /** the one found broken in the world: no power needed, no block dropped */
    static boolean ruin(String turret) {
        return turret.endsWith(RUIN);
    }

    /** the shot's name; {@code ammo} null: a turret without rounds. null: no turret of NTM's */
    public static String shot(String turret, String ammo) {
        return known(turret) ? turret + "." + (ammo == null || ammo.isEmpty() ? "-" : ammo) : null;
    }

    /** the round in the table: the turrets that burn, shock or fire one thing only have none, whatever fuel or upgrade is in */
    static String round(String turret, String ammo) {
        return ammo == null || ROUNDLESS.contains(plain(turret)) ? "-" : ammo;
    }

    /**
     * What of {@code arrived} NTM damage counts on a player. NTM's Maxwell does eleven times as much with its first
     * Overdrive and near three hundred with nine of the best: the table's strength is one Overdrive's and its most.
     */
    static float counted(HurtNumbers numbers, String turret, float arrived) {
        if (!plain(turret).equals("maxwell")) return arrived;
        HurtNumbers.Force beam = numbers.turret("maxwell", "-", null).hit();
        return beam == null ? arrived : Math.min(arrived, (float) beam.ntm());
    }
}
