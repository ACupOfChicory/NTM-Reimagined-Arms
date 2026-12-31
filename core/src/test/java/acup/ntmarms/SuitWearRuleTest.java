package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class SuitWearRuleTest {
    private static final HurtNumbers N = HurtNumbers.get();

    @Test
    void twentyHealthIsATenthOfT51() {
        for (String piece : new String[] {"t51_helmet", "t51_plate", "t51_legs", "t51_boots"}) {
            assertEquals(0.1, SuitWearRule.share(N, piece, 20), 1e-12, piece);
            assertEquals(100_000, SuitWearRule.units(SuitWearRule.share(N, piece, 20), 1_000_000, 0), 1, piece);
        }
    }

    @Test
    void aSetLastsAsLongAsItsLineSays() {
        // the health its wearer loses until the set is gone
        for (Object[] of : new Object[][] {{"iron_chestplate", 200}, {"golden_boots", 100}, {"cobalt_plate", 500}, {"starmetal_legs", 600}, {"liquidator_helmet", 1000},
                {"taurun_plate", 600}, {"trenchmaster_plate", 600}, {"cmb_plate", 140}, {"dns_plate", 200}, {"bj_plate_jetpack", 200}}) {
            double hp = (Integer) of[1];
            assertEquals(0.5, SuitWearRule.share(N, (String) of[0], hp / 2), 1e-9, (String) of[0]);
            assertEquals(1, SuitWearRule.share(N, (String) of[0], hp * 3), 1e-9, "no more than all of it");
        }
    }

    @Test
    void whatIsNoPieceOfASetWearsAsUsual() {
        assertEquals(0.05, SuitWearRule.share(N, "gas_mask_m65", 10), 1e-12);
        assertEquals(0.05, SuitWearRule.share(N, "somebodys_helmet", 10), 1e-12);
    }

    @Test
    void nothingLostWearsNothing() {
        assertEquals(0, SuitWearRule.share(N, "t51_plate", 0));
        assertEquals(0, SuitWearRule.units(0, 1_000_000, 0.999));
    }

    @Test
    void manySmallLossesCostWhatOneBigDoes() {
        Random chance = new Random(5);
        double share = SuitWearRule.share(N, "iron_helmet", 0.3);
        long spent = 0;
        for (int i = 0; i < 100_000; i++) {
            long one = SuitWearRule.units(share, 165, chance.nextDouble());
            assertTrue(one == 0 || one == 1, "a quarter of a unit is none or one");
            spent += one;
        }
        assertEquals(100_000 * 0.3 * 0.005 * 165, spent, 600);
    }

    @Test
    void noMoreThanThereIs() {
        assertEquals(165, SuitWearRule.units(1, 165, 0.9));
    }
}
