package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import acup.gunfeel.HurtDoorRule.Piece;
import acup.gunfeel.HurtDoorRule.Worn;
import acup.gunfeel.HurtNumbers.Guard;

/** The mobs of the one balance against its table of mobs: their health, their blows, and what gets through to them. */
class MobHurtRuleTest {
    private static final HurtNumbers N = HurtNumbers.get();

    private static double blow(String mob, double damage, HurtKind kind, String set) {
        return Math.min(N.capHp(), HurtRule.hurt(N, N.mob(mob).force(damage, kind), 1, set == null ? HurtNumbers.BARE : N.set(set, null), true, false, false, 1));
    }

    @Test
    void theBlowsAreTheTables() {
        // NTM's or the game's damage on Normal; bare, iron, T-51b
        record Line(String mob, double damage, HurtKind kind, double bare, double iron, double t51) {
        }
        for (Line l : List.of(new Line("zombie", 3, HurtKind.MELEE, 3, 0.87, 0.05), new Line("creeper", 33.2, HurtKind.BLAST, 17, 9.23, 0.71),
                new Line("entity_glyphid_behemoth", 25, HurtKind.MELEE, 17, 12.87, 5.11),
                new Line("entity_glyphid_brenda", 50, HurtKind.MELEE, 17, 17, 9.37), new Line("entity_radiation_blaze", 16, HurtKind.BULLET, 16, 7.41, 3.37),
                new Line("wither", 8, HurtKind.BULLET, 12, 5.56, 2.53), new Line("warden", 30, HurtKind.MELEE, 17, 17, 7.66))) {
            assertEquals(l.bare, blow(l.mob, l.damage, l.kind, null), 0.006, l + " bare");
            assertEquals(l.iron, blow(l.mob, l.damage, l.kind, "iron"), 0.006, l + " iron");
            assertEquals(l.t51, blow(l.mob, l.damage, l.kind, "t51"), 0.006, l + " t51");
        }
    }

    @Test
    void theHealthIsTheTables() {
        Map<String, double[]> ntmAndOurs = Map.of("wither", new double[] {300, 1200}, "warden", new double[] {500, 1500}, "ender_dragon", new double[] {200, 400},
                "entity_radiation_blaze", new double[] {120, 480}, "entity_mob_mask_man", new double[] {1000, 2000}, "entity_mob_hunter_chopper", new double[] {750, 750},
                "ravager", new double[] {100, 150}, "zombie", new double[] {20, 20});
        ntmAndOurs.forEach((mob, hp) -> {
            assertEquals(hp[1], hp[0] * MobHurtRule.health(N, mob, 1), 0.01, mob);
            assertEquals(hp[1], hp[0] * MobHurtRule.health(N, mob, 0), 0.01, mob + ", nobody near");
            double crowd = MobHurtRule.CROWDED.contains(mob) ? 1.6 : 1;
            assertEquals(hp[1] * crowd, hp[0] * MobHurtRule.health(N, mob, 2), 0.01, mob + ", two");
        });
        assertEquals(1.6 * MobHurtRule.health(N, "entity_balls_o_tron", 1), MobHurtRule.health(N, "entity_balls_o_tron", 2), 1e-6);
        assertEquals(MobHurtRule.health(N, "entity_ufo", 1), MobHurtRule.health(N, "entity_ufo", 4), 1e-9, "it takes one hurt in five ticks from all of them together");
        assertTrue(MobHurtRule.keeps(N, "entity_ufo") && MobHurtRule.keeps(N, "entity_mob_hunter_chopper") && !MobHurtRule.keeps(N, "zombie"));
        assertEquals(4 * 2.8, MobHurtRule.health(N, "wither", 4), 1e-6);
    }

    @Test
    void whoseHurtAlwaysGetsThrough() {
        HurtWhat gun = HurtWhat.shot("g3.r556_ap", false, false), bot = HurtWhat.shot("g3.r556_ap", false, true);
        assertTrue(MobHurtRule.floored("entity_glyphid_behemoth", gun, true));
        assertTrue(MobHurtRule.floored("entity_glyphid_behemoth", bot, false));
        assertTrue(MobHurtRule.floored("entity_glyphid_behemoth", HurtWhat.blade("desh_sword"), true));
        assertTrue(MobHurtRule.floored("entity_glyphid_behemoth", HurtWhat.once("grenade_he"), true));
        assertFalse(MobHurtRule.floored("entity_glyphid_behemoth", HurtWhat.turret("sentry.p9_fmj", false), false), "a turret's is NTM's");
        assertFalse(MobHurtRule.floored("entity_glyphid_behemoth", HurtWhat.mob("zombie"), false), "a mob's own blow is NTM's");
        assertFalse(MobHurtRule.floored("entity_mob_hunter_chopper", gun, true));
        assertEquals(2, HurtRule.mob(N, 10, 0), 1e-9);
        assertEquals(7, HurtRule.mob(N, 10, 7), 1e-9);
    }

    private static Worn worn(String set, boolean whole, boolean on) {
        Guard none = new Guard(0, 0, 0, 0);
        return new Worn(new Piece(set + "_helmet", none), new Piece(set + "_plate", none), new Piece(set + "_legs", none), new Piece(set + "_boots", none), whole, on, false,
                0, 0, 0, 0, List.of());
    }

    @Test
    void theStrongestSetsHitMobsHarderToo() {
        HurtWhat gun = HurtWhat.shot("g3.r556_ap", false, false), blade = HurtWhat.blade("desh_sword");
        for (String set : List.of("fau", "dns")) {
            var apex = N.set(set, null).apex();
            assertEquals(1.5, MobHurtRule.boost(N, gun, worn(set, true, true), false), 1e-9, set);
            assertEquals(apex.blade(), MobHurtRule.boost(N, blade, worn(set, true, true), false), 1e-9, set);
            assertEquals(1, MobHurtRule.boost(N, gun, worn(set, true, false), false), 1e-9, set + " without its charge");
            assertEquals(1, MobHurtRule.boost(N, gun, worn(set, true, true), true), 1e-9, set + " shocked");
            assertEquals(1, MobHurtRule.boost(N, gun, worn(set, false, true), false), 1e-9, set + " not whole");
            assertEquals(1, MobHurtRule.boost(N, HurtWhat.once("grenade_he"), worn(set, true, true), false), 1e-9, set + ": a grenade");
        }
        assertEquals(1, MobHurtRule.boost(N, gun, worn("t51", true, true), false), 1e-9);
        assertEquals(1, MobHurtRule.boost(N, gun, null, false), 1e-9);
    }
}
