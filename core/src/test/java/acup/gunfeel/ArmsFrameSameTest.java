package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// A4b: 26.2's Arms as it was (main 479e157, word for word on stand-ins of the game's types with the same names and
// members: the item's id read off it, the playing animation a field, draw a flag) against core's ArmsFrame on the same
// stand-ins, through a long run of random frames: every field after each frame and every answer, floats by bits
class ArmsFrameSameTest {
    // the game's types as Arms reads them
    static final class Item {
        final String id;

        Item(String id) {
            this.id = id;
        }
    }

    static final class ItemStack {
        final Item item;

        ItemStack(Item item) {
            this.item = item;
        }

        Item getItem() {
            return item;
        }
    }

    static final class PoseStack {
        final Matrix4f m = new Matrix4f();

        PoseStack last() {
            return this;
        }

        Matrix4f pose() {
            return m;
        }
    }

    static final class Group {
        final String name;
        final float[] bounds, quads;

        Group(String name, float[] bounds, float[] quads) {
            this.name = name;
            this.bounds = bounds;
            this.quads = quads;
        }
    }

    static final class HFRWavefrontObject {
        final Group[] groups;

        HFRWavefrontObject(Group[] groups) {
            this.groups = groups;
        }
    }

    record Port(HFRWavefrontObject model) implements GunGeometryBase.Model {
        @Override
        public int groups() {
            return model.groups.length;
        }

        @Override
        public String name(int p) {
            return model.groups[p].name;
        }

        @Override
        public float[] bounds(int p) {
            return model.groups[p].bounds;
        }

        @Override
        public float[] quads(int p) {
            return model.groups[p].quads;
        }
    }

    static final class GunGeometry extends GunGeometryBase {
        final HFRWavefrontObject model;

        GunGeometry(HFRWavefrontObject model, BitSet parts, int variant) {
            super(new Port(model), parts, variant);
            this.model = model;
        }
    }

    static final class SubmitNodeCollector {
    }

    static Object anim;

    static final class Old {
        static boolean drew;

        // draw keeps the gun's rest entry, not yet valid until a rest frame (Arms.draw → ArmPoses.begin with atRest false)
        static void draw(SubmitNodeCollector collector, int light) {
            drew = true;
            if (keepRest) GUN_REST.computeIfAbsent(geometry, k -> new ArmPoses.GunRest());
        }

        // off for the byte count: the stand-in's own entry is not Arms' bytes
        static boolean keepRest = true;

        // every variant of a gun seen so far (a weapon mod can change which parts NTM draws), and the one in hand
        private static final Map<Item, List<GunGeometry>> VARIANTS = new IdentityHashMap<>();
        private static final Map<Item, GunGeometry> CURRENT = new IdentityHashMap<>();
        private static final Map<GunGeometry, float[][]> GRIP_CACHE = new IdentityHashMap<>();
        // the gun body and the parts each hand holds relative to the aimed gun frame while no animation plays, per gun variant
        private static final Map<GunGeometry, ArmPoses.GunRest> GUN_REST = new IdentityHashMap<>();

        // each arm at rest, per gun variant: during animations the arm keeps this length and thickness
        private static final Map<GunGeometry, ArmRest[]> ARM_REST = new IdentityHashMap<>();

        private static final Matrix4f CAMERA = new Matrix4f();
        private static final Matrix4f KICKED = new Matrix4f();
        // gun frame after aiming, before the model kick
        private static final Matrix4f AIMED = new Matrix4f();
        private static final Matrix4f BODY = new Matrix4f();
        // body frame relative to the gun frame (after the kick), from the previous frame
        private static final Matrix4f REL = new Matrix4f();
        private static boolean haveRel;
        private static Item relItem;
        private static int gripVersion = -1;

        // pose of the part each hand moves with (armPartRight / armPartLeft), this frame
        // [2], [3]: the part the right / left hand carries things within (armRightCarry / armLeftCarry)
        private static final Matrix4f[] FOLLOW = {new Matrix4f(), new Matrix4f(), new Matrix4f(), new Matrix4f()};
        private static final boolean[] HAVE_FOLLOW = new boolean[4];
        private static final int[] FOLLOW_ID = {-1, -1, -1, -1};

        // the parts NTM drew this frame (of the first model it drew) and where
        private static final int MAX_PARTS = 128;
        private static final Matrix4f FROM_ALIGNED = new Matrix4f();
        private static final int[] FRAME_PART = new int[MAX_PARTS];
        private static final Matrix4f[] FRAME_POSE = new Matrix4f[MAX_PARTS];
        private static int frameParts;
        private static HFRWavefrontObject frameModel;

        private static Item item;
        private static GunGeometry geometry;
        private static boolean capturing, haveCamera;
        private static boolean pistolHoldFrame;


        // A gun's rest pose is read while no animation moves it. Taken in hand for the first time it plays its draw
        // animation, so the arms would wait for it to end: that frame the gun is first run through its renderer with
        // the animations held still and drawn nowhere (measuring), only to read the pose.
        public static boolean measuring;
        private static final Map<Item, Integer> MEASURES = new IdentityHashMap<>();

