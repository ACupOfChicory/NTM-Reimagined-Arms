package acup.gunfeel;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

// Arms on the first-person gun, a frame's capture: the parts of the first model the version's renderer draws (NTM's
// OBJ groups in 26.2) and where, which drawn variant of the gun it is, its rest pose read while no animation moves it,
// the body's frame against the gun's, and from these where the gun and its grips are this frame. The version (26.2:
// Arms) hooks the renderer's calls, says whether an animation plays, makes a variant's geometry and draws the arms.
// I: the version's item, M: its model, G: its geometry on that model.
public abstract class ArmsFrame<I, M, G extends GunGeometryBase> {
    // every variant of a gun seen so far (a weapon mod can change which parts the renderer draws), and the one in hand
    final Map<I, List<G>> VARIANTS = new IdentityHashMap<>();
    final Map<I, G> CURRENT = new IdentityHashMap<>();
    final Map<G, float[][]> GRIP_CACHE = new IdentityHashMap<>();
    // the gun body and the parts each hand holds relative to the aimed gun frame while no animation plays, per variant
    public final Map<G, ArmPoses.GunRest> GUN_REST = new IdentityHashMap<>();

    public final Matrix4f CAMERA = new Matrix4f();
    public final Matrix4f KICKED = new Matrix4f();
    // gun frame after aiming, before the model kick
    public final Matrix4f AIMED = new Matrix4f();
    public final Matrix4f BODY = new Matrix4f();
    // body frame relative to the gun frame (after the kick), from the previous frame
    final Matrix4f REL = new Matrix4f();
    boolean haveRel;
    I relItem;
    int gripVersion = -1;

    // pose of the part each hand moves with (armPartRight / armPartLeft), this frame
    // [2], [3]: the part the right / left hand carries things within (armRightCarry / armLeftCarry)
    public final Matrix4f[] FOLLOW = {new Matrix4f(), new Matrix4f(), new Matrix4f(), new Matrix4f()};
    public final boolean[] HAVE_FOLLOW = new boolean[4];
    final int[] FOLLOW_ID = {-1, -1, -1, -1};

    // the parts the renderer drew this frame (of the first model it drew) and where
    static final int MAX_PARTS = 128;
    public final Matrix4f FROM_ALIGNED = new Matrix4f();
    final int[] FRAME_PART = new int[MAX_PARTS];
    final Matrix4f[] FRAME_POSE = new Matrix4f[MAX_PARTS];
    int frameParts;
    M frameModel;

    public I item;
    public G geometry;
    boolean capturing;
    public boolean haveCamera;

    final Map<I, Integer> MEASURES = new IdentityHashMap<>();

    // the version: a model's groups, a group's name, a drawn variant's geometry, the geometry's model, an animation of
    // the gun in hand playing, an item's id (the grip file's key)
    protected abstract int groups(M model);

    protected abstract String groupName(M model, int group);

    protected abstract G geometry(M model, BitSet drawn, int variant);

    protected abstract M model(G geometry);

    protected abstract boolean animating();

    protected abstract String id(I item);

    // its rest pose not read yet (a few tries per gun: one whose pose cannot be read is not run twice every frame)
    public final boolean needsMeasure(I held) {
        G g = CURRENT.get(held);
        if (g != null && g.aligned()) {
            ArmPoses.GunRest gr = GUN_REST.get(g);
            if (gr != null && gr.valid) return false;
        }
        return MEASURES.merge(held, 1, Integer::sum) <= 5;
    }

    // the variant of the gun last drawn in hand
    public final G geometry(I item) {
        G g = CURRENT.get(item);
        return g != null && g.aligned() ? g : null;
    }

    public final void begin(I item) {
        this.item = item;
        geometry = null;
        haveCamera = false;
        frameModel = null;
        frameParts = 0;
        java.util.Arrays.fill(HAVE_FOLLOW, false);
        java.util.Arrays.fill(FOLLOW_ID, -1);
        capturing = true;
    }

    // frame before the renderer's setupFirstPerson: camera-fixed, +X left, +Y up, +Z forward
    public final void cameraFrame(Matrix4fc pose) {
        CAMERA.set(pose);
        haveCamera = true;
    }

    // gun frame after aiming, before the model kick
    public final void aimFrame(Matrix4fc pose) {
        AIMED.set(pose);
    }

    // gun frame after the kick, right before the renderer draws the model
    public final void gunFrame(Matrix4fc pose) {
        KICKED.set(pose);
    }

