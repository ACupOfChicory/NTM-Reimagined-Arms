package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtNumbers.ArmorSet;
import acup.ntmarms.HurtNumbers.Facts;
import acup.ntmarms.HurtNumbers.Force;
import acup.ntmarms.HurtNumbers.Guard;
import acup.ntmarms.HurtNumbers.Part;
import acup.ntmarms.HurtNumbers.Shot;
import acup.ntmarms.gl54.frag.FragSpec;

/** The one balance's rule on the jar's numbers against what the balance's model says, and what it does with the unknown. */
class HurtRuleTest {
    private static final HurtNumbers N = HurtNumbers.get();

    /** the jar's table read anew: what a test asks for in vain stays its own */
    private static HurtNumbers fresh() throws IOException {
        return HurtNumbers.parse(Files.readAllLines(Path.of("src/main/resources/ntmarms-one-balance.tsv")), "the test");
    }

    private static void near(double want, double got, String what) {
        assertEquals(want, got, Math.max(1e-4, Math.abs(want) * 1e-3), what);
    }

    private static ArmorSet set(String name) {
        return N.set(name, null);
    }

    private static double worn(Force f, String set) {
        return HurtRule.hurt(N, f, 1, set(set), true, false, false, 1);
    }

    @Test
    void theModelsNumbers() throws IOException {
        int lines = 0;
        for (String line : Files.readAllLines(Path.of("core/src/test/tables/one-balance.tsv"))) {
            if (line.startsWith("#") || line.isBlank()) continue;
            String[] c = line.split("\t");
            Force f = switch (c[0]) {
                case "shot" -> {
                    Shot s = N.shot(c[1], c[2], null);
                    Force one = s.hit() == null ? s.blast() : s.hit();
                    yield new Force(s.hp(), 1, one.labor(), one.pen(), one.kind());
                }
                case "blade" -> N.blade(c[1], null).force();
                default -> N.once(c[1], null).force();
            };
            assertEquals(HurtKind.valueOf(c[3]), f.kind(), line);
            near(Double.parseDouble(c[4]), f.labor(), "the labor of " + line);
            near(Double.parseDouble(c[5]), f.pen(), "the pen of " + line);
            near(Double.parseDouble(c[6]), f.hp(), "the bare HP of " + line);
            double extra = c[8].equals("extras") ? HurtRule.extra(N, set(c[7]), f.kind(), 20, 0, 3, List.of("insert_yharonite")) : 1;
            near(Double.parseDouble(c[9]), HurtRule.hurt(N, f, 1, set(c[7]), !c[8].equals("off"), c[8].equals("flying"), c[8].equals("shocked"), extra), line);
            lines++;
        }
        assertTrue(lines > 400, lines + " lines");
        assertEquals(List.of(), N.missing(), "every name of the model's table is in the jar's");
    }

    @Test
    void aBareBodyTakesItAll() {
        Force f = N.shot("g3", "r556_ap", null).hit();
        assertEquals(f.hp(), HurtRule.hurt(N, f, 1, N.set(null, null), true, false, false, 1), 1e-9);
        assertEquals(0, HurtRule.hurt(N, f, 0, HurtNumbers.BARE, true, false, false, 1));
        assertEquals(0, HurtRule.hurt(N, f, Double.NaN, HurtNumbers.BARE, true, false, false, 1));
    }

    /** a pellet, a rocket and its blast bring the parts of one press, together the whole */
    @Test
    void aPressComesInParts() {
        Shot buck = N.shot("spas12", "g12", null);
        double pellet = buck.hit().ntm() / 8, sum = 0;
        for (int i = 0; i < 8; i++) sum += buck.hit().hp() * buck.hit().share(pellet);
        near(buck.hp(), sum, "eight pellets");
        Shot rocket = N.shot("quadro", "rocket_heat", null);
        assertNotNull(rocket.hit());
        near(rocket.hp(), rocket.hit().hp() * rocket.hit().share(rocket.hit().ntm()) + rocket.blast().hp() * rocket.blastShare(rocket.blast().ntm()), "a rocket");
        assertEquals(0, rocket.blastShare(rocket.blast().ntm() * 0.2), 1e-9, "NTM's edge is past this blast's");
        assertTrue(rocket.blastShare(rocket.blast().ntm() * 0.8) < 0.8);
        assertEquals(0, buck.blastShare(5));
    }

