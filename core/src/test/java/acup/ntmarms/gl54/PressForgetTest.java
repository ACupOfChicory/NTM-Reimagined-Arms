package acup.ntmarms.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

// "Forget the layout k" goes to the server among the selections: no plain selection reads as one, and every k comes back.
class PressForgetTest {
    @Test
    void everyLayoutComesBack() {
        for (int k = 0; k < PressRules.MAX; k++) {
            assertTrue(PressRules.forgetting(k) < -1);
            assertEquals(k, PressRules.forgotten(PressRules.forgetting(k)));
        }
    }

    @Test
    void aSelectionIsNotForgetting() {
        for (int s : new int[] { -1, 0, 1, 500, Integer.MAX_VALUE }) assertEquals(-1, PressRules.forgotten(s));
    }

    // whatever a client sends below -1 is an index no list has, not a selection
    @Test
    void anyOtherNumberForgetsNothing() {
        for (int s : new int[] { Integer.MIN_VALUE, -1000, PressRules.forgetting(PressRules.MAX) }) assertTrue(PressRules.forgotten(s) >= PressRules.MAX);
    }
}
