package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;

import org.junit.jupiter.api.Test;

class AiCheckTraceTest {
    @Test void runEndDisablesTracingAndClearsItsData() {
        boolean trace = AiGrenades.trace;
        int traced = AiGrenades.traced;
        var partings = new ArrayList<>(AiGrenades.partings);
        try {
            // Two runs in the same process must leave no trace data behind.
            for (int run = 0; run < 2; run++) {
                AiGrenades.trace = true;
                AiGrenades.traced = 3;
                AiGrenades.partings.add("first stage departure");
                AiGrenades.partings.add("last stage departure");

                AiCheck.endTrace();

                assertTrue(AiGrenades.partings.isEmpty());
                assertEquals(0, AiGrenades.traced);
                assertFalse(AiGrenades.trace);
            }
        } finally {
            AiGrenades.trace = trace;
            AiGrenades.traced = traced;
            AiGrenades.partings.clear();
            AiGrenades.partings.addAll(partings);
        }
    }
}
