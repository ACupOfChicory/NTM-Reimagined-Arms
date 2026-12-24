package acup.gunfeel;

import net.minecraft.client.Minecraft;

/**
 * NTM's explosion clouds, gas and casing smoke on 1.21.1 (Config.ntmRenderFixes). DE draws them as Flywheel visuals with
 * order-independent transparency, right after the block entities, and lays them over the frame with their depth written:
 * all that comes after, glass, water, the fire and the tracers, is cut out behind the faintest edge of a cloud. With the
 * depth merely not written the fire and the tracers behind a cloud would lie over it. So the clouds wait: drawn after the
 * fire and before the translucent terrain (MixinFireStage), as 26.2 has them, and only their dense parts write depth.
 * See-through glass behind a thin cloud is then drawn over it, as on 26.2.
 *
 * Left where Flywheel has them, depth and all: under Fabulous, where they go to a target of their own that the game
 * sorts by that depth, and under a shader pack.
 */
public final class NtmClouds {
    /** Flywheel's draw manager (MixinNtmCloudsIndirect, MixinNtmCloudsInstancing) */
    public interface Layer {
        /** its order-independent part, left out of its own render this frame */
        void gunfeel$drawClouds();
    }

    private static boolean open, drawing, broken;
    private static Layer waiting;

    private NtmClouds() {
    }

    /** the level begins to be drawn; outside of it (a level in a screen) nothing waits, nobody would draw it */
    public static void begin() {
        open(Config.ntmRenderFixes && !broken && !Minecraft.useShaderTransparency() && !RenderPort1211.irisPack());
    }

    static void open(boolean on) {
        waiting = null;
        open = on;
    }

    /** whether the layer's clouds wait for {@link #draw}; if not, it draws them now */
    public static boolean waits(Layer layer) {
        if (!open || waiting != null && waiting != layer) return false;
        waiting = layer;
        return true;
    }

    /** the clouds are being drawn in their late place: their depth stays out of the frame */
    public static boolean drawing() {
        return drawing;
    }

    /** the fire is drawn, the translucent terrain is next */
    public static void draw() {
        Layer layer = waiting;
        open(false);
        if (layer == null) return;
        drawing = true;
        try {
            layer.gunfeel$drawClouds();
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            GunFeel.LOGGER.error("NTM's clouds could not be drawn after the fire, from now on they are drawn as NTM draws them", e);
            restore();
        } finally {
            drawing = false;
        }
    }

    // a failure half way leaves Flywheel's framebuffer bound
    private static void restore() {
        if (Minecraft.getInstance() != null) Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }
}