    @Test
    void aShotFallsWithTheDistance() {
        Shot buck = N.shot("spas12", "g12", null), sniper = N.shot("amat", "bmg50_ap", null);
        assertEquals(1, buck.reach(2));
        assertTrue(buck.reach(15) < 1 && buck.reach(15) > buck.reach(20));
        assertEquals(buck.left(), buck.reach(500));
        assertEquals(1, sniper.reach(200));
        assertEquals(1.5, N.part(Part.HEAD));
        assertEquals(0.7, N.part(Part.LEGS));
    }

    @Test
    void theApexSets() {
        for (String name : List.of("fau", "dns")) {
            ArmorSet s = set(name);
            assertNotNull(s.apex(), name);
            assertEquals(1.5, HurtRule.boost(s, true, false, false));
            assertEquals(s.apex().blade(), HurtRule.boost(s, true, false, true));
            assertEquals(1, HurtRule.boost(s, false, false, false), "without its charge");
            assertEquals(1, HurtRule.boost(s, true, true, false), "under a shock");
            assertEquals(8, s.apex().capHp());
            assertEquals(60, s.apex().capTicks());
            Force f = N.shot("amat_subtlety", "bmg50_sm", null).hit();
            assertTrue(HurtRule.hurt(N, f, 1, s, true, false, true, 1) > worn(f, name), "a shock softens it");
        }
        assertNull(set("bj").apex());
        assertEquals(1, HurtRule.boost(set("bj"), true, false, false));
        // the blade has its own number: none for FAU, a price for DNS that a shock does not lift
        assertEquals(1, HurtRule.boost(set("fau"), true, false, true));
        assertEquals(0.8, HurtRule.boost(set("dns"), true, false, true));
        assertEquals(0.8, HurtRule.boost(set("dns"), false, true, true));
        assertEquals(1, HurtRule.boost(null, true, false, false));
    }

    @Test
    void aShockAndAfterIt() {
        ShockMark m = new ShockMark();
        assertFalse(m.on(1000));
        assertTrue(m.hit(N, 1000));
        assertFalse(m.hit(N, 1000), "the second of two at once");
        assertTrue(m.on(1059));
        assertFalse(m.on(1060));
        assertFalse(m.hit(N, 1219));
        assertFalse(m.on(1219));
        assertTrue(m.hit(N, 1220));
        // another world's clock, far behind
        assertFalse(m.on(5));
        assertTrue(m.hit(N, 5));
    }

    /** the world's own hurt has no labor: a set takes off its share, however late the set */
    @Test
    void theWorldsOwnHurt() {
        assertEquals(30, HurtRule.world(N, HurtKind.FALL, 30, HurtNumbers.BARE, true, false, 1, 1));
        assertEquals(0, HurtRule.world(N, HurtKind.FALL, 30, set("t51"), true, false, 1, 1));
        assertEquals(15, HurtRule.world(N, HurtKind.FALL, 30, set("t51"), false, false, 1, 1), "without its charge half of what it did");
        assertEquals(0, HurtRule.world(N, HurtKind.FIRE, 4, set("dns"), true, false, 1, 1));
        assertTrue(HurtRule.world(N, HurtKind.FIRE, 4, set("dns"), false, false, 1, 1) > 0);
        double saw = HurtRule.world(N, HurtKind.MELEE, 100, set("t51"), true, false, 1, 1);
        near(100 / (1 + set("t51").add(HurtKind.MELEE)), saw, "a saw");
    }

    @Test
    void enchantmentsAndTheRestHaveOneCap() {
        ArmorSet t = set("t51");
        assertEquals(1, HurtRule.extra(N, t, HurtKind.BULLET, 0, 0, 0, null));
        assertEquals(1.2, HurtRule.extra(N, t, HurtKind.BULLET, 100, 100, 100, List.of("card_qos", "insert_yharonite")));
        near(1.2, HurtRule.extra(N, t, HurtKind.SHOCK, 0, 0, 0, List.of("card_qos")), "Queen alone is the whole cap");
        assertEquals(HurtRule.extra(N, t, HurtKind.BLAST, 0, 4, 0, null), HurtRule.extra(N, t, HurtKind.BLAST, 8, 0, 0, null), 1e-12);
        assertEquals(1, HurtRule.extra(N, t, HurtKind.MELEE, 0, 16, 0, List.of("no_such_insert")));
        assertEquals(1.2, HurtRule.strong(N, 1.5 * 1.6));
        assertEquals(1.1, HurtRule.strong(N, 1.1));
        assertEquals(10, HurtRule.mob(N, 50, 0));
        assertEquals(45, HurtRule.mob(N, 50, 45));
    }

