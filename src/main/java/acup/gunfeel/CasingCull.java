package acup.gunfeel;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.mixin.CasingInstanceAccess;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// NTM's spent casings, drawn for less (MixinCasingDraw). NTM draws every casing alive each frame (12 s each: some 200
// under the fire of 32 AI mobs), wherever it lies. Here a casing's body is drawn only in the frame and within FAR
// blocks, at most Config.casingMax of them (the nearest; -1 no limit). The casings live, fall and smoke as before:
// their smoke is NTM's own.
public final class CasingCull {
    /** past this a casing (a tenth of a block) is under a pixel (CasingLimits) */
    static final double FAR = CasingLimits.FAR;
    // the stand's switch (FireStand: casing=ntm|cull)
    static boolean on = true;
    /** the stand's control frame: no casing bodies at all (FireStand body-) */
    static boolean hidden;

    private static Frustum frustum;
    private static Vec3 cam;
    // which bodies are drawn: core's (CasingLimits)
    private static final CasingLimits<Object> LIMITS = new CasingLimits<>(new CasingLimits.Staff<>() {
        // the accessor not applied: NTM's casings as they are
        public boolean known(Object o) { return o instanceof CasingInstanceAccess; }
        // as the pose's matrix holds it (PoseStack.translate takes it in floats), so body() finds the same
        public float x(Object o) { return (float) ((CasingInstanceAccess) o).gunfeel$relX(); }
        public float y(Object o) {
            CasingInstanceAccess i = (CasingInstanceAccess) o;
            return (float) (i.gunfeel$relY() - i.gunfeel$heightQuarter() + i.gunfeel$scaleLift());
        }
        public float z(Object o) { return (float) ((CasingInstanceAccess) o).gunfeel$relZ(); }
        public boolean inView(float x, float y, float z) { return CasingCull.inView(x, y, z); }
    });

    private CasingCull() {
    }

    /** the frame's limit, before NTM's casings go to the renderer */
    public static void begin(List<?> instances, CameraRenderState camera) {
        //? if >=26 {
        frustum = camera.cullFrustum;
        //?} else {
        /*frustum = net.minecraft.client.Minecraft.getInstance().levelRenderer.getFrustum();
        *///?}
        cam = camera.pos;
        if (!LIMITS.begin(instances, Config.casingMax)) cam = null;
    }

    /** bodies drawn in the last frame (the stands' count) */
    static int drawn() {
        return LIMITS.drawn();
    }

    static int alive() {
        return LIMITS.alive();
    }

    /** whether a casing's body at this pose is drawn */
    public static boolean body(PoseStack stack) {
        if (hidden) return false;
        if (!on || cam == null) return true;
        var m = stack.last().pose();
        return LIMITS.body(m.m30(), m.m31(), m.m32());
    }

    // relative to the camera; a casing's box with its spin, a quarter of a block across
    private static boolean inView(float x, float y, float z) {
        if (frustum == null) return true;
        double ax = cam.x + x, ay = cam.y + y, az = cam.z + z;
        return frustum.isVisible(new AABB(ax - 0.25, ay - 0.25, az - 0.25, ax + 0.25, ay + 0.25, az + 0.25));
    }
}
