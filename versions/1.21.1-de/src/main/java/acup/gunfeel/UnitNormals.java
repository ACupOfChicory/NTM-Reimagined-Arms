package acup.gunfeel;

import org.joml.Matrix3f;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * A scaled pose's normals brought to length 1 in the pose itself. The game marks such a pose and does it for each normal
 * as it is drawn; DE's collector hands a model part on by a copy of the pose without that mark (SubmitNodeCollector's
 * poseStackOf), and the hand, drawn in the gun's scale, came out a third darker with a gun than on 26.2.
 */
public final class UnitNormals {
    private UnitNormals() {
    }

    /** The pose scaled the same along each axis (its normals else only near 1). */
    public static void of(PoseStack.Pose pose) {
        Matrix3f n = pose.normal();
        float volume = Math.abs(n.determinant());
        if (volume > 0F) n.scale((float) (1 / Math.cbrt(volume)));
    }
}
