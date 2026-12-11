package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

// A suit limb's mesh cut at the joint and the joint's turn, without the game (the version's SuitBendSameTest holds
// them to the bit against the old code on NTM's own meshes).
class SuitBendBaseTest {
    private static final int S = SuitBendBase.STRIDE;

    /** a face of four corners, x and y given, z 0, texture by place, normal out of +z */
    private static float[] face(float... xy) {
        float[] q = new float[SuitBendBase.QUAD];
        for (int c = 0; c < 4; c++) {
            q[c * S] = xy[2 * c];
            q[c * S + 1] = xy[2 * c + 1];
            q[c * S + 3] = xy[2 * c];
            q[c * S + 4] = xy[2 * c + 1];
            q[c * S + 7] = 1;
        }
        return q;
    }

    @Test
    void aFaceAcrossThePlaneIsCutInTwoAndTheSeamLiesOnIt() {
        // 0..1 wide, y 0..2 down the limb, cut at y = 1
        var h = SuitBendBase.cut(face(0, 0, 1, 0, 1, 2, 0, 2), 1, 1F);
        assertEquals(SuitBendBase.QUAD, h.upper().length);
        assertEquals(SuitBendBase.QUAD, h.lower().length);
        assertEquals(3, h.upperNormals().length);
        for (int c = 0; c < 4; c++) {
            assertTrue(h.upper()[c * S + 1] <= 1F, "upper corner " + c);
            assertTrue(h.lower()[c * S + 1] >= 1F, "lower corner " + c);
        }
        // one edge of the upper face on the plane, its texture cut half way
        assertEquals(2 * S, h.seam().length);
        assertEquals(1F, h.seam()[1]);
        assertEquals(1F, h.seam()[S + 1]);
        assertEquals(1F, h.seam()[4]);
    }

    @Test
    void aFaceOnOneSideStaysWholeOnIt() {
        float[] q = face(0, 0, 1, 0, 1, 0.5F, 0, 0.5F);
        var h = SuitBendBase.cut(q, 1, 1F);
        assertEquals(0, h.lower().length);
        assertEquals(0, h.seam().length);
        assertEquals(q.length, h.upper().length);
        for (int i = 0; i < q.length; i++) assertEquals(q[i], h.upper()[i], "" + i);
    }

    @Test
    void theJointOfALimbStraightIsNoTurnAndItsPivotWhereTheLowerPartHangs() {
        Matrix4f turn = new Matrix4f(), id = new Matrix4f();
        Vector3f pivot = new Vector3f();
        // the lower part 6 px down the limb, as it rests
        Matrix4f lower = new Matrix4f().translation(0, 6 / 16F, 0);
        assertTrue(SuitBendBase.joint(id, id, id, lower, 0, 6, 0, 0, 0, 0, 1, 1, 1, turn, pivot));
        assertTrue(turn.equals(id, 1e-6F), turn.toString());
        assertEquals(6 / 16F, pivot.y, 1e-6F);
        // bent a quarter turn about x: the turn is that, about the pivot
        lower.rotateX((float) Math.PI / 2);
        assertTrue(SuitBendBase.joint(id, id, id, lower, 0, 6, 0, 0, 0, 0, 1, 1, 1, turn, pivot));
        Vector3f p = turn.transformPosition(new Vector3f(0, 6 / 16F, 0));
        assertEquals(6 / 16F, p.y, 1e-6F);
        assertEquals(0, p.z, 1e-6F);
        Vector3f below = turn.transformPosition(new Vector3f(0, 7 / 16F, 0));
        assertEquals(6 / 16F, below.y, 1e-6F);
        assertEquals(1 / 16F, Math.abs(below.z), 1e-6F);
        // a mesh lying across the limb is none
        assertFalse(SuitBendBase.joint(id, id, new Matrix4f().rotationZ((float) Math.PI / 2), lower, 0, 6, 0, 0, 0, 0, 1, 1, 1, turn, pivot));
    }
}
