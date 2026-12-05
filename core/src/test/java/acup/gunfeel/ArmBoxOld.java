package acup.gunfeel;
import org.joml.Matrix4f;
import org.joml.Vector3f;
final class ArmBoxOld {
    static float[] cut(boolean right, boolean slim, int n, boolean sleeve) {
        float w = slim ? 3F : 4F;
        float x0 = right ? (slim ? -2F : -3F) : -1F;
        float y0 = -2F + (12 - n);
        int au = right ? 40 : 32, av = right ? 16 : 48, su = right ? 40 : 48, sv = right ? 32 : 48;
        int u = sleeve ? su : au, v = sleeve ? sv : av;
        return new float[] {x0,y0,-2F,w,n,4F,u,v+12-n,v,sleeve?0.25F:0F,64F,64F,right?-5F:5F,2F,0F};
    }
    static Vector3f[] trace(Matrix4f camera, Matrix4f m, boolean right, boolean slim, int crop, Vector3f contact) {
            Matrix4f inCamera = new Matrix4f(camera).invert().mul(m);
            Vector3f grip = ArmContact.pivot(right, slim, contact);
            Vector3f axis = ArmContact.pivot(right, slim, new Vector3f());
            Vector3f wrist = inCamera.transformPosition(new Vector3f(axis.x, 8F / 16F, axis.z));
            Vector3f elbow = inCamera.transformPosition(new Vector3f(axis.x, (12 - crop) / 16F, axis.z));
        return new Vector3f[] {inCamera.transformPosition(grip),wrist,elbow};
    }
    // the branch's name alone (rest, path, carry, release, around, hold, magazine): the trace compares it exactly
    static String branchName(String branch) {
        int space = branch.indexOf(' ');
        return space < 0 ? branch : branch.substring(0, space);
    }

    static String fmt(float v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }

    static String fmt(Vector3f v) {
        return String.format(java.util.Locale.ROOT, "(%.3f %.3f %.3f)", v.x, v.y, v.z);
    }

}
