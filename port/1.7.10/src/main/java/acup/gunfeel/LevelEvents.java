package acup.gunfeel;

import acup.gunfeel.host.Worlds;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.Entity;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

/**
 * What the base keeps of the game's levels: a level forgotten when it goes (26.2: LevelUnload; a WorldView holds its
 * level, so a weak key alone would keep the whole world), and each player's step counted once a server tick.
 */
public final class LevelEvents {
    private LevelEvents() {
    }

    static void register() {
        LevelEvents on = new LevelEvents();
        MinecraftForge.EVENT_BUS.register(on);
        FMLCommonHandler.instance().bus().register(on);
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload e) {
        Worlds.forget(e.world);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = MinecraftServer.getServer();
        if (server == null || server.getConfigurationManager() == null) return;
        for (Object p : server.getConfigurationManager().playerEntityList) ((EntityBody) EntityBody.of((Entity) p)).step();
    }
}
