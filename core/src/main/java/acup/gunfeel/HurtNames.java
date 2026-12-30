package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Whether the installed NTM has every thing the one balance's numbers name. A line of a renamed or missing thing is
 * never asked for, and nothing else tells of it: the hits it was written for count by the nearest line instead.
 */
final class HurtNames {
    private HurtNames() {
    }

    static final String TABLE = "/ntmgunfeel-one-balance.tsv";

    /** what the game has, by the names HurtWhat and HurtDoorRule make of it */
    interface Has {
        /** an item of the game's or of NTM's, by its path */
        boolean item(String path);

        /** any piece of a set: HurtNumbers.setName of some item */
        boolean set(String name);

        /** a creature's type, by its path */
        boolean mob(String path);

        /** the filling of a hand grenade */
        boolean grenade(String filling);

        /** the gun without its {@code gun_} */
        boolean gun(String name);

        /** {@code gun} takes {@code round}, some with a conversion kit alone: this NTM has the round */
        boolean shot(String gun, String round);

        /** a turret's block, without {@code turret_} */
        boolean turret(String name);

        /** a round of any gun or turret */
        boolean round(String name);
    }

    // a hand, a fist of a set, a gun's bayonet, a blow with a gun; the mob of all the others; a grenade's sleeve; rockets, effects and
    // apples that no item is named as
    private static final Set<String> NO_ITEM = Set.of("blade hand", "blade fist", "blade fist_light", "blade bayonet", "mob default",
            "blade hangman_smack", "blade mandrake_butt", "blade mandrake_shock", "blade plasma_bayonet", "once grenade_frag", "once ncrpa_rocket", "magic harming", "magic poison", "magic wither", "med potion_heal2", "med enchanted_apple");

    /** what {@code rows} of the table name and {@code has} lacks, "section name" each, once and in the table's order;
     * {@code elsewhere}: what this version is known not to have, whose lines are for the others */
    static List<String> lost(Iterable<String> rows, Has has, Set<String> elsewhere) {
        Set<String> out = new java.util.LinkedHashSet<>();
        for (String row : rows) {
            if (row.isEmpty() || row.startsWith("#")) continue;
            String[] c = row.split("\t");
            if (c.length < 2 || NO_ITEM.contains(c[0] + ' ' + c[1])) continue;
            String name = c[1], round = c.length > 2 ? c[2] : "-";
            switch (c[0]) {
                case "blade", "magic", "med", "module" -> put(out, has.item(name), c[0], name);
                case "once" -> put(out, name.startsWith("grenade_") ? has.grenade(name.substring(8)) : has.item(name.startsWith("b92") ? "gun_b92" : name), c[0], name);
                case "set" -> put(out, has.set(name), c[0], name);
                case "mob" -> put(out, has.mob(name), c[0], name);
                case "weight" -> put(out, has.gun(name), c[0], name);
                case "shot" -> {
                    if (has.gun(name)) put(out, has.shot(name, round), c[0], name + '.' + round);
                    else put(out, false, c[0], name);
                }
                case "turrethp" -> put(out, has.turret(name), "turret", name);
                case "turret" -> {
                    if (has.turret(name)) put(out, round.equals("-") || has.round(round), c[0], name + '.' + round);
                    else put(out, false, c[0], name);
                }
                default -> {
                    // rules, gases, fires, healing: the mod's own names
                }
            }
        }
        out.removeAll(elsewhere);
        return new ArrayList<>(out);
    }

    private static void put(Set<String> out, boolean found, String section, String name) {
        if (!found) out.add(section + ' ' + name);
    }
}