    @Test
    void partsOfASet() {
        ArmorSet t = set("t51"), d = set("dns"), whole = N.mixed(t, t, t, t), chest = N.mixed(null, d, null, null);
        near(0.8 * t.add(HurtKind.BULLET), whole.add(HurtKind.BULLET), "four parts, not a set");
        near(0.8 * 0.4 * d.add(HurtKind.BULLET), chest.add(HurtKind.BULLET), "a chestplate");
        assertTrue(chest.abilities().isEmpty() && chest.apex() == null);
        assertTrue(Double.isFinite(chest.add(HurtKind.FIRE)), "the part does not keep fire out");
        assertSame(HurtNumbers.BARE, N.mixed(null, null, null, null));
        Force f = N.shot("g3", "r556_ap", null).hit();
        double bare = f.hp(), some = HurtRule.hurt(N, f, 1, chest, true, false, false, 1);
        assertTrue(some < bare && some > worn(f, "dns"));
    }

    /** an item the file does not know: a number all the same, the nearest by damage, and one line about it */
    @Test
    void theUnknown() throws IOException {
        HurtNumbers n = fresh();
        Shot known = n.shot("g3", "r556_ap", null);
        // another round of a known gun: the nearest of that gun's
        Shot round = n.shot("g3", "r556_mystery", new Facts(null, known.hit().ntm(), known.ticks()));
        near(known.hit().ntm(), round.hit().ntm(), "its own damage");
        assertTrue(round.hp() / round.ticks() > 0.5 * known.hp() / known.ticks(), "about as strong a second");
        // another gun: its role's
        Shot gun = n.shot("some_rifle", "some_round", new Facts("rifle", 12, 4));
        assertEquals("rifle", gun.role());
        assertEquals(12, gun.hit().ntm(), 1e-9);
        // nothing known at all
        assertTrue(n.shot("x", "y", null).hp() > 0);
        assertTrue(n.turret("x", "y", null).hp() > 0);
        assertEquals("cmb_sword", nearestBlade(n, 34));
        // a loaf of bread is a hand, without a word in the log
        int before = n.missing().size();
        assertEquals("hand", n.blade("bread", new Facts(null, 1, 0)).item());
        assertEquals(before, n.missing().size());
        assertTrue(n.blade("x", null).force().hp() > 0);
        assertEquals(20, n.once("some_grenade", new Facts(null, 20, 0)).force().ntm());
        assertTrue(n.magic("some_potion", null).hp() > 0);
        assertTrue(n.burn("some_fire").hp() > 0);
        assertTrue(n.mob("some_mob").force(5, HurtKind.MELEE).hp() > 0);
        ArmorSet s = n.set("some_set", new Guard(20, 0, 2, 0.15));
        assertTrue(s.add(HurtKind.BULLET) > 0 && s.apex() == null);
        assertNotNull(n.set("another_set", null));
        // once each, whatever was asked again
        int asked = n.missing().size();
        n.shot("x", "y", null);
        n.set("some_set", null);
        assertEquals(asked, n.missing().size());
        assertEquals(asked, new HashSet<>(n.missing()).size());
        assertTrue(n.missing().contains("gun some_rifle with some_round"), n.missing().toString());
    }

    private static String nearestBlade(HurtNumbers n, double damage) {
        Force f = n.blade("some_blade", new Facts(null, damage, 0)).force();
        assertEquals(damage, f.ntm());
        return f.hp() == n.blade("cmb_sword", null).force().hp() ? "cmb_sword" : "another";
    }