        // its rest pose not read yet (a few tries per gun: one whose pose cannot be read is not run twice every frame)
        public static boolean needsMeasure(Item held) {
            GunGeometry g = CURRENT.get(held);
            if (g != null && g.aligned()) {
                ArmPoses.GunRest gr = GUN_REST.get(g);
                if (gr != null && gr.valid) return false;
            }
            return MEASURES.merge(held, 1, Integer::sum) <= 5;
        }

        // the variant of the gun last drawn in hand
        public static GunGeometry geometry(Item item) {
            GunGeometry g = CURRENT.get(item);
            return g != null && g.aligned() ? g : null;
        }

        public static void begin(ItemStack stack) {
            resetPistolHoldFrame();
            item = stack.getItem();
            geometry = null;
            haveCamera = false;
            frameModel = null;
            frameParts = 0;
            java.util.Arrays.fill(HAVE_FOLLOW, false);
            java.util.Arrays.fill(FOLLOW_ID, -1);
            capturing = true;
            // ArmLayers.newFrame(): the version's
        }

        static void resetPistolHoldFrame() {
            pistolHoldFrame = false;
        }

        // a standardAimingTransform call: only NTM's placing call sets it, a later one in the frame (the heavy
        // revolver's kick) keeps what the placing call set
        public static void pistolHoldFrame(boolean placing, boolean placed) {
            if (placing) pistolHoldFrame = placed;
        }

        static boolean pistolHoldFrame() {
            return pistolHoldFrame;
        }

        // frame before NTM's setupFirstPerson: camera-fixed, +X left, +Y up, +Z forward
        public static void cameraFrame(PoseStack pose) {
            CAMERA.set(pose.last().pose());
            haveCamera = true;
        }

        // gun frame after aiming, before the model kick
        public static void aimFrame(PoseStack pose) {
            AIMED.set(pose.last().pose());
        }

        // gun frame after the kick, right before NTM draws the model
        public static void gunFrame(PoseStack pose) {
            KICKED.set(pose.last().pose());
        }

        // the stand (ScopeSmokeStand): the gun's origin as drawn last, in the camera's frame and in the pose's own
        static Vector3f[] standGun() {
            return new Vector3f[] {new Matrix4f(CAMERA).invert().mul(KICKED).transformPosition(new Vector3f()), KICKED.transformPosition(new Vector3f())};
        }

        public static void part(PoseStack pose, HFRWavefrontObject model, int part) {
            if (!capturing) return;
            if (frameModel == null) {
                frameModel = model;
                FOLLOW_ID[0] = partByName(model, Config.armPartRight);
                FOLLOW_ID[1] = partByName(model, Config.armPartLeft);
                FOLLOW_ID[2] = partByName(model, ArmTimeline.carry(0).part());
                FOLLOW_ID[3] = partByName(model, ArmTimeline.carry(1).part());
            }
            if (model != frameModel) return;
            if (frameParts < MAX_PARTS) {
                if (FRAME_POSE[frameParts] == null) FRAME_POSE[frameParts] = new Matrix4f();
                FRAME_POSE[frameParts].set(pose.last().pose());
                FRAME_PART[frameParts++] = part;
            }
            for (int i = 0; i < 4; i++) {
                if (!HAVE_FOLLOW[i] && FOLLOW_ID[i] >= 0 && part == FOLLOW_ID[i]) {
                    FOLLOW[i].set(pose.last().pose());
                    HAVE_FOLLOW[i] = true;
                }
            }
        }

        private static int partByName(HFRWavefrontObject model, String name) {
            if (name == null || name.isEmpty()) return -1;
            for (int i = 0; i < model.groups.length; i++) if (model.groups[i].name.equalsIgnoreCase(name)) return i;
            return -1;
        }

        // the right-hand grip as drawn this frame, in the pose stack's space (after end())
        public static boolean rightGripRendered(Item held, Vector3f out) {
            if (!haveRel || relItem != held || geometry(held) == null) return false;
            float[] right = grips(held)[0];
            REL.transformPosition(right[0], right[1], right[2], out);
            KICKED.transformPosition(out);
            return true;
        }

        // the gun's two ends along its length as placed this frame without the model kick, in the pose stack's space
        public static boolean gunEndsAimed(Item held, Vector3f back, Vector3f front) {
            if (!haveRel || relItem != held || geometry(held) == null) return false;
            GunGeometry g = geometry(held);
            // KICKED·REL is the body as drawn, AIMED·REL the same before the kick
            AIMED.transformPosition(REL.transformPosition(0F, 0F, g.minZ, back));
            AIMED.transformPosition(REL.transformPosition(0F, 0F, g.maxZ, front));
            return true;
        }

        // the corners of the gun's cloud of vertices (GunGeometry.extremes) as placed this frame without the model kick, in
        // the pose stack's space; null while the gun is not known yet
        public static Vector3f[] gunExtremesAimed(Item held) {
            if (!haveRel || relItem != held || geometry(held) == null) return null;
            Vector3f[] in = geometry(held).extremes();
            Vector3f[] out = new Vector3f[in.length];
            for (int i = 0; i < in.length; i++) out[i] = AIMED.transformPosition(REL.transformPosition(in[i], new Vector3f()));
            return out;
        }

