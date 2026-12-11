package acup.gunfeel.ai.client;

import java.util.HashSet;
import java.util.Set;

import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * For the stand and the tests: what of a layer's piece above the cut (a sleeve, a legging's thigh) a split limb draws on
 * its forearm or shin, out of the upper half as posed. Its opaque texels there are loose where the upper half's last
 * row in the same column is clear (the piece ends above the joint, and the texel hangs on nothing: a stray piece at
 * the elbow or the knee), at the corner where it is not (the piece goes on over the joint, and the texel fills the
 * corner the bend opens). 26.2's LayerSeams reads a model's parts into this.
 */
public final class LayerSeamsBase {
    /** a texel this far out of the upper half, px, is out of it */
    static final float OUT = 0.05F;
    /** samples across a face per pixel of the model */
    static final int STEPS = 4;
    /** a vertex's values: 0..2 the position (model pixels), 3 u, 4 v */
    public static final int X = 0, Y = 1, Z = 2, U = 3, V = 4;

    private LayerSeamsBase() {
    }

    /** loose and corner texels, summed over the limbs */
    public record Count(int loose, int corner) {
        public Count plus(Count o) {
            return new Count(loose + o.loose, corner + o.corner);
        }
    }

    /** the texture's opacity at a pixel */
    @FunctionalInterface
    public interface Alpha {
        boolean opaque(int x, int y);
    }

    /** an empty box for {@link #grow}: min x, y, z, max x, y, z */
    public static float[] box() {
        return new float[] { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
    }

    /** the box grown to take in a point */
    public static void grow(float[] box, float x, float y, float z) {
        box[0] = Math.min(box[0], x);
        box[1] = Math.min(box[1], y);
        box[2] = Math.min(box[2], z);
        box[3] = Math.max(box[3], x);
        box[4] = Math.max(box[4], y);
        box[5] = Math.max(box[5], z);
    }

    /** nothing was put in the box */
    public static boolean empty(float[] box) {
        return box[0] > box[3];
    }

    /**
     * The lower half's faces, as the lower part's pose (its translateAndRotate) puts them, against the upper half's box
     * as drawn (grown): faces[f][k] the f-th face's k-th vertex ({@link #X} .. {@link #V}); a face that is not a quad
     * is counted in the keys but not looked at. texV: the limb's rows' top on the texture, half: the upper half's
     * height, px.
     */
    public static Count lower(float[] box, Matrix4fc pose, float[][][] faces, int texV, float half, int texW, int texH, Alpha alpha) {
        int sides = texV + 4, cut = sides + (int) half;
        Set<Long> loose = new HashSet<>(), corner = new HashSet<>();
        int face = 0;
        for (float[][] q : faces) {
            face++;
            if (q.length != 4) continue;
            float size = Math.max(dist(q[0], q[1]), dist(q[1], q[2]));
            int n = Math.max(2, (int) Math.ceil(size * STEPS));
            for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
                float s = (i + 0.5F) / n, t = (j + 0.5F) / n;
                float u = lerp(q, s, t, U), v = lerp(q, s, t, V);
                int tx = (int) Math.floor(u * texW), ty = (int) Math.floor(v * texH);
                // the side rows above the cut only, opaque
                if (ty < sides || ty >= cut || !alpha.opaque(tx, ty)) continue;
                Vector3f at = pose.transformPosition(lerp(q, s, t, X) / 16F, lerp(q, s, t, Y) / 16F, lerp(q, s, t, Z) / 16F, new Vector3f()).mul(16F);
                boolean out = at.x < box[0] - OUT || at.y < box[1] - OUT || at.z < box[2] - OUT
                        || at.x > box[3] + OUT || at.y > box[4] + OUT || at.z > box[5] + OUT;
                if (!out) continue;
                long key = ((long) face << 32) | ((long) tx << 16) | ty;
                (alpha.opaque(tx, cut - 1) ? corner : loose).add(key);
            }
        }
        return new Count(loose.size(), corner.size());
    }

    /** a quad's vertex value across it */
    private static float lerp(float[][] q, float s, float t, int what) {
        return (1 - s) * (1 - t) * q[0][what] + s * (1 - t) * q[1][what] + s * t * q[2][what] + (1 - s) * t * q[3][what];
    }

    private static float dist(float[] a, float[] b) {
        return (float) Math.sqrt((a[X] - b[X]) * (a[X] - b[X]) + (a[Y] - b[Y]) * (a[Y] - b[Y]) + (a[Z] - b[Z]) * (a[Z] - b[Z]));
    }
}
