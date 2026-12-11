package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * An NTM suit's limb mesh bent at the bots' knee or elbow, the part of it with no game in it (the version's SuitBend
 * puts the halves into NTM's groups and draws them): a group's faces cut by the joint's plane into the half above and
 * the half below, and the joint itself, the lower part's turn in the mesh's frame and the point the cut goes through.
 *
 * <p>A face is NTM's GroupObject quad: four corners of {@link #STRIDE} floats each (x, y, z, u, v, normal x, y, z), a
 * triangle with its last corner twice. y runs down the limb.
 */
public final class SuitBendBase {
    /** floats a corner, and a face */
    public static final int STRIDE = 8, QUAD = 4 * STRIDE;
    /** a vertex this close to the plane is on it, px */
    public static final float ON = 1e-4F;

    private SuitBendBase() {
    }

    /**
     * A group cut by the plane: the faces above it (whole, or their part above) and their normals, those below, and the
     * seam: each edge of an upper face that lies on the plane, its two ends (as the upper face runs) of {@link #STRIDE}
     * floats each. A half with no faces has empty arrays.
     */
    public record Halves(float[] upper, float[] upperNormals, float[] lower, float[] lowerNormals, float[] seam) {
    }

    /** the faces ({@code quads}, {@code faces} of them) cut at y = plane */
    public static Halves cut(float[] quads, int faces, float plane) {
        FloatList up = new FloatList(), down = new FloatList(), upN = new FloatList(), downN = new FloatList(), seam = new FloatList();
        float[][] poly = new float[4][];
        for (int f = 0; f < faces; f++) {
            int base = f * QUAD;
            int n = degenerate(quads, base) ? 3 : 4;
            float[] normal = faceNormal(quads, base);
            int above = 0, below = 0;
            for (int c = 0; c < n; c++) {
                poly[c] = Arrays.copyOfRange(quads, base + c * STRIDE, base + (c + 1) * STRIDE);
                float d = poly[c][1] - plane;
                if (d < -ON) above++;
                else if (d > ON) below++;
            }
            if (above == 0 && below == 0) {
                // in the plane: the end of the half its face looks out of (down the limb: the upper half's end)
                List<float[]> all = List.of(Arrays.copyOf(poly, n));
                if (normal[1] > 0) add(up, upN, all, normal);
                else add(down, downN, all, normal);
                continue;
            }
            List<float[]> top = new ArrayList<>(5), bottom = new ArrayList<>(5);
            for (int c = 0; c < n; c++) {
                float[] a = poly[c], b = poly[(c + 1) % n];
                float da = side(a[1] - plane), db = side(b[1] - plane);
                if (da <= 0) top.add(da == 0 ? onPlane(a, plane) : a);
                if (da >= 0) bottom.add(da == 0 ? onPlane(a, plane) : a);
                if (da * db < 0) {
                    float[] x = cross(a, b, plane);
                    top.add(x);
                    bottom.add(x);
                }
            }
            if (above > 0) {
                add(up, upN, top, normal);
                for (int c = 0; c < top.size(); c++) {
                    float[] a = top.get(c), b = top.get((c + 1) % top.size());
                    if (Math.abs(a[1] - plane) <= ON && Math.abs(b[1] - plane) <= ON && !same(a, b)) {
                        seam.add(a);
                        seam.add(b);
                    }
                }
            }
            if (below > 0) add(down, downN, bottom, normal);
        }
        return new Halves(up.toArray(), upN.toArray(), down.toArray(), downN.toArray(), seam.toArray());
    }

    private static float side(float d) {
        return d < -ON ? -1 : d > ON ? 1 : 0;
    }

    private static float[] onPlane(float[] v, float plane) {
        float[] out = v.clone();
        out[1] = plane;
        return out;
    }

    /** the point of a -> b on the plane, its texture and normal in between */
    private static float[] cross(float[] a, float[] b, float plane) {
        float t = (plane - a[1]) / (b[1] - a[1]);
        float[] out = new float[STRIDE];
        for (int i = 0; i < STRIDE; i++) out[i] = a[i] + (b[i] - a[i]) * t;
        out[1] = plane;
        float len = (float) Math.sqrt(out[5] * out[5] + out[6] * out[6] + out[7] * out[7]);
        if (len > 1e-6F) for (int i = 5; i < 8; i++) out[i] /= len;
        return out;
    }

    private static boolean same(float[] a, float[] b) {
        return Math.abs(a[0] - b[0]) <= ON && Math.abs(a[2] - b[2]) <= ON;
    }

    private static boolean degenerate(float[] q, int face) {
        for (int i = 0; i < 5; i++) if (q[face + 2 * STRIDE + i] != q[face + 3 * STRIDE + i]) return false;
        return true;
    }

    private static float[] faceNormal(float[] q, int base) {
        float[] out = new float[3];
        float ax = q[base + STRIDE] - q[base], ay = q[base + STRIDE + 1] - q[base + 1], az = q[base + STRIDE + 2] - q[base + 2];
        float bx = q[base + 2 * STRIDE] - q[base], by = q[base + 2 * STRIDE + 1] - q[base + 1], bz = q[base + 2 * STRIDE + 2] - q[base + 2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-6F) len = 1F;
        out[0] = nx / len;
        out[1] = ny / len;
        out[2] = nz / len;
        return out;
    }

    /** a polygon of 3 to 5 corners as quads: 0123 and 0344 for five, a triangle with its last corner twice */
    private static void add(FloatList quads, FloatList normals, List<float[]> poly, float[] normal) {
        int n = poly.size();
        if (n < 3) return;
        int[][] split = n == 3 ? new int[][] { { 0, 1, 2, 2 } } : n == 4 ? new int[][] { { 0, 1, 2, 3 } } : new int[][] { { 0, 1, 2, 3 }, { 0, 3, 4, 4 } };
        for (int[] q : split) {
            for (int c : q) quads.add(poly.get(c));
            normals.add(normal);
        }
    }

    // ---------------------------------------------------------------- the joint

    // joint's steps, each frame's the same objects: the render thread's alone (NTM's suits are drawn there)
    private static final Matrix4f LIMB = new Matrix4f(), FIT = new Matrix4f(), UNFIT = new Matrix4f(), STRAIGHT = new Matrix4f();
    private static final Vector3f ALONG = new Vector3f();
    private static final Quaternionf ROTATION = new Quaternionf();

    /**
     * A split limb's joint as its mesh is drawn, into {@code turn} (the lower part's move from straight to now, in the
     * mesh's frame) and {@code pivot} (where the lower part hangs straight, its y the plane to cut at): false for a mesh
     * not standing along the limb. {@code parent} is the pose the limb hangs from, {@code limb} the limb's own move on
     * it, {@code mesh} the mesh's pose; {@code lower} the lower part's move on the limb now, and its rest pose (as the
     * game's PartPose: px, radians, scale) the one it hangs straight at.
     */
    public static boolean joint(Matrix4fc parent, Matrix4fc limb, Matrix4fc mesh, Matrix4fc lower, float x, float y, float z, float xRot, float yRot,
            float zRot, float xScale, float yScale, float zScale, Matrix4f turn, Vector3f pivot) {
        Matrix4f limbPose = LIMB.set(parent).mul(limb);
        // the mesh's frame in the limb's: NTM's fit, a move and a scale
        Matrix4f fit = limbPose.invert(FIT).mul(mesh);
        Matrix4f unfit = fit.invert(UNFIT);
        Vector3f along = unfit.transformDirection(ALONG.set(0F, 1F, 0F)).normalize();
        if (!(along.y > 0.999F)) return false;
        // the lower part's move from where it hangs straight (its initial pose) to where it is now
        Matrix4f straight = STRAIGHT.translation(x / 16F, y / 16F, z / 16F).rotate(ROTATION.rotationZYX(zRot, yRot, xRot)).scale(xScale, yScale, zScale);
        turn.set(unfit).mul(lower).mul(straight.invert()).mul(fit);
        // the cut where the joint is straight: a clip that moves the part does not move the cut (nor make a new one)
        unfit.transformPosition(pivot.set(x / 16F, y / 16F, z / 16F));
        return true;
    }

    /** a growing list of floats */
    private static final class FloatList {
        private float[] data = new float[256];
        private int size;

        void add(float[] v) {
            if (size + v.length > data.length) data = Arrays.copyOf(data, Math.max(data.length * 2, size + v.length));
            System.arraycopy(v, 0, data, size, v.length);
            size += v.length;
        }

        float[] toArray() {
            return Arrays.copyOf(data, size);
        }
    }
}
