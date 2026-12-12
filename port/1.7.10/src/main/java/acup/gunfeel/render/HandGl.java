package acup.gunfeel.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * GL's own matrices while NTM draws the gun in the hands (26.2: the PoseStack it is given). NTM starts them from the
 * eye: it looks along -z, the screen's right is +x, as 26.2's pose past the camera's view.
 */
public final class HandGl {
    // made without LWJGL: the tests have none
    private static final FloatBuffer BUF = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();

    private HandGl() {
    }

    /** The modelview now, into out. */
    public static Matrix4f pose(Matrix4f out) {
        BUF.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, BUF);
        return out.set(BUF);
    }

    public static Matrix4f pose() {
        return pose(new Matrix4f());
    }

    public static Matrix4f projection() {
        BUF.clear();
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, BUF);
        return new Matrix4f().set(BUF);
    }

    /** m as the modelview in the place of the one now; the caller pushes and pops. */
    public static void load(Matrix4f m) {
        BUF.clear();
        m.get(BUF);
        GL11.glLoadMatrix(BUF);
    }
}
