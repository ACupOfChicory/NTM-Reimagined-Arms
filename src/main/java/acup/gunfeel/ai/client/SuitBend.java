package acup.gunfeel.ai.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.SuitBendBase;

import com.hbm.render.loader.GroupObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;


/**
 * An NTM suit's own mesh (HEV, T-51 and the rest) bent at the bots' knee or elbow (BotModel): the limb's group is cut
 * once by the plane of the joint, the half above drawn as the thigh or the upper arm, the half below as the shin or the
 * forearm: two rigid pieces, each as the box under it, nothing joining them (the owner's, 12-11: «чисто поделить на
 * два куска и не пытаться связать их»; till then a band stretched across the cut). The halves are drawn by the GPU
 * (ArmorInstances.takeHalves) and their hits taken as a straight piece's (NtmMeshHits.group); NTM's way on the CPU
 * (Drawing) where the GPU's is off.
 *
 * <p>Built once per group and plane.
 */
public final class SuitBend {
    private static final int STRIDE = SuitBendBase.STRIDE, QUAD = SuitBendBase.QUAD;
    /** a vertex this close to the plane is on it, px */
    static final float ON = SuitBendBase.ON;
    /** off: the mesh rigid on the upper part, as NTM draws it (the stand's "before") */
    public static volatile boolean on = !Boolean.getBoolean("ntmgunfeel.suitBendOff");

    /**
     * A group cut by the joint's plane: the faces above it (whole, or their part above), those below, and the seam:
     * each edge of an upper face that lies on the plane, its two ends ({@code A}, {@code B} as the upper face runs) of
     * {@link GroupObject#STRIDE} floats each. A half with no faces is null.
     */
    public record Cut(@Nullable GroupObject upper, @Nullable GroupObject lower, float[] seam) {
        public int seamEdges() {
            return seam.length / (2 * STRIDE);
        }
    }

    /** the cuts by group (NTM's meshes, dropped with them on a reload) and by plane and shading */
    private static final Map<GroupObject, Planes> CUTS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** a group's cuts by plane and shading (the key {@link #cut} makes), replaced whole when one is added */
    private record Planes(int[] keys, Cut[] cuts) {
    }

    private SuitBend() {
    }

    /** the group cut at {@code y = plane} of its own frame (y down the limb), built once */
    public static Cut cut(GroupObject group, boolean smoothing, float plane) {
        int key = Math.round(plane * 1000F) * 2 + (smoothing ? 1 : 0);
        Cut found = find(CUTS.get(group), key);
        if (found != null) return found;
        synchronized (CUTS) {
            Planes planes = CUTS.get(group);
            found = find(planes, key);
            if (found != null) return found;
            Cut cut = cut(group.name, group.quads(smoothing), group.faceCount(), plane);
            int n = planes == null ? 0 : planes.keys().length;
            int[] keys = planes == null ? new int[1] : java.util.Arrays.copyOf(planes.keys(), n + 1);
            Cut[] cuts = planes == null ? new Cut[1] : java.util.Arrays.copyOf(planes.cuts(), n + 1);
            keys[n] = key;
            cuts[n] = cut;
            CUTS.put(group, new Planes(keys, cuts));
            return cut;
        }
    }

    private static @Nullable Cut find(@Nullable Planes planes, int key) {
        if (planes == null) return null;
        int[] keys = planes.keys();
        for (int i = 0; i < keys.length; i++) if (keys[i] == key) return planes.cuts()[i];
        return null;
    }

    /** the faces ({@code quads}: four corners of {@link GroupObject#STRIDE} floats each) cut at y = plane (SuitBendBase), each half a group named as the whole */
    static Cut cut(String name, float[] quads, int faces, float plane) {
        var h = SuitBendBase.cut(quads, faces, plane);
        return new Cut(group(name, h.upper(), h.upperNormals()), group(name, h.lower(), h.lowerNormals()), h.seam());
    }

    private static @Nullable GroupObject group(String name, float[] quads, float[] normals) {
        return quads.length == 0 ? null : new GroupObject(name, quads, normals);
    }

    // ---------------------------------------------------------------- the joint

    /** a split limb's joint in its mesh's frame: the plane (y) cut at, the lower part's turn there and its pivot */
    public record Bent(float plane, Matrix4f turn, Vector3f pivot) {
    }

