package acup.gunfeel.ai.client;

import org.joml.Matrix4f;
import org.joml.Vector3fc;

import com.hbm.render.loader.GroupObject;

/** SuitBend's package parts for the tests */
public final class SuitBendAccess {
    private SuitBendAccess() {
    }

    public static SuitBend.Cut cut(GroupObject g, float plane) {
        return SuitBend.cut(g.name, g.quads(true), g.faceCount(), plane);
    }

    // the band SuitBend drew across the cut till 12-11 (the owner's: two pieces, nothing between), for SuitBendTest's
    // ways; SuitBend's own as it was (3de06a8)

    /** the band's steps: two, turned half the bend each */
    public static final int SEGMENTS = 2;

    /** whether the bend opens the seam's edge at {@code e} */
    public static boolean opens(Matrix4f bend, float[] seam, int e) {
        org.joml.Vector3f scratch = new org.joml.Vector3f();
        float plane = seam[e + 1];
        boolean moved = false, up = true;
        for (int i = e; i <= e + GroupObject.STRIDE; i += GroupObject.STRIDE) {
            bend.transformPosition(seam[i], seam[i + 1], seam[i + 2], scratch);
            moved |= scratch.distanceSquared(seam[i], seam[i + 1], seam[i + 2]) > SuitBend.ON * SuitBend.ON;
            up &= scratch.y < plane - SuitBend.ON;
        }
        return moved && !up;
    }

    /** a rigid matrix that turns about {@code pivot} taken {@code t} of the way from none */
    public static Matrix4f partway(Matrix4f m, Vector3fc pivot, float t) {
        org.joml.Quaternionf q = new org.joml.Quaternionf().slerp(m.getNormalizedRotation(new org.joml.Quaternionf()), t);
        org.joml.Vector3f drift = m.transformPosition(new org.joml.Vector3f(pivot)).sub(pivot).mul(t);
        return new Matrix4f().translation(new org.joml.Vector3f(pivot).add(drift)).rotate(q).translate(new org.joml.Vector3f(pivot).negate());
    }
}
