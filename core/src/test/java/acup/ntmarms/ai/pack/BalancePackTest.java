package acup.ntmarms.ai.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtKind;
import acup.ntmarms.HurtNumbers;
import acup.ntmarms.HurtNumbers.Shot;
import acup.ntmarms.HurtNumbers.Part;

/** An author's changes to the balance over the table of the mod's jar. */
class BalancePackTest {
    private static final HurtNumbers OWN = HurtNumbers.parse(HurtNumbers.table(), "the test");

    private final PackFiles files = new PackFiles();

    @AfterEach
    void theModsOwnAgain() {
        HurtNumbers.follow(null);
        HurtNumbers.tune("");
    }

    private HurtNumbers read(String... texts) {
        for (int i = 0; i < texts.length; i++) files.put(PackFiles.Kind.BALANCE, "mypack:" + (char) ('a' + i), "balance/" + (char) ('a' + i) + ".json", texts[i]);
        BalancePack p = BalancePack.read(files, HurtNumbers.table(), id -> id.equals("mymod:ogre"));
        HurtNumbers.tune(p.lines);
        return HurtNumbers.get();
    }

    private void fine() {
        assertEquals(List.of(), files.problems);
    }

    private void told(String at, String part) {
        assertTrue(files.problems.stream().anyMatch(p -> p.at().equals(at) && p.message().contains(part)), at + ", " + part + ": " + files.problems);
    }

    private static Shot shot(HurtNumbers n, String gun, String ammo) {
        assertTrue(n.has(gun, ammo), gun + " " + ammo);
        return n.shot(gun, ammo, null);
    }

    @Test
    void noFilesNothingChanged() {
        assertSame(HurtNumbers.get(), read());
        assertEquals("", HurtNumbers.tuned());
        fine();
    }

    @Test
    void aGunsAndARoundsOwnChangeBothCount() {
        HurtNumbers n = read("{\"guns\": {\"hbm:gun_g3\": {\"damage\": 2, \"range\": 0.5, \"rounds\": {\"hbm:ammo_standard_r762_ap\": {\"damage\": 1.5, \"piercing\": 3}, \"r762_sp\": {\"hp\": 6}}}}}");
        fine();
        Shot was = shot(OWN, "g3", "r762_ap"), now = shot(n, "g3", "r762_ap");
        assertEquals(was.hit().hp() * 3, now.hit().hp(), 1e-9);
        assertEquals(was.hit().ntm(), now.hit().ntm(), 0, "a hit of NTM's is told by the same damage");
        assertEquals(was.hit().pen() * 3, now.hit().pen(), 1e-9);
        assertEquals(was.full() / 2, now.full(), 1e-9);
        assertEquals(was.till() / 2, now.till(), 1e-9);
        assertEquals(6, shot(n, "g3", "r762_sp").hit().hp(), 1e-9);
        assertEquals(shot(OWN, "g3", "r556_sp").hit().hp() * 2, shot(n, "g3", "r556_sp").hit().hp(), 1e-9);
        assertEquals(shot(OWN, "m2", "bmg50_sp"), shot(n, "m2", "bmg50_sp"), "another gun is as it was");
    }

    @Test
    void aShotOfNothingIsStillThatShot() {
        HurtNumbers n = read("{\"guns\": {\"g3\": {\"damage\": 0}, \"hbm:gun_congolake\": {\"rounds\": {\"g40_heat\": {\"damage\": 0}}}}}");
        fine();
        assertEquals(0, shot(n, "g3", "r762_ap").hp(), 1e-5);
        assertEquals(0, shot(n, "congolake", "g40_heat").hp(), 1e-5);
    }

    @Test
    void aBlastIsNoWiderThanNtms() {
        Shot was = shot(OWN, "g3", "r762_he");
        HurtNumbers n = read("{\"guns\": {\"g3\": {\"rounds\": {\"r762_he\": {\"radius\": 2}}}}}");
        fine();
        assertEquals(was.radius() * 2, shot(n, "g3", "r762_he").radius(), 1e-9);
        assertEquals(was.shrink() * 2, shot(n, "g3", "r762_he").shrink(), 1e-9);
        n = read("{\"thrown\": {\"grenade_he\": {\"radius\": 50}}, \"guns\": {\"g3\": {\"rounds\": {\"r762_ap\": {\"radius\": 2}}}}}");
        told("thrown.grenade_he.radius", "3 is the most");
        told("guns.g3.rounds.r762_ap.radius", "no blast");
        assertEquals(1, n.once("grenade_he", null).shrink(), 1e-9);
        assertEquals(OWN.once("grenade_he", null).radius() * 3, n.once("grenade_he", null).radius(), 1e-4);
    }

