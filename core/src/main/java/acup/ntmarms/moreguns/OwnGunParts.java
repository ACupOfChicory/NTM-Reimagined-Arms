package acup.ntmarms.moreguns;

import java.util.List;
import java.util.Map;

/** What the weapon table puts on the Mandrake and the Self-Charger: each for its gun alone. */
public final class OwnGunParts {
    public static final String SCOPE_2X = "mandrake_scope", LASER = "mandrake_laser", GRAVITY = "mandrake_gravity", SHOCKER = "mandrake_shocker",
            SCOPE_4X = "selfcharger_scope", COMPRESSOR = "selfcharger_compressor";
    public static final List<String> NAMES = List.of(SCOPE_2X, LASER, GRAVITY, SHOCKER, SCOPE_4X, COMPRESSOR);
    /** the part's group in the gun's model */
    private static final Map<String, String> DRAWN = Map.of(SCOPE_2X, "Scope", LASER, "Laser", GRAVITY, "Gravity", SHOCKER, "Shocker", SCOPE_4X, "Scope", COMPRESSOR, "Compressor");

    public static final float LASER_SPREAD = 0.64F, GRAVITY_KICK = 0.55F, COMPRESSOR_DAMAGE = 1.25F;
    // NTM up to 1.21.1 numbers what is put on a gun; saved with the gun: never change one
    private static final int FIRST_ID = 74500;

    private OwnGunParts() {
    }

    public static int id(String part) {
        return FIRST_ID + NAMES.indexOf(part);
    }

    /** the gun it is for */
    public static String gun(String part) {
        return part.startsWith("mandrake") ? GunMoves.MANDRAKE : GunMoves.SELF_CHARGER;
    }

    /** what of {@code gun} is there only with something put on it: that thing's name, null if the group is the gun's own */
    public static String attachment(String gun, String group) {
        for (String part : NAMES) if (gun(part).equals(gun) && DRAWN.get(part).equals(group)) return part;
        return null;
    }

    /** where NTM lets it be put, one of a kind at a time: by the names NTM up to 1.21.1 has for them */
    public static String place(String part) {
        return part.endsWith("scope") ? "SCOPE" : part.toUpperCase(java.util.Locale.ROOT);
    }

    /** whether a group of the model is drawn: {@code on}: what is put on it is there */
    public static boolean shown(String group, boolean scoped, boolean loading, boolean on) {
        if (group.equals("Ball")) return GunMoves.lumpShown(loading);
        // the scope stands where the gun's own sight is
        if (group.equals("Sight") && scoped) return false;
        return on;
    }
}