    @Test
    void aBrokenLineIsLeftOut() {
        HurtNumbers n = HurtNumbers.parse(List.of("# a table", "", "blade\ta_sword\t5\t6\t3\t1\t12\t0\t0\t1", "blade\tbroken\tfive", "shot\tx", "set\ty\t1",
                "once\tz\tNO_KIND\t1\t1\t1\t1\t1\t1"), "the test");
        assertEquals(5, n.blade("broken", null).force().hp());
        assertEquals(new HurtCapRule.Grows(17, 20, 40), n.cap());
        assertEquals(20, n.capTicks());
    }

    /** the jar's table: whole numbers in every line, every set of the old balance in it */
    @Test
    void theTableIsWhole() throws IOException {
        Set<String> roles = Set.of("pistol", "smg", "shotgun", "rifle", "mg", "sniper", "launcher", "rocket", "laser", "arc", "tau", "flame", "nuke", "apex", "turret");
        for (String line : Files.readAllLines(Path.of("src/main/resources/ntmarms-one-balance.tsv"))) {
            assertFalse(line.contains("\tnan") || line.contains("None"), line);
            String[] c = line.split("\t");
            if (c[0].equals("shot") || c[0].equals("turret")) {
                Shot s = c[0].equals("shot") ? N.shot(c[1], c[2], null) : N.turret(c[1], c[2], null);
                assertTrue(roles.contains(s.role()), line);
                assertTrue(s.hp() > 0 && s.ticks() > 0 && s.ntm() > 0 && s.labor() > 0, line);
            }
        }
        // euphemium's set stays NTM's own
        for (String set : BalanceArmorBase.SETS.keySet()) if (!set.equals("euphemium")) assertEquals(set, set(set).name());
        assertEquals(List.of(), N.missing());
        assertNotNull(N.row("med", "syringe_metal_stimpak"));
        assertNotNull(N.row("turrethp", "chekhov"));
        assertNull(N.row("med", "no_such_thing"));
    }

    /** a line that takes health says for how much of NTM's damage, or the door cannot tell a weak hit from a whole one */
    @Test
    void everyHitStandsForADamage() throws IOException {
        Set<String> seen = new HashSet<>();
        for (String line : Files.readAllLines(Path.of("src/main/resources/ntmarms-one-balance.tsv"))) {
            String[] c = line.split("\t");
            seen.add(c[0]);
            switch (c[0]) {
                case "blade" -> whole(N.blade(c[1], null).force(), line);
                case "once" -> whole(N.once(c[1], null).force(), line);
                case "magic" -> whole(N.magic(c[1], null), line);
                case "shot", "turret" -> {
                    Shot s = c[0].equals("shot") ? N.shot(c[1], c[2], null) : N.turret(c[1], c[2], null);
                    for (Force f : new Force[] {s.hit(), s.blast()}) if (f != null) whole(f, line);
                }
                // the mod's own fires: HP a second, marked as such
                case "burn" -> assertEquals("-", c[3], line);
                default -> {
                }
            }
        }
        assertTrue(seen.containsAll(Set.of("blade", "once", "magic", "shot", "turret", "burn")), seen.toString());
    }

    private static void whole(Force f, String line) {
        assertTrue(f.hp() > 0 && f.ntm() > 0 && f.labor() > 0 && f.pen() > 0, line);
        assertEquals(1, f.share(f.ntm()), line);
    }

    @Test
    void aBlowAndABlastBringTheirShare() {
        assertEquals(1, N.blade("hand", null).share(1));
        assertEquals(1, N.blade("hand", null).force().hp(), 0.05);
        assertTrue(worn(N.blade("hand", null).force(), "t51") < 0.05);
        assertEquals(0.5, N.blade("iron_sword", null).share(3));
        assertEquals(1, N.blade("iron_spear", null).share(30), "a charge is a blow");
        assertEquals(2, N.blade("mace", null).share(60), "from high up");
        HurtNumbers.Once he = N.once("grenade_he", null), laser = N.once("grenade_laser", null);
        assertEquals(1, he.blastShare(25));
        // NTM's reaches 15 blocks and falls evenly, this one ends at 5
        assertEquals(0.5, he.blastShare(25 * (1 - 2.5 / 15)), 1e-3);
        assertEquals(0, he.blastShare(25 * (1 - 5.1 / 15)));
        assertEquals(30D / 35, laser.blastShare(30), 1e-6);
        // the game's poison of the second level: 1 every 12 ticks
        Force poison = N.magic("poison", null);
        assertEquals(poison.hp(), 20D / 12 * poison.hp() * poison.share(1), 1e-3);
    }

