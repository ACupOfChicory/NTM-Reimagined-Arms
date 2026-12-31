package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.Test;

// A fast swim is a sprint in the game: the rules that a gun fired or aimed stops a sprint (MixinSprintStop, the node's copy
// at the end of aiStep), and that chlorine does, must ask whether the player swims, or the first shot under water ends the swim. On 26.2 the
// game asks it itself, on land alone (shouldStopRunSprinting).
class SwimFireTest {
    @Test
    void firingUnderWaterLeavesTheSwim() throws IOException {
        Set<String> calls = ClientClasses.calls("acup/ntmarms/mixin/mc/MixinSprintStop");
        assertTrue(calls.contains("LocalPlayer.setSprinting(Z)V"), calls.toString());
        assertTrue(calls.contains("LocalPlayer.isSwimming()Z"), "the sprint is stopped without a look at the swim");
    }

    // the same of chlorine's rule (MixinGasSprint)
    @Test
    void chlorineLeavesTheSwim() throws IOException {
        Set<String> calls = ClientClasses.calls("acup/ntmarms/mixin/mc/MixinGasSprint");
        assertTrue(calls.contains("LocalPlayer.setSprinting(Z)V"), calls.toString());
        assertTrue(calls.contains("LocalPlayer.isSwimming()Z"), "the sprint is stopped without a look at the swim");
    }
}
