package acup.gunfeel.smoke.client;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeFogBase;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
//? if >=26 {
import net.minecraft.client.renderer.fog.FogData;
//?}
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Client: inside a cloud the player does not see out. The world's fog closes in to a block and a half and takes the
 * smoke's colour (every vanilla shader draws the fog, so this holds whatever draws the smoke itself); and where the
 * volume is not drawn (smokeQuality slices, a shader pack, the raymarch failed) a grey layer over the screen, as a carved
 * pumpkin's, which no shader pack touches. The density, its easing, how far the fog closes and the colours are core's
 * SmokeFogBase; here the camera, the light there and the game's fog.
 */
public final class SmokeFog {
    private static final SmokeFogBase F = new SmokeFogBase();

    private SmokeFog() {
    }

    /** The smoke density at the camera, eased over a few frames (0 = clear, 0.7 = dense smoke). */
    public static float atCamera() {
        return F.atCamera();
    }

    // once a frame: the density where the camera is
    @Hook(HookPoint.SMOKE_FRAME)
    public static void frame(Camera camera, float frameSeconds) {
        SmokeClouds all = SmokeClient.current();
        float d = 0F;
        var level = Minecraft.getInstance().level;
        if (all != null && !all.isEmpty() && level != null) {
            //? if >=26 {
            Vec3 p = camera.position();
            //?} else {
            /*Vec3 p = camera.getPosition();
            *///?}
            d = F.at(all, level.getGameTime(), p.x, p.y, p.z);
            if (d > 0F) F.light = SmokeLight.brightness(level, BlockPos.containing(p));
        }
        F.ease(d, frameSeconds);
    }

    @Hook(HookPoint.SMOKE_FOG)
    public static void fog(ViewportEvent.RenderFog e) {
        float k = F.amount();
        if (k <= 0F) return;
        // 1.21.1: one fog a time (the terrain, the sky), its planes taken only from a cancelled event
        //? if >=26 {
        FogData f = e.getFogData();
        f.environmentalStart = SmokeFogBase.close(f.environmentalStart, 0F, k);
        f.environmentalEnd = SmokeFogBase.close(f.environmentalEnd, 1.5F, k);
        f.renderDistanceStart = SmokeFogBase.close(f.renderDistanceStart, 0F, k);
        f.renderDistanceEnd = SmokeFogBase.close(f.renderDistanceEnd, 1.5F, k);
        f.skyEnd = SmokeFogBase.close(f.skyEnd, 1.5F, k);
        f.cloudEnd = SmokeFogBase.close(f.cloudEnd, 1.5F, k);
        //?} else {
        /*e.setNearPlaneDistance(SmokeFogBase.close(e.getNearPlaneDistance(), 0F, k));
        e.setFarPlaneDistance(SmokeFogBase.close(e.getFarPlaneDistance(), 1.5F, k));
        e.setCanceled(true);
        *///?}
    }

    @Hook(HookPoint.SMOKE_FOG)
    public static void color(ViewportEvent.ComputeFogColor e) {
        float k = F.amount();
        if (k <= 0F) return;
        float l = F.lit();
        e.setRed(F.channel(e.getRed(), 16, l, k));
        e.setGreen(F.channel(e.getGreen(), 8, l, k));
        e.setBlue(F.channel(e.getBlue(), 0, l, k));
    }

    /** Whether the grey screen layer is needed: the volume is not drawn now. */
    static boolean layerNeeded() {
        return !SmokeRender.drawingVolume();
    }

    @Hook(HookPoint.SMOKE_FOG)
    public static void layer(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (!F.layerShown() || !layerNeeded()) return;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), F.layerArgb());
    }
}
