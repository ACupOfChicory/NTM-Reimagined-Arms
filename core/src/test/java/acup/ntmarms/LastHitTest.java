package acup.ntmarms;

import static acup.ntmarms.SchemeFakes.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.ntmarms.host.Body;
import acup.ntmarms.host.FinalShots;

/**
 * Shots to a kill in the game's floats against the exact ones, on every pair, launcher's round and set there is, hits on
 * the body: never fewer, and one more only where a kill takes hundreds.
 */
class LastHitTest {
    private static final Body PLAYER = body(true), SHOOTER = body(true);
    /** the healths a player and a mob may have: the hit is a share of them */
    private static final float[] HEALTHS = {20F, 24F, 30F, 40F, 100F, 200F};
    /** euphemium's longest kills: what floats lose over so many shots is above {@link BalanceFinalBase#LAST_HIT} */
    private static final int LONG = 300;

    private ServerSettings.Snapshot remote;

    @BeforeEach
    void ours() {
        remote = ServerSettings.remote();
        balance(true);
    }

    @AfterEach
    void back() {
        ServerSettings.useRemote(remote);
    }

    /** a cell of evenly many shots: a projectile's damage exact and as the mod deals it, the projectiles of a shot, the set's pool */
    private record Cell(String name, String set, double exact, float dealt, int projectiles, double pool) {
    }

    private static Map<String, BalanceFinalRule.Armor> sets() {
        Map<String, BalanceFinalRule.Armor> sets = new TreeMap<>(BalanceFinalBase.state().sets());
        sets.put("none", BalanceFinalRule.MODEL_SETS.get("none"));
        return sets;
    }

    private static List<Cell> pairs() {
        var s = BalanceFinalBase.state();
        List<Cell> cells = new ArrayList<>();
        for (var pr : s.pairs().values()) for (var set : sets().entrySet()) {
            if (FlamerRule.flamer(pr.gun())) continue;
            var armor = set.getValue();
            double click = BalanceFinalRule.clickDamage(pr, armor, s.sets().get("fau"), s.refs(), s.params());
            cells.add(new Cell(pr.id(), set.getKey(), click / pr.projectiles(), new BalanceFinalBase.Hit(pr, armor, click).projectile(),
                    (int) Math.round(pr.projectiles()), armor.pool()));
        }
        return cells;
    }

    private static boolean fits(String launcher, String round) {
        boolean grenade = round.startsWith("g40"), rocket = round.startsWith("rocket"), micro = round.equals("rocket_micro");
        return switch (launcher) {
            case "congolake", "mk108" -> grenade;
            case "fliegerfaust" -> micro;
            case "gl54" -> !grenade && !rocket;
            default -> rocket && !micro;
        };
    }

    /** the launchers' rounds that struck, by the blast's own way through the mod */
    private static List<Cell> blasts() {
        var s = BalanceFinalBase.state();
        var r = s.blast();
        List<Cell> cells = new ArrayList<>();
        for (var l : r.launchers().entrySet()) for (var round : r.rounds().entrySet()) {
            if (!fits(l.getKey(), round.getKey())) continue;
            double tier = BalanceBlastRule.pairTier(l.getValue(), round.getValue(), r.cap());
            for (var set : sets().entrySet()) {
                var armor = set.getValue();
                double near = BalanceBlastRule.nearLauncher(l.getValue(), BalanceBlastRule.target(tier, armor, s.params(), r));
                double exact = BalanceBlastRule.share(near, r.hits().direct()) * (BalanceFinalRule.HP + armor.pool());
                cells.add(new Cell(l.getKey() + "." + round.getKey(), set.getKey(), exact, blast(l.getKey(), round.getKey(), set.getKey()), 1, armor.pool()));
            }
        }
        return cells;
    }

    private static float blast(String gun, String ammo, String set) {
        FinalShots base = shots(set), reads = fake(FinalShots.class, (p, m, a) -> switch (m.getName()) {
            case "gunName" -> gun;
            case "ammoName" -> ammo;
            case "loadedAmmo", "countShot" -> null;
            case "time" -> 0L;
            default -> m.invoke(base, a);
        });
        Shot shot = new Shot(10F);
        BalanceFinalBase.fired(shot, SHOOTER, new Object(), new Object(), reads, BalanceFinalBase::on);
        float[] took = {Float.NaN};
        BalanceFinalBase.blastAt(new Object(), shot, PLAYER, true, true, () -> {
            took[0] = BalanceFinalBase.damage(PLAYER, new Hurt("hbm:explosive", "EXPL", false), reads, BalanceFinalBase::on, NOW);
            return true;
        }, reads, BalanceFinalBase::on, NOW);
        return took[0];
    }

