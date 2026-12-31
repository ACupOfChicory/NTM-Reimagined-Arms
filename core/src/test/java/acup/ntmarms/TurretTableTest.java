package acup.ntmarms;

import static acup.ntmarms.SchemeFakes.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.host.Body;
import acup.ntmarms.host.ExplosiveShots;
import acup.ntmarms.host.FinalShots;

/**
 * NTM's turrets on players against the whole table of them (turrets.tsv: each turret, ammo and set): a shot from where
 * the turret fires it through the balance's armour and the pools, shot after shot until the player is dead.
 */
class TurretTableTest {
    private static final Body PLAYER = body(true), MOB = body(false);

    private ServerSettings.Snapshot remote;

    @BeforeEach
    void ours() {
        remote = ServerSettings.remote();
        balance(true);
    }

    @AfterEach
    void back() {
        FlamerScheme.forget(PLAYER);
        ServerSettings.useRemote(remote);
    }

    /** a row's turret and ammo as the game has them, NTM's damage, type and ticks between shots, the share that hits */
    private record Gun(TurretRule.Round round, float raw, String type, int delay, double p, int mag, int reload) {
    }

    private static final Map<String, Gun> GUNS = new HashMap<>();

    private static void gun(String row, String turret, String ammo, double raw, String type, int delay, double p) {
        GUNS.put(row, new Gun(TurretRule.of(turret, ammo), (float) raw, type, delay, p, 0, 0));
    }

    static {
        String phys = "hbm:physical", expl = "hbm:explosive";
        for (var e : Map.of("SP", 1.0, "FMJ", 0.8, "JHP", 1.5, "AP", 1.25, "DU", 1.5).entrySet()) {
            String a = e.getKey().toLowerCase();
            double k = e.getValue();
            if (!a.equals("du")) {
                gun("Sentry|9 мм " + e.getKey(), TurretRule.SENTRY, "p9_" + a, 5 * k, phys, 10, 1);
                gun("Friendly|5,56 " + e.getKey(), TurretRule.FRIENDLY, "r556_" + a, 10 * k, phys, 5, 1);
            }
            gun("Chekhov|.50 " + e.getKey(), TurretRule.CHEKHOV, "bmg50_" + a, 10 * k, phys, 2, 1);
        }
        gun("Sentry битый|9 мм FMJ, раз в 1 с", TurretRule.SENTRY_DAMAGED, "p9_fmj", 4, phys, 20, 1);
        gun("Jeremy|240 мм APFSDS-T", TurretRule.JEREMY, "shell_apfsds_t", 100, phys, 40, 1);
        gun("Jeremy|240 мм APFSDS-DU", TurretRule.JEREMY, "shell_apfsds_du", 125, phys, 40, 1);
        gun("Jeremy|240 мм фугас", TurretRule.JEREMY, "shell", 50, expl, 40, 1);
        gun("Jeremy|240 мм мощный фугас", TurretRule.JEREMY, "shell_explosive", 75, expl, 40, 1);
        gun("Howard|20 мм DGK", TurretRule.HOWARD, "dgk", 2.5, "hbm:shrapnel", 2, 0.5);
        gun("Howard битый|без патронов", TurretRule.HOWARD_DAMAGED, "none", 2.5, "hbm:shrapnel", 4, 0.25);
        for (var e : Map.of("HE", "he", "HEAT", "heat", "DEMO", "demo", "INC", "inc", "с фосфором", "phosphorus").entrySet())
            GUNS.put("Richard|ракета " + e.getKey(), new Gun(TurretRule.of(TurretRule.RICHARD, "rocket_" + e.getValue()), 22.5F, expl, 10, 1, 17, 100));
        gun("Fritz|дизель", TurretRule.FRITZ, "flame_diesel", 1.1, "hbm:fire", 1, 1);
        gun("Fritz|balefire", TurretRule.FRITZ, "flame_balefire", 20, "hbm:fire", 1, 1);
        gun("Tauon|уран", TurretRule.TAUON, "tau_uranium", 35, "hbm:electricity", 5, 1);
        GUNS.put("Maxwell|без улучшений", new Gun(TurretRule.maxwell(0, 0), 0.25F, "hbm:microwave", 1, 1, 0, 0));
        GUNS.put("Maxwell|9 × скорость III", new Gun(TurretRule.maxwell(27, 0), 7F, "hbm:microwave", 1, 1, 0, 0));
        GUNS.put("Maxwell|9 × разгон III", new Gun(TurretRule.maxwell(0, 27), 67.75F, "hbm:microwave", 1, 1, 0, 0));
    }

