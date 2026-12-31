package acup.ntmarms;

import org.joml.Matrix4fc;

public interface GpuPoseAccess {
    Matrix4fc ntmarms$pose();
    long ntmarms$revision();
    void ntmarms$seed(Matrix4fc pose);
    /** something of its pose besides the matrix changed (JointedPose) */
    void ntmarms$touched();
}