        // the middle of the gun's cloud of vertices (their mean across, halfway along) as placed this frame without the
        // model kick, in the pose stack's space
        public static boolean gunMiddleAimed(Item held, Vector3f out) {
            if (!haveRel || relItem != held || geometry(held) == null) return false;
            GunGeometry g = geometry(held);
            AIMED.transformPosition(REL.transformPosition(g.meanX, g.meanY, (g.minZ + g.maxZ) / 2F, out));
            return true;
        }

        // the same as drawn this frame
        public static boolean gunMiddleRendered(Item held, Vector3f out) {
            if (!haveRel || relItem != held || geometry(held) == null) return false;
            GunGeometry g = geometry(held);
            KICKED.transformPosition(REL.transformPosition(g.meanX, g.meanY, (g.minZ + g.maxZ) / 2F, out));
            return true;
        }

        // the gun's two ends along its length (model z min / max) as drawn this frame, in the pose stack's space
        public static boolean gunEndsRendered(Item held, Vector3f back, Vector3f front) {
            if (!haveRel || relItem != held || geometry(held) == null) return false;
            GunGeometry g = geometry(held);
            KICKED.transformPosition(REL.transformPosition(0F, 0F, g.minZ, back));
            KICKED.transformPosition(REL.transformPosition(0F, 0F, g.maxZ, front));
            return true;
        }

        // pivot (right-hand grip) and gun length in the gun frame, for the model kick
        public static float kickFrame(Item held, Vector3f pivot) {
            if (!haveRel || relItem != held || geometry(held) == null) return 0F;
            float[] right = grips(held)[0];
            REL.transformPosition(right[0], right[1], right[2], pivot);
            GunGeometry g = geometry(held);
            Vector3f a = REL.transformPosition(0F, 0F, g.minZ, new Vector3f());
            Vector3f b = REL.transformPosition(0F, 0F, g.maxZ, new Vector3f());
            return a.distance(b);
        }

        public static void end(ItemStack stack, SubmitNodeCollector collector, int light, boolean drawArms) {
            capturing = false;
            geometry = variant();
            int body = -1;
            if (geometry != null) {
                // the body: the gun's biggest part (smaller parts may be drawn first, moved by an animation)
                for (int k = 0; k < frameParts && body < 0; k++) if (FRAME_PART[k] < 0 || FRAME_PART[k] == geometry.bodyPart) body = k;
            }
            if (body < 0) {
                haveRel = false;
                return;
            }
            BODY.set(FRAME_POSE[body]);
            if (!geometry.aligned()) {
                // how the renderer turns the model and places its parts, read while no animation moves them
                if (anim == null) {
                    Matrix4f rel = new Matrix4f(KICKED).invert().mul(BODY);
                    org.joml.Matrix3f r = new org.joml.Matrix3f();
                    rel.get3x3(r);
                    Matrix4f toBody = new Matrix4f(BODY).invert();
                    for (int k = 0; k < frameParts; k++) {
                        int p = FRAME_PART[k];
                        if (p >= 0 && geometry.partRest[p] == null) geometry.partRest[p] = new Matrix4f(toBody).mul(FRAME_POSE[k]);
                    }
                    geometry.align(r);
                }
                if (!geometry.aligned()) {
                    haveRel = false;
                    return;
                }
            }
            // model space -> the gun's aligned frame (a whole-quarter-turn rotation: its inverse is its transpose)
            Matrix4f fromAligned = new Matrix4f().set(new org.joml.Matrix3f(geometry.toAligned).transpose());
            FROM_ALIGNED.set(fromAligned);
            BODY.mul(fromAligned);
            for (int i = 0; i < 4; i++) if (HAVE_FOLLOW[i]) FOLLOW[i].mul(fromAligned);
            REL.set(KICKED).invert().mul(BODY);
            haveRel = true;
            relItem = item;
            if (measuring) {
                if (!haveCamera) return;
                ArmPoses.GunRest gr = GUN_REST.computeIfAbsent(geometry, k -> new ArmPoses.GunRest());
                Matrix4f aimedInv = new Matrix4f(AIMED).invert();
                gr.body.set(aimedInv).mul(BODY);
                for (int i = 0; i < 2; i++) gr.hold[i].set(aimedInv).mul(HAVE_FOLLOW[i] ? FOLLOW[i] : BODY);
                gr.valid = true;
                return;
            }
            if (drawArms && haveCamera && Config.arms) draw(collector, light);
        }

        // The variant matching the parts drawn this frame. A new variant is only taken while no animation
        // plays (animations may hide parts for a moment); during one the gun keeps its current variant.
        private static GunGeometry variant() {
            if (frameModel == null || frameParts == 0) return null;
            BitSet drawn = new BitSet();
            for (int k = 0; k < frameParts; k++) {
                if (FRAME_PART[k] < 0) drawn.set(0, frameModel.groups.length);
                else if (FRAME_PART[k] < frameModel.groups.length) drawn.set(FRAME_PART[k]);
            }
            List<GunGeometry> list = VARIANTS.computeIfAbsent(item, k -> new ArrayList<>());
            GunGeometry g = null;
            for (GunGeometry v : list) if (v.model == frameModel && v.parts.equals(drawn)) g = v;
            if (g == null && anim == null && !drawn.isEmpty()) {
                g = new GunGeometry(frameModel, drawn, list.size());
                list.add(g);
            }
            if (g == null) g = CURRENT.get(item);
            if (g != null) CURRENT.put(item, g);
            return g;
        }

