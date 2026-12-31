package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtDoorRule.Piece;
import acup.ntmarms.HurtDoorRule.Worn;
import acup.ntmarms.HurtNumbers.ArmorSet;
import acup.ntmarms.HurtNumbers.Force;
import acup.ntmarms.HurtNumbers.Guard;
import acup.ntmarms.HurtNumbers.Shot;
import acup.ntmarms.host.Body;

/** The tooltips' numbers on the jar's own table are the rule's. */
class HurtTipsTest {
    private static final HurtNumbers N = table();

    private static HurtNumbers table() {
        try {
            return HurtNumbers.parse(java.nio.file.Files.readAllLines(java.nio.file.Path.of("src/main/resources/ntmarms-one-balance.tsv")), "the test");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static final Guard NONE = new Guard(0, 0, 0, 0);

    private static final Body READER = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> {
        if (m.getName().equals("effectAmplifier")) return -1;
        throw new AssertionError(m.getName());
    });

    private boolean shocked;

    /** only what the reader wears may be asked: nobody has struck */
    private HurtDoorRule.Reads reads(Worn worn) {
        return (HurtDoorRule.Reads) Proxy.newProxyInstance(HurtDoorRule.class.getClassLoader(), new Class<?>[] {HurtDoorRule.Reads.class}, (p, m, a) -> switch (m.getName()) {
            case "worn" -> worn;
            case "corrosion" -> 0.0;
            case "shocked" -> shocked;
            default -> throw new AssertionError(m.getName());
        });
    }

    private static Worn worn(String set, boolean on, int protection) {
        return new Worn(new Piece(set + "_helmet", NONE), new Piece(set + "_plate", NONE), new Piece(set + "_legs", NONE), new Piece(set + "_boots", NONE), true, on, false,
                protection, 0, 0, 0, List.of());
    }

    private HurtTips.Press press(String gun, String ammo, double strong, Worn worn) {
        return HurtTips.press(N, N.shot(gun, ammo, null), strong, READER, reads(worn));
    }

    private static double off(Force f, double share, String set, boolean on, boolean shocked, double extra) {
        return f == null ? 0 : HurtRule.hurt(N, f, share, N.set(set, null), on, false, shocked, extra);
    }

    @Test
    void aGunTellsItsOwnStrengthBesideThePlayersCap() {
        Shot weak = N.shot("greasegun", "p9_fmj", null), strong = N.shot("spas12", "g12", null);
        assertEquals(weak.hit().ntm() * 0.5, press("greasegun", "p9_fmj", 0.5, Worn.NOTHING).mob(), 1e-9);
        assertEquals(false, press("greasegun", "p9_fmj", 1, Worn.NOTHING).most());
        HurtTips.Press p = press("spas12", "g12", 10, Worn.NOTHING);
        assertEquals(strong.hit().ntm() * 10, p.mob(), 1e-9);
        // far beyond full health: no cap, the number is its own
        assertEquals(strong.hit().hp() * strong.hit().share(strong.hit().ntm() * 10), p.bare(), 1e-9);
        assertEquals(false, p.most());
        p = press("spas12", "g12", 0.7, Worn.NOTHING);
        double whole = strong.hit().hp() * strong.hit().share(strong.hit().ntm() * 0.7);
        assertTrue(whole > 17 && whole < 40, "" + whole);
        assertEquals(17 + 3 * (whole - 17) / 23, p.bare(), 1e-9);
        assertEquals(true, p.most());
    }

    // the cap as it was decided: all up to 17, 17 to 20 for one up to 40, all again from there
    private static double capped(double hp) {
        return hp <= 17 || hp >= 40 ? hp : 17 + 3 * (hp - 17) / 23;
    }

    @Test
    void aShotTakesWhatTheRuleSays() {
        for (String gun : List.of("g3 r556_ap", "spas12 g12", "amat_subtlety bmg50_sm", "congolake g40_heat", "tesla_cannon capacitor", "laser_pistol capacitor", "flamer flame_diesel", "maresleg_akimbo g12_explosive", "liberator g12_explosive", "gl54 gl54_grenade_airburst", "gl54 gl54_grenade_inc", "fatman nuke_tots", "folly secret_folly_nuke")) {
            String[] g = gun.split(" ");
            Shot s = N.shot(g[0], g[1], null);
            boolean free = g[1].contains("nuke");
            assertEquals((free ? s.hp() : capped(s.hp())), press(g[0], g[1], 1, Worn.NOTHING).bare(), 1e-9, gun);
            assertEquals((free ? s.hp() : capped(s.hp())), press(g[0], g[1], 1, Worn.NOTHING).me(), 1e-4, gun);
            for (String set : List.of("steel", "t51", "rpa", "dns")) for (boolean on : new boolean[] {true, false}) {
                double want = off(s.hit(), 1, set, on, false, 1) + off(s.blast(), 1, set, on, false, 1);
                assertEquals(free ? want : set.equals("dns") && on ? Math.min(8, want) : capped(want), press(g[0], g[1], 1, worn(set, on, 0)).me(), 1e-4, gun + " on " + set + ", charged " + on);
            }
        }
        assertEquals(List.of(), N.missing());
    }

    @Test
    void theReadersOwnStateIsInIt() {
        Force f = N.shot("greasegun", "p9_fmj", null).hit();
        // four pieces of Protection IV
        double extra = HurtRule.extra(N, N.set("steel", null), HurtKind.BULLET, 16, 0, 0, List.of());
        assertTrue(extra > 1);
        assertEquals(off(f, 1, "steel", true, false, extra), press("greasegun", "p9_fmj", 1, worn("steel", true, 16)).me(), 1e-4);
        // the strongest sets' own cap, and the shock that takes it away
        assertEquals(8, press("greasegun", "p9_fmj", 1e6, worn("dns", true, 0)).me(), 1e-9);
        shocked = true;
        // the common one is left, and it holds no overkill
        assertEquals(off(f, 1e6, "dns", true, true, 1), press("greasegun", "p9_fmj", 1e6, worn("dns", true, 0)).me(), 1e-2);
        assertEquals(off(f, 1, "dns", true, true, 1), press("greasegun", "p9_fmj", 1, worn("dns", true, 0)).me(), 1e-4);
    }

    @Test
    void aGunsModsAndWearCount() {
        Shot s = N.shot("greasegun", "p9_fmj", null);
        assertEquals(s.hp() * 1.5, press("greasegun", "p9_fmj", 1.5, Worn.NOTHING).bare(), 1e-9);
        assertEquals(off(s.hit(), 0.5, "t51", true, false, 1), press("greasegun", "p9_fmj", 0.5, worn("t51", true, 0)).me(), 1e-4);
    }

    @Test
    void aShotThatBurstsIsToldByItsPieces() {
        Shot s = N.shot("autoshotgun_shredder", "g12", null);
        for (Worn worn : List.of(Worn.NOTHING, worn("t51", true, 0), worn("dns", true, 0))) {
            HurtTips.Press p = HurtTips.press(N, s, 1, 8, 0.125, READER, reads(worn)), whole = press("autoshotgun_shredder", "g12", 1, worn), one = press("autoshotgun_shredder", "g12", 0.125, worn);
            assertEquals(new HurtTips.Pieces(8, one.bare(), one.me()), p.pieces());
            assertEquals(whole.me(), p.me(), 1e-9);
            assertTrue(p.pieces().me() < p.me());
        }
        assertEquals(s.hp() / 8, HurtTips.press(N, s, 1, 8, 0.125, READER, reads(Worn.NOTHING)).pieces().bare(), 1e-9);
        // an explosive drop is stronger than the beam it is of: the line's own HP at most, under the cap all the same
        assertEquals(HurtDoorBase.capped(N, "g12_explosive", N.shot("autoshotgun_shredder", "g12_explosive", null).hp()), HurtTips.press(N, N.shot("autoshotgun_shredder", "g12_explosive", null), 1, 1, 2.5, READER, reads(Worn.NOTHING)).pieces().bare(), 1e-9);
        assertNull(press("g3", "r556_ap", 1, Worn.NOTHING).pieces());
    }

    /** the door lets one shot of the Shredder take one line of the table at most: neither a drop nor the flash is told as more */
    @Test
    void aPieceIsNoMoreThanTheWholeLine() {
        Shot s = N.shot("autoshotgun_shredder", "g12_explosive", null);
        Worn t51 = worn("t51", true, 0);
        HurtTips.Press p = HurtTips.press(N, s, 1, 1, 2.5, READER, reads(t51));
        assertEquals(5.2889, p.pieces().me(), 1e-3);
        assertEquals(p.me(), p.pieces().me(), 1e-9);
        assertEquals(5.2889, HurtTips.armored(N, s, 1, 1, 2.5), 1e-3);
        // a gun made stronger, and a worn one: its drop is still 2.5 of what the flash is
        for (double strong : new double[] {1.5, 0.3}) {
            p = HurtTips.press(N, s, strong, 1, 2.5, READER, reads(t51));
            assertEquals(off(s.hit(), Math.min(1, strong), "t51", true, false, 1), p.me(), 1e-4);
            assertEquals(off(s.hit(), Math.min(1, strong * 2.5), "t51", true, false, 1), p.pieces().me(), 1e-4);
            assertEquals(p.pieces().me(), HurtTips.armored(N, s, strong, 1, 2.5), 1e-3);
            // a mob has it whole
            assertEquals(s.hit().ntm() * strong, p.mob(), 1e-9);
        }
        // the other rounds' drops are a part of the line, and stay it
        for (String round : List.of("g12 8", "g12_slug 1", "g12_flechette 8", "g12_magnum 4", "g12_phosphorus 8", "g12_anthrax 8")) {
            String[] r = round.split(" ");
            Shot other = N.shot("autoshotgun_shredder", r[0], null);
            int count = Integer.parseInt(r[1]);
            p = HurtTips.press(N, other, 1, count, 1.0 / count, READER, reads(t51));
            assertEquals(press("autoshotgun_shredder", r[0], 1.0 / count, t51).me(), p.pieces().me(), 1e-9, round);
            assertEquals(press("autoshotgun_shredder", r[0], 1, t51).me(), HurtTips.armored(N, other, 1, count, 1.0 / count), 1e-3, round);
        }
    }

    @Test
    void theAmmoMenuSaysWhatTheTooltipDoes() {
        for (String gun : List.of("g3 r556_ap", "spas12 g12", "congolake g40_heat", "tesla_cannon capacitor", "laser_pistol capacitor", "maresleg_akimbo g12_explosive", "gl54 gl54_grenade_airburst", "fatman nuke_tots"))
            for (double strong : new double[] {0.5, 1, 1.5}) {
                String[] g = gun.split(" ");
                Shot s = N.shot(g[0], g[1], null);
                assertEquals(press(g[0], g[1], strong, worn("t51", true, 0)).me(), HurtTips.armored(N, s, strong, 0, 0), 1e-3, gun);
            }
        // the Shredder: every drop of the shot
        Shot s = N.shot("autoshotgun_shredder", "g12", null);
        assertEquals(press("autoshotgun_shredder", "g12", 1, worn("t51", true, 0)).me(), HurtTips.armored(N, s, 1, 8, 0.125), 1e-3);
    }

    private HurtTips.Blow blow(String item, double damage, double own, Worn worn) {
        return HurtTips.blow(N, item, damage, own, true, READER, reads(worn));
    }

    @Test
    void aBlowTakesWhatTheRuleSays() {
        for (String item : List.of("iron_sword", "desh_sword", "smashing_hammer", "schrabidium_hammer", "ullapool_caber")) {
            HurtNumbers.Blade blade = N.blade(item, null);
            // the caber says 7 of itself, its row is of its blast
            double damage = item.equals("ullapool_caber") ? 7 : blade.force().ntm();
            assertEquals(capped(blade.force().hp()), blow(item, damage, 12, Worn.NOTHING).bare(), 1e-4, item);
            assertEquals(capped(blade.force().hp()), blow(item, damage, 12, Worn.NOTHING).me(), 1e-4, item);
            for (String set : List.of("steel", "t51", "rpa", "dns"))
                assertEquals(Math.min(set.equals("dns") ? 8 : 1e9, capped(off(blade.force(), 1, set, true, false, 1))), blow(item, damage, 12, worn(set, true, 0)).me(), 1e-4, item + " on " + set);
        }
        assertEquals(List.of(), N.missing());
        // Sharpness gives a fifth at most
        assertEquals(1.2 * N.blade("iron_sword", null).force().hp(), blow("iron_sword", 60, 12, Worn.NOTHING).bare(), 1e-4);
    }

    @Test
    void aBlowTellsWhatElseItIs() {
        HurtTips.Blow hammer = blow("schrabidium_hammer", 2048, 12.5, Worn.NOTHING), sword = blow("desh_sword", 13.5, 12.5, Worn.NOTHING);
        assertEquals(2, hammer.rest(), 1e-9);
        assertEquals(1, hammer.stun(), 1e-9);
        assertEquals(0, sword.rest(), 1e-9);
        assertEquals(0, sword.drink(), 1e-9);
        // a slow axe of the game's shows its own rest
        assertEquals(0, blow("iron_axe", 9, 22, Worn.NOTHING).rest(), 1e-9);
        assertEquals(0.25, blow("cmb_sword", 36, 12.5, Worn.NOTHING).drink(), 1e-6);
        // with no charge neither
        HurtTips.Blow empty = HurtTips.blow(N, "cmb_sword", 36, 12.5, false, READER, reads(Worn.NOTHING));
        assertEquals(0, empty.stun() + empty.drink(), 0);
    }

    @Test
    void aThingWithoutALineStrikesAsTheNearest() {
        HurtNumbers own = table();
        HurtTips.Blow b = HurtTips.blow(own, "iron_pickaxe", 4, 16.7, true, null, reads(Worn.NOTHING));
        HurtNumbers.Blade near = own.blade("iron_pickaxe", new HurtNumbers.Facts(null, 4, 0));
        assertTrue(b.bare() > 0);
        assertEquals(near.force().hp(), b.bare(), 1e-6);
        assertEquals(0, b.stun() + b.drink() + b.rest(), 0);
    }

    @Test
    void aSetTellsItsKinds() {
        ArmorSet t51 = HurtTips.setOf(N, "t51_plate", NONE);
        double[] times = HurtTips.times(N, t51, true);
        for (int i = 0; i < times.length; i++) assertEquals(1 + t51.add(HurtTips.KINDS.get(i)), times[i], 1e-9);
        assertEquals(List.of(HurtKind.BLAST), HurtTips.side(times, true));
        assertEquals(List.of(HurtKind.SHOCK), HurtTips.side(times, false));
        // without its charge it guards worse, and what it let none of in comes through
        double[] off = HurtTips.times(N, HurtTips.setOf(N, "dns_plate", NONE), false), on = HurtTips.times(N, HurtTips.setOf(N, "dns_plate", NONE), true);
        for (int i = 0; i < off.length; i++) assertTrue(off[i] < on[i] && off[i] > 1);
        assertEquals(List.of(HurtKind.FIRE), HurtTips.side(on, true));
        // as good against all: nothing stands out
        double[] alike = HurtTips.times(N, HurtTips.setOf(N, "alloy_helmet", NONE), true);
        assertEquals(List.of(), HurtTips.side(alike, true));
        assertEquals(List.of(), HurtTips.side(alike, false));
    }

    @Test
    void whatIsNoArmourTellsNothing() {
        assertNull(HurtTips.setOf(N, "elytra", NONE));
        assertNull(HurtTips.setOf(N, "gas_mask_m65", NONE));
        // a table of its own: what it had not got is kept in it
        assertNotNull(HurtTips.setOf(table(), "some_shell", new Guard(12, 4, 0, 0)));
    }

    @Test
    void aSetLastsByTheHealthLost() {
        // a two hundredth of it a lost HP
        assertEquals(200, HurtTips.lasts(N, N.set("steel", null), 1, 0), 1e-9);
        assertEquals(50, HurtTips.lasts(N, N.set("steel", null), 0.25, 0), 1e-9);
        assertEquals(600, HurtTips.lasts(N, N.set("starmetal", null), 1, 0), 1e-9);
        assertEquals(200 / 0.7, HurtTips.lasts(N, N.set("steel", null), 1, 3), 1e-9);
        assertEquals(0, HurtTips.lasts(N, N.set("steel", null), -1, 0), 1e-9);
    }

    // a round with no damage of its own (NTM's nuclear .50) is told of by its line; one that calls something down has none
    @Test
    void theTableIsAskedForItsOwnLine() {
        assertTrue(N.has("amat", "bmg50_nuclear"));
        assertTrue(N.has("n_i_4_n_i", "ni4ni_arc"));
        assertFalse(N.has("amat", "secret_m44_equestrian"));
        assertFalse(N.has("no_such_gun", "bmg50_nuclear"));
    }

    @Test
    void aNumberIsShort() {
        assertEquals("4.8", HurtTips.shown(4.79869));
        assertEquals("17", HurtTips.shown(17));
        assertEquals("10", HurtTips.shown(9.96));
        assertEquals("<0.1", HurtTips.shown(0.01));
        assertEquals("0", HurtTips.shown(0));
        assertEquals("0.25", HurtTips.number(0.25F));
        assertEquals("1", HurtTips.number(1));
    }
}
