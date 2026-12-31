package acup.ntmarms.gas;

import static acup.ntmarms.gas.GasPoisonReads26Test.accesses;
import static acup.ntmarms.gas.GasPoisonReads26Test.node;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

// The game's respawn reaches GasServer.respawned (GasRespawnTest: what the client is told then): the listener of
// PlayerRespawnEvent, the event the game sends once the new body is in the level
class GasRespawn26Test {
    @Test
    void theRespawnIsListenedTo() throws Exception {
        List<List<String>> listeners = node(GasSetup.class).methods.stream().map(m -> accesses(m))
                .filter(c -> c.stream().anyMatch(s -> s.startsWith("net/neoforged/neoforge/event/entity/player/PlayerEvent$PlayerRespawnEvent."))).toList();
        assertEquals(1, listeners.size());
        assertEquals(1, listeners.getFirst().stream().filter(s -> s.equals("acup/ntmarms/gas/GasServer.respawned(Lnet/minecraft/server/level/ServerPlayer;)V")).count(),
                listeners::toString);
    }
}
