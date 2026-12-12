package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import com.hbm.particle.ParticleSpentCasing;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.render.CameraFrame;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.mixins.early.EffectRendererAccess;
import acup.gunfeel.render.RenderFrame1710;
import acup.gunfeel.render.ViewBox;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;

// NTM's spent casings, drawn for less (MixinCasingDraw). NTM draws every casing alive each frame (12 s each: some 200
// under the fire of 32 AI mobs), wherever it lies. Here a casing's body is drawn only in the frame and within FAR
// blocks, at most Config.casingMax of them (the nearest; -1 no limit). The casings live, fall and smoke as before:
// their smoke is NTM's own.
public final class CasingCull {
    /** past this a casing (a tenth of a block) is under a pixel (CasingLimits) */
    static final double FAR = CasingLimits.FAR;
    // the game's list of particles NTM's casings are in (ParticleSpentCasing.getFXLayer)
    private static final int LAYER = 3;
    // the stand's switch
    static boolean on = true;
    /** the stand's control frame: no casing bodies at all */
    static boolean hidden;

    private static final ViewBox VIEW = new ViewBox();
    private static final List<ParticleSpentCasing> CASINGS = new ArrayList<>();
    private static double camX, camY, camZ;
    private static float partial;
    private static boolean limited;
    // which bodies are drawn: core's (CasingLimits)
    private static final CasingLimits<ParticleSpentCasing> LIMITS = new CasingLimits<>(new CasingLimits.Staff<>() {
        // the mixin not applied: NTM's casings as they are
        public boolean known(ParticleSpentCasing c) { return c instanceof CasingBody; }
        public float x(ParticleSpentCasing c) { return CasingCull.x(c); }
        public float y(ParticleSpentCasing c) { return CasingCull.y(c); }
        public float z(ParticleSpentCasing c) { return CasingCull.z(c); }
        // a casing's box with its spin, a quarter of a block to each side
        public boolean inView(float x, float y, float z) { return VIEW.cube(x, y, z, 0.25F); }
    });

    private CasingCull() {
    }

    // where NTM draws a casing (its middle), from the mod's camera
    static float x(ParticleSpentCasing c) {
        return (float) (c.prevPosX + (c.posX - c.prevPosX) * partial - camX);
    }

    static float y(ParticleSpentCasing c) {
        return (float) (c.prevPosY + (c.posY - c.prevPosY) * partial - camY - c.height / 4 + ((CasingBody) c).gunfeel$config().getScaleY() * 0.01);
    }

    static float z(ParticleSpentCasing c) {
        return (float) (c.prevPosZ + (c.posZ - c.prevPosZ) * partial - camZ);
    }

    static float partial() {
        return partial;
    }

    /**
     * The frame's casings, before CasingBatches draws them at the same place: each one's body taken for the instanced
     * draw, or left out, or left to NTM, which draws its particles after this. 26.2 does it in NTM's own loop.
     */
    static void draw(RenderSink sink) {
        CASINGS.clear();
        if (!Feature.CASINGS.on()) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.theWorld == null || !(mc.effectRenderer instanceof EffectRendererAccess effects)) return;
        List<?> layer = effects.gunfeel$layers()[LAYER];
        for (int i = 0, n = layer.size(); i < n; i++) if (layer.get(i) instanceof ParticleSpentCasing c) CASINGS.add(c);
        CasingInstances.begin();
        if (CASINGS.isEmpty()) return;
        CameraFrame frame = sink.frame();
        camX = frame.camX();
        camY = frame.camY();
        camZ = frame.camZ();
        partial = RenderFrame1710.partial();
        VIEW.frame();
        limited = LIMITS.begin(CASINGS, Config.casingMax);
        long number = RenderFrame1710.PORT.frameNumber();
        boolean pack = frame.translucency() == CameraFrame.SHADER_PACK;
        for (ParticleSpentCasing c : CASINGS)
            if (c instanceof CasingBody body && (!body(c) || !pack && CasingInstances.take(c, body.gunfeel$config()))) body.gunfeel$taken(number);
        CASINGS.clear();
    }

    /** bodies drawn in the last frame (the stands' count) */
    static int drawn() {
        return LIMITS.drawn();
    }

    static int alive() {
        return LIMITS.alive();
    }

    // whether the casing's body is drawn
    private static boolean body(ParticleSpentCasing c) {
        if (hidden) return false;
        if (!on || !limited) return true;
        return LIMITS.body(x(c), y(c), z(c));
    }

    /** the light where NTM takes it: at the casing's place, the packed light of the game */
    static int light(Entity c) {
        return c.worldObj.getLightBrightnessForSkyBlocks(GameMath.floor(c.prevPosX + (c.posX - c.prevPosX) * partial),
                GameMath.floor(c.prevPosY + (c.posY - c.prevPosY) * partial), GameMath.floor(c.prevPosZ + (c.posZ - c.prevPosZ) * partial), 0);
    }
}
