package acup.gunfeel;

import org.joml.Matrix4f;
import org.joml.Vector4f;

// What the player model's layers (armour, suits, other mods') draw on an arm holding a gun, kept only where it sits on
// that arm: the vertices as they come, then sent on primitive by primitive, dropped far from the arm and cut at the
// arm's cut. The version (26.2: ArmLayers) runs the layers, takes their vertices in (its Clip, a vertex consumer that
// is this buffer) and sends what is kept to its own vertex consumer through Out.
/**
 * One Clip a layer: count never goes back and the slots are fresh, so inVertex's clearing of a slot only matters to a
 * buffer used again. A port that reuses a Clip must reset count and keep that clearing (unset attributes are never
 * sent on, but a slot's set bits would be kept).
 */
public class ArmLayerClip {
    // how far from the arm (in the arm's frame) a layer's geometry is still kept: the rest of the player model is moved
    // further than this while the layers run
    public static final float KEEP = 64F;
    public static final int COLOR = 1, UV = 2, OVERLAY = 4, LIGHT = 8, NORMAL = 16;

    /** where the kept vertices go: a whole vertex, or a vertex then what of it was set, in this order */
    public interface Out {
        void full(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz);

        void vertex(float x, float y, float z);

        void color(int argb);

        void uv(float u, float v);

        void overlay(int u, int v);

        void light(int u, int v);

        void normal(float x, float y, float z);
    }

    // vertices a primitive (4 quads, 3 triangles)
    protected final int per;
    // x y z u v nx ny nz, then color, overlay, light, what was set
    float[] f = new float[8 * 64];
    int[] i = new int[4 * 64];
    int count = -1;
    /** the vertices taken in and sent on by the last flush */
    public int in, out;

    protected ArmLayerClip(int per) {
        this.per = per;
    }

    protected final void inVertex(float x, float y, float z) {
        count++;
        if (count * 8 + 8 > f.length) {
            f = java.util.Arrays.copyOf(f, f.length * 2);
            i = java.util.Arrays.copyOf(i, i.length * 2);
        }
        int b = count * 8;
        f[b] = x;
        f[b + 1] = y;
        f[b + 2] = z;
        for (int k = 3; k < 8; k++) f[b + k] = 0F;
        int c = count * 4;
        i[c] = -1;
        i[c + 1] = 0;
        i[c + 2] = 0;
        i[c + 3] = 0;
    }

    private void set(int what) {
        if (count >= 0) i[count * 4 + 3] |= what;
    }

    protected final void inColor(int argb) {
        if (count < 0) return;
        i[count * 4] = argb;
        set(COLOR);
    }

    protected final void inUv(float u, float v) {
        if (count < 0) return;
        f[count * 8 + 3] = u;
        f[count * 8 + 4] = v;
        set(UV);
    }

    protected final void inOverlay(int u, int v) {
        if (count < 0) return;
        i[count * 4 + 1] = u & 0xFFFF | v << 16;
        set(OVERLAY);
    }

    protected final void inLight(int u, int v) {
        if (count < 0) return;
        i[count * 4 + 2] = u & 0xFFFF | v << 16;
        set(LIGHT);
    }

    protected final void inNormal(float x, float y, float z) {
        if (count < 0) return;
        f[count * 8 + 5] = x;
        f[count * 8 + 6] = y;
        f[count * 8 + 7] = z;
        set(NORMAL);
    }

    protected final void inFull(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
        inVertex(x, y, z);
        int b = count * 8, c = count * 4;
        f[b + 3] = u;
        f[b + 4] = v;
        f[b + 5] = nx;
        f[b + 6] = ny;
        f[b + 7] = nz;
        i[c] = color;
        i[c + 1] = overlay;
        i[c + 2] = light;
        i[c + 3] = COLOR | UV | OVERLAY | LIGHT | NORMAL;
    }