    @Test
    void everyKindOfThing() {
        HurtNumbers n = read("{\"turrets\": {\"hbm:turret_chekhov\": {\"damage\": 2, \"health\": 3}}, \"melee\": {\"minecraft:diamond_sword\": {\"hp\": 7}},"
                + "\"thrown\": {\"mine_he\": {\"damage\": 0.5}}, \"effects\": {\"syringe_poison\": {\"hp\": 3}}, \"fires\": {\"balefire\": {\"damage\": 2}},"
                + "\"armor\": {\"hbm:t51_plate\": {\"protection\": 2, \"protection_from\": {\"fire\": 3}, \"durability\": 4, \"regen\": 0.2}},"
                + "\"inserts\": {\"hbm:insert_kevlar\": {\"protection\": 100}}, \"medicines\": {\"med_bag\": {\"hp\": 1, \"seconds\": 2, \"pause\": 3}},"
                + "\"mobs\": {\"zombie\": {\"health\": 2}, \"mymod:ogre\": {\"damage\": 3}}, \"rules\": {\"head\": 2, \"most_hp_per_second\": 20, \"most_hp_of_a_strong_hit\": 25, \"overkill_hp\": 60}}");
        fine();
        assertEquals(OWN.turret("chekhov", "bmg50_ap", null).hp() * 2, n.turret("chekhov", "bmg50_ap", null).hp(), 1e-9);
        assertEquals(OWN.row("turrethp", "chekhov")[0] * 3, n.row("turrethp", "chekhov")[0], 1e-9);
        assertEquals(7, n.blade("diamond_sword", null).force().hp(), 1e-9);
        assertEquals(OWN.once("mine_he", null).force().hp() / 2, n.once("mine_he", null).force().hp(), 1e-9);
        assertEquals(3, n.magic("syringe_poison", null).hp(), 1e-9);
        assertEquals(OWN.burn("balefire").hp() * 2, n.burn("balefire").hp(), 1e-9);
        var was = OWN.set("t51", null);
        var now = n.set("t51", null);
        assertEquals(was.add(HurtKind.BULLET) * 2, now.add(HurtKind.BULLET), 1e-9);
        assertEquals(was.add(HurtKind.FIRE) * 6, now.add(HurtKind.FIRE), 1e-9);
        assertEquals(was.wear() * 4, now.wear(), 1e-9);
        assertEquals(0.2, now.regen(), 1e-9);
        assertEquals(0.9, n.module("insert_kevlar").bullets(), 1e-9, "never the whole of it");
        assertEquals(List.of(1.0, 2.0, 3.0), java.util.Arrays.stream(n.row("med", "med_bag")).boxed().toList());
        assertEquals(OWN.mob("zombie").health() * 2, n.mob("zombie").health(), 1e-9);
        assertEquals(OWN.mob("ogre").damage() * 3, n.mob("ogre").damage(), 1e-9);
        assertEquals(2, n.part(Part.HEAD), 0);
        assertEquals(20, n.cap().from(), 0);
        assertEquals(25, n.cap().top(), 0);
        assertEquals(60, n.cap().over(), 0);
        assertEquals(List.of(), n.missing());
    }

    @Test
    void filesCountOneAfterAnother() {
        HurtNumbers n = read("{\"guns\": {\"g3\": {\"damage\": 2}}}", "{\"enabled\": false, \"guns\": {\"g3\": {\"damage\": 50}}}", "{\"guns\": {\"hbm:gun_g3\": {\"damage\": 3}}}");
        fine();
        assertEquals(shot(OWN, "g3", "r762_ap").hp() * 6, shot(n, "g3", "r762_ap").hp(), 1e-9);
    }

