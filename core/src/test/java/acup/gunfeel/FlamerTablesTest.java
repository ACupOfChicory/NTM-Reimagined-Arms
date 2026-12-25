package acup.gunfeel;

import static acup.gunfeel.SchemeFakes.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;

/**
 * The flamethrowers against the whole of their two tables: the fires with no stream (flamer-puddles.tsv: a puddle, a lump)
 * and the streams (flamer-streams.tsv), which a fire under the target's feet must leave as they are.
 */
class FlamerTablesTest {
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

    private static BalanceFinalRule.Armor armor(String set) {
        return BalanceFinalBase.state().sets().getOrDefault(set, BalanceFinalRule.MODEL_SETS.get("none"));
    }

    private static double standing(Body body, String pair, String set) {
        return BalanceFinalBase.flamerStanding(body, pair, 7, shots(set), BalanceFinalBase::on, NOW);
    }

    // FlamerHits.burn's hurt: no projectile, NTM's fire, through the balance's armour
    private static double burnt(String set, FlamerScheme.Hurt hurt) {
        return hurt == null ? 0 : FlamerScheme.burnNow(PLAYER, () -> health(PLAYER, set, new Hurt("hbm:fire", "FIRE", false), (float) hurt.hp(), Float.NaN));
    }

    @Test
    void everyFireBurnsByTheTable() {
        int rows = 0;
        for (var row : table("flamer-puddles.tsv")) {
            String pair = row.get("gun") + "." + row.get("fuel"), set = row.get("set"), at = pair + " on " + set;
            double rate = standing(PLAYER, pair, set), need = 20 + armor(set).pool(), seconds = Double.parseDouble(row.get("our_s"));
            assertEquals(Double.parseDouble(row.get("our_hps")), rate * 20, 6e-5, at);
            // stood in until dead
            FlamerScheme.forget(PLAYER);
            double done = 0;
            long t = 0;
            for (; done < need * (1 - 1e-6); t++) {
                FlamerScheme.stand(PLAYER, pair, 7, rate, 60, t);
                done += burnt(set, FlamerScheme.tick(PLAYER, true, true, true, need - done, t + 1));
                assertTrue(t < 72_000, at);
            }
            assertEquals(seconds, t / 20.0, 0.0551, at);
            // a fire is ten times slower than the stream it is left of
            assertEquals(10 * Double.parseDouble(row.get("stream_s")), seconds, 0.0025 * seconds + 0.26, at);
            rows++;
        }
        assertEquals(72, rows);
    }

    /** the seconds a stream held on the player takes to kill (its hits' share P counted), a fire of its pair under it or not */
    private static double stream(String pair, String set, double rad, double fire) {
        String gun = pair.substring(0, pair.indexOf('.')), ammo = pair.substring(pair.indexOf('.') + 1);
        int fuel = FlamerRule.fuelOf(ammo);
        var g = FlamerRule.GUNS.get(gun);
        var pr = BalanceFinalBase.pairs().get(pair);
        double q = FlamerRule.click(pr, armor(set), armor("fau"), rad, BalanceFinalBase.state().params()), p = FlamerRule.P[fuel];
        double[] share = FlamerRule.SHARES[fuel];
        double need = 20 + armor(set).pool(), done = 0;
        FlamerScheme.forget(PLAYER);
        long shots = 0, next = 0;
        for (long t = 0; t <= 24_000; t++) {
            if (fire > 0) FlamerScheme.stand(PLAYER, pair, 7, fire, 60, t);
            if (t == next) {
                done += Math.min(FlamerRule.HEAD_MOST, q * share[0]) * p;
                FlamerScheme.hit(PLAYER, pair, 7, q * (share[1] + share[2] * Math.pow(10, -rad)) * p / FlamerRule.LIFE[fuel], FlamerRule.LIFE[fuel], t);
                shots++;
                next += g.delay() + (shots % g.mag() == 0 ? g.reload() : 0);
            }
            // (the table's model takes the last 1e-8 HP for rounding)
            var hurt = FlamerScheme.tick(PLAYER, true, true, true, need - done - 1e-8, t);
            if (hurt != null) done += hurt.hp();
            if (done >= need - 1e-8) return Math.max(14, t) / 20.0;
        }
        return Double.POSITIVE_INFINITY;
    }