    private static Hurt source(Gun g) {
        String cat = switch (g.type()) {
            case "hbm:explosive" -> "EXPL";
            case "hbm:fire" -> "FIRE";
            case "hbm:electricity", "hbm:microwave" -> "EN";
            default -> "PHYS";
        };
        return new Hurt(g.type(), cat, cat.equals("EN"));
    }

    // NTM's number where the balance leaves a hit alone
    private static final float NTM = 3.21F;

    /** one shot of the turret on {@code body}: what it takes of the health, and (a player's with a pool) of the pool */
    private static float[] shoot(Gun g, Body body, String set, float left) {
        var reads = shots(set);
        Shot shot = new Shot(g.raw());
        Hurt source = source(g);
        var round = g.round();
        if (round.kind() == TurretRule.Kind.BEAM || g.type().equals("hbm:shrapnel")) {
            // MixinBalanceTurretBeam: on players alone, with our balance on
            if (body.player() && BalanceFinalBase.on()) BalanceFinalBase.turretBeam(round, source);
            BalanceFinalBase.beamLeft(source, left);
        } else {
            BalanceFinalBase.turretFired(shot, round.pair().gun(), round.pair().ammo(), reads);
            shot.damage *= left;
            if (round.kind() != TurretRule.Kind.BLAST) {
                BalanceFinalBase.turretSource(shot, source);
                if (!body.player()) BalanceFinalBase.turretNotPlayer(source);
            }
        }
        java.util.function.Supplier<float[]> hurt = () -> {
            float hp = health(body, set, source, g.raw() * left, NTM);
            return new float[] {hp, body.player() ? BalanceFinalBase.drain(body, source, reads, BalanceFinalBase::on, NOW) : Float.NaN};
        };
        if (round.kind() != TurretRule.Kind.BLAST) return hurt.get();
        float[][] out = new float[1][];
        BalanceFinalBase.blastAt(new Object(), shot, body, true, true, () -> {
            out[0] = hurt.get();
            return true;
        }, reads, BalanceFinalBase::on, NOW);
        return out[0];
    }

    /** what one of the turret's bullets leaves burning on {@code body}: {HP a tick, life ticks}, or null */
    private static double[] burn(Gun g, Body body, String set) {
        Shot shot = new Shot(g.raw());
        BalanceFinalBase.turretFired(shot, g.round().pair().gun(), g.round().pair().ammo(), shots(set));
        return BalanceFinalBase.flamerBurn(body, shot, shots(set), BalanceFinalBase::on, NOW);
    }

    /** the seconds the turret takes to kill the player in {@code set}, its hits' share counted, and the first hit's HP */
    private static double[] kill(Gun g, String set) {
        double need = 20 + BalanceFinalBase.state().sets().getOrDefault(set, BalanceFinalRule.MODEL_SETS.get("none")).pool();
        boolean flame = g.round().kind() == TurretRule.Kind.FLAME;
        double done = 0, first = 0;
        long shots = 0, next = 0;
        FlamerScheme.forget(PLAYER);
        for (long t = 0; t < 72_000; t++) {
            if (flame) {
                var hurt = FlamerScheme.tick(PLAYER, true, true, true, need - done, t);
                if (hurt != null) done += hurt.hp();
            }
            if (t == next) {
                float[] hit = shoot(g, PLAYER, set, 1F);
                assertEquals(hit[0], hit[1], 1e-5F, "the pool takes what the health does");
                done += hit[0] * g.p();
                if (shots++ == 0) first = hit[0];
                if (flame) {
                    // by the turret's bullet, as the game asks (FlamerHits.impact)
                    double[] burn = burn(g, PLAYER, set);
                    FlamerScheme.hit(PLAYER, g.round().id(), -1, burn[0], (int) burn[1], t);
                }
                next += g.delay() + (g.mag() > 0 && shots % g.mag() == 0 ? g.reload() : 0);
            }
            // (a float's HP a hit)
            if (done >= need * (1 - 1e-6)) return new double[] {Math.max(shots > 1 ? 0.7 : 0, t / 20.0), first};
        }
        return new double[] {Double.POSITIVE_INFINITY, first};
    }

