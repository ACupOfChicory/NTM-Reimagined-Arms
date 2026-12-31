package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class HurtNamesTest {
    private record Fake(Set<String> names) implements HurtNames.Has {
        @Override public boolean item(String path) { return names.contains(path); }
        @Override public boolean set(String name) { return names.contains(name + "_plate"); }
        @Override public boolean mob(String path) { return names.contains(path); }
        @Override public boolean grenade(String filling) { return names.contains("filling " + filling); }
        @Override public boolean gun(String name) { return names.contains("gun_" + name); }
        @Override public boolean shot(String gun, String round) { return names.contains(gun + '.' + round); }
        @Override public boolean turret(String name) { return names.contains("turret_" + name); }
        @Override public boolean round(String name) { return names.contains(name); }
    }

    private static final List<String> ROWS = List.of("# shot\tname\tammo", "", "rule\tK\t1", "gas\tchlorine\t1.5", "burn\tfire\t1", "blade\thand\t1", "blade\tcrowbar\t1",
            "blade\tcopper_spear\t1", "once\tgrenade_he\tBLAST", "once\tmine_ap\tBLAST", "set\tt51\t1", "mob\tdefault\t1", "mob\tzombie\t1", "shot\tg3\tr556_ap\tx",
            "shot\tg3\tr556_new\tx", "shot\tnew\ta\tx", "shot\tnew\tb\tx", "turret\ttauon\t-\tx", "turret\tsentry\tp9_sp\tx", "turrethp\thoward\t1", "turret\thoward\t-\tx",
            "weight\tnew\t0.1");

    @Test
    void whatTheGameLacksIsToldOnce() {
        var has = new Fake(Set.of("crowbar", "filling he", "zombie", "gun_g3", "g3.r556_ap", "turret_tauon", "turret_sentry"));
        assertEquals(List.of("blade copper_spear", "once mine_ap", "set t51", "shot g3.r556_new", "shot new", "turret sentry.p9_sp", "turret howard", "weight new"),
                HurtNames.lost(ROWS, has, Set.of()));
    }

    @Test
    void whatIsAnotherVersionsIsNotTold() {
        var has = new Fake(Set.of("crowbar", "filling he", "mine_ap", "t51_plate", "zombie", "gun_g3", "g3.r556_ap", "turret_tauon", "turret_sentry", "p9_sp", "turret_howard"));
        assertEquals(List.of("shot g3.r556_new", "weight new"), HurtNames.lost(ROWS, has, Set.of("blade copper_spear", "shot new")));
    }

    @Test
    void theB92IsLookedForByItsItem() {
        var rows = List.of("once\tb92\tBLAST", "once\tb92_overload\tBLAST");
        assertEquals(List.of(), HurtNames.lost(rows, new Fake(Set.of("gun_b92")), Set.of()));
        assertEquals(List.of("once b92", "once b92_overload"), HurtNames.lost(rows, new Fake(Set.of()), Set.of()));
    }

    @Test
    void nothingIsToldOfTheModsOwnNames() {
        assertEquals(List.of(), HurtNames.lost(List.of("rule\tK\t1", "rad\tkill\t1000", "heal\tfood\t8", "burn\tblack\t1", "blade\tbayonet\t1", "magic\tpoison\t1"), new Fake(Set.of()), Set.of()));
    }

    /** a section the check does not know would go unchecked in silence */
    @Test
    void everySectionOfTheJarsTableIsKnown() throws Exception {
        var known = Set.of("rule", "set", "shot", "turret", "turrethp", "blade", "once", "magic", "burn", "mob", "module", "med", "heal", "gas", "rad", "weight");
        for (String row : Files.readAllLines(Path.of("src/main/resources" + HurtNames.TABLE))) if (!row.isEmpty() && !row.startsWith("#")) assertTrue(known.contains(row.split("\t")[0]), row);
    }
}
