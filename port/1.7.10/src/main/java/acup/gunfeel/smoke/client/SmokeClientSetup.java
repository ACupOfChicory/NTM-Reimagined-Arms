package acup.gunfeel.smoke.client;

import acup.gunfeel.GunFeel;
import acup.gunfeel.render.RenderFrame1710;
import acup.gunfeel.smoke.SmokeClouds;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.world.World;
import net.minecraftforge.client.event.EntityViewRenderEvent;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Client: the smoke's events (26.2: SmokeClientSetup). The fog itself is MixinSmokeFog's, the glass's cover
 * MixinSmokeGlass's, the places of the frame {@link RenderFrame1710}'s.
 */
public final class SmokeClientSetup {
    // ticks without a cloud to draw before the GPU side is let go
    private static final int IDLE_TICKS = 200;
    private static int idle;
    private static long lastFrame;
    // the world of the last tick: a change of it is the player leaving
    private static World world;

    private SmokeClientSetup() {
    }

    public static void init() {
        SmokeClientSetup events = new SmokeClientSetup();
        FMLCommonHandler.instance().bus().register(events);
        MinecraftForge.EVENT_BUS.register(events);
        SmokeSlices.init(RenderFrame1710.PORT);
        RenderFrame1710.pass(SmokeRender::afterOpaque, (view, projection, x, y, z, partial) -> {
            SmokeRender.afterLast(view, projection, x, y, z, partial);
            SmokeRender.frame();
        });
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        World now = Minecraft.getMinecraft().theWorld;
        if (now != world) {
            world = now;
            // out of the world altogether; through a portal SmokeClient forgets the clouds by itself
            if (now == null) {
                SmokeClient.leave();
                SmokeLight.clear();
                releaseGpu(true);
            }
        }
        if (now == null) return;
        SmokeClient.tick();
        SmokeAtlas.update();
        idleCheck();
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.START) return;
        long now = System.nanoTime();
        float seconds = lastFrame == 0L ? 0.016F : Math.min(0.25F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        SmokeFog.frame(seconds);
    }

    // after the other mods' colours: the smoke is nearer than what they tint
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void fogColor(EntityViewRenderEvent.FogColors e) {
        SmokeFog.color(e);
    }

    // over the helmet's overlay, under the rest of the HUD (26.2: above the camera overlays)
    @SubscribeEvent
    public void overlay(RenderGameOverlayEvent.Post e) {
        if (e.type != RenderGameOverlayEvent.ElementType.HELMET) return;
        ScaledResolution r = e.resolution;
        SmokeFog.layer(r.getScaledWidth(), r.getScaledHeight());
    }

    // The atlas, the depth copy, the target and the rest take video memory (tens of megabytes on a 4K screen) whether or
    // not a cloud is there: after ten seconds without anything to draw they are given back, and made again with the next
    // cloud.
    private static void idleCheck() {
        SmokeClouds all = SmokeClient.current();
        if (all != null && !all.isEmpty() && SmokeRender.wanted()) {
            idle = 0;
            return;
        }
        if (idle < IDLE_TICKS && ++idle == IDLE_TICKS) releaseGpu(false);
    }

    private static void releaseGpu(boolean world) {
        try {
            SmokeAtlas.close();
            SmokeRender.release(world);
            if (world) SmokeSlices.clear();
        } catch (RuntimeException ex) {
            GunFeel.LOGGER.debug("Smoke: freeing the GPU side failed", ex);
        }
        idle = world ? 0 : IDLE_TICKS;
    }
}