    @Test
    void everyTurretKillsInTheTablesTime() {
        int rows = 0;
        for (var row : table("turrets.tsv")) {
            String at = row.get("turret") + "|" + row.get("ammo"), set = row.get("set");
            Gun g = GUNS.get(at);
            assertNotNull(g, at);
            assertEquals(Double.parseDouble(row.get("tier")), g.round().pair().tier(), at);
            double ttk = Double.parseDouble(row.get("our_ttk")), hit = Double.parseDouble(row.get("our_hit"));
            double[] is = kill(g, set);
            boolean flame = g.round().kind() == TurretRule.Kind.FLAME;
            // Howard's hits are chance's: the time in the table is by whole shots
            assertEquals(ttk, is[0], flame ? Math.max(0.1, ttk * 0.01) : 0.0051, at + " on " + set);
            // the flame's hit in the table counts a hand flamer's misses and reloads, the turret has none (the time is the table's)
            if (!flame) assertEquals(hit * BalanceFinalBase.LAST_HIT, is[1], 6e-5, at + " on " + set + ", a hit");
            rows++;
        }
        assertEquals(248, rows);
        assertEquals(31, GUNS.size());
    }

    @Test
    void theTableIsAllTheTurretsRounds() {
        Set<String> tested = new java.util.TreeSet<>();
        GUNS.values().forEach(g -> tested.add(g.round().id()));
        tested.removeIf(id -> id.startsWith(TurretRule.MAXWELL));
        assertEquals(new java.util.TreeSet<>(TurretRule.rounds().keySet()), tested);
        // the nuclear shell is not here: NTM's
        assertNull(TurretRule.of(TurretRule.JEREMY, "shell_w9"));
    }

    @Test
    void aShotTakesWhatIsLeftOfIt() {
        for (String at : new String[] {"Chekhov|.50 AP", "Tauon|уран", "Howard|20 мм DGK", "Fritz|дизель"})
            for (String set : new String[] {"none", "hev"})
                assertEquals(shoot(GUNS.get(at), PLAYER, set, 1F)[0] * 0.4F, shoot(GUNS.get(at), PLAYER, set, 0.4F)[0], 1e-5F, at + " on " + set);
    }

    /** what a mob wears: nothing, the plate and boots of a set alone, all of it */
    private enum Worn { BARE, PARTLY, WHOLE }

    /** what is left of a hit of {@code amount} on the mob NTM's armour leaves {@code ntm} of, {@code reads} the game's */
    private static float onMob(Hurt source, String set, Worn worn, float amount, float ntm, FinalShots reads) {
        return BalanceArmorBase.applyOf(MOB, source, amount, 0F, 0F, ntm, HURTS, reads, NOW, CAP, BalanceFinalBase::on, wears(set, worn));
    }

    private static java.util.function.BiFunction<Body, Integer, String> wears(String set, Worn worn) {
        return (b, slot) -> worn == Worn.WHOLE || worn == Worn.PARTLY && slot % 2 == 1 ? set : null;
    }

    /** {@code then} while {@code bullet}'s impact is under way */
    private static void during(Object bullet, Runnable then) {
        ExplosiveShots server = fake(ExplosiveShots.class, (p, m, a) -> switch (m.getName()) {
            case "client" -> false;
            default -> throw new AssertionError(m.getName());
        });
        ExplosiveDamageBase.impact((b, h) -> then.run(), bullet, null, false, server, null);
    }

