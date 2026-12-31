package acup.ntmarms;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtDoorBase.Strike;

/**
 * What a player was hurt with, by the names of the balance's table: a gun with its round, a turret's, a blade, a thing
 * that goes off once, a potion, a fire, a mob, or the world. It has no numbers: only the line of the table to ask for.
 *
 * @param name the gun, the turret without {@code turret_}, the item, the mob's type; of {@link Of#WORLD} and
 *     {@link Of#UNKNOWN} the damage type
 * @param ammo the round of a gun or a turret ("-": a turret without rounds), else null
 * @param blast the hurt is its blast, not its direct hit
 * @param mob a mob holds the gun
 */
record HurtWhat(Of of, String name, @Nullable String ammo, boolean blast, boolean mob) {
    enum Of {
        SHOT, TURRET, BLADE, ONCE, MAGIC, BURN, MOB,
        /** a fall, lava, a machine: nobody strikes and no item does */
        WORLD,
        /** a player struck and nothing tells with what */
        UNKNOWN
    }

    /** The hurt as it is asked; each question is put only when the ones before it have told nothing. */
    interface Clues {
        /** the damage type's name, "namespace:path", or null */
        @Nullable String type();

        /** NTM's damage, before any armour */
        float arrived();

        boolean blast();

        /** the turret's round behind it, "turret.ammo" (TurretRule), or null */
        @Nullable String turretRound();

        /** a turret's, of a round of the table or not */
        boolean turret();

        /** the pair "gun.ammo" of the projectile, the beam or the round whose blast it is, or null */
        @Nullable String shot();

        /** the filling of the hand grenade going off, or null */
        @Nullable String grenade();

        /** the living one behind it: null for nobody, else whether it is a player */
        @Nullable Boolean byPlayer();

        /** the type of the one behind it, without its namespace, or null */
        @Nullable String striker();

        /** the type of the entity dealing it, without its namespace, or null */
        @Nullable String direct();

        /** the item dealing it (in the hand, or the one the arrow was shot from), without its namespace, or null */
        @Nullable String weapon();
    }

    static HurtWhat once(String item) {
        return new HurtWhat(Of.ONCE, item, null, true, false);
    }

    /** NTM's hand grenade: its sleeve of fragments is a line of its own with High-Explosive in it */
    static HurtWhat grenade(String filling, boolean sleeve) {
        return once(sleeve && filling.equals("he") ? SLEEVE : "grenade_" + filling);
    }

    /** the sleeve's fragments, whatever the grenade is filled with */
    static final String SLEEVE = "grenade_frag";

    /** the NCRPA suit's rocket: the thing itself flies, its blast is the line's */
    static final String SHOULDER_ROCKET = "ncrpa_rocket";

    /** a fragment or a bomblet it has let out: a hit of its own, not a place in its blast */
    HurtWhat piece() {
        return name.equals(SHOULDER_ROCKET) ? this : new HurtWhat(of, name, ammo, false, mob);
    }

    static HurtWhat mob(String type) {
        return new HurtWhat(Of.MOB, type, null, false, false);
    }

    /** a mob going off; what it lets out or throws is a {@link #piece} */
    static HurtWhat mobBlast(String type) {
        return new HurtWhat(Of.MOB, type, null, true, false);
    }

    /** fire, phosphorus, balefire, black */
    static HurtWhat burn(String fire) {
        return new HurtWhat(Of.BURN, fire, null, false, false);
    }

    static HurtWhat blade(String item) {
        return new HurtWhat(Of.BLADE, item, null, false, false);
    }

    private static HurtWhat magic(String id) {
        return new HurtWhat(Of.MAGIC, id, null, false, false);
    }

    /** a turret's {@code round} as the table names it: a damaged one is its whole one, fuel and upgrades are no rounds */
    static HurtWhat turret(String round, boolean blast) {
        int dot = round.indexOf('.');
        String turret = dot < 0 ? round : round.substring(0, dot), ammo = dot < 0 ? "-" : round.substring(dot + 1);
        if (turret.startsWith("turret_")) turret = turret.substring(7);
        if (turret.endsWith("_damaged")) turret = turret.substring(0, turret.length() - 8);
        return new HurtWhat(Of.TURRET, turret, ROUNDLESS.contains(turret) ? "-" : ammo, blast, false);
    }

