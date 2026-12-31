package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.HurtDoorBase.By;
import acup.ntmarms.HurtDoorBase.Strike;
import acup.ntmarms.HurtDoorBase.Way;
import acup.ntmarms.host.Body;

/** The one door: which hurts go through it, which the cap holds, and that a hurt outside it is not touched. */
class HurtDoorTest {
    private static Body body() {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "equals" -> p == a[0];
            case "hashCode" -> System.identityHashCode(p);
            case "toString" -> "body";
            default -> throw new AssertionError(m.getName());
        });
    }

    private record Hurt(@Nullable String type, boolean gas, boolean turret, boolean blast, @Nullable Body directBody, @Nullable Body strikerBody)
            implements HurtDoorBase.Asked {
    }

    private final Body player = body(), other = body(), rocket = body();

    private static Hurt nobody(String type) {
        return new Hurt(type, false, false, false, null, null);
    }

    private Way way(Hurt hurt) {
        return HurtDoorBase.way(hurt, player, null);
    }

    @AfterEach
    void forget() {
        HurtDoorBase.forgetLedgers();
    }

    @Test
    void whatNoArmourIsForGoesPast() {
        for (String type : HurtDoorBase.PAST) assertEquals(Way.PAST, way(nobody(type)), type);
        // the blood of a blood bag costs in armour what the bag gives back
        assertEquals(Way.PAST, way(nobody("hbm:blood_loss")));
        // whoever is behind it
        assertEquals(Way.PAST, way(new Hurt("minecraft:generic_kill", false, false, false, other, other)));
        assertEquals(Way.PAST, way(new Hurt("minecraft:magic", true, false, false, null, other)), "our gas");
    }

    @Test
    void theWorldIsNotCapped() {
        for (String type : new String[] {"minecraft:fall", "minecraft:lava", "minecraft:falling_anvil", "hbm:acid", "hbm:meteorite", "hbm:blackhole",
                "hbm:boxcar", "hbm:blender", "hbm:nuclear_blast"})
            assertEquals(Way.FREE, way(nobody(type)), type);
        assertEquals(Way.FREE, way(new Hurt("minecraft:explosion", false, false, true, null, null)), "a barrel's blast");
    }

    @Test
    void whoStrikesIsCapped() {
        assertEquals(Way.CAPPED, way(new Hurt("minecraft:player_attack", false, false, false, other, other)));
        assertEquals(Way.CAPPED, way(new Hurt("minecraft:arrow", false, false, false, rocket, other)));
        assertEquals(Way.CAPPED, way(new Hurt("hbm:physical", false, false, false, rocket, other)));
        assertEquals(Way.CAPPED, way(new Hurt("hbm:physical", false, true, false, null, null)), "a turret names nobody");
        assertEquals(Way.CAPPED, way(new Hurt("minecraft:explosion", false, false, true, other, other)), "a creeper");
    }

    @Test
    void onesOwnFollyIsFreeAndOnesOwnRocketIsNot() {
        for (String type : HurtDoorBase.SELF) assertEquals(Way.FREE, way(new Hurt(type, false, false, false, player, player)), type);
        assertEquals(Way.FREE, way(new Hurt("hbm:physical", false, false, false, player, player)), "the Uzi at one's own head");
        assertEquals(Way.CAPPED, way(new Hurt("hbm:physical", false, false, false, rocket, player)));
        assertEquals(Way.CAPPED, way(new Hurt("hbm:explosive", false, false, true, player, player)));
        assertEquals(Way.CAPPED, way(new Hurt("hbm:explosive", false, false, true, null, player)));
    }

    @Test
    void thePlaceTellsWhatTheSourceDoesNot() {
        Hurt mine = new Hurt("minecraft:explosion", false, false, true, null, null), beast = nobody("hbm:radiation");
        assertEquals(Way.CAPPED, HurtDoorBase.way(mine, player, new Strike(HurtWhat.once("mine_ap"), true)));
        assertEquals(Way.CAPPED, HurtDoorBase.way(beast, player, new Strike(HurtWhat.mob("entity_radiation_blaze"), true)));
        assertEquals(Way.FREE, HurtDoorBase.way(mine, player, new Strike(HurtWhat.once("nuke_boy"), false)));
    }

    /** a shard or a bomblet hurts later and names nobody: it is still the thing's that has let it out */
    @Test
    void whatAStrikeLetsOutIsItsOwn() {
        Object shard = new Object(), rocket = new Object(), stray = new Object();
        HurtDoorBase.during(new Strike(HurtWhat.once("mine_shrap"), true), () -> HurtDoorBase.letOut(shard, false));
        HurtDoorBase.during(new Strike(HurtWhat.once("ncrpa_rocket"), true), () -> HurtDoorBase.letOut(rocket, false));
        HurtDoorBase.letOut(stray, false);
        assertNull(HurtDoorBase.strikeBy(stray));
        assertNull(HurtDoorBase.strikeBy(null));
        Strike of = HurtDoorBase.strikeBy(shard);
        assertEquals("mine_shrap", of.what().name());
        assertFalse(of.what().blast(), "a hit of its own");
        assertEquals(Way.CAPPED, HurtDoorBase.way(nobody("hbm:shrapnel"), player, of));
        assertEquals(HurtWhat.once("ncrpa_rocket"), HurtDoorBase.strikeBy(rocket).what(), "the rocket's blast is the line's");
        // the place in the code comes first
        Strike mine = new Strike(HurtWhat.once("mine_ap"), true);
        HurtDoorBase.during(mine, () -> assertEquals(mine, HurtDoorBase.strikeBy(shard)));
    }

    /** a Nuclear Creeper's blast and its shards, a Digger's stones: the mob's, and the cap holds them */
    @Test
    void whatAMobSetsOffIsTheMobs() {
        Object stone = new Object();
        HurtWhat blast = HurtWhat.mobBlast("entity_mob_nuclear_creeper");
        Strike creeper = new Strike(blast, true, 1, null, HurtFires.Behind.of(living(false)));
        assertEquals(Way.CAPPED, HurtDoorBase.way(nobody("hbm:nuclear_blast"), player, creeper));
        assertEquals(Way.FREE, way(nobody("hbm:nuclear_blast")), "a bomb's");
        HurtDoorBase.during(creeper, () -> HurtDoorBase.letOut(stone, false));
        assertEquals(HurtWhat.mob("entity_mob_nuclear_creeper"), HurtDoorBase.strikeBy(stone).what(), "a hit of its own");
        assertEquals(Way.CAPPED, HurtDoorBase.way(nobody("hbm:rubble"), player, HurtDoorBase.strikeBy(stone)));
        assertEquals(By.MOB, HurtDoorBase.by(new HurtDoorBase.Mark(true, blast, false, creeper.behind()), nobody("hbm:nuclear_blast"), player));
    }

    /** NTM's wave hurts every tick it eats the ground */
    @Test
    void aWaveHurtsEachOnce() {
        Object wave = new Object(), second = new Object();
        Strike schrab = new Strike(HurtWhat.once("grenade_schrab"), true);
        HurtDoorBase.during(schrab, () -> {
            HurtDoorBase.letOut(wave, true);
            HurtDoorBase.letOut(second, true);
        });
        HurtDoorBase.Rule rule = (t, h, arrived, part, strike) -> arrived;
        Hurt blast = nobody("hbm:nuclear_blast");
        java.util.function.BiFunction<Object, Body, Float> hurt = (w, who) ->
                HurtDoorBase.enter(Way.CAPPED, rule, who, blast, 9F, HurtNumbers.Part.BODY, HurtDoorBase.strikeOf(w)).health();
        assertEquals(9F, hurt.apply(wave, player));
        assertEquals(0F, hurt.apply(wave, player));
        assertEquals(9F, hurt.apply(wave, other));
        assertEquals(9F, hurt.apply(second, player), "another grenade");
        // a mine's blast may well hurt one twice: nothing is remembered of it
        assertEquals(9F, HurtDoorBase.enter(Way.CAPPED, rule, player, blast, 9F, HurtNumbers.Part.BODY, schrab).health());
        assertEquals(9F, HurtDoorBase.enter(Way.CAPPED, rule, player, blast, 9F, HurtNumbers.Part.BODY, schrab).health());
    }

    @Test
    void aStrikeLastsAsLongAsItsCode() {
        Strike mine = new Strike(HurtWhat.once("mine_ap"), true), charge = new Strike(HurtWhat.once("charge_c4"), true);
        HurtDoorBase.during(mine, () -> {
            HurtDoorBase.during(charge, () -> assertEquals(charge, HurtDoorBase.strikeNow()));
            assertEquals(mine, HurtDoorBase.strikeNow());
            HurtDoorBase.during(null, () -> assertNull(HurtDoorBase.strikeNow()));
            assertEquals(mine, HurtDoorBase.strikeNow());
        });
        assertNull(HurtDoorBase.strikeNow());
        assertThrows(IllegalStateException.class, () -> HurtDoorBase.during(mine, () -> {
            throw new IllegalStateException();
        }));
        assertNull(HurtDoorBase.strikeNow());
    }

    @Test
    void pastTheDoorTheRuleIsNotAsked() {
        HurtDoorBase.Rule never = (t, h, arrived, part, strike) -> {
            throw new AssertionError("asked");
        };
        assertNull(HurtDoorBase.enter(Way.PAST, never, player, this, 5F, HurtNumbers.Part.BODY, null));
    }

    @Test
    void aNumberThatIsNoneTakesNothing() {
        HurtDoorBase.Rule bad = (t, h, arrived, part, strike) -> arrived;
        assertEquals(6F, HurtDoorBase.enter(Way.CAPPED, bad, player, this, 6F, HurtNumbers.Part.HEAD, null).health());
        assertEquals(0F, HurtDoorBase.enter(Way.FREE, bad, player, this, Float.NaN, HurtNumbers.Part.BODY, null).health());
        assertEquals(0F, HurtDoorBase.enter(Way.FREE, bad, player, this, -3F, HurtNumbers.Part.BODY, null).health());
    }

    private static HurtCapRule.Cut leave(Way way, UUID target, long now, float shield, float damage) {
        var in = HurtDoorBase.enter(way, HurtDoorBase.ARRIVED, body(), "hurt", shield + damage, HurtNumbers.Part.BODY, null);
        assertNotNull(in);
        in.mark().shielded(shield + damage, damage);
        return HurtDoorBase.leave(in.mark(), target, null, null, now, damage);
    }

    @Test
    void fourAtOnceTakeSeventeen() {
        UUID target = new UUID(0, 1);
        float all = 0;
        for (int i = 0; i < 4; i++) all += leave(Way.CAPPED, target, 100, 0F, 15F).damage();
        assertEquals(17F, all);
        assertEquals(17F, HurtDoorBase.lately(target, 100, 20));
        // another player has a room of their own
        assertEquals(15F, leave(Way.CAPPED, new UUID(0, 2), 100, 0F, 15F).damage());
        assertEquals(15F, leave(Way.CAPPED, target, 120, 0F, 15F).damage());
    }

    @Test
    void theShieldIsInTheCapAndGetsItsRestBack() {
        UUID target = new UUID(0, 3);
        // thirty in all: the cap has grown to 18.7
        var cut = leave(Way.CAPPED, target, 100, 20F, 10F);
        assertEquals(0F, cut.damage(), 1e-5F);
        assertEquals(20F - 18.6957F, cut.shield(), 1e-3F);
    }

    @Test
    void aFallKills() {
        UUID target = new UUID(0, 4);
        var cut = leave(Way.FREE, target, 100, 5F, 60F);
        assertEquals(60F, cut.damage());
        assertEquals(0F, cut.shield());
    }

    @Test
    void theSwitch() {
        assertEquals("true", BalanceKeys.ARMS.get(HurtDoorBase.KEY));
        assertEquals("false", BalanceKeys.NTM.get(HurtDoorBase.KEY));
        try {
            assertFalse(HurtDoorBase.on(), "a version that has not its hooks");
            HurtDoorBase.open(() -> false);
            assertFalse(HurtDoorBase.on(), "NTM's balance");
            assertFalse(HurtDoorBase.wholeBlast(living(true)), "a blast by the parts of the body, as without the door");
        } finally {
            HurtDoorBase.open(null);
        }
    }

    private static Body living(boolean person) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "equals" -> p == a[0];
            case "hashCode" -> System.identityHashCode(p);
            case "toString" -> person ? "player" : "mob";
            case "player" -> person;
            default -> throw new AssertionError(m.getName());
        });
    }

    private static HurtDoorBase.Mark mark(boolean capped, @Nullable HurtWhat what) {
        return new HurtDoorBase.Mark(capped, what, false);
    }

    @Test
    void whoIsBehindALoss() {
        Body person = living(true), mob = living(false);
        HurtWhat mine = HurtWhat.once("mine_ap");
        assertEquals(By.PLAYER, HurtDoorBase.by(mark(true, null), new Hurt("hbm:physical", false, false, false, rocket, person), player));
        assertEquals(By.MOB, HurtDoorBase.by(mark(true, null), new Hurt("minecraft:mob_attack", false, false, false, mob, mob), player));
        assertEquals(By.SELF, HurtDoorBase.by(mark(true, null), new Hurt("hbm:explosive", false, false, true, rocket, player), player));
        assertEquals(By.TURRET, HurtDoorBase.by(mark(true, null), new Hurt("hbm:physical", false, true, false, null, null), player));
        assertEquals(By.MOB, HurtDoorBase.by(mark(true, HurtWhat.mob("entity_radiation_blaze")), nobody("hbm:radiation"), player), "names nobody");
        assertEquals(By.THING, HurtDoorBase.by(mark(true, mine), nobody("minecraft:explosion"), player));
        assertEquals(By.WORLD, HurtDoorBase.by(mark(false, null), nobody("minecraft:fall"), player));
        // a burning's source names nobody: whoever has lit it
        HurtWhat burn = HurtWhat.burn("fire");
        assertEquals(By.PLAYER, HurtDoorBase.by(new HurtDoorBase.Mark(true, burn, false, HurtFires.Behind.of(person)), nobody("minecraft:on_fire"), player));
        assertEquals(By.WORLD, HurtDoorBase.by(mark(false, burn), nobody("minecraft:on_fire"), player), "lava");
    }

    @Test
    void aShotInTheHeadHasNoCap() {
        HurtWhat shot = HurtWhat.shot("amat.bmg50_jhp", false, false);
        assertTrue(HurtDoorBase.uncapped(shot, HurtNumbers.Part.HEAD, 45F));
        for (HurtNumbers.Part part : new HurtNumbers.Part[] {HurtNumbers.Part.BODY, HurtNumbers.Part.ARMS, HurtNumbers.Part.LEGS})
            assertFalse(HurtDoorBase.uncapped(shot, part, 45F), part.name());
        assertFalse(HurtDoorBase.uncapped(HurtWhat.shot("amat.bmg50_he", true, false), HurtNumbers.Part.HEAD, 45F), "a blast");
        assertFalse(HurtDoorBase.uncapped(HurtWhat.shot("amat.bmg50_jhp", false, true), HurtNumbers.Part.HEAD, 45F), "a mob's gun");
        assertFalse(HurtDoorBase.uncapped(HurtWhat.once("mine_ap"), HurtNumbers.Part.HEAD, 45F));
        assertFalse(HurtDoorBase.uncapped(null, HurtNumbers.Part.HEAD, 45F));
    }

    @Test
    void theSilverBulletHasNoneAnywhere() {
        HurtWhat silver = HurtWhat.shot("folly.secret_folly_sm", false, false);
        for (HurtNumbers.Part part : HurtNumbers.Part.values()) assertTrue(HurtDoorBase.uncapped(silver, part, 45F), part.name());
        // no cap at all: neither everyone's nor the set's own
        UUID target = new UUID(0, 12);
        assertEquals(41F, HurtDoorBase.leave(mark(false, silver), target, new HurtCapRule.Cap(8, 60), null, 100, 41F).damage(), 1e-4F);
    }

    @Test
    void theMiddleOfANuclearBlastAndAShapedChargeHaveNoCap() {
        HurtNumbers.Part body = HurtNumbers.Part.BODY;
        HurtWhat mini = HurtWhat.shot("fatman.nuke_standard", true, false), high = HurtWhat.shot("fatman.nuke_high", true, false);
        assertTrue(HurtDoorBase.uncapped(mini, body, 81F));
        assertFalse(HurtDoorBase.uncapped(mini, body, 79F), "farther off");
        assertTrue(HurtDoorBase.uncapped(high, body, 201F));
        assertFalse(HurtDoorBase.uncapped(high, body, 199F));
        assertTrue(HurtDoorBase.uncapped(HurtWhat.shot("folly.secret_folly_nuke", true, false), body, 201F));
        // eight small ones, 35 each
        assertTrue(HurtDoorBase.uncapped(HurtWhat.shot("fatman.nuke_tots", true, false), body, 30F));
        assertFalse(HurtDoorBase.uncapped(HurtWhat.shot("fatman.nuke_hive", true, false), body, 25F), "rockets");
        assertFalse(HurtDoorBase.uncapped(HurtWhat.shot("fatman.nuke_standard", true, true), body, 100F), "a mob's");
        assertTrue(HurtDoorBase.uncapped(HurtWhat.shot("panzerschreck.rocket_heat", false, false), body, 10F));
        assertTrue(HurtDoorBase.uncapped(HurtWhat.shot("panzerschreck.rocket_heat", true, false), body, 10F));
        assertFalse(HurtDoorBase.uncapped(HurtWhat.shot("panzerschreck.rocket_he", true, false), body, 30F));
        assertFalse(HurtDoorBase.uncapped(HurtWhat.shot("congolake.g40_heat", true, false), body, 30F));
    }

    @Test
    void rubberIsHeldToLess() {
        UUID target = new UUID(0, 11);
        var rubber = mark(true, HurtWhat.shot("spas12.g12_rubber_slug", false, false));
        assertEquals(12.75F, HurtDoorBase.leave(rubber, target, null, null, 100, 21.6F).damage(), 1e-4F);
        // a second in the same second finds nothing left, buckshot still finds the rest of its own
        assertEquals(0F, HurtDoorBase.leave(rubber, target, null, null, 105, 21.6F).damage(), 1e-4F);
        var powder = mark(true, HurtWhat.shot("spas12.g12_bp", false, false));
        assertEquals(18.5391F - 12.75F, HurtDoorBase.leave(powder, target, null, null, 110, 28.8F).damage(), 1e-4F);
    }

    @Test
    void aLossIsWhatTheCapsHaveLeft() {
        List<HurtDoorBase.Loss> told = new ArrayList<>();
        HurtDoorBase.onLoss(loss -> {
            if (loss.target() == player) told.add(loss);
        });
        UUID target = new UUID(0, 9);
        Hurt shot = new Hurt("hbm:physical", false, false, false, rocket, living(true));
        HurtWhat what = HurtWhat.once("mine_ap");

        var first = mark(true, what);
        var cut = HurtDoorBase.leave(first, target, null, null, 100, 15F);
        HurtDoorBase.lost(first, shot, player, cut.damage() - 4F, 4F);
        assertEquals(List.of(new HurtDoorBase.Loss(player, By.PLAYER, shot.strikerBody(), what, true, 11F, 4F, 0F)), told);

        // two are left of the cap: the shield has taken ten, eight of them are given back
        told.clear();
        var second = mark(true, what);
        second.shielded(16F, 6F);
        cut = HurtDoorBase.leave(second, target, null, null, 100, 6F);
        HurtDoorBase.lost(second, shot, player, cut.damage(), 0F);
        assertEquals(1, told.size());
        assertEquals(2F, told.get(0).shield() + told.get(0).health(), 1e-4F);

        // nothing is left at all: nothing was lost
        told.clear();
        var third = mark(true, what);
        cut = HurtDoorBase.leave(third, target, null, null, 100, 9F);
        HurtDoorBase.lost(third, shot, player, cut.damage(), 0F);
        assertEquals(List.of(), told);
    }

    private static float struck(@Nullable HurtWhat what, UUID target, Object shooter, float damage) {
        return HurtDoorBase.leave(mark(true, what), target, null, new HurtCapRule.Press(shooter, 100), 100, damage).damage();
    }

    @Test
    void aStrongHitTakesMoreAndAnOverkillAll() {
        assertEquals(18.0435F, struck(null, new UUID(0, 20), "a", 25F), 1e-3F);
        assertEquals(45F, struck(HurtWhat.shot("sacred_dragon.g10", false, false), new UUID(0, 21), "a", 45F));
        // eight pellets of six: one press of 48
        UUID target = new UUID(0, 22);
        float all = 0;
        for (int i = 0; i < 8; i++) all += struck(null, target, "a", 6F);
        assertEquals(48F, all, 1e-3F);
        // the same of eight people is a crowd
        target = new UUID(0, 23);
        all = 0;
        for (int i = 0; i < 8; i++) all += struck(null, target, "man " + i, 6F);
        assertEquals(17F, all, 1e-3F);
        // rubber never kills by its strength
        assertEquals(12.75F, struck(HurtWhat.shot("spas12.g12_rubber_slug", false, false), new UUID(0, 24), "a", 60F), 1e-3F);
    }

    @Test
    void theSettingSwitchesTheCapOff() {
        HurtNumbers n = HurtNumbers.get();
        assertEquals(17, HurtDoorBase.capped(n, null, 17), 0);
        try {
            ServerSettings.useRemote(new ServerSettings.Snapshot("", java.util.Map.of(HurtDoorBase.CAP, "false"), java.util.Map.of(), ""));
            assertEquals(30, HurtDoorBase.capped(n, null, 30), 0);
            assertEquals(30F, struck(null, new UUID(0, 25), "a", 30F));
            // a set's own is the set's
            assertEquals(8F, HurtDoorBase.leave(mark(true, null), new UUID(0, 26), new HurtCapRule.Cap(8, 60), null, 100, 30F).damage());
        } finally {
            ServerSettings.useRemote(null);
        }
    }
}