        private static float[][] grips(Item held) {
            if (gripVersion != Grips.version()) {
                GRIP_CACHE.clear();
                PROFILE_CACHE.clear();
                gripVersion = Grips.version();
            }
            return GRIP_CACHE.computeIfAbsent(geometry(held), geo -> {
                Grips.Grip g = Grips.get(held.id, geo.missing);
                float[] r = g.rightAt() != null ? g.rightAt() : geo.grip(g.right());
                float[] l = g.leftAt() != null ? g.leftAt() : geo.grip(g.left());
                return new float[][] {r, l, geo.holdCenter(r), geo.holdCenter(l)};
            });
        }

        private static final int PROFILE_STEPS = 64;
        private static final Map<GunGeometry, float[][][]> PROFILE_CACHE = new IdentityHashMap<>();

        // the path each hand slides along: the gun's surface from stock to muzzle at that hand's x/y fractions
        private static float[][][] profiles(Item held) {
            grips(held); // keeps the caches in step with the grip file
            return PROFILE_CACHE.computeIfAbsent(geometry(held), geo -> {
                Grips.Grip g = Grips.get(held.id, geo.missing);
                float[] r = g.rightAt() != null ? geo.fractions(g.rightAt()) : g.right();
                float[] l = g.leftAt() != null ? geo.fractions(g.leftAt()) : g.left();
                return new float[][][] {geo.profile(r[0], r[1], PROFILE_STEPS), geo.profile(l[0], l[1], PROFILE_STEPS)};
            });
        }

        // the part's pose this frame (in the gun's aligned frame), or null when it was not drawn
        static List<String> editorParts() {
            if (frameModel == null) return List.of();
            var names = new ArrayList<String>();
            for (var group : frameModel.groups) names.add(group.name);
            return names;
        }

        // the arm editor: the part was drawn in the last frame (a path key on it moves the hand); no frame yet = drawn
        static boolean editorPartDrawn(String name, int nth) {
            return frameModel == null || partPose(name, nth) != null;
        }

        static Matrix4f partPose(String name, int nth) {
            int id = partByName(frameModel, name);
            if (id < 0) return null;
            int found = -1, n = 0;
            for (int k = 0; k < frameParts; k++) {
                if (FRAME_PART[k] != id) continue;
                if (nth < 0 || n == nth) found = k;
                if (n++ == nth) break;
            }
            return found < 0 ? null : new Matrix4f(FRAME_POSE[found]).mul(FROM_ALIGNED);
        }

    }

    static final class Now extends ArmsFrame<Item, HFRWavefrontObject, GunGeometry> {
        @Override
        protected int groups(HFRWavefrontObject model) {
            return model.groups.length;
        }

        @Override
        protected String groupName(HFRWavefrontObject model, int group) {
            return model.groups[group].name;
        }

        @Override
        protected GunGeometry geometry(HFRWavefrontObject model, BitSet drawn, int variant) {
            return new GunGeometry(model, drawn, variant);
        }

        @Override
        protected HFRWavefrontObject model(GunGeometry geometry) {
            return geometry.model;
        }

        @Override
        protected boolean animating() {
            return anim != null;
        }

        @Override
        protected String id(Item item) {
            return item.id;
        }
    }

    // a box's six faces as quads, STRIDE floats a vertex
    static float[] box(float[] b) {
        float[] q = new float[6 * 4 * GunGeometryBase.STRIDE];
        int k = 0;
        int[][] faces = {{0, 0}, {0, 1}, {1, 0}, {1, 1}, {2, 0}, {2, 1}};
        for (int[] f : faces) {
            int ax = f[0], u = (ax + 1) % 3, v = (ax + 2) % 3;
            for (int c = 0; c < 4; c++) {
                float[] p = new float[3];
                p[ax] = f[1] == 0 ? b[ax] : b[ax + 3];
                p[u] = (c == 1 || c == 2) ? b[u + 3] : b[u];
                p[v] = c >= 2 ? b[v + 3] : b[v];
                q[k] = p[0];
                q[k + 1] = p[1];
                q[k + 2] = p[2];
                k += GunGeometryBase.STRIDE;
            }
        }
        return q;
    }

    static HFRWavefrontObject model(SplittableRandom r, int groups) {
        Group[] g = new Group[groups];
        for (int p = 0; p < groups; p++) {
            float x = f(r, 0.5), y = f(r, 0.5), z = f(r, 3);
            float[] b = {x, y, z, x + 0.05F + (float) r.nextDouble() * 0.6F, y + 0.05F + (float) r.nextDouble() * 0.5F, z + 0.1F + (float) r.nextDouble() * 4F};
            g[p] = new Group(r.nextInt(15) == 0 ? "" : "G" + p, b, box(b));
        }
        return new HFRWavefrontObject(g);
    }

    static float f(SplittableRandom r, double s) {
        return (float) ((r.nextDouble() * 2 - 1) * s);
    }

