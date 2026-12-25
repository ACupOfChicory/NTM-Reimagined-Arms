package acup.gunfeel;

import net.minecraft.client.Minecraft;

/**
 * NTM's explosion clouds, gas and casing smoke on 1.21.1 (Config.ntmRenderFixes). DE draws them as Flywheel visuals with
 * order-independent transparency, right after the block entities, and lays them over the frame with their depth written:
 * all that comes after, glass, water, the fire and the tracers, is cut out behind the faintest edge of a cloud. With the
 * depth merely not written the glass and water behind a thin cloud would lie over it. So the clouds wait and are laid
 * once, after water and glass (MixinFireStage, CloudsOver).
 *
 * Left where Flywheel has them, depth and all: under Fabulous, where they go to a target of their own that the game sorts
 * by that depth, under a shader pack, and in a frame with NTM's fire as cubes. Those stand in the frame before the water,
 * with their depth and no cover: laid later, a cloud behind a half gone cube would be hidden whole, or lie over it. In the
 * first frame with fire, not foreseen, and when the program did not load: after the fire and before the translucent
 * terrain, only their dense parts writing depth.
 */
public final class NtmClouds {
    /** Flywheel's draw manager (MixinNtmCloudsIndirect, MixinNtmCloudsInstancing) */
    public interface Layer {
        /** its order-independent part, left out of its own render this frame */
        void gunfeel$drawClouds();
    }

    private static boolean open, drawing, broken;
    private static Layer waiting;
    // this frame: they are laid after water and glass; they have been, and what comes over them since is watched
    private static boolean late, laid;

    private NtmClouds() {
    }

    /** the level begins to be drawn, with fire in it or without; outside of it (a level in a screen) nothing waits, nobody would draw it */
    public static void begin(boolean fire) {
        open(!fire && Config.ntmRenderFixes && !broken && !Minecraft.useShaderTransparency() && !RenderPort1211.irisPack());
    }

    static void open(boolean on) {
        waiting = null;
        late = laid = false;
        open = on;
    }

    /** whether the layer's clouds wait to be drawn here; if not, it draws them now */
    public static boolean waits(Layer layer) {
        if (!open || waiting != null && waiting != layer) return false;
        waiting = layer;
        return true;
    }

    /** the clouds are being drawn in their late place: their depth stays out of the frame */
    public static boolean drawing() {
        return drawing;
    }

    /** they are being laid after water and glass: into a picture of their own, hidden by the opaque world only */
    public static boolean late() {
        return drawing && late;
    }

    /** the depth that hides them: the frame's, or after water and glass the frame's before these */
    public static int depth(int frame) {
        return late() ? CoverDepths.beforeTexture() : frame;
    }

    /** where Flywheel brings them together is about to be drawn into: whether their near edge is to be written there */
    public static boolean front() {
        if (!late) return CoverDepths.cloudFront();
        CloudsOver.bindPicture();
        return true;
    }

    /** the fire, if there is any, is drawn, the translucent terrain is next */
    public static void beforeWater(boolean fire) {
        open = false;
        if (waiting == null) return;
        if (!fire && CloudsOver.ready()) {
            try {
                CoverDepths.before();
                FrameCover.share();
                late = true;
                return;
            } catch (RuntimeException | LinkageError e) {
                fail(e);
            }
        }
        draw();
    }

    /** water and glass are drawn, the particles are next */
    public static void afterWater() {
        if (!late) return;
        draw();
        late = false;
        if (!laid) return;
        try {
            CoverDepths.after();
        } catch (RuntimeException | LinkageError e) {
            laid = false;
            fail(e);
        }
    }

    /** the particles, the sky's clouds and the rain are drawn */
    static void afterWeather() {
        if (!laid) return;
        try {
            CloudsOver.again();
        } catch (RuntimeException | LinkageError e) {
            laid = false;
            fail(e);
        }
    }

    /**
     * All that is see-through is drawn, the smoke is next: it lays what of it is behind the frame's depth under the cover
     * in the alpha, the rest over. Without the clouds' depth all of the smoke would lie over their thin parts.
     */
    static void beforeSmoke() {
        if (!laid) return;
        laid = false;
        if (!FrameCover.on()) return;
        try {
            CloudsOver.depth();
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /** this frame's clouds are laid after water and glass, the frame before them is CloudsOver.glass */
    public static boolean laid() {
        return laid;
    }

    /** the frame before the clouds were laid ({@link #laid}) */
    public static int glass() {
        return CloudsOver.glass();
    }

    private static void draw() {
        Layer layer = waiting;
        waiting = null;
        if (layer == null) return;
        drawing = true;
        try {
            layer.gunfeel$drawClouds();
            if (late) {
                CloudsOver.lay();
                laid = true;
            }
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        } finally {
            drawing = false;
        }
    }

    // a failure half way leaves a framebuffer bound that is not the frame's
    private static void fail(Throwable e) {
        broken = true;
        GunFeel.LOGGER.error("NTM's clouds could not be drawn after the fire, from now on they are drawn as NTM draws them", e);
        if (Minecraft.getInstance() != null) Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
    }

    /** the level is left */
    static void leave() {
        open(false);
        CloudsOver.leave();
    }
}