    // a round the old table gives this gun, which does not take it
    private static final Set<String> NOT_TAKEN = Set.of("g3_zebra r556_duplex");

    /** every round a gun takes, the mod's own among them, has its own line */
    @Test
    void everyRoundOfEveryGun() throws IOException {
        HurtNumbers n = fresh();
        int pairs = 0;
        for (String table : List.of("ntmarms-balance-guns.tsv", "ntmarms-balance-final-pairs.tsv")) {
            for (String line : Files.readAllLines(Path.of("src/main/resources", table))) {
                String[] c = line.split("\t");
                if (line.isBlank() || line.startsWith("#") || c[0].startsWith("turret") || NOT_TAKEN.contains(c[0] + " " + c[1]) || c[1].equals("*") || c[1].endsWith("_equestrian")) continue;
                n.shot(c[0], c[1], null);
                pairs++;
            }
        }
        assertEquals(List.of(), n.missing());
        assertTrue(pairs > 400, "" + pairs);
        for (String gun : List.of("maresleg", "maresleg_akimbo", "spas12", "autoshotgun", "autoshotgun_shredder", "liberator")) n.shot(gun, "g12_anthrax", null);
        assertEquals(List.of(), n.missing());
    }

    /** a blast is whole in its middle and gone where its line ends, by what NTM's own brings there; a press of several is all of them */
    @Test
    void aBlastIsWholeInItsMiddle() throws IOException {
        int lines = 0;
        Set<String> seen = new HashSet<>();
        for (String line : Files.readAllLines(Path.of("core/src/test/tables/one-blasts.tsv"))) {
            if (line.startsWith("#") || line.isBlank()) continue;
            String[] c = line.split("\t");
            double middle = Double.parseDouble(c[3]), edge = Double.parseDouble(c[4]);
            int blasts = Integer.parseInt(c[5]);
            Shot s = c[0].equals("once") ? null : c[0].equals("shot") ? N.shot(c[1], c[2], null) : N.turret(c[1], c[2], null);
            java.util.function.DoubleUnaryOperator share = s == null ? N.once(c[1], null)::blastShare : s::blastShare;
            assertEquals(1D / blasts, share.applyAsDouble(middle), 2e-3, "in the middle: " + line);
            assertEquals(0, share.applyAsDouble(edge), 0.01, "at its edge: " + line);
            double half = share.applyAsDouble((middle + edge) / 2);
            assertTrue(half > 0.3 / blasts && half < 0.7 / blasts, "half way " + half + ": " + line);
            if (s != null) {
                assertEquals(blasts, s.blasts(), line);
                assertEquals(s.blast().hp(), blasts * share.applyAsDouble(middle) * s.blast().hp(), s.blast().hp() * 2e-3 * blasts, line);
            }
            seen.add(c[0] + " " + c[1] + " " + c[2]);
            lines++;
        }
        assertTrue(lines > 80, "" + lines);
        // no line of a blast is left out, but those of the GL-54's fragments
        for (String line : Files.readAllLines(Path.of("src/main/resources/ntmarms-one-balance.tsv"))) {
            String[] c = line.split("\t");
            if (c[0].equals("shot") && !c[5].equals("-") && !c[1].equals("gl54")) assertTrue(seen.contains("shot " + c[1] + " " + c[2]), line);
        }
    }

    /** a fragment grenade's line stands for all that one creature may take of a burst; against armour its steel balls bite no more than they cost, the piercing one's do */
    @Test
    void theFragmentsOfAGrenade() {
        for (FragSpec f : List.of(FragSpec.AIRBURST, FragSpec.AP, FragSpec.INCENDIARY))
            assertEquals(f.damage(), N.shot("gl54", "gl54_grenade_" + f.kind().key, null).blast().ntm(), 1e-3, f.kind().key);
        for (String set : List.of("t51", "ajr", "bismuth", "bj", "dns")) {
            double[] hp = new double[4];
            String[] kinds = {"he", "airburst", "inc", "ap"};
            for (int i = 0; i < 4; i++) hp[i] = HurtRule.hurt(N, N.shot("gl54", "gl54_grenade_" + kinds[i], null).blast(), 1, N.set(set, null), true, false, false, 1);
            assertTrue(hp[1] < 0.75 * hp[0], set + ": HE is the better against armour, " + hp[1] + " of " + hp[0]);
            assertEquals(hp[1], hp[2], 1e-3, set);
            assertTrue(hp[3] > 2 * hp[1], set + ": the piercing one is for armour");
        }
    }

