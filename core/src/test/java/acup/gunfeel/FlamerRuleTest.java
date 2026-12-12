package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// The flamers' pairs against bravo's model (notes/balance/flamers/fl-tiers-report.md, «поправка», variant C; its
// calculate(db_head=True), the scheme's mode): q a shot, and the times held on the body and ideal
class FlamerRuleTest {
    private static final BalanceFinalRule.Params P = BalanceFinalRule.Params.DEFAULT;

    // the model's sets (scheme_final.py ARMOR: its pools, DNS 40 and FAU 45) and their radiation protection (NTM's
    // hazmat tables: HEV 2.3, CMB 1.3, DNS 5, euphemium 10)
    private static BalanceFinalRule.Armor set(String kind, double tier, double pool) {
        return new BalanceFinalRule.Armor(kind, tier, tier, 0, pool);
    }

    private static final BalanceFinalRule.Armor NONE = set("none", 0, 0), STEEL = set("steel", 1, 0), HEV = set("hev", 4, 0), CMB = set("cmb", 7, 0),
            FAU = set("fau", 8, 45), DNS = set("dns", 9, 40), EUPH = set("euph", 9, 150);

    private static double q(String gun, int fuel, BalanceFinalRule.Armor a, double rad) {
        return FlamerRule.click(FlamerRule.pair(gun, fuel), a, FAU, rad, P);
    }

    @Test
    void theModelsQ() {
        // calibrate's q (its bisection: 1e-9 of it)
        assertEquals(0.7891351863545136, q("flamer", 0, NONE, 0), 1e-7);
        assertEquals(0.1095110331818478, q("flamer", 0, HEV, 2.3), 1e-7);
        assertEquals(0.590541357825971, q("flamer_topaz", 1, STEEL, 0.045), 1e-7);
        assertEquals(0.8778832478580421, q("flamer", 3, HEV, 2.3), 1e-7);
        assertEquals(0.02973325552636007, q("flamer", 2, DNS, 5), 1e-8);
        assertEquals(0.04711418677120687, q("flamer_topaz", 3, EUPH, 10), 1e-8);
        assertEquals(0.5728032990608054, q("flamer_daybreaker", 0, CMB, 1.3), 1e-7);
    }

    @Test
    void theModelsTimes() {
        var pr = FlamerRule.pair("flamer", 0);
        double q = q("flamer", 0, HEV, 2.3);
        // held on the body: the ladder's 13.5 s; ideal (the head, every shot): 6.0 s
        assertEquals(13.5, FlamerRule.ttk(pr, HEV, q, 1, FlamerRule.P[0], 2.3, P), 1e-9);
        assertEquals(6.0, FlamerRule.ttk(pr, HEV, q, FlamerRule.HEAD, 1, 2.3, P), 1e-9);
        // Daybreaker's direct hit has the head too (variant C)
        var db = FlamerRule.pair("flamer_daybreaker", 0);
        double qd = q("flamer_daybreaker", 0, CMB, 1.3);
        assertEquals(28.0, FlamerRule.ttk(db, CMB, qd, 1, FlamerRule.P[0], 1.3, P), 1e-9);
        assertEquals(11.0, FlamerRule.ttk(db, CMB, qd, FlamerRule.HEAD, 1, 1.3, P), 1e-9);
    }

    @Test
    void pairs() {
        var pr = FlamerRule.pair("flamer_topaz", 3);
        assertEquals("flamer_topaz.flame_balefire", pr.id());
        assertEquals(5, pr.tier());
        assertEquals(2, pr.projectiles());
        assertTrue(!pr.phys());
        assertNull(FlamerRule.pair("chemthrower", 0));
        assertNull(FlamerRule.pair("flamer", 4));
        assertEquals(2, FlamerRule.fuelOf("flame_napalm"));
        assertEquals(-1, FlamerRule.fuelOf("flame_nograv"));
    }
}
