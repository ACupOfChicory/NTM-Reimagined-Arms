package acup.gunfeel;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;

/** The hitboxes' kept poses: checked against their mobs each tick of a server's world, gone with the world. */
public final class ModelHitEvents {
    private ModelHitEvents() {}

    static void register() {
        ModelHitEvents on = new ModelHitEvents();
        MinecraftForge.EVENT_BUS.register(on);
        FMLCommonHandler.instance().bus().register(on);
    }

    @SubscribeEvent
    public void tick(TickEvent.WorldTickEvent e) {
        if (e.phase == TickEvent.Phase.END && !e.world.isRemote) ModelHits.tick(e.world);
    }

    @SubscribeEvent
    public void unload(WorldEvent.Unload e) {
        ModelHits.clear(e.world);
    }
}