    /** Folly's silver bullet kills a whole one of any set with the most extra life and hearts, by a leg too */
    @Test
    void theSilverBulletEndsAnyone() {
        Force f = N.shot("folly", "secret_folly_sm", null).hit();
        for (String set : List.of("iron", "t51", "hev", "rpa", "ncrpa", "bj", "fau", "dns"))
            assertTrue(worn(f, set) * N.part(Part.LEGS) / 1.2 >= 24, set + " " + worn(f, set));
    }

    /** what the owner named: the health a hit of these takes from T-51 */
    @Test
    void theBlasts() {
        Object[][] want = {{"fatman", "nuke_standard", 100}, {"fatman", "nuke_high", 150}, {"fatman", "nuke_balefire", 150}, {"panzerschreck", "rocket_he", 12},
                {"panzerschreck", "rocket_heat", 20}, {"stinger", "rocket_he", 12}, {"quadro", "rocket_he", 8}, {"missile_launcher", "rocket_he", 16},
                {"congolake", "g40_he", 5}, {"congolake", "g40_heat", 10}, {"mk108", "g40_he", 3}, {"flaregun", "g26_flare_weapon", 0.7}};
        for (Object[] w : want) {
            Shot s = N.shot((String) w[0], (String) w[1], null);
            double got = (s.hit() == null ? 0 : worn(s.hit(), "t51")) + (s.blast() == null ? 0 : worn(s.blast(), "t51"));
            assertEquals(((Number) w[2]).doubleValue(), got, 0.02 * got, w[0] + " " + w[1]);
        }
        // the summit takes one and no more
        for (String round : List.of("nuke_standard", "nuke_high", "nuke_balefire")) for (String set : List.of("fau", "dns")) {
            double got = worn(N.shot("fatman", round, null).blast(), set);
            assertTrue(got > 4 && got < 20, round + " " + set + " " + got);
        }
    }

    /** a rubber slug is a quarter weaker than the same gun's black powder buckshot, on a bare body and in any armour */
    @Test
    void theRubberSlug() {
        for (String gun : List.of("maresleg", "maresleg_broken", "spas12", "autoshotgun", "autoshotgun_sexy", "maresleg_akimbo", "liberator")) {
            Force f = N.shot(gun, "g12_rubber_slug", null).hit();
            Force powder = N.shot(gun, "g12_bp", null).hit();
            assertEquals(0.75 * powder.hp(), f.hp(), 1e-3, gun);
            assertEquals(0.75 * powder.ntm(), f.ntm(), 1e-3, gun);
            for (String set : List.of("iron", "t51", "hev", "dns")) assertEquals(0.75 * worn(powder, set), worn(f, set), 1e-3, gun + " " + set);
        }
    }

    /** a table of before the count of blasts reads as one blast a press */
    @Test
    void aLineWithoutBlastsIsOne() throws IOException {
        List<String> old = new java.util.ArrayList<>();
        for (String line : Files.readAllLines(Path.of("src/main/resources/ntmarms-one-balance.tsv"))) {
            String[] c = line.split("\t");
            old.add(c[0].equals("shot") && c.length > 20 ? String.join("\t", java.util.Arrays.copyOf(c, 20)) : line);
        }
        HurtNumbers n = HurtNumbers.parse(old, "the test");
        assertEquals(1, n.shot("fatman", "nuke_tots", null).blasts());
        assertEquals(1, n.shot("fatman", "nuke_tots", null).blastShare(280), 1e-6);
        assertEquals(8, N.shot("fatman", "nuke_tots", null).blasts());
    }

