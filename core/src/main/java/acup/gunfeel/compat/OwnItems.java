package acup.gunfeel.compat;

import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.gl54.GrenadeKind;

/**
 * The items each of the mod's systems adds to the game, with their stack sizes. They lie in worlds: where a system is off
 * and its items are not made, something has to be registered under their names all the same (StandIns), or the
 * game drops them from every chest and inventory it loads, for good.
 */
public final class OwnItems {
    /** {@code id}: with the namespace; {@code stack}: as many as the real one stacks to */
    public record Own(Feature feature, String id, int stack) {
        public String name() {
            return id.substring(id.indexOf(':') + 1);
        }
    }

    public static final String GUN = "gun_gl54", MAG = "gl54_mag", MAG_EMPTY = "gl54_mag_empty", GRENADE = "gl54_grenade_";
    public static final List<Own> ALL = all();

    private OwnItems() {
    }

    private static List<Own> all() {
        List<Own> out = new ArrayList<>();
        String ours = Compat.MOD_ID + ":";
        out.add(new Own(Feature.GL54, ours + GUN, 1));
        out.add(new Own(Feature.GL54, ours + MAG, 4));
        out.add(new Own(Feature.GL54, ours + MAG_EMPTY, 4));
        for (GrenadeKind k : GrenadeKind.values()) out.add(new Own(Feature.GL54, ours + GRENADE + k.key, 64));
        out.add(new Own(Feature.SHOCK, ours + "ammo_g12_shock", 64));
        out.add(new Own(Feature.RUBBER_SLUG, ours + "ammo_g12_rubber_slug", 64));
        out.add(new Own(Feature.DUPLEX, ours + "ammo_r556_duplex", 64));
        out.add(new Own(Feature.DUPLEX, ours + "ammo_r762_duplex", 64));
        out.add(new Own(Feature.NUCLEAR_BMG50, ours + "ammo_bmg50_nuclear", 64));
        out.add(new Own(Feature.UNIVERSAL_BAG, ours + "universal_ammo_bag", 1));
        for (String g : List.of("gun_mandrake", "gun_selfcharger", "gun_nauseator")) out.add(new Own(Feature.MORE_GUNS, ours + g, 1));
        for (String p : List.of("mandrake_scope", "mandrake_laser", "mandrake_gravity", "mandrake_shocker", "selfcharger_scope", "selfcharger_compressor"))
            out.add(new Own(Feature.MORE_GUNS, ours + p, 16));
        // NTM makes these under its own name, for our materials' shapes (GunMechanisms)
        for (String m : List.of("steel", "dura_steel", "workers_alloy", "ferrouranium", "tc_alloy"))
            out.add(new Own(Feature.GUN_MECHANISMS, Compat.HBM_ID + ":part_mechanism_" + m, 64));
        return List.copyOf(out);
    }

    /** the system has items of its own */
    public static boolean of(Feature f) {
        return ALL.stream().anyMatch(o -> o.feature() == f);
    }
}