    /**
     * The joint of a split limb (BotModel) as its mesh is drawn: {@code parent} the pose the limb hangs from, {@code
     * mesh} the mesh's pose on it. Null for a limb not split, or a mesh not standing along the limb.
     */
    public static @Nullable Bent bent(Matrix4fc parent, net.minecraft.client.model.geom.ModelPart limb, Matrix4fc mesh) {
        Matrix4f turn = new Matrix4f();
        Vector3f pivot = new Vector3f();
        return bent(parent, limb, mesh, turn, pivot) ? new Bent(pivot.y, turn, pivot) : null;
    }

    // bent's and draw's steps, each frame's the same objects: the render thread's alone (NTM's suits are drawn there)
    private static final PoseStack OWN = new PoseStack(), CHILD = new PoseStack();
    //? if >=26 {
    private static final PoseStack.Pose LOWER = new PoseStack.Pose();
    //?} else {
    /*// (1.21.1's Pose has no public constructor nor mulPose: the lower half's pose is a stack's)
    private static final PoseStack LOWER = new PoseStack();
    *///?}

    /** {@link #bent(Matrix4fc, net.minecraft.client.model.geom.ModelPart, Matrix4fc)} into {@code turn} and {@code pivot} (its y the plane): false for none */
    public static boolean bent(Matrix4fc parent, net.minecraft.client.model.geom.ModelPart limb, Matrix4fc mesh, Matrix4f turn, Vector3f pivot) {
        net.minecraft.client.model.geom.ModelPart lower = BotModel.lower(limb);
        if (lower == null) return false;
        OWN.setIdentity();
        limb.translateAndRotate(OWN);
        CHILD.setIdentity();
        lower.translateAndRotate(CHILD);
        var rest = lower.getInitialPose();
        //? if >=26 {
        return SuitBendBase.joint(parent, OWN.last().pose(), mesh, CHILD.last().pose(), rest.x(), rest.y(), rest.z(), rest.xRot(), rest.yRot(), rest.zRot(),
                rest.xScale(), rest.yScale(), rest.zScale(), turn, pivot);
        //?} else {
        /*return SuitBendBase.joint(parent, OWN.last().pose(), mesh, CHILD.last().pose(), rest.x, rest.y, rest.z, rest.xRot, rest.yRot, rest.zRot,
                1F, 1F, 1F, turn, pivot);
        *///?}
    }

    // ---------------------------------------------------------------- drawing

    /**
     * A bent limb's piece as submitted (MixinBotSuitFit), drawn later in the frame (the feature's build): the joint, the
     * cut, the light and the colour kept on it till then. Once drawn it is free for the next limb, so a frame makes none
     * after the first; one submitted and never drawn is left to the collector.
     */
    public static final class Drawing implements net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer {
        private static final java.util.ArrayDeque<Drawing> FREE = new java.util.ArrayDeque<>();
        /** the joint: the lower part's turn and its pivot (its y the plane cut at) */
        public final Matrix4f turn = new Matrix4f();
        public final Vector3f pivot = new Vector3f();
        private @Nullable Cut cut;
        private @Nullable GroupObject group;
        private String bone = "";
        private int light, color;
        private boolean smoothing, taken;

        private Drawing() {
        }

        /** a free one (its joint to be set by {@link SuitBend#bent(Matrix4fc, net.minecraft.client.model.geom.ModelPart, Matrix4fc, Matrix4f, Vector3f)}) */
        public static Drawing take() {
            Drawing d;
            synchronized (FREE) {
                d = FREE.poll();
            }
            if (d == null) d = new Drawing();
            d.taken = true;
            return d;
        }

        /** back unused */
        public void free() {
            cut = null;
            group = null;
            if (!taken) return;
            taken = false;
            synchronized (FREE) {
                FREE.push(this);
            }
        }

        /** the piece to draw: NTM's group of the suit's mesh cut at the joint, as NTM would draw it whole */
        public Drawing of(Cut cut, GroupObject group, String bone, int light, int color, boolean smoothing) {
            this.cut = cut;
            this.group = group;
            this.bone = bone;
            this.light = light;
            this.color = color;
            this.smoothing = smoothing;
            return this;
        }

