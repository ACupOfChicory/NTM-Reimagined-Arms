package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.ai.AiBotsPayload;
import acup.gunfeel.ai.AiCellsPayload;
import acup.gunfeel.ai.AiRoomsPayload;
import net.minecraft.core.BlockPos;

// The debug view (/armsai debug) let go of as the player leaves a world: each of its three pictures, whichever came last.
class AiDebugClientTest {
    private static final AiCellsPayload CELLS = new AiCellsPayload(BlockPos.ZERO, new byte[3], new int[1], new short[1]);
    private static final AiBotsPayload BOTS = new AiBotsPayload(List.of(
            new AiBotsPayload.Bot(7, "stays", Double.NaN, Double.NaN, Double.NaN, Long.MIN_VALUE, Long.MIN_VALUE, new long[0])));
    private static final AiRoomsPayload ROOMS = new AiRoomsPayload(BlockPos.ZERO, new byte[AiRoomsPayload.MARK], List.of());

    @Test
    void leavingAWorldLeavesNothingToDraw() {
        assertTrue(AiDebugClient.empty());
        AiDebugClient.receive(CELLS);
        assertFalse(AiDebugClient.empty());
        AiDebugClient.clear();
        assertTrue(AiDebugClient.empty(), "the cells");
        AiBotsClient.receive(BOTS);
        assertFalse(AiDebugClient.empty());
        AiDebugClient.clear();
        assertTrue(AiDebugClient.empty(), "the AI mobs");
        AiRoomsClient.receive(ROOMS);
        assertFalse(AiDebugClient.empty());
        AiDebugClient.clear();
        assertTrue(AiDebugClient.empty(), "the rooms");
    }
}
