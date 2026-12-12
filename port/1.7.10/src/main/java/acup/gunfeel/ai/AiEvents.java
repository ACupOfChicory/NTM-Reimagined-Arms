package acup.gunfeel.ai;

import cpw.mods.fml.common.FMLCommonHandler;
import net.minecraftforge.common.MinecraftForge;

/**
 * The AI's handlers on the game's buses, all made here (26.2: AiEvents.register and GunFeelMod's listeners): a bot's
 * pose to a player who starts to see it; the map's and terrain's level ticks, chunks and unloads.
 */
public final class AiEvents {
    private AiEvents() {
    }

    /** once, from the mod's preInit, both sides */
    public static void register() {
        MinecraftForge.EVENT_BUS.register(new AiPose.Events());
        AiLevelEvents levels = new AiLevelEvents();
        MinecraftForge.EVENT_BUS.register(levels);
        // TickEvent is FML's bus
        FMLCommonHandler.instance().bus().register(levels);
    }
}
