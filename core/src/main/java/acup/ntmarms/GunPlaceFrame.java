package acup.ntmarms;

import org.joml.Matrix4f;
import org.joml.Vector3f;

public final class GunPlaceFrame<I> {
    public interface Guns<I> {
        boolean ends(I item, Vector3f back, Vector3f front);
        boolean middle(I item, Vector3f mid);
        void placed(I item, Vector3f back, Vector3f front, Vector3f drawn, Vector3f localFront, float length);
    }
    // view-space pivot of the turns, from the last frame: the middle of the gun's cloud of vertices (their mean across,
    // halfway along), as the measurements turn the gun around its middle; the ends' axis (x = y = 0 of the model) may
    // be far from it, and a turn of the run around it would carry the middle away
    final Vector3f PIVOT = new Vector3f(0.35F, -0.45F, -0.7F);
    // the gun's length in the view space, from the last frame: the L the shifts are measured in
    float length = 1F;
    // the same for the run's pose alone (WalkSprintBase.runMiddle, runLength)
    final Vector3f RUN_PIVOT = new Vector3f(PIVOT);
    float runLength = 1F;
    final Matrix4f APPLIED = new Matrix4f();
    // this frame's move in view space from the start of NTM's first-person transform to its setupFirstPerson: the
    // turn's sway (WeaponSway), WalkSprint and NTM's own bob, all but NTM's half turn about y (identity at rest).
    // PistolHold places the gun from the hip in the frame before them, and the move goes on top (moved). BASE is the
    // pose at that start, before WeaponSway
    final Matrix4f MOVED = new Matrix4f(), IDENTITY = new Matrix4f(), BASE = new Matrix4f();
    boolean based;
    boolean haveApplied;
    I appliedItem;
    // the gun PIVOT and length were measured on; another gun starts from rest and is measured first
    I measuredItem;

    /** The pose before the turn's sway (WeaponSway) and apply, at the start of NTM's first-person transform. */
    public void base(Matrix4f pose) {
        BASE.set(pose);
        based = true;
    }

    /**
     * At NTM's setupFirstPerson: the move since base, past NTM's half turn about y (its only fixed step there), for
     * moved; identity when base was not called for this pass (the rest pose's measuring pass, our code off).
     */
    public void setup(Matrix4f pose) {
        setup(pose, java.util.function.Function.identity());
    }

    public <P> void setup(P pose, java.util.function.Function<P, Matrix4f> matrix) {
        MOVED.identity();
        if (!based) return;
        based = false;
        Matrix4f rest = new Matrix4f(BASE).rotateY((float) Math.PI);
        if (Math.abs(rest.determinant()) > 1e-12F) new Matrix4f(matrix.apply(pose)).mul(rest.invert(), MOVED);
    }

    /** The pose past apply for the gun drawn, for gunPlaced; moved belongs to this gun from now. */
    void applied(Matrix4f pose, I item) {
        applied(pose, item, java.util.function.Function.identity());
    }

    <P> void applied(P pose, I item, java.util.function.Function<P, Matrix4f> matrix) {
        appliedItem = item;
        haveApplied = true;
        APPLIED.set(matrix.apply(pose));
    }

    /**
     * This frame's move of the gun drawn in view space before NTM places it: the turn's sway, WalkSprint (its shift
     * and turns around the gun's middle) and NTM's own bob, identity while none moves it; for PistolHold.hip, called
     * between setup and gunPlaced.
     */
    public Matrix4f moved(I item) {
        return haveApplied && appliedItem == item ? MOVED : IDENTITY;
    }

    public void gunPlaced(I item, Guns<I> guns) {
        if (!haveApplied || appliedItem != item) return;
        // once per apply: a second pass of the same gun (the other hand) is not measured against this one's matrix
        haveApplied = false;
        Vector3f back = new Vector3f(), front = new Vector3f(), mid = new Vector3f();
        if (!guns.ends(item, back, front) || !guns.middle(item, mid)) return;
        // APPLIED = view·T; a point in view space is view⁻¹·p, and before T it is T⁻¹ of that
        Matrix4f inv = new Matrix4f(APPLIED).invert();
        Vector3f drawn = new Vector3f(front);
        inv.transformPosition(back);
        inv.transformPosition(front);
        inv.transformPosition(mid);
        // the ends at rest (without the sway and our poses: BASE is the pose before both) for the gun at a wall
        float len = back.distance(front);
        guns.placed(item, BASE.transformPosition(back, new Vector3f()), BASE.transformPosition(front, new Vector3f()), drawn, front, len);
        if (!WalkSprintBase.measurable(len, mid)) {
            // a gun not measured stays still: say so in a trace
            if (TestLog.frames()) TestLog.c(-1, "walkSprintSkip", "item", item, "length", len, "middle", mid);
            return;
        }
        PIVOT.set(mid);
        length = len;
        // front has come out of the pose with back and mid
        runLength = WalkSprintBase.runLength(len, WalkSprintBase.runMiddle(mid, front, RUN_PIVOT));
        measuredItem = item;
    }
}