    /** a gun with the kit of another caliber (NTM's XWeaponModManager) has a line for every round it then takes */
    @Test
    void aGunWithAnotherCalibersKit() throws IOException {
        HurtNumbers n = fresh();
        Map<String, List<String>> rounds = Map.of("p22", List.of("sp", "fmj", "jhp", "ap"), "p9", List.of("sp", "fmj", "jhp", "ap"), "p45", List.of("sp", "fmj", "jhp", "ap", "du"),
                "m357", List.of("sp", "fmj", "jhp", "ap", "express"), "m44", List.of("sp", "fmj", "jhp", "ap", "express"), "r556", List.of("sp", "fmj", "jhp", "ap"),
                "r762", List.of("sp", "fmj", "jhp", "ap", "du", "he"), "bmg50", List.of("sp", "fmj", "jhp", "ap", "du", "he"));
        Map<String, List<String>> kits = Map.of("henry", List.of("p22", "p9", "p45", "m357", "r556", "r762", "bmg50"), "uzi", List.of("p22", "p45"), "uzi_akimbo", List.of("p22", "p45"),
                "star_f", List.of("p9"), "star_f_akimbo", List.of("p9"), "greasegun", List.of("p45"), "lag", List.of("p45", "m357", "m44"), "carbine", List.of("r556"), "g3", List.of("r762"));
        Map<String, List<String>> all = new HashMap<>(kits);
        for (String minigun : List.of("minigun", "minigun_dual")) all.put(minigun, List.of("r556", "bmg50"));
        all.forEach((gun, calibers) -> calibers.forEach(c -> rounds.get(c).forEach(r -> n.shot(gun, c + "_" + r, null))));
        assertEquals(List.of(), n.missing());
        // the gun stays itself: its role with any round
        all.forEach((gun, calibers) -> calibers.forEach(c -> assertEquals(n.shot(gun, OWN.get(gun), null).role(), n.shot(gun, c + "_sp", null).role(), gun)));
    }

    private static final Map<String, String> OWN = Map.ofEntries(Map.entry("henry", "m44_sp"), Map.entry("uzi", "p9_sp"), Map.entry("uzi_akimbo", "p9_sp"), Map.entry("star_f", "p22_sp"),
            Map.entry("star_f_akimbo", "p22_sp"), Map.entry("greasegun", "p9_sp"), Map.entry("lag", "p9_sp"), Map.entry("carbine", "r762_sp"), Map.entry("g3", "r556_sp"),
            Map.entry("minigun", "r762_sp"), Map.entry("minigun_dual", "r762_sp"));

