package acup.gunfeel;

import net.minecraft.server.MinecraftServer;

/**
 * -Dntmgunfeel.trace (Trace), the server's side: its time is the server's tick count, and its side of the test log is on
 * from the start. Without the property nothing changes. A client's lines need the client's own time and clock (26.2:
 * TraceClient).
 */
final class TraceHooks {
    private TraceHooks() {
    }

    static void register() {
        if (!Trace.ON) return;
        Trace.server(() -> {
            MinecraftServer server = MinecraftServer.getServer();
            return server == null ? -1L : server.getTickCounter();
        });
        TestLog.set(false, true);
        GunFeel.LOGGER.info("Trace on: seed {}, clock {}, file {}", Rng.seed(), GunClock.real() ? "real" : "game", TestLog.file());
    }
}
