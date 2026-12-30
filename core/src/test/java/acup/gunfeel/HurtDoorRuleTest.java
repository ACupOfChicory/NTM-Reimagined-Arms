package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.HurtDoorBase.Strike;
import acup.gunfeel.HurtDoorRule.Piece;
import acup.gunfeel.HurtDoorRule.Worn;
import acup.gunfeel.HurtNumbers.Guard;
import acup.gunfeel.HurtNumbers.Part;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.Hurts;

/** The door's rule on the jar's own table: whatever a player is hurt with takes the health of its line. */
class HurtDoorRuleTest {
    // read anew: what a test asks for in vain stays its own
    private static final HurtNumbers N;

    static {
        try {
            N = HurtNumbers.parse(java.nio.file.Files.readAllLines(java.nio.file.Path.of("src/main/resources/ntmgunfeel-one-balance.tsv")), "the test");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private record Told(@Nullable String type, float arrived, boolean blast, @Nullable String turretRound, boolean turret, @Nullable String shot,
            @Nullable String grenade, @Nullable Boolean byPlayer, @Nullable String striker, @Nullable String direct, @Nullable String weapon) implements HurtWhat.Clues {
        Told by(float damage) {
            return new Told(type, damage, blast, turretRound, turret, shot, grenade, byPlayer, striker, direct, weapon);
        }
    }

    private static Body body(int resistance) {
        return (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (p, m, a) -> switch (m.getName()) {
            case "effectAmplifier" -> resistance - 1;
            case "equals" -> p == a[0];
            case "hashCode" -> System.identityHashCode(p);
            case "toString" -> "body";
            default -> throw new AssertionError(m.getName());
        });
    }

    private final Body target = body(0), owner = body(0);
    private final Map<Body, Worn> worn = new HashMap<>();
    private final java.util.Set<Body> shocked = new java.util.HashSet<>();
    private final List<String> struck = new java.util.ArrayList<>();
    private double blocks, swing = 1;
    private float pads = 1;
    private boolean owned, dry;
    private double uncovered = 1, corrosion;
    private @Nullable Object round;

    private final HurtDoorRule rule = new HurtDoorRule(new HurtDoorRule.Reads() {
        @Override
        public HurtWhat.Clues clues(Object hurt, float arrived) {
            return ((Told) hurt).by(arrived);
        }

        @Override
        public boolean is(Object hurt, int what) {
            Told t = (Told) hurt;
            return switch (what) {
                case Hurts.FALL -> "minecraft:fall".equals(t.type());
                case Hurts.EXPLOSION -> t.blast();
                case Hurts.FIRE -> "minecraft:lava".equals(t.type());
                default -> throw new AssertionError(what);
            };
        }

        @Override
        public double blocks(Body target, Object hurt) {
            return blocks;
        }

        @Override
        public double swing(Object hurt) {
            return swing;
        }

        @Override
        public boolean powered(Object hurt) {
            return !dry;
        }

        @Override
        public @Nullable Body owner(Object hurt) {
            return owned ? owner : null;
        }

        @Override
        public Worn worn(Body player) {
            return worn.getOrDefault(player, Worn.NOTHING);
        }

        @Override
        public boolean shocked(Body player) {
            return shocked.contains(player);
        }

        @Override
        public double corrosion(Body target) {
            return corrosion;
        }

        @Override
        public void struck(Body target, boolean shocks, boolean attack) {
            struck.add(shocks + " " + attack);
        }

        @Override
        public @Nullable Object round(Object hurt) {
            return round;
        }

        @Override
        public double uncovered(Body target) {
            return uncovered;
        }

        @Override
        public float pads(Body target, Object hurt) {
            return pads;
        }
    }, N);

    private static Told shot(String pair, boolean blast) {
        return new Told("hbm:physical", 0, blast, null, false, pair, null, true, "player", "bullet", null);
    }

    private static Told blow(String type, String item) {
        return new Told(type, 0, false, null, false, null, null, true, "player", "player", item);
    }

    private static Told world(String type) {
        return new Told(type, 0, false, null, false, null, null, null, null, null, null);
    }

    private static final Guard NONE = new Guard(0, 0, 0, 0);

    private static Worn suit(String set, String plate, String legs, boolean on, boolean flying) {
        return new Worn(new Piece(set + "_helmet", NONE), new Piece(set + plate, NONE), new Piece(set + legs, NONE), new Piece(set + "_boots", NONE), true, on, flying,
                0, 0, 0, 0, List.of());
    }

    private static Worn ntm(String set, boolean on) {
        return suit(set, "_plate", "_legs", on, false);
    }

    private double hp(Told hurt, double arrived) {
        return hp(hurt, arrived, Part.BODY, null);
    }

    private double hp(Told hurt, double arrived, Part part, @Nullable Strike strike) {
        return rule.health(target, hurt, (float) arrived, part, strike);
    }

    private static void near(double want, double got) {
        assertEquals(want, got, Math.max(1e-3, Math.abs(want) * 2e-3));
    }

    @AfterEach
    void forget() {
        HurtMisses.forget();
    }

    @Test
    void aBulletByItsLine() {
        Told ap = shot("g3.r556_ap", false);
        near(4.79869, hp(ap, 6.25));
        near(4.79869 / 2, hp(ap, 3.125));
        near(4.79869 * 1.5, hp(ap, 6.25, Part.HEAD, null));
        near(4.79869 * 0.85, hp(ap, 6.25, Part.ARMS, null));
        near(4.79869 * 0.7, hp(ap, 6.25, Part.LEGS, null));
        blocks = 500;
        near(4.79869 * 0.65, hp(ap, 6.25));
        blocks = 0;
        worn.put(target, ntm("t51", true));
        near(1.01, Math.round(hp(ap, 6.25) * 100) / 100.0);
        assertEquals(0, hp(ap, 0));
        assertEquals(0, hp(ap, Double.NaN));
    }

    /** the body of a shell has struck a part, its blast has none */
    @Test
    void aBlastHasNoPart() {
        Told rocketBlast = shot("panzerschreck.rocket_heat", true), rocket = shot("panzerschreck.rocket_heat", false);
        Strike mine = new Strike(HurtWhat.once("mine_ap"), true);
        Told went = new Told("minecraft:explosion", 0, true, null, false, null, null, null, null, null, null);
        double blast = hp(rocketBlast, 10), blown = hp(went, 25, Part.BODY, mine), hit = hp(rocket, 10);
        assertTrue(blast > 0 && blown > 0 && hit > 0, blast + " " + blown + " " + hit);
        for (Part part : Part.values()) {
            assertEquals(blast, hp(rocketBlast, 10, part, null), part + " of a rocket's blast");
            assertEquals(blown, hp(went, 25, part, mine), part + " of a mine's");
            near(hit * N.part(part), hp(rocket, 10, part, null));
        }
    }

    @Test
    void aMobsGunIsWeaker() {
        Told ap = new Told("hbm:physical", 0, false, null, false, "g3.r556_ap", null, false, "entity_fbi", "bullet", null);
        near(4.79869 * 0.45, hp(ap, 6.25));
    }

    /** a rocket's body and its blast are two hurts of one line; a grenade launcher's round has the blast alone */
    private static final double JET = HurtNumbers.get().shot("panzerschreck", "rocket_heat", null).hit().hp(), BURST = HurtNumbers.get().shot("gl54", "gl54_grenade_airburst", null).blast().hp();

    @Test
    void aRocketAndItsBlast() {
        near(JET, hp(shot("panzerschreck.rocket_heat", false), 37.5));
        // as NTM sends it: by the blast's own type
        near(JET, hp(shot("panzerschreck.rocket_heat", true), 37.5));
        near(JET / 3, hp(shot("panzerschreck.rocket_heat", true), 12.5));
        near(JET, hp(shot("panzerschreck.rocket_heat", false), 37.5, Part.BODY, null));
        near(BURST, hp(shot("gl54.airburst", true), 23));
        near(BURST / 2, hp(shot("gl54.airburst", false), 11.5));
        // the Tesla Cannon's bolt: a blast by its shape, weaker with the distance to its owner
        Told tesla = shot("tesla_cannon.capacitor", true);
        near(22.99, hp(tesla, 35));
        blocks = 500;
        near(22.99 * 0.3, hp(tesla, 35));
        blocks = 0;
        // the infrared one's bolt to the next target
        near(24.6199, hp(shot("tesla_cannon.capacitor_ir", false), 28));
        assertEquals(0, hp(shot("congolake.g40_he", false), 35), "its hit is in its blast");
    }

    /** however many of a grenade's fragments meet a person, together they are its line, and each burst for itself */
    @Test
    void aBurstTakesNoMoreThanItsLine() {
        Told fragment = shot("gl54.airburst", false);
        double[] sum = {0, 0};
        Runnable burst = () -> {
            for (int i = 0; i < 156; i++) sum[0] += hp(fragment, 1.25);
        };
        HurtBurst.of(burst);
        near(BURST, sum[0]);
        HurtBurst.of(burst);
        near(BURST * 2, sum[0]);
        // few of them: only what they bring
        HurtBurst.of(() -> {
            for (int i = 0; i < 10; i++) sum[1] += hp(fragment, 1.25);
        });
        near(BURST * 12.5 / 23, sum[1]);
        // in armour the whole line in that armour, and no other gun's is held
        worn.put(target, ntm("t51", true));
        double whole = hp(fragment, 23);
        sum[0] = 0;
        HurtBurst.of(burst);
        near(whole, sum[0]);
        worn.clear();
        HurtBurst.of(() -> near(4.79869 * 2, hp(shot("g3.r556_ap", false), 12.5)));
    }

    /** the Shredder's beam and the shells it lets out: together no more of one person than the line, whatever each brings */
    @Test
    void aShotOfTheShredderTakesNoMoreThanItsLine() {
        Told hit = shot("autoshotgun_shredder.g12_magnum", false);
        Object beam = new Object(), other = new Object();
        Object[] shells = {new Object(), new Object(), new Object(), new Object()};
        for (Object shell : shells) HurtBurst.sheds(beam, shell);
        double sum = 0;
        round = beam;
        sum += hp(hit, 50);
        near(17.834, sum);
        for (Object shell : shells) {
            round = shell;
            sum += hp(hit, 50);
        }
        near(35.668, sum);
        // the shell's own blast is of the same shot, and another person has a line of their own
        assertEquals(0, hp(shot("autoshotgun_shredder.g12_magnum", true), 50));
        near(17.834, rule.health(body(0), hit, 50, Part.BODY, null));
        // the next shot is a line again
        round = other;
        near(35.668, hp(hit, 200));
        // a hit in the head is worth more than the line is, as of any gun
        round = new Object();
        near(35.668 * N.part(Part.HEAD), hp(hit, 100, Part.HEAD, null));
        assertEquals(0, hp(hit, 100, Part.HEAD, null));
        // no other gun's shot is held
        near(4.79869 * 4, hp(shot("g3.r556_ap", false), 12.5) + hp(shot("g3.r556_ap", false), 12.5));
    }

    /** the cover's share that NTM's damage does not tell: of a blast's line and of a nameless one, as linear as the line is */
    @Test
    void aBlastBehindCoverTakesItsShare() {
        Told blast = shot("panzerschreck.rocket_heat", true);
        double open = hp(blast, 12.5), nobodys = hp(world("minecraft:explosion"), 10);
        uncovered = 0.4;
        near(open * 0.4, hp(blast, 12.5));
        near(nobodys * 0.4, hp(world("minecraft:explosion"), 10));
        uncovered = 0;
        assertEquals(0, hp(blast, 12.5));
    }

    private boolean shocks(Object hurt, Strike strike) {
        return rule.what(hurt, strike).shocks();
    }

    @Test
    void aTurretKnowsNoPartsAndNoDistance() {
        Told sentry = new Told("hbm:physical", 0, false, "turret_sentry.p9_ap", true, null, null, null, null, null, null);
        blocks = 500;
        near(6.71724, hp(sentry, 6.25, Part.HEAD, null));
    }

    @Test
    void theMaxwellAndTheFritzHaveAMost() {
        for (String turret : new String[] {"maxwell", "fritz"}) {
            Told beam = new Told("hbm:microwave", 0, false, "turret_" + turret + ".-", true, null, null, null, null, null, null);
            double full = N.turret(turret, "-", null).hit().ntm(), most = hp(beam, full);
            assertTrue(most > 0, turret);
            near(most, hp(beam, full * 27));
            assertTrue(hp(beam, full / 10) < most / 5, turret + " with a tenth");
        }
    }

    @Test
    void aBlow() {
        Told desh = blow("minecraft:player_attack", "desh_sword");
        near(15.5884, hp(desh, 13.5));
        // Sharpness, Strength and a critical together
        near(15.5884 * 1.2, hp(desh, 40));
        near(15.5884 * 1.1, hp(desh, 13.5 * 1.1));
        swing = 0;
        near(15.5884 * 0.2, hp(desh, 13.5 * 0.2));
        swing = 0.5;
        near(15.5884 * 0.4, hp(desh, 13.5 * 0.4));
        near(15.5884 * 0.4 * 1.2, hp(desh, 40));
        swing = 1;
        near(0.999166, hp(blow("minecraft:player_attack", "air"), 1));
        // a mace's fall is in the table: two blows at the most
        near(30.9606, hp(blow("minecraft:mace_smash", "mace"), 6));
        near(30.9606 * 2, hp(blow("minecraft:mace_smash", "mace"), 90));
        assertEquals(0, hp(blow("hbm:health_drain", "vampire"), 10), "NTM's second hurt of the same blow");
    }

    @Test
    void aGrenadeAndAMine() {
        Told he = new Told("hbm:explosive", 0, true, null, false, null, "he", true, "player", "grenade", null);
        near(N.once("grenade_he", null).force().hp(), hp(he, 25));
        assertTrue(hp(he, 15) < hp(he, 20));
        Strike mine = new Strike(HurtWhat.once("mine_ap"), true);
        var ap = N.once("mine_ap", null);
        near(ap.force().hp(), hp(world("minecraft:explosion"), ap.force().ntm(), Part.BODY, mine));
    }

    /** the line of a thing with fragments is the blast and all of them together */
    @Test
    void aBlastAndItsFragments() {
        Told told = world("minecraft:explosion");
        double shrap = N.once("mine_shrap", null).force().hp();
        Strike blast = new Strike(HurtWhat.once("mine_shrap"), true), shard = new Strike(HurtWhat.once("mine_shrap").piece(), true);
        near(shrap / 3, hp(told, 7.5, Part.BODY, blast));
        near(shrap * 2 / 3, hp(world("hbm:shrapnel"), 15, Part.BODY, shard));
        double frag = N.once("grenade_frag", null).force().hp();
        near(frag * 25 / 35, hp(told, 25, Part.BODY, new Strike(HurtWhat.grenade("he", true), true)));
        near(frag * 10 / 35, hp(told, 10, Part.BODY, new Strike(HurtWhat.grenade("he", true).piece(), true)));
        near(N.once("grenade_he", null).force().hp(), hp(told, 25, Part.BODY, new Strike(HurtWhat.grenade("he", false), true)));
        near(N.once("grenade_wp", null).force().hp(), hp(told, 10, Part.BODY, new Strike(HurtWhat.grenade("wp", true), true)));
        // half of its own damage is the same place in the blast for one with fragments and one without
        double half = N.once("mine_shrap", null).blastShare(22.5 / 2);
        near(shrap / 3 * half, hp(told, 3.75, Part.BODY, blast));
    }

    @Test
    void aSyringeAndABurning() {
        near(12.4834, hp(blow("hbm:euthanized", "syringe_poison"), 30));
        // two seconds between the hurts of NTM's fire, half a second of the black one's
        near(2.4, hp(world("minecraft:on_fire"), 2, Part.BODY, new Strike(HurtWhat.burn("fire"), true, 2)));
        near(2, hp(world("minecraft:on_fire"), 10, Part.BODY, new Strike(HurtWhat.burn("black"), true, 0.5)));
    }

    @Test
    void aMob() {
        Told zombie = new Told("minecraft:mob_attack", 0, false, null, false, null, null, false, "zombie", "zombie", null);
        near(3, hp(zombie, 3));
        worn.put(target, suit("iron", "_chestplate", "_leggings", true, false));
        assertTrue(hp(zombie, 3) < 3 && hp(zombie, 3) >= 0.6);
        // the RAD Beast strikes from afar, with NTM's radiation: as a bullet, no blow of a hand
        Strike beast = new Strike(HurtWhat.mob("entity_radiation_blaze"), true);
        near(5.93, Math.round(hp(world("hbm:radiation"), 16, Part.BODY, beast) * 100) / 100.0);
        worn.put(target, ntm("t51", true));
        near(2.7, Math.round(hp(world("hbm:radiation"), 16, Part.BODY, beast) * 100) / 100.0);
        // a mob that goes off is a blast to the armour, whatever type NTM gives it
        double blast = hp(world("hbm:nuclear_blast"), 40, Part.BODY, new Strike(HurtWhat.mobBlast("entity_mob_nuclear_creeper"), true));
        near(hp(new Told("minecraft:explosion", 0, true, null, false, null, null, false, "entity_mob_nuclear_creeper", null, null), 40), blast);
    }

    @Test
    void theWorldAndOnesOwnFolly() {
        near(30, hp(world("minecraft:fall"), 30));
        pads = 0.5F;
        near(15, hp(world("minecraft:fall"), 30));
        near(4, hp(world("minecraft:lava"), 4));
        worn.put(target, ntm("t51", true));
        assertEquals(0, hp(world("minecraft:fall"), 30));
        double left = 1000 / (1 + N.set("t51", null).add(HurtKind.ALL));
        near(left, hp(world("hbm:tau_blast"), 1000));
        assertEquals(HurtWhat.Of.WORLD, HurtWhat.of(world("hbm:tau_blast").by(1000), null).of());
    }

    @Test
    void theApexSets() {
        Told folly = shot("amat_subtlety.bmg50_sm", false);
        var f = N.shot("amat_subtlety", "bmg50_sm", null).hit();
        worn.put(target, suit("dns", "_plate", "_legs", true, false));
        double ground = hp(folly, f.ntm());
        near(2.39, Math.round(ground * 100) / 100.0);
        worn.put(target, suit("dns", "_plate", "_legs", true, true));
        near(3.49, Math.round(hp(folly, f.ntm()) * 100) / 100.0);
        assertEquals(new HurtCapRule.Cap(8, 60), rule.own(target));
        worn.put(target, suit("dns", "_plate", "_legs", false, false));
        near(7.26, Math.round(hp(folly, f.ntm()) * 100) / 100.0);
        assertNull(rule.own(target), "without its charge");
        worn.put(target, suit("dns", "_plate", "_legs", true, false));
        shocked.add(target);
        near(5.34, Math.round(hp(folly, f.ntm()) * 100) / 100.0);
        assertNull(rule.own(target), "in a shock the common cap alone");
        shocked.clear();
        worn.remove(target);
        double bare = hp(folly, f.ntm());
        owned = true;
        near(bare, hp(folly, f.ntm()));
        worn.put(owner, suit("dns", "_plate", "_legs", true, false));
        near(bare * 1.5, hp(folly, f.ntm()));
        shocked.add(owner);
        near(bare, hp(folly, f.ntm()));
        shocked.clear();
        worn.put(owner, suit("dns", "_plate", "_legs", false, false));
        near(bare, hp(folly, f.ntm()));
    }

    @Test
    void whatShocks() {
        assertTrue(shocks(shot("tesla_cannon.capacitor", true), null));
        assertTrue(shocks(shot("n_i_4_n_i.ni4ni_arc", false), null));
        assertTrue(shocks(blow("minecraft:player_attack", "elec_sword"), null), "its blow is a blow, not a current");
        assertTrue(shocks(world("hbm:electric"), new Strike(HurtWhat.once("grenade_emp"), true)));
        assertFalse(shocks(world("hbm:electric"), new Strike(HurtWhat.once("back_tesla"), true)), "a coil on the back strikes all the time");
        assertFalse(shocks(world("hbm:electric"), null), "a fence");
        assertFalse(shocks(shot("g3.r556_ap", false), null));
        assertFalse(shocks(blow("minecraft:player_attack", "desh_sword"), null));
    }

    @Test
    void aDryElectricSwordStrikesWithoutAShock() {
        Told sword = blow("minecraft:player_attack", "elec_sword");
        var full = HurtDoorBase.enter(HurtDoorBase.Way.CAPPED, rule, target, sword, 13.5F, Part.BODY, null);
        dry = true;
        var empty = HurtDoorBase.enter(HurtDoorBase.Way.CAPPED, rule, target, sword, 13.5F, Part.BODY, null);
        assertTrue(full.mark().shocks);
        assertFalse(empty.mark().shocks);
        assertEquals(full.health(), empty.health(), "the blade is as sharp");
    }

    @Test
    void theMarkCarriesTheShock() {
        Told tesla = shot("tesla_cannon.capacitor", true);
        assertTrue(HurtDoorBase.enter(HurtDoorBase.Way.CAPPED, rule, target, tesla, 35F, Part.BODY, null).mark().shocks);
        assertFalse(HurtDoorBase.enter(HurtDoorBase.Way.CAPPED, rule, target, tesla, 0F, Part.BODY, null).mark().shocks, "it took nothing");
        assertFalse(HurtDoorBase.enter(HurtDoorBase.Way.CAPPED, rule, target, shot("g3.r556_ap", false), 9F, Part.BODY, null).mark().shocks);
        rule.struck(target, true, false);
        assertEquals(List.of("true false"), struck);
    }

    @Test
    void whatNoLineKnowsIsTheNearestAndIsWrittenDown() {
        Told odd = new Told("othermod:ray", 0, false, null, false, null, null, true, "player", "ray", "othermod_gun");
        double got = hp(odd, 12);
        assertTrue(got > 0 && got < 60, "" + got);
        Told gun = shot("no_such_gun.no_such_round", false);
        assertTrue(hp(gun, 12) > 0);
    }

    @Test
    void theSetByItsPieces() {
        assertEquals("t51", HurtNumbers.setName("t51_plate"));
        assertEquals("iron", HurtNumbers.setName("iron_chestplate"));
        assertEquals("iron", HurtNumbers.setName("iron_leggings"));
        assertEquals("hazmat_red", HurtNumbers.setName("hazmat_plate_red"));
        assertEquals("hazmat_paa", HurtNumbers.setName("hazmat_paa_legs"));
        assertEquals("bj", HurtNumbers.setName("bj_plate_jetpack"));
        assertNull(HurtNumbers.setName("gas_mask_m65"));
        Piece iron = new Piece("iron_helmet", new Guard(15, 0, 0, 0));
        assertEquals("BARE", HurtDoorRule.set(N, Worn.NOTHING) == HurtNumbers.BARE ? "BARE" : HurtDoorRule.set(N, Worn.NOTHING).toString());
        var one = HurtDoorRule.set(N, new Worn(iron, null, null, null, false, true, false, 0, 0, 0, 0, List.of()));
        assertNotNull(one);
        assertTrue(one.add(HurtKind.BULLET) > 0 && one.add(HurtKind.BULLET) < N.set("iron", null).add(HurtKind.BULLET));
    }
}