    // the log's frame: what was sent on, in the arm's pixels (the arm box: x -3..1 or -2..1 on the right, -1..3 or
    // -1..2 on the left, y from the cut to 10, z -2..2)
    /** min x y z, max x y z of what the last flush sent on, with log */
    public final float[] box = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};

    // the primitives to `to`: those with a vertex beyond KEEP in the arm's frame (toArm) dropped, the rest cut at the
    // arm's cut (cutY in that frame, NaN: none). log: the box of what is sent on (right: which arm)
    public final void flush(Out to, Matrix4f toArm, float cutY, boolean right, boolean log) {
        int total = count + 1;
        in = total;
        Vector4f p = new Vector4f();
        float[] side = new float[per];
        float[] poly = new float[8 * (per + 2)];
        int[] polyI = new int[4 * (per + 2)];
        for (int s = 0; s + per <= total; s += per) {
            boolean far = false, all = true, none = true;
            for (int k = 0; k < per; k++) {
                int b = (s + k) * 8;
                toArm.transform(p.set(f[b], f[b + 1], f[b + 2], 1F));
                if (Math.abs(p.x) > KEEP || Math.abs(p.y) > KEEP || Math.abs(p.z) > KEEP) far = true;
                side[k] = Float.isNaN(cutY) ? 1F : p.y - cutY;
                if (side[k] < 0F) all = false;
                else none = false;
            }
            if (far || none) continue;
            if (all) {
                for (int k = 0; k < per; k++) emit(to, f, i, s + k, p, toArm, right, log);
                out += per;
                continue;
            }
            // Sutherland-Hodgman against the cut plane, then back to this topology
            int m = 0;
            for (int k = 0; k < per; k++) {
                int a = s + k, b = s + (k + 1) % per;
                float da = side[k], db = side[(k + 1) % per];
                if (da >= 0F) copy(a, poly, polyI, m++);
                if ((da >= 0F) != (db >= 0F)) lerp(a, b, da / (da - db), poly, polyI, m++);
            }
            if (m < 3) continue;
            if (per == 4) {
                for (int k = 1; k + 1 < m; k += 2) {
                    int last = Math.min(k + 2, m - 1);
                    emit(to, poly, polyI, 0, p, toArm, right, log);
                    emit(to, poly, polyI, k, p, toArm, right, log);
                    emit(to, poly, polyI, k + 1, p, toArm, right, log);
                    emit(to, poly, polyI, last, p, toArm, right, log);
                    out += 4;
                }
            } else {
                for (int k = 1; k + 1 < m; k++) {
                    emit(to, poly, polyI, 0, p, toArm, right, log);
                    emit(to, poly, polyI, k, p, toArm, right, log);
                    emit(to, poly, polyI, k + 1, p, toArm, right, log);
                    out += 3;
                }
            }
        }
    }

    private void copy(int from, float[] pf, int[] pi, int to) {
        System.arraycopy(f, from * 8, pf, to * 8, 8);
        System.arraycopy(i, from * 4, pi, to * 4, 4);
    }

    private void lerp(int a, int b, float t, float[] pf, int[] pi, int to) {
        for (int k = 0; k < 8; k++) pf[to * 8 + k] = f[a * 8 + k] + (f[b * 8 + k] - f[a * 8 + k]) * t;
        int ca = i[a * 4], cb = i[b * 4];
        int color = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            int va = ca >>> sh & 255, vb = cb >>> sh & 255;
            color |= Math.round(va + (vb - va) * t) << sh;
        }
        pi[to * 4] = color;
        // overlay and light from the end that is kept
        int near = t < 0.5F ? a : b;
        pi[to * 4 + 1] = i[near * 4 + 1];
        pi[to * 4 + 2] = i[near * 4 + 2];
        pi[to * 4 + 3] = i[a * 4 + 3] & i[b * 4 + 3];
    }

    // (the log's toArm, right and log are arguments, not fields: the Clip stays as big as it was with the version's
    // two fields for Out)
    private void emit(Out to, float[] pf, int[] pi, int v, Vector4f p, Matrix4f toArm, boolean right, boolean log) {
        int b = v * 8, c = v * 4, what = pi[c + 3];
        if (log) {
            toArm.transform(p.set(pf[b], pf[b + 1], pf[b + 2], 1F));
            // arm frame -> the arm part's pixels (the part sits at x -5 / 5, y 2)
            float x = p.x * 16F + (right ? 5F : -5F), y = p.y * 16F - 2F, z = p.z * 16F;
            box[0] = Math.min(box[0], x);
            box[1] = Math.min(box[1], y);
            box[2] = Math.min(box[2], z);
            box[3] = Math.max(box[3], x);
            box[4] = Math.max(box[4], y);
            box[5] = Math.max(box[5], z);
        }
        if (what == (COLOR | UV | OVERLAY | LIGHT | NORMAL)) {
            to.full(pf[b], pf[b + 1], pf[b + 2], pi[c], pf[b + 3], pf[b + 4], pi[c + 1], pi[c + 2], pf[b + 5], pf[b + 6], pf[b + 7]);
            return;
        }
        to.vertex(pf[b], pf[b + 1], pf[b + 2]);
        if ((what & COLOR) != 0) to.color(pi[c]);
        if ((what & UV) != 0) to.uv(pf[b + 3], pf[b + 4]);
        if ((what & OVERLAY) != 0) to.overlay(pi[c + 1] & 0xFFFF, pi[c + 1] >>> 16);
        if ((what & LIGHT) != 0) to.light(pi[c + 2] & 0xFFFF, pi[c + 2] >>> 16);
        if ((what & NORMAL) != 0) to.normal(pf[b + 5], pf[b + 6], pf[b + 7]);
    }

    // a point (x, y, z) of a submitted pose beyond KEEP from the arm (toArm: into the arm's frame)
    public static boolean far(Matrix4f toArm, Matrix4f pose, float x, float y, float z) {
        Vector4f at = new Vector4f(x, y, z, 1F);
        pose.transform(at);
        toArm.transform(at);
        return !(Math.abs(at.x) <= KEEP && Math.abs(at.y) <= KEEP && Math.abs(at.z) <= KEEP);
    }
}
