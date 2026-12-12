package acup.gunfeel.smoke.client;

import org.lwjgl.opengl.GL11;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.render.RenderFrame1710;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeFogBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.util.MathHelper;
import net.minecraftforge.client.event.EntityViewRenderEvent;

/**
 * Client: inside a cloud the player does not see out (26.2: SmokeFog). The world's fog closes in to a block and a half
 * and takes the smoke's colour; and where the volume is not drawn (smokeQuality off, a shader pack, no framebuffers,
 * the raymarch failed) a grey layer over the screen, as a carved pumpkin's, which no shader pack touches. The density,
 * its easing, how far the fog closes and the colours are core's SmokeFogBase; here the camera, the light there and the
 * game's fog.
 */
public final class SmokeFog {
    private static final SmokeFogBase F = new SmokeFogBase();

    private SmokeFog() {
    }

    /** The smoke density at the camera, eased over a few frames (0 = clear, 0.7 = dense smoke). */
    public static float atCamera() {
        return F.atCamera();
    }

    /** once a frame: the density where the camera was in the last one */
    @Hook(HookPoint.SMOKE_FRAME)
    public static void frame(float frameSeconds) {
        SmokeClouds all = SmokeClient.current();
        float d = 0F;
        var level = Minecraft.getMinecraft().theWorld;
        if (all != null && !all.isEmpty() && level != null) {
            double x = RenderFrame1710.camX(), y = RenderFrame1710.camY(), z = RenderFrame1710.camZ();
            d = F.at(all, level.getTotalWorldTime(), x, y, z);
            if (d > 0F) F.light = SmokeLight.brightness(level, MathHelper.floor_double(x), MathHelper.floor_double(y), MathHelper.floor_double(z));
        }
        F.ease(d, frameSeconds);
    }

    /**
     * The game has set a fog (MixinSmokeFog): a linear one, the terrain's or the sky's, closes in. Those of water, lava
     * and blindness are not linear or nearer, and stay: {@link SmokeFogBase#close} never opens one.
     */
    @Hook(HookPoint.SMOKE_FOG)
    public static void fog() {
        float k = F.amount();
        if (k <= 0F || GL11.glGetInteger(GL11.GL_FOG_MODE) != GL11.GL_LINEAR) return;
        float start = GL11.glGetFloat(GL11.GL_FOG_START), end = GL11.glGetFloat(GL11.GL_FOG_END);
        GL11.glFogf(GL11.GL_FOG_START, SmokeFogBase.close(start, 0F, k));
        GL11.glFogf(GL11.GL_FOG_END, SmokeFogBase.close(end, 1.5F, k));
    }

    @Hook(HookPoint.SMOKE_FOG)
    public static void color(EntityViewRenderEvent.FogColors e) {
        float k = F.amount();
        if (k <= 0F) return;
        float l = F.lit();
        e.red = F.channel(e.red, 16, l, k);
        e.green = F.channel(e.green, 8, l, k);
        e.blue = F.channel(e.blue, 0, l, k);
    }

    /** Whether the grey screen layer is needed: the volume is not drawn now. */
    static boolean layerNeeded() {
        return !SmokeRender.drawingVolume();
    }

    /** over the world, under the HUD; the matrices are the HUD's */
    @Hook(HookPoint.SMOKE_FOG)
    public static void layer(int width, int height) {
        if (!F.layerShown() || !layerNeeded()) return;
        boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), blend = GL11.glIsEnabled(GL11.GL_BLEND), alpha = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        Gui.drawRect(0, 0, width, height, F.layerArgb());
        GL11.glColor4f(1F, 1F, 1F, 1F);
        if (depth) GL11.glEnable(GL11.GL_DEPTH_TEST);
        if (alpha) GL11.glEnable(GL11.GL_ALPHA_TEST);
        if (blend) GL11.glEnable(GL11.GL_BLEND);
    }
}
