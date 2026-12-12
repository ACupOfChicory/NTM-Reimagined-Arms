package acup.gunfeel;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;

/**
 * The client's part of a trace (TraceHooks): its time is the world's game time and the frame's partial tick, and the
 * mod's clock (GunClock) runs on that time too, so a recoil or a hole's life is the same in every run that steps its
 * frames the same. (NTM 1.7.10's animations go by a clock of its own, not by the game's time.)
 */
public final class TraceClient {
    private static long last = Long.MIN_VALUE;
    // the frame's, from its start to the next one's
    private static volatile float partial;

    private TraceClient() {
    }

    static void register() {
        FMLCommonHandler.instance().bus().register(new TraceClient());
        Trace.client(() -> {
            var world = Minecraft.getMinecraft().theWorld;
            return world == null ? -1L : world.getTotalWorldTime();
        }, () -> partial);
        GunClock.use(TraceClient::nanos);
        // a scenario writes only what it plays, from the start
        if (!System.getProperty("ntmgunfeel.scenario", "").trim().isEmpty()) Trace.scenario = true;
        TestLog.set(true, true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void frame(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) partial = e.renderTickTime;
    }

    // game time in ns, never going back (a partial tick that starts over before its tick is counted)
    private static synchronized long nanos() {
        var world = Minecraft.getMinecraft().theWorld;
        if (world == null) return last == Long.MIN_VALUE ? 0L : last;
        double ticks = world.getTotalWorldTime() + partial;
        long now = Math.round(ticks * 50_000_000.0);
        if (now > last) last = now;
        return last;
    }
}
