package acup.ntmarms;

import org.joml.Quaternionf;

import com.hbm.particle.casing.Casing;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.rendertype.RenderType;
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
    /** the floats a casing has in NTM's array: its place from the camera, its yaw, its pitch */
    static final int POSE = 5;
    // the stand's switch (FireStand: casing=ntm|cull)
    static boolean on = true;
    /** the stand's control frame: no casing bodies at all (FireStand body-) */
    static boolean hidden;

    private static Frustum frustum;
    private static Vec3 cam;
    private static float[] places = new float[256 * 3];
    // which bodies are drawn: core's (CasingLimits); the places come in an array
    private static final CasingLimits<Void> LIMITS = new CasingLimits<>(new CasingLimits.Staff<>() {
        public boolean known(Void v) { return false; }
        public float x(Void v) { return 0F; }
        public float y(Void v) { return 0F; }
        public float z(Void v) { return 0F; }
        public boolean inView(float x, float y, float z) { return CasingCull.inView(x, y, z); }
    });

    private CasingCull() {
    }

    /**
     * NTM's frame of casings, before it goes to the renderer: those whose body NTM is to draw are moved to the front of
     * its arrays, in their order; how many they are. The rest are not drawn, or the GPU's (CasingInstances). A frame is
     * filled anew by NTM each time it is taken.
     */
    public static int keep(Casing[] casings, float[] poses, int[] lights, int count, int[][] parts, RenderType type, CameraRenderState camera) {
        CasingInstances.begin();
        return keep(casings, poses, lights, count, camera, i -> own(casings[i], poses, i * POSE, lights[i]) || CasingInstances.take(type, casings[i], parts, poses, i * POSE, lights[i]));
    }

    // a case with a model of its own
    private static boolean own(Casing casing, float[] poses, int at, int light) {
        if (!acup.ntmarms.gl54.Gl54CaseModel.mine(casing)) return false;
        PoseStack stack = new PoseStack();
        place(stack, casing, poses, at);
        acup.ntmarms.gl54.Gl54CaseModel.add(stack.last(), light);
        return true;
    }

    static int keep(Casing[] casings, float[] poses, int[] lights, int count, CameraRenderState camera, java.util.function.IntPredicate taken) {
        begin(casings, poses, count, camera);
        int kept = 0;
        for (int i = 0; i < count; i++) {
            if (!body(i) || taken.test(i)) continue;
            if (kept != i) {
                casings[kept] = casings[i];
                lights[kept] = lights[i];
                System.arraycopy(poses, i * POSE, poses, kept * POSE, POSE);
            }
            kept++;
        }
        // NTM lets go of as many as it counts
        for (int i = kept; i < count; i++) casings[i] = null;
        return kept;
    }

    /** the frame's limit */
    private static void begin(Casing[] casings, float[] poses, int count, CameraRenderState camera) {
        frustum = camera.cullFrustum;
        cam = camera.pos;
        if (places.length < count * 3) places = new float[count * 6];
        for (int i = 0; i < count; i++) {
            places[i * 3] = poses[i * POSE];
            places[i * 3 + 1] = poses[i * POSE + 1] + casings[i].meshLift();
            places[i * 3 + 2] = poses[i * POSE + 2];
        }
        LIMITS.begin(places, count, Config.casingMax);
    }

    /** bodies drawn in the last frame (the stands' count) */
    static int drawn() {
        return LIMITS.drawn();
    }

    static int alive() {
        return LIMITS.alive();
    }

    /** whether the body of the frame's i-th casing is drawn */
    private static boolean body(int i) {
        if (hidden) return false;
        return !on || LIMITS.body(places[i * 3], places[i * 3 + 1], places[i * 3 + 2]);
    }

    private static final Quaternionf TURN = new Quaternionf();

    /** the pose NTM gives the casing's model (CasingParticleGroup.Frame.drawMeshes, its steps in its order) */
    static void place(PoseStack stack, Casing casing, float[] poses, int at) {
        stack.translate(poses[at], poses[at + 1] + casing.meshLift(), poses[at + 2]);
        stack.scale(Casing.MESH_SCALE, Casing.MESH_SCALE, Casing.MESH_SCALE);
        stack.mulPose(TURN.rotationY((180F - poses[at + 3]) * (float) (Math.PI / 180.0)));
        stack.mulPose(TURN.rotationX(-poses[at + 4] * (float) (Math.PI / 180.0)));
        stack.scale(casing.scaleX(), casing.scaleY(), casing.scaleZ());
    }

    // relative to the camera; a casing's box with its spin, a quarter of a block across
    private static boolean inView(float x, float y, float z) {
        if (frustum == null) return true;
        double ax = cam.x + x, ay = cam.y + y, az = cam.z + z;
        return frustum.isVisible(new AABB(ax - 0.25, ay - 0.25, az - 0.25, ax + 0.25, ay + 0.25, az + 0.25));
    }
}
