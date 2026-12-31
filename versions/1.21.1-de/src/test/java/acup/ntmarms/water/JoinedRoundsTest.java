package acup.ntmarms.water;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import acup.ntmarms.ClientClasses;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

// A round shot under water shows its gas bubble by the way it flies (WaterFx.joined). 1.21.1 sends that after the round
// itself, so the client must look at it a tick later, not as it joins.
class JoinedRoundsTest {
    @Test
    void theClientLooksAtARoundOnceItsMovementCame() throws IOException {
        Set<String> init = ClientClasses.calls("acup/ntmarms/NtmArms");
        String joined = "WaterFx.joined(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;)V";
        assertFalse(init.contains(joined), "a round is looked at as it joins, before it moves");
        assertTrue(init.contains("JoinedRounds.joined(Lnet/minecraft/world/entity/Entity;)V"), init.toString());
        assertTrue(init.contains("JoinedRounds.tick()V"));
        assertTrue(init.contains("JoinedRounds.leave()V"));
        assertTrue(ClientClasses.calls("acup/ntmarms/water/JoinedRounds").contains(joined));
    }

    @Test
    void eachRoundIsHandedOutOnceInOrder() {
        JoinedRounds.Waiting<float[]> waiting = new JoinedRounds.Waiting<>();
        List<Float> seen = new ArrayList<>();
        float[] first = {0F}, second = {0F}, late = {3F};
        waiting.add(first);
        waiting.add(second);
        // the packets after the join
        first[0] = 1F;
        second[0] = 2F;
        waiting.pass(r -> {
            seen.add(r[0]);
            if (r == first) waiting.add(late);
        });
        assertEquals(List.of(1F, 2F), seen);
        waiting.pass(r -> seen.add(r[0]));
        waiting.pass(r -> seen.add(r[0]));
        assertEquals(List.of(1F, 2F, 3F), seen);
        waiting.add(first);
        waiting.clear();
        waiting.pass(r -> seen.add(r[0]));
        assertEquals(3, seen.size());
    }
}