    private static final Set<String> ROUNDLESS = Set.of("fritz", "howard", "tauon", "maxwell");

    /** {@code pair}: "gun.ammo"; the GL-54's rounds are kept by their kind and named in the table by their item */
    static HurtWhat shot(String pair, boolean blast, boolean mob) {
        int dot = pair.indexOf('.');
        String gun = dot < 0 ? pair : pair.substring(0, dot), ammo = dot < 0 ? "" : pair.substring(dot + 1);
        if (gun.equals("gl54") && !ammo.startsWith("gl54_")) ammo = "gl54_grenade_" + ammo;
        return new HurtWhat(Of.SHOT, gun, ammo, blast, mob);
    }

    /** what dealt the hurt; {@code strike}: what its place in the code tells, or null */
    static HurtWhat of(Clues c, @Nullable Strike strike) {
        if (strike != null && strike.what() != null) return strike.what();
        String type = c.type() == null ? "" : c.type();
        // one's own folly is no weapon's: no line of the table is as strong
        if (HurtDoorBase.SELF.contains(type)) return new HurtWhat(Of.WORLD, type, null, false, false);
        String round = c.turretRound();
        if (round != null) return turret(round, c.blast());
        if (c.turret()) return new HurtWhat(Of.UNKNOWN, type, null, c.blast(), false);
        Boolean player = c.byPlayer();
        boolean mob = player != null && !player;
        String shot = c.shot();
        if (shot != null) return shot(shot, c.blast(), mob);
        String filling = c.grenade();
        if (filling != null) return once("grenade_" + filling);
        // the two that name a player or nobody and are always a syringe's
        if (type.equals("hbm:euthanized")) return magic("syringe_poison");
        if (type.equals("hbm:taint")) return magic("syringe_taint");
        if (mob) return new HurtWhat(Of.MOB, c.striker() == null ? "" : c.striker(), null, c.blast(), false);
        switch (type) {
            case "minecraft:wither" -> {
                return magic("wither");
            }
            case "minecraft:magic", "minecraft:indirect_magic" -> {
                // the game's poison takes 1 at a time and names nobody; the weakest Harming takes 6
                return magic(player == null && c.arrived() <= 1F ? "poison" : "harming");
            }
            case "minecraft:thorns" -> {
                return new HurtWhat(Of.WORLD, type, null, false, false);
            }
            default -> {
            }
        }
        if (player == null) return new HurtWhat(Of.WORLD, type, null, c.blast(), false);
        if (c.blast()) return new HurtWhat(Of.UNKNOWN, type, null, true, false);
        String weapon = c.weapon();
        if (type.equals("minecraft:arrow")) return magic("crossbow".equals(weapon) ? "crossbow" : "bow");
        if (type.equals("minecraft:trident")) return blade("trident");
        if (!BLOWS.contains(type)) return new HurtWhat(Of.UNKNOWN, type, null, false, false);
        if (weapon == null || weapon.equals("air")) return blade(HAND);
        // a gun in the hand strikes with its bayonet alone
        return blade(weapon.startsWith("gun_") ? "bayonet" : weapon);
    }

    /** a bare hand's blow */
    static final String HAND = "hand";

    /** the damage types of a blow with what is in the hand, NTM's second blows among them */
    static final Set<String> BLOWS = Set.of("minecraft:player_attack", "minecraft:mace_smash", "minecraft:spear", "hbm:health_drain", "hbm:bolt");

    // electric by any round of theirs; the shock shell hits as a slug and says so itself (ShockServer)
    private static final Set<String> SHOCK_GUNS = Set.of("tesla_cannon", "n_i_4_n_i");

    /** its hit takes a set's abilities away for a while: told by the thing, an Electric Sword's blow is a blow */
    boolean shocks() {
        return switch (of) {
            case SHOT -> SHOCK_GUNS.contains(name);
            case ONCE -> name.equals("grenade_emp");
            case BLADE -> name.equals("elec_sword");
            default -> false;
        };
    }

    /** Nothing of the table answers for it and somebody should: the unknown, and a blast nobody owned up to. */
    boolean untold() {
        return of == Of.UNKNOWN || of == Of.WORLD && blast;
    }
}
