package acup.gunfeel.ai;

import java.util.concurrent.ConcurrentLinkedQueue;

import acup.gunfeel.ServerThread;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.world.WorldServer;
import net.minecraftforge.event.world.ChunkEvent;
import net.minecraftforge.event.world.WorldEvent;

/**
 * The AI's map and terrain layers kept with the server's levels (26.2: GunFeelMod's level tick and unload, AiEvents.chunk):
 * each level's tick after its entities, a chunk's copy dropped and taken again with the chunk, a level's all dropped
 * with it. A chunk event off the server thread waits for its next tick.
 */
public final class AiLevelEvents {
    private final ConcurrentLinkedQueue<Runnable> later = new ConcurrentLinkedQueue<>();

    @SubscribeEvent
    public void tick(TickEvent.WorldTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.world instanceof WorldServer level)) return;
        ServerThread.here();
        for (Runnable r; (r = later.poll()) != null; ) r.run();
        TacticalMap.tickLevel(level);
        AiTerrain.tickLevel(level);
    }

    @SubscribeEvent
    public void loaded(ChunkEvent.Load e) {
        chunk(e, true);
    }

    @SubscribeEvent
    public void unloaded(ChunkEvent.Unload e) {
        chunk(e, false);
    }

    private void chunk(ChunkEvent e, boolean loaded) {
        if (!(e.world instanceof WorldServer level) || !TacticalMap.active && !AiTerrain.active) return;
        int cx = e.getChunk().xPosition, cz = e.getChunk().zPosition;
        Runnable r = () -> {
            AiTerrain.chunk(level, cx, cz, loaded);
            TacticalMap map = TacticalMap.peek(level);
            if (map == null) return;
            if (loaded) map.chunkLoaded(cx, cz);
            else map.chunkUnloaded(cx, cz);
        };
        if (ServerThread.is()) r.run();
        else later.add(r);
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload e) {
        if (!(e.world instanceof WorldServer level)) return;
        TacticalMap.forget(level);
        AiTerrain.forget(level);
    }
}
