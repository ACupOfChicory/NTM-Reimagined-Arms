package acup.gunfeel.render;

import org.joml.FrustumIntersection;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import acup.gunfeel.mixins.early.ActiveRenderInfoAccess;

/** The frame's view volume for places relative to the mod's camera: of the matrices the mod itself draws with. */
public final class ViewBox {
    private final Matrix4f view = new Matrix4f(), projection = new Matrix4f(), inverse = new Matrix4f();
    private final Vector3f eye = new Vector3f();
    private final FrustumIntersection volume = new FrustumIntersection();

    /** the world's matrices as the game keeps them now */
    public void frame() {
        view.set(0, ActiveRenderInfoAccess.gunfeel$modelview());
        projection.set(0, ActiveRenderInfoAccess.gunfeel$projection());
        RenderPort1710.camera(view, eye, inverse);
        set(projection, view);
    }

    void set(Matrix4f projection, Matrix4f view) {
        volume.set(projection.mul(view, inverse));
    }

    /** a cube of that half side around the place is (or may be) in view */
    public boolean cube(float x, float y, float z, float half) {
        return volume.testAab(x - half, y - half, z - half, x + half, y + half, z + half);
    }
}
