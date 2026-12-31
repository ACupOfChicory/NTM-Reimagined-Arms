package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtDoorBase.Strike;
import acup.ntmarms.HurtWhat.Of;

/** What a player was hurt with, told by what the game and NTM say of the hurt, and the journal of what they do not. */
class HurtWhatTest {
    private record Hurt(@Nullable String type, float arrived, boolean blast, @Nullable String turretRound, boolean turret, @Nullable String shot,
            @Nullable String grenade, @Nullable Boolean byPlayer, @Nullable String striker, @Nullable String direct, @Nullable String weapon) implements HurtWhat.Clues {
    }

    private static Hurt hurt(String type, float arrived, @Nullable Boolean player, @Nullable String striker, @Nullable String direct, @Nullable String weapon) {
        return new Hurt(type, arrived, false, null, false, null, null, player, striker, direct, weapon);
    }

    private static Hurt shot(String pair, boolean blast, boolean player) {
        return new Hurt("hbm:physical", 5, blast, null, false, pair, null, player, player ? "player" : "entity_fbi", "bullet", null);
    }

    private static HurtWhat of(Hurt h) {
        return HurtWhat.of(h, null);
    }

    @AfterEach
    void forget() {
        HurtMisses.forget();
    }

    @Test
    void aGunByItsPair() {
        assertEquals(new HurtWhat(Of.SHOT, "g3", "r762_ap", false, false), of(shot("g3.r762_ap", false, true)));
        assertEquals(new HurtWhat(Of.SHOT, "panzerschreck", "rocket_heat", true, false), of(shot("panzerschreck.rocket_heat", true, true)));
        assertEquals(new HurtWhat(Of.SHOT, "greasegun", "p9_fmj", false, true), of(shot("greasegun.p9_fmj", false, false)), "in a mob's hands");
        assertEquals("gl54_grenade_airburst", of(shot("gl54.airburst", true, true)).ammo());
    }

    @Test
    void aTurretByItsRound() {
        String[][] rounds = {{"turret_sentry.p9_ap", "sentry", "p9_ap"}, {"turret_sentry_damaged.p9_fmj", "sentry", "p9_fmj"}, {"turret_howard.dgk", "howard", "-"},
                {"turret_howard_damaged.none", "howard", "-"}, {"turret_fritz.flame_diesel", "fritz", "-"}, {"turret_tauon.tau_uranium", "tauon", "-"},
                {"turret_maxwell.red3_black1", "maxwell", "-"}, {"turret_jeremy.shell_apfsds_du", "jeremy", "shell_apfsds_du"}};
        for (String[] r : rounds)
            assertEquals(new HurtWhat(Of.TURRET, r[1], r[2], false, false), of(new Hurt("hbm:physical", 5, false, r[0], true, null, null, null, null, null, null)), r[0]);
        // every round the turrets' rule knows has a turret of the table's
        for (String id : TurretRule.rounds().keySet())
            assertTrue(java.util.Set.of("sentry", "friendly", "chekhov", "jeremy", "richard", "fritz", "howard", "tauon", "maxwell").contains(HurtWhat.turret(id, false).name()), id);
        assertTrue(of(new Hurt("hbm:physical", 5, false, null, true, null, null, null, null, null, null)).untold(), "a turret's of no round");
    }

    @Test
    void aBlowByWhatIsInTheHand() {
        assertEquals(HurtWhat.blade("desh_sword"), of(hurt("minecraft:player_attack", 12, true, "player", "player", "desh_sword")));
        assertEquals(HurtWhat.blade("vampire"), of(hurt("hbm:health_drain", 12, true, "player", "player", "vampire")), "NTM's second blow");
        assertEquals(HurtWhat.blade("mace"), of(hurt("minecraft:mace_smash", 40, true, "player", "player", "mace")));
        assertEquals(HurtWhat.blade(HurtWhat.HAND), of(hurt("minecraft:player_attack", 1, true, "player", "player", "air")));
        assertEquals(HurtWhat.blade("bayonet"), of(hurt("minecraft:player_attack", 10, true, "player", "player", "gun_mas36")));
        assertEquals(HurtWhat.blade("trident"), of(hurt("minecraft:trident", 8, true, "player", "trident", "trident")));
    }