    /** the names the other parts of the balance ask by */
    @Test
    void theNamesOthersAskBy() throws IOException {
        HurtNumbers n = fresh();
        for (String s : List.of("tau.tau_uranium", "tau.tau_uranium_charge", "gl54.gl54_grenade_he", "gl54.gl54_grenade_airburst", "gl54.gl54_grenade_ap", "gl54.gl54_grenade_inc",
                "amat.bmg50_nuclear", "amat_subtlety.bmg50_nuclear", "amat_penance.bmg50_nuclear", "tesla_cannon.capacitor", "tesla_cannon.capacitor_overcharge", "n_i_4_n_i.ni4ni_arc",
                "maresleg.g12_shock", "folly.secret_folly_sm", "folly.secret_folly_nuke", "fatman.nuke_standard", "flamer.flame_balefire", "jet_lmg.r556_ap", "jet_hmg.bmg50_ap",
                "jet_laser.capacitor", "jet_rocket.rocket_he", "jet_bomb.nuke_standard")) n.shot(s.substring(0, s.indexOf('.')), s.substring(s.indexOf('.') + 1), null);
        for (String s : List.of("hand", "fist", "fist_light", "bayonet", "hangman_smack", "ballistic_gauntlet", "ullapool_caber", "mace", "elec_sword", "desh_sword", "schrabidium_hammer",
                "schrabidium_sword", "cmb_sword", "meteorite_sword_baleful", "shimmer_axe", "memespoon", "iron_spear", "trident")) n.blade(s, null);
        for (String s : List.of("grenade_he", "grenade_frag", "grenade_cluster", "grenade_cluster_heavy", "grenade_emp", "grenade_schrab", "mine_ap", "mine_he", "mine_shrap", "mine_fat",
                "charge_dynamite", "charge_c4", "stick_dynamite", "ncrpa_rocket", "back_tesla", "b92", "b92_overload")) n.once(s, null);
        for (String s : List.of("poison", "wither", "harming", "syringe_poison", "syringe_taint", "bow", "crossbow")) n.magic(s, null);
        for (String s : List.of("fire", "phosphorus", "balefire", "black")) n.burn(s);
        for (String s : List.of("card_qos", "ink", "armor_polish", "morning_glory", "bandaid", "insert_yharonite")) assertNotNull(n.module(s), s);
        for (String s : List.of("bj", "fau", "dns", "rpa", "ncrpa", "cobalt", "starmetal", "liquidator", "taurun", "trenchmaster", "t51", "hazmat_red", "hazmat_grey")) n.set(s, null);
        for (String s : List.of("zombie", "creeper", "wither", "warden", "entity_glyphid", "entity_glyphid_behemoth", "entity_glyphid_brenda", "entity_mob_mask_man", "entity_radiation_blaze", "entity_mob_nuclear_creeper",
                "entity_fbi")) assertNotSame(n.mob("no such mob"), n.mob(s), s);
        assertEquals(List.of(), n.missing());
        for (String s : List.of("chekhov", "sentry", "jeremy", "howard", "tauon", "maxwell")) assertNotNull(n.row("turrethp", s), s);
        // a ruin stands half of a whole one; the siege ones only a blast breaks, but they hurt by lines of their own
        for (String s : List.of("sentry", "howard")) assertEquals(n.row("turrethp", s)[0] / 2, n.row("turrethp", s + "_damaged")[0], 1e-3, s);
        for (String s : List.of("arty", "himars")) assertNull(n.row("turrethp", s), s);
        for (String s : List.of("arty.arty", "arty.arty_he", "arty.arty_mini_nuke", "arty.arty_nuke", "himars.himars_standard", "himars.himars_single_tb")) {
            Shot shell = n.turret(s.substring(0, s.indexOf('.')), s.substring(s.indexOf('.') + 1), null);
            assertTrue(shell.blast().hp() > 17 && shell.hit() == null && shell.radius() <= 40, s);
            assertEquals(0, shell.blastShare(1), 0.01, s);
        }
        assertEquals(List.of(), n.missing());
        assertEquals(new HurtNumbers.Mob(105, 1, 1), n.mob("entity_balls_o_tron_seg"));
        // the charge: a unit of it every half a second, each an equal share of the whole. NTM's unit is 5, the gun's 25 is not in it
        Shot charge = n.shot("tau", "tau_uranium_charge", null), quick = n.shot("tau", "tau_uranium", null);
        assertEquals(13 * 5, charge.hit().ntm());
        assertTrue(charge.hit().share(2 * 5) * charge.hp() <= quick.hp() * 10 / quick.ticks(), "no gain in letting go at once");
    }

    @Test
    void theOldJavasJarHasTheTable() throws IOException {
        assertTrue(Files.readAllLines(Path.of("port/1.7.10/shared-resources.txt")).contains("ntmarms-one-balance.tsv"));
    }

    @Test
    void acidTakesItsShareOfASetsLifeAndLittleOfTheStrongest() {
        double top = acup.ntmarms.gas.GasRules.ACID_K_MAX;
        assertEquals(1, HurtRule.uncorroded(N, set("t51"), 0));
        assertEquals(0.9, HurtRule.uncorroded(N, set("t51"), top / 4), 1e-6);
        assertEquals(0.6, HurtRule.uncorroded(N, set("t51"), top), 1e-6);
        assertEquals(0.6, HurtRule.uncorroded(N, set("t51"), 5), 1e-6);
        for (String apex : new String[] {"fau", "dns"}) for (double k : new double[] {top / 4, top}) assertEquals(0.9, HurtRule.uncorroded(N, set(apex), k), 1e-6, apex);
        Force f = new Force(10, 10, 60, 1, HurtKind.BULLET);
        double whole = HurtRule.hurt(N, f, 1, set("t51"), true, false, false, 1), eaten = HurtRule.hurt(N, f, 1, set("t51"), true, false, false, 0.6, 1);
        assertTrue(eaten > whole * 1.2 && eaten < whole / 0.6 * 2, whole + " and " + eaten);
        assertEquals(whole, HurtRule.hurt(N, f, 1, set("t51"), true, false, false, 1, 1));
        assertEquals(10, HurtRule.hurt(N, f, 1, HurtNumbers.BARE, true, false, false, 0.6, 1), 1e-9, "nothing to eat on a bare body");
    }
}
