package acup.gunfeel;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IReloadableResourceManager;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.client.resources.IResourceManagerReloadListener;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;

/** The client's frame and tick for the model hitboxes, F3+B's view of them and the player's own hits (26.2: GunFeel). */
public final class ModelHitClientEvents implements IResourceManagerReloadListener {
    private World world;

    private ModelHitClientEvents() {
    }

    static void register() {
        ModelHitClientEvents on = new ModelHitClientEvents();
        MinecraftForge.EVENT_BUS.register(on);
        FMLCommonHandler.instance().bus().register(on);
        GunHit.received = GunHitClient::receive;
        if (Minecraft.getMinecraft().getResourceManager() instanceof IReloadableResourceManager manager)
            manager.registerReloadListener(on);
    }

    /** a pack's models and textures may differ: what was cut by the old ones goes */
    @Override
    public void onResourceManagerReload(IResourceManager m) {
        ModelHitClient.clear();
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        ModelHitClient.frame();
        ModelHitClient.diagnostics();
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        World now = Minecraft.getMinecraft().theWorld;
        if (now != world) {
            world = now;
            GunHitClient.clear();
            HitReports.clear();
        }
        if (now == null || Minecraft.getMinecraft().isGamePaused()) return;
        ModelHits.tick(now);
        HitReports.tick();
    }

    /** the world is drawn, under Angelica a pack's frame is ended; the hand is not drawn yet */
    @SubscribeEvent
    public void last(RenderWorldLastEvent e) {
        ModelHitClient.finishFrame();
        ModelHitDebug.render();
    }
}