    @Test
    void arrowsPotionsAndSyringes() {
        assertEquals("bow", of(hurt("minecraft:arrow", 9, true, "player", "arrow", "bow")).name());
        assertEquals("crossbow", of(hurt("minecraft:arrow", 9, true, "player", "arrow", "crossbow")).name());
        assertEquals(HurtWhat.mob("skeleton"), of(hurt("minecraft:arrow", 4, false, "skeleton", "arrow", "bow")), "the archer's, not the bow's");
        assertEquals("poison", of(hurt("minecraft:magic", 1, null, null, null, null)).name());
        assertEquals("harming", of(hurt("minecraft:magic", 6, null, null, null, null)).name());
        assertEquals("harming", of(hurt("minecraft:indirect_magic", 1, true, "player", "splash_potion", null)).name(), "a splash's edge is no poison");
        assertEquals("wither", of(hurt("minecraft:wither", 1, null, null, null, null)).name());
        assertEquals("syringe_poison", of(hurt("hbm:euthanized", 30, true, "player", "player", "syringe_poison")).name());
    }

    @Test
    void mobsAndTheWorld() {
        assertEquals(HurtWhat.mob("entity_glyphid"), of(hurt("minecraft:mob_attack", 5, false, "entity_glyphid", "entity_glyphid", null)));
        assertEquals(new HurtWhat(Of.MOB, "creeper", null, true, false), of(new Hurt("minecraft:explosion", 30, true, null, false, null, null, false, "creeper", "creeper", null)));
        for (String type : new String[] {"minecraft:fall", "minecraft:lava", "hbm:acid", "hbm:blender"}) {
            HurtWhat w = of(hurt(type, 4, null, null, null, null));
            assertEquals(Of.WORLD, w.of(), type);
            assertFalse(w.untold(), type);
        }
    }

    @Test
    void whatIsToldByItsPlaceGoesFirst() {
        Hurt mine = new Hurt("hbm:explosive", 20, true, null, false, null, null, null, null, null, null);
        assertEquals(HurtWhat.once("mine_he"), HurtWhat.of(mine, new Strike(HurtWhat.once("mine_he"), true)));
        assertEquals(HurtWhat.burn("phosphorus"), HurtWhat.of(hurt("minecraft:on_fire", 5, null, null, null, null), new Strike(HurtWhat.burn("phosphorus"), true)));
        assertTrue(HurtWhat.of(mine, new Strike(null, true)).untold(), "only that it is an attack is known");
        assertEquals(HurtWhat.once("grenade_he"), of(new Hurt("hbm:explosive", 20, true, null, false, null, "he", true, "player", null, null)));
    }

    @Test
    void eachUntoldThingIsNotedOnceWithAllThatIsKnown() {
        Hurt near = new Hurt("hbm:explosive", 40, true, null, false, null, null, true, "player", "entity_charge", "detonator");
        Hurt far = new Hurt("hbm:explosive", 7, true, null, false, null, null, true, "player", "entity_charge", "detonator");
        assertTrue(HurtMisses.note("not told", of(near), near));
        assertFalse(HurtMisses.note("not told", of(far), far), "the same thing from farther");
        Hurt other = new Hurt("hbm:explosive", 40, true, null, false, null, null, true, "player", "entity_other", null);
        assertTrue(HurtMisses.note("not told", of(other), other));
        assertEquals("not told: unknown hbm:explosive | type hbm:explosive, damage 40.00, a blast | by player, through entity_charge, item detonator", HurtMisses.lines().get(0));
        Hurt sword = hurt("minecraft:player_attack", 9, true, "player", "player", "their_sword");
        assertTrue(HurtMisses.note("no line", of(sword), sword));
        assertEquals("no line: blade their_sword | type minecraft:player_attack, damage 9.00 | by player, through player, item their_sword", HurtMisses.lines().get(2));
        for (int i = 0; i < 2 * HurtMisses.MOST; i++) {
            Hurt h = hurt("minecraft:player_attack", 9, true, "player", "player", "sword" + i);
            HurtMisses.note("no line", of(h), h);
        }
        assertEquals(HurtMisses.MOST, HurtMisses.lines().size());
    }
}