    @Test
    void aMobTakesNtmsNumberFromEveryTurret() {
        // NTM's number is what its own code hands the balance: whatever it is, it comes through untouched
        // (SchemeCheck holds the whole hit against NTM's in the game)
        for (var e : GUNS.entrySet()) for (String set : new String[] {"steel", "t51", "hev", "security", "bj", "rpa"}) for (Worn worn : Worn.values())
            for (float ntm : new float[] {0F, 0.37F, 2.55F, 83.3F}) {
                Gun g = e.getValue();
                var round = g.round();
                Shot shot = new Shot(g.raw());
                Hurt source = source(g);
                FinalShots reads = shots(set);
                Runnable hit = () -> {
                    String at = e.getKey() + " on a mob, " + set + " " + worn;
                    assertEquals(ntm, onMob(source, set, worn, g.raw(), ntm, reads), 0F, at);
                    // nor does NTM's early check see an armour of ours, nor the mob lose the armour of its own
                    assertFalse(BalanceArmorBase.coversOf(MOB, source, HURTS, reads, NOW, BalanceFinalBase::on, wears(set, worn)), at);
                    assertTrue(BalanceFinalBase.turretOnMob(MOB, source), at);
                    assertFalse(BalanceFinalBase.turretOnMob(PLAYER, source), at);
                };
                if (round.kind() == TurretRule.Kind.BEAM || g.type().equals("hbm:shrapnel")) {
                    BalanceFinalBase.turretBeamOnMob(source);
                    hit.run();
                    continue;
                }
                BalanceFinalBase.turretFired(shot, round.pair().gun(), round.pair().ammo(), reads);
                if (round.kind() == TurretRule.Kind.BLAST) during(shot, hit);
                else {
                    BalanceFinalBase.turretSource(shot, source);
                    BalanceFinalBase.turretNotPlayer(source);
                    hit.run();
                }
            }
    }

    @Test
    void aShotOfNoTurretStillMeetsOurArmour() {
        Hurt nobodys = new Hurt("hbm:physical", "PHYS", false);
        assertNotEquals(NTM, onMob(nobodys, "t51", Worn.WHOLE, 100F, NTM, shots("t51")), "a like bullet of nobody's");
        assertTrue(BalanceArmorBase.coversOf(MOB, nobodys, HURTS, shots("t51"), NOW, BalanceFinalBase::on, wears("t51", Worn.WHOLE)));
        assertEquals(NTM, onMob(nobodys, "t51", Worn.BARE, 100F, NTM, shots("t51")), 0F);
    }

    @Test
    void aTurretsRoundOfNoTableIsNtmsOnAMobToo() {
        // the nuclear shell, a round NTM adds
        Shot shot = new Shot(100F);
        Hurt source = new Hurt("hbm:physical", "PHYS", false);
        BalanceFinalBase.turretFired(shot, TurretRule.JEREMY, "shell_w9", shots("t51"));
        BalanceFinalBase.turretSource(shot, source);
        assertEquals(NTM, onMob(source, "t51", Worn.WHOLE, 100F, NTM, shots("t51")), 0F);
    }

    @Test
    void whatAnArtilleryShellHurtsIsNtmsWhileItGoesOff() {
        Hurt blast = new Hurt("minecraft:explosion", "EXPL", false);
        float before = onMob(blast, "t51", Worn.WHOLE, 60F, NTM, shots("t51"));
        assertNotEquals(NTM, before);
        assertThrows(IllegalStateException.class, () -> BalanceFinalBase.turretShell(() -> {
            // a cluster's shell in its shell
            BalanceFinalBase.turretShell(() -> { });
            assertEquals(NTM, onMob(blast, "t51", Worn.WHOLE, 60F, NTM, shots("t51")), 0F);
            assertFalse(BalanceFinalBase.turretOnMob(PLAYER, blast));
            throw new IllegalStateException();
        }));
        assertEquals(before, onMob(blast, "t51", Worn.WHOLE, 60F, NTM, shots("t51")), 0F, "over with the impact");
    }