    // the stand (ScopeSmokeStand): the gun's origin as drawn last, in the camera's frame and in the pose's own
    public final Vector3f[] standGun() {
        return new Vector3f[] {new Matrix4f(CAMERA).invert().mul(KICKED).transformPosition(new Vector3f()), KICKED.transformPosition(new Vector3f())};
    }

    public final void part(Matrix4fc pose, M model, int part) {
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
            FRAME_POSE[frameParts].set(pose);
            FRAME_PART[frameParts++] = part;
        }
        for (int i = 0; i < 4; i++) {
            if (!HAVE_FOLLOW[i] && FOLLOW_ID[i] >= 0 && part == FOLLOW_ID[i]) {
                FOLLOW[i].set(pose);
                HAVE_FOLLOW[i] = true;
            }
        }
    }

    private int partByName(M model, String name) {
        if (name == null || name.isEmpty()) return -1;
        for (int i = 0; i < groups(model); i++) if (groupName(model, i).equalsIgnoreCase(name)) return i;
        return -1;
    }

    // the right-hand grip as drawn this frame, in the pose stack's space (after end())
    public final boolean rightGripRendered(I held, Vector3f out) {
        if (!haveRel || relItem != held || geometry(held) == null) return false;
        float[] right = grips(held)[0];
        REL.transformPosition(right[0], right[1], right[2], out);
        KICKED.transformPosition(out);
        return true;
    }

    // the gun's two ends along its length as placed this frame without the model kick, in the pose stack's space
    public final boolean gunEndsAimed(I held, Vector3f back, Vector3f front) {
        if (!haveRel || relItem != held || geometry(held) == null) return false;
        G g = geometry(held);
        // KICKED·REL is the body as drawn, AIMED·REL the same before the kick
        AIMED.transformPosition(REL.transformPosition(0F, 0F, g.minZ, back));
        AIMED.transformPosition(REL.transformPosition(0F, 0F, g.maxZ, front));
        return true;
    }

    // the corners of the gun's cloud of vertices (GunGeometryBase.extremes) as placed this frame without the model
    // kick, in the pose stack's space; null while the gun is not known yet
    public final Vector3f[] gunExtremesAimed(I held) {
        if (!haveRel || relItem != held || geometry(held) == null) return null;
        Vector3f[] in = geometry(held).extremes();
        Vector3f[] out = new Vector3f[in.length];
        for (int i = 0; i < in.length; i++) out[i] = AIMED.transformPosition(REL.transformPosition(in[i], new Vector3f()));
        return out;
    }

    // the middle of the gun's cloud of vertices (their mean across, halfway along) as placed this frame without the
    // model kick, in the pose stack's space
    public final boolean gunMiddleAimed(I held, Vector3f out) {
        if (!haveRel || relItem != held || geometry(held) == null) return false;
        G g = geometry(held);
        AIMED.transformPosition(REL.transformPosition(g.meanX, g.meanY, (g.minZ + g.maxZ) / 2F, out));
        return true;
    }

    // the same as drawn this frame
    public final boolean gunMiddleRendered(I held, Vector3f out) {
        if (!haveRel || relItem != held || geometry(held) == null) return false;
        G g = geometry(held);
        KICKED.transformPosition(REL.transformPosition(g.meanX, g.meanY, (g.minZ + g.maxZ) / 2F, out));
        return true;
    }

    // the gun's two ends along its length (model z min / max) as drawn this frame, in the pose stack's space
    public final boolean gunEndsRendered(I held, Vector3f back, Vector3f front) {
        if (!haveRel || relItem != held || geometry(held) == null) return false;
        G g = geometry(held);
        KICKED.transformPosition(REL.transformPosition(0F, 0F, g.minZ, back));
        KICKED.transformPosition(REL.transformPosition(0F, 0F, g.maxZ, front));
        return true;
    }

    // pivot (right-hand grip) and gun length in the gun frame, for the model kick
    public final float kickFrame(I held, Vector3f pivot) {
        if (!haveRel || relItem != held || geometry(held) == null) return 0F;
        float[] right = grips(held)[0];
        REL.transformPosition(right[0], right[1], right[2], pivot);
        G g = geometry(held);
        Vector3f a = REL.transformPosition(0F, 0F, g.minZ, new Vector3f());
        Vector3f b = REL.transformPosition(0F, 0F, g.maxZ, new Vector3f());
        return a.distance(b);
    }

    // the frame's end, its capture done: the variant, the body, the rest pose read while no animation plays, the body
    // against the gun frame; measuring: the rest pose kept (GUN_REST), nothing drawn. True: the arms may be drawn
    public final boolean end(boolean measuring) {
        capturing = false;
        geometry = variant();
        int body = -1;
        if (geometry != null) {
            // the body: the gun's biggest part (smaller parts may be drawn first, moved by an animation)
            for (int k = 0; k < frameParts && body < 0; k++) if (FRAME_PART[k] < 0 || FRAME_PART[k] == geometry.bodyPart) body = k;
        }
        if (body < 0) {
            haveRel = false;
            return false;
        }
        BODY.set(FRAME_POSE[body]);
        if (!geometry.aligned()) {
            // how the renderer turns the model and places its parts, read while no animation moves them
            if (!animating()) {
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
                return false;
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
            if (!haveCamera) return false;
            ArmPoses.GunRest gr = GUN_REST.computeIfAbsent(geometry, k -> new ArmPoses.GunRest());
            Matrix4f aimedInv = new Matrix4f(AIMED).invert();
            gr.body.set(aimedInv).mul(BODY);
            for (int i = 0; i < 2; i++) gr.hold[i].set(aimedInv).mul(HAVE_FOLLOW[i] ? FOLLOW[i] : BODY);
            gr.valid = true;
            return false;
        }
        return true;
    }

    // The variant matching the parts drawn this frame. A new variant is only taken while no animation
    // plays (animations may hide parts for a moment); during one the gun keeps its current variant.
    private G variant() {
        if (frameModel == null || frameParts == 0) return null;
        BitSet drawn = new BitSet();
        for (int k = 0; k < frameParts; k++) {
            if (FRAME_PART[k] < 0) drawn.set(0, groups(frameModel));
            else if (FRAME_PART[k] < groups(frameModel)) drawn.set(FRAME_PART[k]);
        }
        List<G> list = VARIANTS.computeIfAbsent(item, k -> new ArrayList<>());
        G g = null;
        for (G v : list) if (model(v) == frameModel && v.parts.equals(drawn)) g = v;
        if (g == null && !animating() && !drawn.isEmpty()) {
            g = geometry(frameModel, drawn, list.size());
            list.add(g);
        }
        if (g == null) g = CURRENT.get(item);
        if (g != null) CURRENT.put(item, g);
        return g;
    }

    public final float[][] grips(I held) {
        if (gripVersion != Grips.version()) {
            GRIP_CACHE.clear();
            PROFILE_CACHE.clear();
            gripVersion = Grips.version();
        }
        // a hit without the lambda (it would hold this and held: a frame's object more than the static one did)
        G at = geometry(held);
        float[][] known = GRIP_CACHE.get(at);
        if (known != null) return known;
        return GRIP_CACHE.computeIfAbsent(at, geo -> {
            Grips.Grip g = Grips.get(id(held), geo.missing);
            float[] r = g.rightAt() != null ? g.rightAt() : geo.grip(g.right());
            float[] l = g.leftAt() != null ? g.leftAt() : geo.grip(g.left());
            return new float[][] {r, l, geo.holdCenter(r), geo.holdCenter(l)};
        });
    }

    static final int PROFILE_STEPS = 64;
    final Map<G, float[][][]> PROFILE_CACHE = new IdentityHashMap<>();

    // the path each hand slides along: the gun's surface from stock to muzzle at that hand's x/y fractions
    public final float[][][] profiles(I held) {
        grips(held); // keeps the caches in step with the grip file
        G at = geometry(held);
        float[][][] known = PROFILE_CACHE.get(at);
        if (known != null) return known;
        return PROFILE_CACHE.computeIfAbsent(at, geo -> {
            Grips.Grip g = Grips.get(id(held), geo.missing);
            float[] r = g.rightAt() != null ? geo.fractions(g.rightAt()) : g.right();
            float[] l = g.leftAt() != null ? geo.fractions(g.leftAt()) : g.left();
            return new float[][][] {geo.profile(r[0], r[1], PROFILE_STEPS), geo.profile(l[0], l[1], PROFILE_STEPS)};
        });
    }

    // the arm editor: the parts of the model drawn last
    public final List<String> editorParts() {
        if (frameModel == null) return List.of();
        var names = new ArrayList<String>();
        for (int i = 0; i < groups(frameModel); i++) names.add(groupName(frameModel, i));
        return names;
    }

    // the arm editor: the part was drawn in the last frame (a path key on it moves the hand); no frame yet = drawn
    public final boolean editorPartDrawn(String name, int nth) {
        return frameModel == null || partPose(name, nth) != null;
    }

    // the part's pose this frame (in the gun's aligned frame), or null when it was not drawn
    public final Matrix4f partPose(String name, int nth) {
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