        @Override
        public void render(PoseStack.Pose pose, VertexConsumer buffer) {
            Cut c = cut;
            GroupObject g = group;
            if (c == null || g == null) return;
            try {
                draw(c, pose, buffer, light, color, smoothing, turn);
                if (capture != null) record(bone, g, smoothing, c, pose, new Bent(pivot.y, turn, pivot),
                        //? if >=26 {
                        net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position());
                        //?} else {
                        /*net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
                        *///?}
            } finally {
                free();
            }
        }
    }


    /**
     * The cut group drawn on the CPU: its upper half in {@code pose}, the lower one in {@code pose} times {@code bend}
     * (the lower part's turn on the joint, in the group's frame)
     */
    public static void draw(Cut cut, PoseStack.Pose pose, VertexConsumer buffer, int light, int color, boolean smoothing, Matrix4fc bend) {
        if (cut.upper() != null) cut.upper().emit(pose, buffer, light, color, smoothing);
        if (cut.lower() == null) return;
        //? if >=26 {
        PoseStack.Pose lower = LOWER;
        lower.set(pose);
        lower.mulPose(bend);
        //?} else {
        /*LOWER.setIdentity();
        LOWER.last().pose().set(pose.pose());
        LOWER.last().normal().set(pose.normal());
        LOWER.mulPose(new Matrix4f(bend));
        PoseStack.Pose lower = LOWER.last();
        *///?}
        cut.lower().emit(lower, buffer, light, color, smoothing);
    }

    // ---------------------------------------------------------------- the stand's record

    /** the stand's record of each split limb's mesh as drawn (SuitBendStand), by NTM's bone; null when not recording */
    public static volatile java.util.@Nullable Map<String, Drawn> capture;

    /**
     * A limb's mesh in the world as drawn this frame, triangles of 9 numbers: bent (the two halves) and rigid
     * (the whole mesh on the upper part, as NTM draws it); the joint, the hinge's line across the limb, the upper part's
     * way up and the lower part's way down.
     */
    public record Drawn(List<double[]> bent, List<double[]> rigid, org.joml.Vector3d pivot, Vector3f across, Vector3f up, Vector3f down) {
    }

    /** the group as {@link #draw} puts it, and as NTM would, into {@link #capture} */
    public static void record(String bone, GroupObject group, boolean smoothing, Cut cut, PoseStack.Pose pose, Bent bent,
            net.minecraft.world.phys.Vec3 camera) {
        var into = capture;
        if (into == null) return;
        Matrix4f upper = new Matrix4f(pose.pose()), lower = new Matrix4f(pose.pose()).mul(bent.turn());
        Vector3f at = upper.transformPosition(new Vector3f(bent.pivot()));
        Drawn d = into.computeIfAbsent(bone, b -> new Drawn(new ArrayList<>(), new ArrayList<>(),
                new org.joml.Vector3d(at.x + camera.x, at.y + camera.y, at.z + camera.z), upper.transformDirection(new Vector3f(1, 0, 0)).normalize(),
                upper.transformDirection(new Vector3f(0, -1, 0)).normalize(), lower.transformDirection(new Vector3f(0, 1, 0)).normalize()));
        quads(d.rigid(), group.quads(smoothing), upper, camera);
        if (cut.upper() != null) quads(d.bent(), cut.upper().quads(smoothing), upper, camera);
        if (cut.lower() != null) quads(d.bent(), cut.lower().quads(smoothing), lower, camera);
    }

    private static void quads(List<double[]> out, float[] q, Matrix4f m, net.minecraft.world.phys.Vec3 camera) {
        for (int f = 0; f < q.length; f += QUAD) {
            double[] a = world(m, q, f, camera), b = world(m, q, f + STRIDE, camera), c = world(m, q, f + 2 * STRIDE, camera), d = world(m, q, f + 3 * STRIDE, camera);
            out.add(tri(a, b, c));
            out.add(tri(a, c, d));
        }
    }

    private static double[] world(Matrix4f m, float[] d, int i, net.minecraft.world.phys.Vec3 camera) {
        Vector3f p = m.transformPosition(d[i], d[i + 1], d[i + 2], new Vector3f());
        return new double[] { p.x + camera.x, p.y + camera.y, p.z + camera.z };
    }

    private static double[] tri(double[] a, double[] b, double[] c) {
        return new double[] { a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2] };
    }
}