    @Test
    void theFritzsFireOnAMobIsNtms() {
        assertNull(burn(GUNS.get("Fritz|дизель"), MOB, "hev"));
        var reads = shots("hev");
        String puddle = "flamer.flame_diesel";
        // lit by nobody: the turret's; by a shooter: the hand flamer's
        assertEquals(0, BalanceFinalBase.flamerStanding(MOB, puddle, -1, reads, BalanceFinalBase::on, NOW));
        assertTrue(BalanceFinalBase.flamerStanding(MOB, puddle, 7, reads, BalanceFinalBase::on, NOW) > 0);
        assertEquals(BalanceFinalBase.flamerStanding(PLAYER, puddle, 7, reads, BalanceFinalBase::on, NOW),
                BalanceFinalBase.flamerStanding(PLAYER, puddle, -1, reads, BalanceFinalBase::on, NOW));
    }

    @Test
    void withNtmsBalanceEveryShotIsNtms() {
        for (var e : GUNS.entrySet()) for (String set : new String[] {"none", "hev", "fau"}) {
            Gun g = e.getValue();
            balance(true);
            float ours = shoot(g, PLAYER, set, 1F)[0];
            assertNotEquals(NTM, ours, e.getKey());
            balance(false);
            float[] ntm = shoot(g, PLAYER, set, 1F);
            assertEquals(NTM, ntm[0], 0F, e.getKey() + " on " + set);
            assertTrue(Float.isNaN(ntm[1]), e.getKey());
            // a shot in flight as the balance is turned on again
            balance(true);
            assertEquals(ours, shoot(g, PLAYER, set, 1F)[0], 0F, e.getKey() + " on " + set);
        }
    }

    @Test
    void aRocketsOwnHitIsInItsBlast() {
        // HEAT: NTM hurts the one struck again beside the blast, by a source of the bullet's
        Gun heat = GUNS.get("Richard|ракета HEAT");
        Shot shot = new Shot(15F);
        BalanceFinalBase.turretFired(shot, TurretRule.RICHARD, "rocket_heat", shots("hev"));
        Hurt again = source(heat);
        BalanceFinalBase.turretSource(shot, again);
        assertEquals(0F, health(PLAYER, "hev", again, 45F, NTM), 0F);
    }

    @Test
    void thePoolIsTakenFromOnce() {
        // NTM's hurt past the cooldown hurts twice when the first is called off, and the pool calls it off
        Hurt source = source(GUNS.get("Maxwell|без улучшений"));
        BalanceFinalBase.turretBeam(TurretRule.maxwell(0, 0), source);
        var reads = shots("dns");
        assertTrue(BalanceFinalBase.drain(PLAYER, source, reads, BalanceFinalBase::on, NOW) > 0);
        assertEquals(0F, BalanceFinalBase.drain(PLAYER, source, reads, BalanceFinalBase::on, NOW), 0F);
    }

