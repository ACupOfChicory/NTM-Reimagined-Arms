package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.HurtDoorRule.Piece;
import acup.gunfeel.HurtDoorRule.Worn;
import acup.gunfeel.HurtNumbers.ArmorSet;
import acup.gunfeel.HurtNumbers.Force;
import acup.gunfeel.HurtNumbers.Guard;
import acup.gunfeel.HurtNumbers.Shot;
import acup.gunfeel.host.Body;

/** The tooltips' numbers on the jar's own table are the rule's. */
class HurtTipsTest {
    private static final HurtNumbers N = table();

    private static HurtNumbers table() {
        try {
            return HurtNumbers.parse(java.nio.file.Files.readAllLines(java.nio.file.Path.of("src/main/resources/ntmgunfeel-one-balance.tsv")), "the test");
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
    void aShotTakesWhatTheRuleSays() {
        for (String gun : List.of("g3 r556_ap", "spas12 g12", "amat_subtlety bmg50_sm", "congolake g40_heat", "tesla_cannon capacitor", "laser_pistol capacitor", "flamer flame_diesel")) {
            String[] g = gun.split(" ");
            Shot s = N.shot(g[0], g[1], null);
            assertEquals(Math.min(17, s.hp()), press(g[0], g[1], 1, Worn.NOTHING).bare(), 1e-9, gun);
            assertEquals(Math.min(17, s.hp()), press(g[0], g[1], 1, Worn.NOTHING).me(), 1e-4, gun);
            for (String set : List.of("steel", "t51", "rpa", "dns")) for (boolean on : new boolean[] {true, false}) {
                double want = off(s.hit(), 1, set, on, false, 1) + off(s.blast(), 1, set, on, false, 1);
                assertEquals(Math.min(set.equals("dns") && on ? 8 : 17, want), press(g[0], g[1], 1, worn(set, on, 0)).me(), 1e-4, gun + " on " + set + ", charged " + on);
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
        assertEquals(8, press("fatman", "nuke_standard", 1000, worn("dns", true, 0)).me(), 1e-9);
        shocked = true;
        assertEquals(17, press("fatman", "nuke_standard", 1000, worn("dns", true, 0)).me(), 1e-9);
        assertEquals(off(f, 1, "dns", true, true, 1), press("greasegun", "p9_fmj", 1, worn("dns", true, 0)).me(), 1e-4);
    }

    @Test
    void aGunsModsAndWearCount() {
        Shot s = N.shot("greasegun", "p9_fmj", null);
        assertEquals(s.hp() * 1.5, press("greasegun", "p9_fmj", 1.5, Worn.NOTHING).bare(), 1e-9);
        assertEquals(off(s.hit(), 0.5, "t51", true, false, 1), press("greasegun", "p9_fmj", 0.5, worn("t51", true, 0)).me(), 1e-4);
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

    @Test
    void aNumberIsShort() {
        assertEquals("4.8", HurtTips.shown(4.79869));
        assertEquals("17", HurtTips.shown(17));
        assertEquals("10", HurtTips.shown(9.96));
        assertEquals("<0.1", HurtTips.shown(0.01));
        assertEquals("0", HurtTips.shown(0));
    }
}