    // a pose: whole quarter turns with a little wobble (a gun as NTM turns it), moved; or anything
    static void pose(SplittableRandom r, Matrix4f m) {
        m.identity().translate(f(r, 2), f(r, 2), f(r, 2));
        if (r.nextInt(4) == 0) m.rotateXYZ(f(r, 3), f(r, 3), f(r, 3));
        else m.rotateXYZ(r.nextInt(4) * (float) Math.PI / 2 + f(r, 0.1), r.nextInt(4) * (float) Math.PI / 2 + f(r, 0.1), r.nextInt(4) * (float) Math.PI / 2 + f(r, 0.1));
        if (r.nextInt(3) == 0) m.scale(0.2F + (float) r.nextDouble());
    }

    static void same(Matrix4fc a, Matrix4fc b, String at) {
        for (int c = 0; c < 4; c++) for (int k = 0; k < 4; k++) assertEquals(Float.floatToRawIntBits(a.get(c, k)), Float.floatToRawIntBits(b.get(c, k)), at + " [" + c + "," + k + "]");
    }

    static void same(Vector3f a, Vector3f b, String at) {
        assertEquals(Float.floatToRawIntBits(a.x), Float.floatToRawIntBits(b.x), at + " x");
        assertEquals(Float.floatToRawIntBits(a.y), Float.floatToRawIntBits(b.y), at + " y");
        assertEquals(Float.floatToRawIntBits(a.z), Float.floatToRawIntBits(b.z), at + " z");
    }

    static void same(float[] a, float[] b, String at) {
        assertEquals(a == null, b == null, at);
        if (a == null) return;
        assertEquals(a.length, b.length, at);
        for (int i = 0; i < a.length; i++) assertEquals(Float.floatToRawIntBits(a[i]), Float.floatToRawIntBits(b[i]), at + " [" + i + "]");
    }

    // the old geometry and the new one stand for each other (the same variant of the same gun, read alike)
    static void same(GunGeometry a, GunGeometry b, Map<GunGeometry, GunGeometry> pairs, String at) {
        assertEquals(a == null, b == null, at);
        if (a == null) return;
        GunGeometry was = pairs.putIfAbsent(a, b);
        assertTrue(was == null || was == b, at + " pair");
        assertTrue(a.model == b.model && a.parts.equals(b.parts) && a.variant == b.variant, at + " variant");
        assertEquals(a.aligned(), b.aligned(), at + " aligned");
        for (int c = 0; c < 3; c++) for (int k = 0; k < 3; k++) assertEquals(Float.floatToRawIntBits(a.toAligned.get(c, k)), Float.floatToRawIntBits(b.toAligned.get(c, k)), at + " toAligned");
        for (int p = 0; p < a.partRest.length; p++) {
            assertEquals(a.partRest[p] == null, b.partRest[p] == null, at + " partRest " + p);
            if (a.partRest[p] != null) same(a.partRest[p], b.partRest[p], at + " partRest " + p);
        }
    }