    @Test
    void aSourceMadeOfTheHitsIsTheSameHit() {
        // NTM 1.0.5 hurts by a new source made of the bullet's, or of the beam's with what is left of it
        Gun sentry = GUNS.get("Sentry|9 мм FMJ"), maxwell = GUNS.get("Maxwell|без улучшений");
        var reads = shots("dns");
        Shot shot = new Shot(sentry.raw());
        BalanceFinalBase.turretFired(shot, TurretRule.SENTRY, "p9_fmj", reads);
        Hurt bullet = source(sentry), beam = source(maxwell), madeOfBullet = source(sentry), madeOfBeam = source(maxwell);
        BalanceFinalBase.turretSource(shot, bullet);
        BalanceFinalBase.turretBeam(TurretRule.maxwell(0, 0), beam);
        BalanceFinalBase.beamLeft(beam, 0.5F);
        assertNotEquals(shoot(sentry, PLAYER, "hev", 1F)[0], health(PLAYER, "hev", madeOfBullet, sentry.raw(), NTM), "nothing is known of it yet");
        BalanceFinalBase.turretCarry(bullet, madeOfBullet);
        BalanceFinalBase.turretCarry(beam, madeOfBeam);
        assertEquals(shoot(sentry, PLAYER, "hev", 1F)[0], health(PLAYER, "hev", madeOfBullet, sentry.raw(), NTM), 0F);
        assertEquals(shoot(maxwell, PLAYER, "hev", 0.5F)[0], health(PLAYER, "hev", madeOfBeam, maxwell.raw() * 0.5F, NTM), 0F);
        assertTrue(BalanceFinalBase.drain(PLAYER, beam, reads, BalanceFinalBase::on, NOW) > 0);
        assertEquals(0F, BalanceFinalBase.drain(PLAYER, madeOfBeam, reads, BalanceFinalBase::on, NOW), 0F, "one hit, one drain");
    }

    @Test
    void aSourceMadeOfTheHitsIsNtmsOnAMobToo() {
        // the Tauon's beam, whose damage type NTM 1.1.0 changed, and a bullet of no round of the table
        Hurt beam = new Hurt("hbm:subatomic", "EN", false), madeOfBeam = new Hurt("hbm:subatomic", "EN", false);
        Hurt bullet = new Hurt("hbm:physical", "PHYS", false), madeOfBullet = new Hurt("hbm:physical", "PHYS", false);
        Shot shot = new Shot(100F);
        BalanceFinalBase.turretBeamOnMob(beam);
        BalanceFinalBase.turretFired(shot, TurretRule.JEREMY, "shell_w9", shots("t51"));
        BalanceFinalBase.turretSource(shot, bullet);
        for (Hurt[] h : new Hurt[][] {{beam, madeOfBeam}, {bullet, madeOfBullet}}) {
            assertNotEquals(NTM, onMob(h[1], "t51", Worn.WHOLE, 35F, NTM, shots("t51")), "nothing is known of it yet");
            BalanceFinalBase.turretCarry(h[0], h[1]);
            assertEquals(NTM, onMob(h[1], "t51", Worn.WHOLE, 35F, NTM, shots("t51")), 0F);
        }
    }

    @Test
    void aSourceMadeOfAnyOtherIsNoTurrets() {
        Hurt from = source(GUNS.get("Sentry|9 мм FMJ")), to = source(GUNS.get("Sentry|9 мм FMJ"));
        float before = health(PLAYER, "hev", to, 4F, NTM);
        BalanceFinalBase.turretCarry(from, to);
        BalanceFinalBase.turretCarry(null, to);
        BalanceFinalBase.turretCarry(from, null);
        assertEquals(before, health(PLAYER, "hev", to, 4F, NTM), 0F);
    }

    /** vanilla's armour (CombatRules) on what NTM's threshold and resistance left */
    private static double vanilla(double damage, double armor) {
        return damage * (1 - Math.max(armor / 5, Math.min(20, armor - damage / 2)) / 25);
    }

    /** NTM's own numbers of a run without the mod: a husk (2 points) in T-51's plate and boots (11), rounds of 0.1 and 0.15 */
    @Test
    void theRoundsPiercingIsOfTheSetsPointsToo() {
        int met = BalanceFinalBase.armorWhole(2, 11);
        assertEquals(13, met);
        assertEquals(10.1, vanilla(12.5, met * (1 - 0.15)), 1e-4);
        assertEquals(4.26875, vanilla(6.25, met * (1 - 0.15)), 1e-4);
        assertEquals(2.448, vanilla(4, met * (1 - 0.1)), 1e-4);
        assertEquals(6.8, vanilla(10, met), 1e-4);
        assertEquals(30, BalanceFinalBase.armorWhole(20, 26));
        assertEquals(4, BalanceFinalBase.armorWhole(2.5, 1.9));
    }
}
