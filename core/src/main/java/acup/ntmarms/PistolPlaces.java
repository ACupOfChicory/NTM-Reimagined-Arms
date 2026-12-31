package acup.ntmarms;

import java.util.IdentityHashMap;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class PistolPlaces<I> {
    public interface Guns<I> {
        boolean animating();
        boolean ends(I item, Vector3f back, Vector3f front);
        boolean middle(I item, Vector3f out);
        Vector3f[] corners(I item);
        Matrix4f moved(I item);
    }
    private final Guns<I> guns;
    public PistolPlaces(Guns<I> guns) { this.guns = guns; }
    // each gun's two ends and its middle past NTM's placing call (relative to where it puts the gun), from an earlier
    // frame
    private final Map<I, Vector3f[]> ENDS = new IdentityHashMap<>();
    // each gun's corners (GunGeometry.extremes) the same way
    private final Map<I, Vector3f[]> CORNERS = new IdentityHashMap<>();
    // this frame: the pose past the hip shift and the tilt, for the gun drawn
    private final Matrix4f FRAME = new Matrix4f();
    private I framed;
    // NTM's setupFirstPerson is about to place the gun: its first standardAimingTransform is the placing one
    private boolean placing;
    // this frame's camera view the hands' pose is drawn through, past a half turn about y: the eye's space is
    // VIEW·pose with the eye looking along +z and the screen's right -x, as the pose space is when the camera looks
    // along the world's +z (yaw 0, pitch 0). The pose space itself is turned with the world, not with the camera
    private final Matrix4f VIEW = new Matrix4f();

    /**
     * The hip place in the frame of standardAimingTransform (the pose as it is there), from NTM's aimed place
     * aX, aY, aZ: false while the gun is not measured yet, then NTM's own hold is kept.
     */
    public boolean hip(Matrix4f pose, I item, double aX, double aY, double aZ, Vector3f out) {
        return hip(pose, item, aX, aY, aZ, out, java.util.function.Function.identity());
    }

    public <P> boolean hip(P pose, I item, double aX, double aY, double aZ, Vector3f out, java.util.function.Function<P, Matrix4f> matrix) {
        Vector3f[] ends = ENDS.get(item);
        if (ends == null) return false;
        float[] k = PistolPlace.hipScales(Config.selectedGun());
        return PistolPlace.hip(VIEW, matrix.apply(pose), guns.moved(item), ends, (float) aX, (float) aY, (float) aZ, k[0], k[1], k[2], out);
    }

    /**
     * The view the hands are drawn through (the model-view): the eye's space looks
     * along -z with the screen's right +x, half a turn about y from the frame hip works in.
     */
    public void view(org.joml.Matrix4fc view) {
        VIEW.rotationY((float) Math.PI).mul(view);
    }

    Matrix4f eye() {
        return VIEW;
    }

    /**
     * The aimed place in the frame of standardAimingTransform, from NTM's aimed place aX, aY, aZ: false while the gun
     * is not measured yet, then NTM's own place is kept.
     */
    public boolean aim(Matrix4f pose, I item, double aX, double aY, double aZ, Vector3f out) {
        return aim(pose, item, aX, aY, aZ, out, java.util.function.Function.identity());
    }

    public <P> boolean aim(P pose, I item, double aX, double aY, double aZ, Vector3f out, java.util.function.Function<P, Matrix4f> matrix) {
        Vector3f[] corners = CORNERS.get(item);
        if (corners == null) return false;
        return PistolPlace.aim(VIEW, matrix.apply(pose), guns.moved(item), corners, (float) aX, (float) aY, (float) aZ, out);
    }

    /** The gun was measured, so it has its hip place. */
    public boolean known(I item) {
        return ENDS.containsKey(item);
    }

    // the guns whose measures were asked for, each once
    private final java.util.Set<I> asked = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    // the gun being measured now, null: none
    private I measured;

    /**
     * The gun about to be drawn (Config selected for it) is held by its measures and has none yet: a new one, with
     * nothing on it, is to be run through its renderer at rest, once, then {@link #over}. All of its kind are held by
     * these: what is put on a gun does not move it in the hand, and no animation has to end first. {@code scoped}: a new
     * one is aimed through a scope, its aimed place is NTM's then.
     */
    public boolean asks(I item, java.util.function.BooleanSupplier scoped) {
        if (asked.contains(item) || !PistolPlace.on() && !PistolPlace.aimOn()) return false;
        asked.add(item);
        if (PistolPlace.on() || !scoped.getAsBoolean()) measured = item;
        return measured != null;
    }

    /** {@code item} is the gun being measured now: its frame and its place count. */
    public boolean measures(I item) {
        return item == measured;
    }

    /** That pass is over; false: the gun could not be measured. */
    public boolean over(I item) {
        measured = null;
        return known(item);
    }

    /** NTM is about to call setupFirstPerson for the gun drawn. */
    public void setup() {
        placing = true;
    }

    /** This standardAimingTransform is the first since setupFirstPerson began: the one placing the gun. */
    public boolean placing() {
        boolean was = placing;
        placing = false;
        return was;
    }

    /** The frame the gun is drawn in from the placing call on (its hip shift and tilt done), for the gun drawn. */
    public void framed(Matrix4f pose, I item) {
        FRAME.set(pose);
        framed = item;
    }

    /**
     * After NTM drew the gun: its ends and middle in the frame past the placing call, so as they are when aimed at aX, aY, aZ
     * with no tilt; only while no NTM animation moves the gun's body.
     */
    public void placed(I item) {
        if (framed != item) return;
        framed = null;
        if (guns.animating()) return;
        Vector3f back = new Vector3f(), front = new Vector3f(), mid = new Vector3f();
        if (!guns.ends(item, back, front) || !guns.middle(item, mid)) return;
        Matrix4f inv = new Matrix4f(FRAME).invert();
        inv.transformPosition(back);
        inv.transformPosition(front);
        inv.transformPosition(mid);
        if (ok(back) && ok(front) && ok(mid) && back.distanceSquared(front) > 1e-6F) ENDS.put(item, new Vector3f[] {back, front, mid});
        Vector3f[] corners = guns.corners(item);
        if (corners == null || corners.length == 0) return;
        for (Vector3f c : corners) if (!ok(inv.transformPosition(c))) return;
        CORNERS.put(item, corners);
    }

    private static boolean ok(Vector3f v) {
        return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z) && v.lengthSquared() < 100F;
    }
}
