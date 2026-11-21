package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

// The stands' N01 check off the game: AiSmoke's answers as the former code's on inputs into each branch (NTM's frag
// force the real one); a difference a log line with both answers, fifty lines at most, all counted.
class AiN01AlikeTest {
    @Test
    void smokesPureAnswersAsTheFormerCodesInEveryBranch() {
        List<String> log = new ArrayList<>();
        AiN01Alike a = new AiN01Alike(log::add);
        a.cases();
        assertEquals(0, a.differ, log.toString());
        assertTrue(a.agrees());
        for (AiN01Alike.Branch b : List.of(AiN01Alike.Branch.STOCK_NONE, AiN01Alike.Branch.STOCK_SOME, AiN01Alike.Branch.STOCK_FULL,
                AiN01Alike.Branch.AIM_LOW, AiN01Alike.Branch.AIM_MID, AiN01Alike.Branch.AIM_HIGH,
                AiN01Alike.Branch.FORCE_LOW, AiN01Alike.Branch.FORCE_MID, AiN01Alike.Branch.FORCE_HIGH))
            assertTrue(a.branches[b.ordinal()] > 0, b.name());
        assertFalse(a.complete(), "the water's answers come only from the stages' mobs");
        assertEquals(0, a.compared[AiN01Alike.Input.SWIMS.ordinal()]);
    }

    @Test
    void eachDifferenceALineFiftyAtMost() {
        List<String> log = new ArrayList<>();
        AiN01Alike a = new AiN01Alike(log::add);
        for (int i = 0; i < 60; i++) a.aim(14, 7.5);
        assertEquals(60, a.differ);
        assertEquals(50, log.size());
        assertEquals("[smoke/water alike] differ: AIM AIM_MID threat 0x1.cp3: core 0x1.ep2, former 0x1.cp2", log.get(0));
        assertFalse(a.agrees());
    }
}