    /** the exact shots: the hit that empties the pool is called off, with the rest of its shot */
    private static int exact(Cell c) {
        double click = c.exact() * c.projectiles();
        // (the last bits of a double are not a shot either)
        int pool = c.pool() > 0 ? (int) Math.ceil(c.pool() / c.exact() - 1e-7) : 0;
        int pools = (pool + c.projectiles() - 1) / c.projectiles();
        return pools + (int) Math.ceil(BalanceFinalRule.HP / click - 1e-7);
    }

    /** the same as the game counts: the pool and the health are floats, and so is each hit */
    private static int game(Cell c, float dealt, float health) {
        float pool = (float) c.pool(), hp = health, hit = dealt * health / (float) BalanceFinalRule.HP;
        for (int shots = 1; ; shots++) {
            boolean pooled = pool > 0F;
            for (int i = 0; i < c.projectiles(); i++) {
                if (pooled) pool = Math.max(0F, pool - dealt);
                else if ((hp -= hit) <= 0F) return shots;
            }
        }
    }

    private static List<Cell> all() {
        List<Cell> all = pairs();
        all.addAll(blasts());
        return all;
    }

    @Test
    void killsWithTheTablesLastShot() {
        var cells = all();
        assertTrue(cells.size() > 5000, "cells: " + cells.size());
        List<String> fewer = new ArrayList<>(), more = new ArrayList<>();
        for (var c : cells) for (float health : HEALTHS) {
            int want = exact(c), got = game(c, c.dealt(), health);
            String at = c.name() + " on " + c.set() + ", " + health + " HP: " + got + " for " + want;
            if (got < want) fewer.add(at);
            if (got > want && !(c.set().equals("euphemium") && want > LONG && got == want + 1)) more.add(at);
        }
        assertEquals(List.of(), fewer);
        assertEquals(List.of(), more);
    }

    /** the game's own check (SchemeCheck) shoots by this table */
    @Test
    void theGamesCasesAreTheTables() {
        Map<String, Cell> cells = new TreeMap<>();
        for (var c : all()) cells.put(c.name() + " " + c.set(), c);
        for (var row : table("last-hits.tsv")) {
            var c = cells.get(row.get("gun") + "." + row.get("ammo") + " " + row.get("set"));
            assertNotNull(c, row.toString());
            // a mob has no pool, and the set's armour is the same
            assertEquals(Integer.parseInt(row.get("shots")), exact(c), row.toString());
            assertEquals(1, c.projectiles(), row.toString());
            assertTrue(row.get("who").equals("player") || c.pool() == 0, row.toString());
        }
    }

    // the last shot but one leaves the target alive with what a shot of the table's leaves, not with a hair
    @Test
    void theRuleIsNoShotsWorth() {
        for (var c : all()) {
            assertEquals(c.exact(), c.dealt(), c.exact() * 2.1e-5, c.name() + " on " + c.set());
            assertTrue(c.dealt() > c.exact(), c.name() + " on " + c.set());
        }
    }

    // a flamer's kill is its stream's and its burning's: neither has any of it
    @Test
    void theFlamersAreAsTheyWere() {
        var s = BalanceFinalBase.state();
        int seen = 0;
        for (var pr : s.pairs().values()) {
            if (!FlamerRule.flamer(pr.gun())) continue;
            double q = FlamerRule.click(pr, BalanceFinalRule.MODEL_SETS.get("none"), s.sets().get("fau"), 0, s.params()) / pr.projectiles();
            int fuel = FlamerRule.fuelOf(pr.ammo());
            for (var armor : sets().values()) for (double click : new double[] {q, 20.0 / 3, 0.1})
                assertEquals((float) (click / pr.projectiles()), new BalanceFinalBase.Hit(pr, armor, click).projectile(), 0F, pr.id());
            double[] burn = BalanceFinalBase.flamerBurnOf(PLAYER, pr.id(), shots("none"), BalanceFinalBase::on, NOW);
            assertNotNull(burn, pr.id());
            double[] shares = FlamerRule.SHARES[fuel];
            assertEquals(q * (shares[1] + shares[2]), burn[0] * burn[1], q * 1e-9, pr.id());
            seen++;
        }
        assertTrue(seen > 0);
    }
}
