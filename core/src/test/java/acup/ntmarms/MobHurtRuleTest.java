package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtDoorRule.Piece;
import acup.ntmarms.HurtDoorRule.Worn;
import acup.ntmarms.HurtNumbers.Guard;

/** The mobs of the one balance: their health by its table and by the players near, and what gets through to them. */
class MobHurtRuleTest {
    private static final HurtNumbers N = HurtNumbers.get();

    @Test
    void theHealthIsTheTablesAndGrowsWithThePlayers() {
        double each = N.row("rule", "MOB_CROWD")[0];
        assertTrue(each > 0);
        for (String mob : List.of("warden", "wither", "ender_dragon", "ravager", "zombie", "entity_radiation_blaze", "entity_glyphid_behemoth", "entity_glyphid_brenda",
                "entity_mob_mask_man", "entity_mob_hunter_chopper", "entity_balls_o_tron", "entity_ufo", "entity_glyphid_nuclear")) {
            double one = N.mob(mob).health();
            assertEquals(one, MobHurtRule.health(N, mob, 1), 1e-9, mob);
            assertEquals(one, MobHurtRule.health(N, mob, 0), 1e-9, mob + ", nobody near");
            boolean crowd = !List.of("ravager", "zombie", "entity_radiation_blaze", "entity_ufo", "entity_glyphid_nuclear").contains(mob);
            assertEquals(crowd ? one * (1 + each) : one, MobHurtRule.health(N, mob, 2), 1e-9, mob + ", two");
            assertEquals(crowd ? one * (1 + 3 * each) : one, MobHurtRule.health(N, mob, 4), 1e-9, mob + ", four");
            assertEquals(crowd || one != 1, MobHurtRule.keeps(N, mob), mob);
        }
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
        assertEquals(10 * N.row("rule", "MOB_MIN")[0], HurtRule.mob(N, 10, 0), 1e-9);
        assertEquals(9, HurtRule.mob(N, 10, 9), 1e-9);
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
            assertEquals(apex.hit(), MobHurtRule.boost(N, gun, worn(set, true, true), false), 1e-9, set);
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
