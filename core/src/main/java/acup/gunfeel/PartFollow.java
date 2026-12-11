package acup.gunfeel;

import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * A hole on a part a renderer moves (a door's leaf, a press head): kept in the part's own space and put where the part
 * is each frame, cut where NTM cuts the part (a leaf sliding into its frame). {@code model}: the hole's mesh with
 * positions in the part's space; {@code mesh}, the point and {@code light}: where it is now (mesh null: cut away whole).
 * The game's side: its level {@code L}, a part's key {@code K} and pose {@code P} (a matrix and the cut planes), and the
 * light at a point.
 */
public abstract class PartFollow<L, K, P> {
    /** the block entity's block */
    public final int bx, by, bz;
    public final K key;
    private final Object be;
    private final float[] model;
    private final Vector3f center;
    private double x, y, z;
    private float[] mesh;
    private int light;
    private Matrix4f placed;
    private float[][] cut;
    // the block entity's poses stay the same map while none of its parts moves: the part is looked up again only when
    // it changes, not every frame (the key hashes a list of model objects)
    private Map<K, P> lastPoses;
    private P lastFound;
    private P lastPose;

    /**
     * A hole made at world point (wx, wy, wz) on the part {@code key} of the block entity {@code be} at block (bx, by,
     * bz), the part then at {@code pose}; {@code mesh} in the world, {@code light} there.
     */
    protected PartFollow(Object be, int bx, int by, int bz, K key, Matrix4fc pose, double wx, double wy, double wz, float[] mesh, int light) {
        this.be = be;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
        this.key = key;
        Vector3f c = new Vector3f((float) (wx - bx), (float) (wy - by), (float) (wz - bz));
        center = new Vector3f();
        model = PartHoleMesh.toPart(pose, c, mesh, center);
        placed = new Matrix4f(pose);
        x = wx;
        y = wy;
        z = wz;
        this.mesh = mesh;
        this.light = light;
    }

    /** The part's matrix in a pose. */
    protected abstract Matrix4fc matrix(P pose);

    /** The planes NTM cuts the part at in a pose (null: none). */
    protected abstract float[][] planes(P pose);

    /** The light at the block the point is in (one read of the world). */
    protected abstract int light(L level, double x, double y, double z);

    /** Counted for the performance report (Perf.moved). */
    protected void moved(boolean byPose, boolean byCut, float poseDiff, float cutDiff) {
        Perf.moved(be, byPose, byCut, poseDiff, cutDiff);
    }

    public double x() {
        return x;
    }

    public double y() {
        return y;
    }

    public double z() {
        return z;
    }

    public float[] mesh() {
        return mesh;
    }

    public int light() {
        return light;
    }

    /** The part's pose among the block entity's {@code poses} (looked up again only when the map is another). */
    public P pose(Map<K, P> poses) {
        if (poses != lastPoses || HoleBenchMetrics.legacy()) {
            lastFound = poses.get(key);
            lastPoses = poses;
        }
        return lastFound;
    }

    /** Puts the hole where the part is at {@code now}; true when the part moved (or was cut otherwise) since the last frame. */
    public boolean place(L level, P now) {
        if (!HoleBenchMetrics.legacy() && lastPose == now) {
            if (HoleBenchMetrics.CHECK_MOTION) {
                HoleBenchMetrics.poseChecks++;
                if (!matrix(now).equals(placed) || !java.util.Arrays.deepEquals(planes(now), cut))
                    HoleBenchMetrics.failure = "Позу следа нельзя было пропустить: изменилась матрица или срез";
            }
            return false;
        }
        lastPose = now;
        boolean samePose = matrix(now).equals(placed), sameCut = java.util.Arrays.deepEquals(planes(now), cut);
        if (samePose && sameCut) return false;
        if (HoleBenchMetrics.CHECK_MOTION) HoleBenchMetrics.poseUpdates++;
        moved(!samePose, !sameCut, PartHoleMesh.poseDiff(matrix(now), placed), PartHoleMesh.cutDiff(planes(now), cut));
        placed = new Matrix4f(matrix(now));
        float[][] p = planes(now);
        cut = p == null ? null : PartHoleMesh.copy(p);
        Vector3f c = new Vector3f(), n = new Vector3f();
        mesh = PartHoleMesh.place(placed, cut, center, model, c, n);
        // (the block's int and the float point add as floats, as Vec3(be.getX() + c.x, ...) did)
        double ax = bx + c.x, ay = by + c.y, az = bz + c.z;
        double dx = x - ax, dy = y - ay, dz = z - az;
        if (dx * dx + dy * dy + dz * dz > 1e-4) light = light(level, ax + n.x * 0.05, ay + n.y * 0.05, az + n.z * 0.05);
        x = ax;
        y = ay;
        z = az;
        return true;
    }
}