    @Test
    void aMistakeIsToldAndLeftOutAlone() {
        HurtNumbers n = read("{\"_note\": 1, \"guns\": {\"hbm:gun_g33\": {\"damage\": 2}, \"g3\": {\"damage\": \"much\", \"hp\": 5, \"piercing\": 2, \"rounds\": {\"r762_app\": {}}}, \"m2\": {\"damge\": 2}},"
                + "\"mobs\": {\"mymod:troll\": {}}, \"melee\": {\"iron_sword\": {\"damage\": 2, \"hp\": 5}}, \"armour\": {}}", "{\"guns\": ");
        told("guns.hbm:gun_g33", "did you mean \"g3\"");
        told("guns.g3.damage", "expected a number");
        told("guns.g3.hp", "\"rounds\"");
        told("guns.g3.rounds.r762_app", "did you mean \"r762_ap\"");
        told("guns.m2.damge", "did you mean \"damage\"");
        told("mobs.mymod:troll", "no such mob");
        told("melee.iron_sword.hp", "the same thing");
        told("armour", "did you mean \"armor\"");
        told("", "is no JSON");
        assertEquals(9, files.problems.size(), "each once: " + files.problems);
        assertEquals(shot(OWN, "g3", "r762_ap").hit().pen() * 2, shot(n, "g3", "r762_ap").hit().pen(), 1e-9, "the rest of the file counts");
        assertEquals(OWN.blade("iron_sword", null), n.blade("iron_sword", null));
    }

    @Test
    void thePlayersFollowTheServerTheyAreOn() {
        HurtNumbers own = read("{\"guns\": {\"g3\": {\"damage\": 2}}}");
        String lines = HurtNumbers.tuned();
        assertEquals(HurtNumbers.table().stream().filter(l -> l.startsWith("shot\tg3\t")).count(), lines.lines().count(), "the changed lines alone");
        HurtNumbers.follow("");
        assertEquals(shot(OWN, "g3", "r762_ap"), shot(HurtNumbers.get(), "g3", "r762_ap"), "a server without changes");
        HurtNumbers.follow(null);
        assertSame(own, HurtNumbers.get());
        HurtNumbers.tune("");
        HurtNumbers.follow(lines);
        assertEquals(shot(own, "g3", "r762_ap"), shot(HurtNumbers.get(), "g3", "r762_ap"));
    }

    // ---------------------------------------------------------------- what the mod ships and shows

    @Test
    void theJarsExampleIsRight() {
        String text = PackFixture.text("balance", "tuning");
        assertTrue(text.contains("\"enabled\": false"));
        read(text);
        assertEquals("", HurtNumbers.tuned(), "switched off");
        read(text.replace("\"enabled\": false", "\"enabled\": true"));
        fine();
        assertFalse(HurtNumbers.tuned().isEmpty());
    }

    @Test
    void theFilesOnThePageAreRight() throws Exception {
        Path at = Path.of("docs/balance-tuning.md");
        Matcher m = Pattern.compile("```json\\n(.*?)\\n```", Pattern.DOTALL).matcher(Files.readString(Files.exists(at) ? at : Path.of("..").resolve(at)));
        int n = 0;
        while (m.find()) {
            read(m.group(1));
            fine();
            assertFalse(HurtNumbers.tuned().isEmpty());
            n++;
        }
        assertEquals(2, n);
    }

    @Test
    void theListHasEverythingAndMarksWhatIsChanged() {
        read("{\"guns\": {\"g3\": {\"rounds\": {\"r762_sp\": {\"hp\": 6}}}}, \"mobs\": {\"mymod:ogre\": {\"damage\": 3}}}");
        String list = BalancePack.list(HurtNumbers.table(), HurtNumbers.tuned());
        List<String> lines = list.lines().toList();
        assertTrue(lines.contains("    r762_sp 6 *"), list);
        assertTrue(lines.contains("ogre 3, 1 *"), list);
        assertEquals(2, lines.stream().filter(l -> l.endsWith(" *")).count());
        Set<String> all = Set.copyOf(lines);
        for (String line : HurtNumbers.table()) {
            String[] c = line.split("\t");
            if (c[0].equals("shot") || c[0].equals("turret")) assertTrue(all.contains(c[1]), line);
        }
        String own = BalancePack.list(HurtNumbers.table(), "");
        assertFalse(own.contains(" *\n"));
        assertTrue(own.contains("none gets in"), "a set that lets no fire in");
    }
}