    @Test
    void theStreamsTableStays() {
        int rows = 0;
        double worst = 0;
        Set<String> pairs = new HashSet<>();
        for (var row : table("flamer-streams.tsv")) {
            String pair = row.get("pair"), set = row.get("set"), at = pair + " on " + set;
            double rad = Double.parseDouble(row.get("rad")), table = Double.parseDouble(row.get("normal"));
            // the steps the pair is above the set
            assertEquals(Double.parseDouble(row.get("tier")), BalanceFinalBase.pairs().get(pair).tier() - armor(set).tier(), at);
            // a hit's HP and the time to kill, as accepted
            assertEquals(Double.parseDouble(row.get("q")), FlamerRule.click(BalanceFinalBase.pairs().get(pair), armor(set), armor("fau"), rad, BalanceFinalBase.state().params()), 6e-6, at);
            double alone = stream(pair, set, rad, 0);
            assertEquals(table, alone, 0.0051, at);
            pairs.add(pair);
            rows++;
            // the same with its own fire under the target's feet and on it (gas leaves none)
            if (pair.endsWith(".flame_gas")) continue;
            double fire = FlamerRule.standing(BalanceFinalBase.pairs().get(pair), armor(set), armor("fau"), BalanceFinalBase.state().params());
            double over = stream(pair, set, rad, fire);
            worst = Math.max(worst, Math.abs(over / alone - 1));
            assertEquals(alone, over, alone * 0.003, at + ", in a puddle");
        }
        System.out.printf(java.util.Locale.ROOT, "the streams' table with a fire under the target: off by %.2f %% at most%n", worst * 100);
        assertEquals(200, rows);
        assertEquals(8, pairs.size());
    }

    @Test
    void theDaybreakersShotsStay() {
        for (var row : table("flamer-puddles.tsv")) {
            String pair = row.get("gun") + "." + row.get("fuel"), set = row.get("set"), at = pair + " on " + set;
            double alone = stream(pair, set, RAD.get(set), 0);
            assertEquals(Double.parseDouble(row.get("stream_s")), alone, 0.0051, at);
            assertEquals(alone, stream(pair, set, RAD.get(set), standing(PLAYER, pair, set)), alone * 0.003, at + ", in a puddle");
        }
    }

    @Test
    void withNtmsBalanceNoFireIsOurs() {
        for (String gun : FlamerRule.GUNS.keySet()) for (String fuel : FlamerRule.AMMO) for (String set : new String[] {"none", "hev", "fau"}) {
            String pair = gun + "." + fuel;
            balance(true);
            double rate = standing(PLAYER, pair, set);
            assertTrue(rate > 0, pair);
            FlamerScheme.stand(PLAYER, pair, 7, rate, 60, 0);
            FlamerScheme.hit(PLAYER, pair, 7, rate, 100, 0);
            assertTrue(FlamerScheme.ours(PLAYER, BalanceFinalBase::on));
            // the balance turned over as the body burns: NTM's burning from that tick on, whatever it stands in
            balance(false);
            assertFalse(FlamerScheme.ours(PLAYER, BalanceFinalBase::on));
            assertFalse(FlamerScheme.journaled(PLAYER));
            assertEquals(0, standing(PLAYER, pair, set));
            assertNull(BalanceFinalBase.flamerBurnOf(PLAYER, pair, shots(set), BalanceFinalBase::on, NOW));
            FlamerScheme.stand(PLAYER, pair, 7, standing(PLAYER, pair, set), 60, 1);
            assertFalse(FlamerScheme.journaled(PLAYER));
            // and back: nothing of before
            balance(true);
            assertFalse(FlamerScheme.ours(PLAYER, BalanceFinalBase::on));
            assertEquals(rate, standing(PLAYER, pair, set));
        }
    }

    @Test
    void aBareMobsFireIsNtms() {
        assertEquals(0, standing(MOB, "flamer.flame_diesel", "none"));
        // in a set of the table: as a player in it, whoever lit it (a mob's flamethrower is the same pair)
        assertEquals(standing(PLAYER, "flamer.flame_diesel", "hev"), standing(MOB, "flamer.flame_diesel", "hev"));
        // a fire of no flamethrower's
        assertEquals(0, standing(PLAYER, "stg77.r556_ap", "hev"));
        assertEquals(0, standing(PLAYER, null, "hev"));
    }
}
