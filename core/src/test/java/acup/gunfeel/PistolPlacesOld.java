package acup.gunfeel;
import java.util.*;
import org.joml.Matrix4f;
import org.joml.Vector3f;
final class PistolPlacesOld {
    final PistolPlaces.Guns<Object> guns;
    PistolPlacesOld(PistolPlaces.Guns<Object> guns) { this.guns = guns; }
    // each gun's two ends and its middle past NTM's placing call (relative to where it puts the gun), from an earlier
    // frame
     final Map<Object, Vector3f[]> ENDS = new IdentityHashMap<>();
    // each gun's corners (GunGeometry.extremes) the same way
     final Map<Object, Vector3f[]> CORNERS = new IdentityHashMap<>();
    // this frame: the pose past the hip shift and the tilt, for the gun drawn
     final Matrix4f FRAME = new Matrix4f();
     Object framed;
    // NTM's setupFirstPerson is about to place the gun: its first standardAimingTransform is the placing one
     boolean placing;
    // this frame's camera view the hands' pose is drawn through, past a half turn about y: the eye's space is
    // VIEW·pose with the eye looking along +z and the screen's right -x, as the pose space is when the camera looks
    // along the world's +z (yaw 0, pitch 0). The pose space itself is turned with the world, not with the camera
     final Matrix4f VIEW = new Matrix4f();

    public boolean hip(GunPlaceFrameOld.Pose pose, Object item, double aX, double aY, double aZ, Vector3f out) {
        Vector3f[] ends = ENDS.get(item);
        if (ends == null) return false;
        float[] k = PistolPlace.hipScales(Config.selectedGun());
        return PistolPlace.hip(VIEW, pose.last().pose(), guns.moved(item), ends, (float) aX, (float) aY, (float) aZ, k[0], k[1], k[2], out);
    }
    public void view(org.joml.Matrix4fc view) {
        VIEW.rotationY((float) Math.PI).mul(view);
    }
    Matrix4f eye() {
        return VIEW;
    }
    public boolean aim(GunPlaceFrameOld.Pose pose, Object item, double aX, double aY, double aZ, Vector3f out) {
        Vector3f[] corners = CORNERS.get(item);
        if (corners == null) return false;
        return PistolPlace.aim(VIEW, pose.last().pose(), guns.moved(item), corners, (float) aX, (float) aY, (float) aZ, out);
    }
    public void setup() {
        placing = true;
    }
    public boolean placing() {
        boolean was = placing;
        placing = false;
        return was;
    }
    public void framed(GunPlaceFrameOld.Pose pose, Object item) {
        FRAME.set(pose.last().pose());
        framed = item;
    }
    public void placed(Object item) {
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
    private boolean ok(Vector3f v) {
        return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z) && v.lengthSquared() < 100F;
    }
}