    @Test
    void framesAsBefore() {
        SplittableRandom r = new SplittableRandom(26);
        Now now = new Now();
        Map<GunGeometry, GunGeometry> pairs = new IdentityHashMap<>();
        Item[] items = {new Item("hbm:gun_a"), new Item("hbm:gun_b"), new Item("hbm:gun_c")};
        List<HFRWavefrontObject> models = new ArrayList<>();
        for (int k = 0; k < 6; k++) models.add(model(r, 1 + r.nextInt(k == 0 ? 3 : 12)));
        PoseStack pose = new PoseStack();
        String carryR = Config.armRightCarry, carryL = Config.armLeftCarry, partR = Config.armPartRight, partL = Config.armPartLeft;
        int drawn = 0, aligned = 0, measured = 0, gunsKnown = 0, many = 0;
        try {
            for (int frame = 0; frame < 40000; frame++) {
                String at = "frame " + frame;
                if (r.nextInt(50) == 0) Config.armPartRight = r.nextBoolean() ? "" : "G" + r.nextInt(6);
                if (r.nextInt(50) == 0) Config.armPartLeft = r.nextBoolean() ? "" : "g" + r.nextInt(6);
                if (r.nextInt(80) == 0) Config.armRightCarry = r.nextBoolean() ? "" : "G" + r.nextInt(4) + " bus 100 0,0,0";
                if (r.nextInt(80) == 0) Config.armLeftCarry = r.nextBoolean() ? "" : "G" + r.nextInt(4) + " bus 100 0,0,0";
                if (r.nextInt(300) == 0) Grips.set(items[r.nextInt(3)].id, r.nextBoolean(), (float) r.nextDouble(), (float) r.nextDouble(), (float) r.nextDouble(), false);
                if (r.nextInt(400) == 0) Grips.setAt(items[r.nextInt(3)].id, r.nextBoolean(), f(r, 0.3), f(r, 0.3), f(r, 2), false);
                Item item = items[r.nextInt(10) < 7 ? 0 : 1 + r.nextInt(2)];
                ItemStack stack = new ItemStack(item);
                Old.begin(stack);
                now.begin(item);
                if (r.nextInt(8) != 0) {
                    pose(r, pose.m);
                    Old.cameraFrame(pose);
                    now.cameraFrame(pose.last().pose());
                }
                pose(r, pose.m);
                Old.aimFrame(pose);
                now.aimFrame(pose.last().pose());
                if (r.nextInt(4) != 0) pose(r, pose.m);
                Old.gunFrame(pose);
                now.gunFrame(pose.last().pose());
                HFRWavefrontObject first = models.get(r.nextInt(10) < 6 ? 0 : r.nextInt(models.size()));
                int parts = r.nextInt(20) == 0 ? 120 + r.nextInt(30) : r.nextInt(r.nextBoolean() ? 3 : 14);
                if (parts > 128) many++;
                // the same body pose for a frame in two (a gun at rest), else anything
                boolean still = r.nextBoolean();
                Matrix4f bodyAt = new Matrix4f();
                pose(r, bodyAt);
                for (int k = 0; k < parts; k++) {
                    HFRWavefrontObject m = r.nextInt(12) == 0 ? models.get(r.nextInt(models.size())) : first;
                    // (a group of the model or -1, the whole model: NTM sends no other; end() as it was indexes partRest by it)
                    int p = r.nextInt(15) == 0 ? -1 : r.nextInt(m.groups.length);
                    if (still) pose.m.set(bodyAt).translate(0F, 0F, 0.01F * Math.max(p, 0));
                    else pose(r, pose.m);
                    Old.part(pose, m, p);
                    now.part(pose.last().pose(), m, p);
                }
                anim = r.nextInt(3) == 0 ? "reload" : null;
                boolean measuring = r.nextInt(5) == 0, drawArms = r.nextInt(6) != 0;
                Old.measuring = measuring;
                Old.drew = false;
                Old.end(stack, new SubmitNodeCollector(), 0, drawArms);
                boolean nowDraws = now.end(measuring) && drawArms && now.haveCamera && Config.arms;
                assertEquals(Old.drew, nowDraws, at + " draw");
                if (nowDraws) now.GUN_REST.computeIfAbsent(now.geometry, k -> new ArmPoses.GunRest());
                // parts drawn outside a frame (another renderer's, after end): not captured
                for (int k = r.nextInt(5) == 0 ? 1 + r.nextInt(3) : 0; k > 0; k--) {
                    HFRWavefrontObject m = models.get(r.nextInt(models.size()));
                    int p = r.nextInt(m.groups.length);
                    pose(r, pose.m);
                    Old.part(pose, m, p);
                    now.part(pose.last().pose(), m, p);
                }
                if (Old.drew) drawn++;
                // the state after the frame
                same(Old.geometry, now.geometry, pairs, at + " geometry");
                assertEquals(Old.haveRel, now.haveRel, at + " haveRel");
                assertTrue(Old.relItem == now.relItem, at + " relItem");
                assertEquals(Old.haveCamera, now.haveCamera, at + " haveCamera");
                assertEquals(Old.frameParts, now.frameParts, at + " frameParts");
                assertTrue(Old.frameModel == now.frameModel, at + " frameModel");
                for (int k = 0; k < Old.frameParts; k++) {
                    assertEquals(Old.FRAME_PART[k], now.FRAME_PART[k], at + " part " + k);
                    same(Old.FRAME_POSE[k], now.FRAME_POSE[k], at + " pose " + k);
                }
                for (int i = 0; i < 4; i++) {
                    assertEquals(Old.FOLLOW_ID[i], now.FOLLOW_ID[i], at + " follow id " + i);
                    assertEquals(Old.HAVE_FOLLOW[i], now.HAVE_FOLLOW[i], at + " have follow " + i);
                    same(Old.FOLLOW[i], now.FOLLOW[i], at + " follow " + i);
                }
                for (Matrix4f[] m : new Matrix4f[][] {{Old.CAMERA, now.CAMERA}, {Old.KICKED, now.KICKED}, {Old.AIMED, now.AIMED}, {Old.BODY, now.BODY}, {Old.REL, now.REL}, {Old.FROM_ALIGNED, now.FROM_ALIGNED}})
                    same(m[0], m[1], at + " frame matrix");
                if (Old.geometry != null && Old.geometry.aligned()) aligned++;
                assertEquals(Old.GUN_REST.size(), now.GUN_REST.size(), at + " rests");
                for (var e : Old.GUN_REST.entrySet()) {
                    ArmPoses.GunRest a = e.getValue(), b = now.GUN_REST.get(pairs.get(e.getKey()));
                    assertEquals(a.valid, b.valid, at + " rest valid");
                    same(a.body, b.body, at + " rest body");
                    same(a.hold[0], b.hold[0], at + " rest hold 0");
                    same(a.hold[1], b.hold[1], at + " rest hold 1");
                }
                if (measuring && Old.GUN_REST.containsKey(Old.geometry)) measured++;
                // what the rest of the game asks
                for (Item held : items) {
                    String h = at + " " + held.id;
                    same(Old.geometry(held), now.geometry(held), pairs, h + " geometry(item)");
                    if (Old.geometry(held) != null) gunsKnown++;
                    Vector3f a1 = new Vector3f(9F), a2 = new Vector3f(9F), b1 = new Vector3f(9F), b2 = new Vector3f(9F);
                    assertEquals(Old.rightGripRendered(held, a1), now.rightGripRendered(held, b1), h);
                    same(a1, b1, h + " rightGrip");
                    assertEquals(Old.gunEndsAimed(held, a1, a2), now.gunEndsAimed(held, b1, b2), h);
                    same(a1, b1, h + " endsAimed back");
                    same(a2, b2, h + " endsAimed front");
                    assertEquals(Old.gunEndsRendered(held, a1, a2), now.gunEndsRendered(held, b1, b2), h);
                    same(a1, b1, h + " endsRendered back");
                    same(a2, b2, h + " endsRendered front");
                    assertEquals(Old.gunMiddleAimed(held, a1), now.gunMiddleAimed(held, b1), h);
                    same(a1, b1, h + " middleAimed");
                    assertEquals(Old.gunMiddleRendered(held, a1), now.gunMiddleRendered(held, b1), h);
                    same(a1, b1, h + " middleRendered");
                    assertEquals(Float.floatToRawIntBits(Old.kickFrame(held, a1)), Float.floatToRawIntBits(now.kickFrame(held, b1)), h + " kick");
                    same(a1, b1, h + " kick pivot");
                    Vector3f[] ea = Old.gunExtremesAimed(held), eb = now.gunExtremesAimed(held);
                    assertEquals(ea == null, eb == null, h + " extremes");
                    if (ea != null) {
                        assertEquals(ea.length, eb.length, h);
                        for (int i = 0; i < ea.length; i++) same(ea[i], eb[i], h + " extremes " + i);
                    }
                    if (Old.geometry(held) != null) {
                        float[][] ga = Old.grips(held), gb = now.grips(held);
                        for (int i = 0; i < 4; i++) same(ga[i], gb[i], h + " grips " + i);
                        float[][][] pa = Old.profiles(held), pb = now.profiles(held);
                        for (int i = 0; i < 2; i++) {
                            assertEquals(pa[i].length, pb[i].length, h);
                            for (int j = 0; j < pa[i].length; j++) same(pa[i][j], pb[i][j], h + " profile " + i + " " + j);
                        }
                    }
                    if (r.nextInt(4) == 0) assertEquals(Old.needsMeasure(held), now.needsMeasure(held), h + " needsMeasure");
                }
                // the frame now also knows the parts of the other models drawn, and those of a body drawn as one whole
                List<String> names = now.editorParts();
                assertEquals(Old.editorParts(), names.subList(0, Old.editorParts().size()), at + " editorParts");
                boolean whole = false;
                for (int k = 0; k < now.frameParts; k++) whole |= now.FRAME_PART[k] < 0;
                for (int k = 0; k < 3; k++) {
                    String name = r.nextInt(6) == 0 ? "" : (r.nextBoolean() ? "G" : "g") + r.nextInt(6);
                    int nth = r.nextInt(4) - 1;
                    if (Old.frameModel != null) {
                        Matrix4f pa = Old.partPose(name, nth), pb = now.partPose(name, nth);
                        if (pa == null && pb != null) {
                            assertTrue(whole || now.otherParts > 0, at + " partPose of a part not drawn");
                            continue;
                        }
                        assertEquals(pa == null, pb == null, at + " partPose");
                        if (pa != null) same(pa, pb, at + " partPose");
                    }
                    assertEquals(Old.editorPartDrawn(name, nth), now.editorPartDrawn(name, nth), at + " editorPartDrawn");
                }
                Vector3f[] sa = Old.standGun(), sb = now.standGun();
                same(sa[0], sb[0], at + " stand 0");
                same(sa[1], sb[1], at + " stand 1");
            }
        } finally {
            Config.armRightCarry = carryR;
            Config.armLeftCarry = carryL;
            Config.armPartRight = partR;
            Config.armPartLeft = partL;
            anim = null;
        }
        System.out.println("ArmsFrameSameTest: drawn " + drawn + ", aligned " + aligned + ", measured " + measured + ", guns known " + gunsKnown + ", over 128 parts " + many);
        assertTrue(drawn > 3000 && aligned > 5000 && measured > 500 && gunsKnown > 10000 && many > 500, drawn + " " + aligned + " " + measured + " " + gunsKnown + " " + many);
    }

    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("ArmsFrameSameTest: bytes for 1000 frames each interpreted (begin and frames, 60 parts, end drawing, end"
                + " measuring, the queries): old " + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            Old.keepRest = false;
            Now now = new Now();
            stages(0, now);
            stages(1, now);
            System.out.println(stages(0, now));
            System.out.println(stages(1, now));
        }
    }

    // side 0: Arms as it was; 1: core's ArmsFrame (the version's Arms hands it pose.last().pose() as the old one read it)
    static String stages(int side, Now now) {
        var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long tid = Thread.currentThread().getId();
        SplittableRandom r = new SplittableRandom(3);
        HFRWavefrontObject model = model(r, 10);
        Item item = new Item("hbm:gun_alloc");
        ItemStack stack = new ItemStack(item);
        PoseStack camera = new PoseStack(), aim = new PoseStack(), gun = new PoseStack();
        pose(r, camera.m);
        pose(r, aim.m);
        pose(r, gun.m);
        PoseStack[] parts = new PoseStack[60];
        for (int k = 0; k < parts.length; k++) {
            parts[k] = new PoseStack();
            parts[k].m.set(gun.m).translate(0F, 0F, 0.01F * k);
        }
        SubmitNodeCollector collector = new SubmitNodeCollector();
        Vector3f a = new Vector3f(), b = new Vector3f();
        anim = null;
        long[] bytes = new long[5];
        for (int frame = 0; frame < 1000; frame++) {
            boolean measuring = frame % 2 == 1;
            long b0 = bean.getThreadAllocatedBytes(tid);
            if (side == 0) {
                Old.begin(stack);
                Old.cameraFrame(camera);
                Old.aimFrame(aim);
                Old.gunFrame(gun);
            } else {
                now.begin(stack.getItem());
                now.cameraFrame(camera.last().pose());
                now.aimFrame(aim.last().pose());
                now.gunFrame(gun.last().pose());
            }
            long b1 = bean.getThreadAllocatedBytes(tid);
            for (int k = 0; k < parts.length; k++) {
                if (side == 0) Old.part(parts[k], model, k % 10);
                else now.part(parts[k].last().pose(), model, k % 10);
            }
            long b2 = bean.getThreadAllocatedBytes(tid);
            if (side == 0) {
                Old.measuring = measuring;
                Old.end(stack, collector, 0, true);
            } else if (now.end(measuring) && now.haveCamera && Config.arms) Old.drew = true;
            long b3 = bean.getThreadAllocatedBytes(tid);
            bytes[0] += b1 - b0;
            bytes[1] += b2 - b1;
            bytes[measuring ? 3 : 2] += b3 - b2;
            if (side == 0) {
                Old.rightGripRendered(item, a);
                Old.gunEndsAimed(item, a, b);
                Old.gunEndsRendered(item, a, b);
                Old.gunMiddleAimed(item, a);
                Old.gunMiddleRendered(item, a);
                Old.kickFrame(item, a);
                Old.geometry(item);
            } else {
                now.rightGripRendered(item, a);
                now.gunEndsAimed(item, a, b);
                now.gunEndsRendered(item, a, b);
                now.gunMiddleAimed(item, a);
                now.gunMiddleRendered(item, a);
                now.kickFrame(item, a);
                now.geometry(item);
            }
            bytes[4] += bean.getThreadAllocatedBytes(tid) - b3;
        }
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 5; i++) out.append(i == 0 ? "" : " ").append(bytes[i]);
        return out.toString();
    }

    // a part past the model's groups (NTM never sends one): end() as it was indexed partRest by it; core's the same
    @Test
    void partPastTheModelAsBefore() {
        SplittableRandom r = new SplittableRandom(7);
        HFRWavefrontObject m = model(r, 4);
        Item item = new Item("hbm:gun_past");
        PoseStack pose = new PoseStack();
        pose(r, pose.m);
        Now now = new Now();
        anim = null;
        Old.begin(new ItemStack(item));
        now.begin(item);
        Old.aimFrame(pose);
        now.aimFrame(pose.last().pose());
        Old.gunFrame(pose);
        now.gunFrame(pose.last().pose());
        for (int p : new int[] {0, 1, 5}) {
            Old.part(pose, m, p);
            now.part(pose.last().pose(), m, p);
        }
        Old.measuring = false;
        String old = thrown(() -> Old.end(new ItemStack(item), new SubmitNodeCollector(), 0, true));
        String nw = thrown(() -> now.end(false));
        assertEquals(old, nw);
        assertTrue(old.startsWith("java.lang.ArrayIndexOutOfBoundsException"), old);
    }

    static String thrown(Runnable run) {
        try {
            run.run();
            return "none";
        } catch (RuntimeException e) {
            return e.getClass().getName() + ": " + e.getMessage();
        }
    }

    // the Stinger: its body drawn as one whole, its rocket a part of another model
    @Test
    void partsOfAWholeBodyAndOfAnotherModel() {
        var body = new HFRWavefrontObject(new Group[] {new Group("Tube", new float[] {0, 0, -4, 1, 1, 4}, box(new float[] {0, 0, -4, 1, 1, 4}))});
        var other = new HFRWavefrontObject(new Group[] {new Group("Launcher", new float[6], box(new float[6])), new Group("Rocket", new float[6], box(new float[6]))});
        Matrix4f bodyAt = new Matrix4f().translate(1, 2, 3).rotateY((float) Math.PI), rocketAt = new Matrix4f().translate(4, 5, 6);
        Now now = new Now();
        now.begin(new Item("hbm:gun_s"));
        now.cameraFrame(new Matrix4f());
        now.aimFrame(new Matrix4f());
        now.gunFrame(new Matrix4f());
        now.part(bodyAt, body, -1);
        now.part(rocketAt, other, 1);
        assertTrue(now.end(false));
        same(new Matrix4f(bodyAt).mul(now.FROM_ALIGNED), now.partPose("Tube", 0), "a part of the whole body");
        same(rocketAt, now.partPose("Rocket", 0), "the other model's part, in its own axes");
        same(rocketAt, now.partPose("rocket", -1), "the last one");
        assertEquals(null, now.partPose("Rocket", 1), "there is one rocket");
        assertEquals(null, now.partPose("Launcher", 0), "not drawn");
        assertEquals(List.of("Tube", "Rocket", "Rest"), now.editorParts());
        // drawn no more in the next frame
        now.begin(now.item);
        now.part(bodyAt, body, -1);
        now.end(false);
        assertEquals(null, now.partPose("Rocket", 0), "of the frame before");
    }
}
