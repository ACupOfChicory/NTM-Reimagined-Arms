package acup.gunfeel;

import static acup.gunfeel.SchemeFakes.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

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

    @Test
    void aMobTakesATurretsShotAsBefore() {
        for (var e : GUNS.entrySet()) {
            Gun g = e.getValue();
            // bare: NTM's; in a set: what the balance's armour made of a shot of nobody's (a blast, a bullet), NTM's (a beam, a flame)
            for (String set : new String[] {"none", "hev"}) {
                Hurt nobodys = source(g);
                float before = health(MOB, set, nobodys, g.raw(), NTM);
                assertEquals(before, shoot(g, MOB, set, 1F)[0], 1e-6F, e.getKey() + " on a mob, " + set);
            }
        }
        assertNull(burn(GUNS.get("Fritz|дизель"), MOB, "hev"));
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
    void aSourceMadeOfAnyOtherIsNoTurrets() {
        Hurt from = source(GUNS.get("Sentry|9 мм FMJ")), to = source(GUNS.get("Sentry|9 мм FMJ"));
        float before = health(PLAYER, "hev", to, 4F, NTM);
        BalanceFinalBase.turretCarry(from, to);
        BalanceFinalBase.turretCarry(null, to);
        BalanceFinalBase.turretCarry(from, null);
        assertEquals(before, health(PLAYER, "hev", to, 4F, NTM), 0F);
    }
}
