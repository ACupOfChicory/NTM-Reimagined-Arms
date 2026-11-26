package acup.gunfeel;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;

// The drawn model under a hit point (a block drawn by its renderer: NTM's machines): its texture there, to take a hit's
// crumbs' colours from. The version gathers the triangles near the hit (26.2: BulletFx's Crumbs, RenderedMesh) and
// makes the crumbs; the picking is here.
public final class CrumbPick {
    private CrumbPick() {
    }

    /** where on a triangle's texture the crumbs take their colours, and a pixel's size there (to pick near pixels) */
    public record At<T extends MeshTri>(T tri, float u, float v, double du, double dv) {
    }

    /** why the last find found what it did, for the version's log */
    public static String why = "";

    // the bullet's line (dir from at) through the hit (the hit is on the block's cells or hitbox, up to a cell off the
    // model): the first shown pixel it meets near there; else the triangle closest to the point. name: a texture's name
    // for why
    public static <T extends MeshTri> @Nullable At<T> find(List<T> near, double atX, double atY, double atZ,
            double dirX, double dirY, double dirZ, Function<T, String> name) {
        if (near.isEmpty()) return null;
        // dir.normalize() (Vec3's, as BulletFxBase.normalize), without a vector
        double len = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        boolean zero = len < BulletFxBase.NORMAL_MIN;
        double ndx = zero ? 0.0 : dirX / len, ndy = zero ? 0.0 : dirY / len, ndz = zero ? 0.0 : dirZ / len;
        org.joml.Vector3d o = new org.joml.Vector3d(atX - ndx * 0.3, atY - ndy * 0.3, atZ - ndz * 0.3), dv = new org.joml.Vector3d(ndx, ndy, ndz);
        At<T> first = null;
        double firstT = 3.3;
        int crossing = 0, clear = 0, noColour = 0;
        for (T t : near) {
            double k = t.cross(o, dv);
            if (Double.isNaN(k) || k < 0 || k >= 3.3) continue;
            crossing++;
            org.joml.Vector3d pt0 = new org.joml.Vector3d(dv).mul(k).add(o);
            double[] w0 = t.weights(pt0, 1e-3);
            if (w0 == null || !t.opaqueAt(w0)) {
                clear++;
                continue;
            }
            At<T> c = of(t, pt0);
            if (c == null) {
                noColour++;
                if (noColour == 1) why = "first colourless: " + name.apply(t);
                continue;
            }
            if (k >= firstT) continue;
            firstT = k;
            first = c;
        }
        why = String.format(Locale.ROOT, "%d crossings (%d on clear pixels, %d without colour%s), first shown at %.2f",
                crossing, clear, noColour, noColour > 0 ? "; " + why : "", first == null ? Double.NaN : firstT - 0.3);
        if (first != null) return first;
        org.joml.Vector3d pt = new org.joml.Vector3d(atX, atY, atZ);
        // no shown pixel on the line (the hitbox is bigger than the model): the machine's surface nearest the hit
        At<T> best = null;
        double bestD = 1.0;
        for (T t : near) {
            org.joml.Vector3d tn = t.normal();
            if (tn == null) continue;
            double d = Math.abs(tn.dot(new org.joml.Vector3d(pt).sub(t.corner(0))));
            if (d >= bestD) continue;
            double[] w = t.weights(pt, 1e-3);
            if (w == null || !t.opaqueAt(w)) continue;
            float u = (float) (w[0] * t.uv()[0] + w[1] * t.uv()[2] + w[2] * t.uv()[4]);
            float v = (float) (w[0] * t.uv()[1] + w[1] * t.uv()[3] + w[2] * t.uv()[5]);
            if (t.tex().color(u, v) == 0) continue;
            double[] g = t.tex().grid();
            bestD = d;
            best = new At<>(t, u, v, g == null ? 0.01 : g[1], g == null ? 0.01 : g[3]);
        }
        return best;
    }

    private static <T extends MeshTri> @Nullable At<T> of(T t, org.joml.Vector3d pt) {
        double[] w = t.weights(pt, 1e-3);
        if (w == null || !t.opaqueAt(w)) return null;
        float u = (float) (w[0] * t.uv()[0] + w[1] * t.uv()[2] + w[2] * t.uv()[4]);
        float v = (float) (w[0] * t.uv()[1] + w[1] * t.uv()[3] + w[2] * t.uv()[5]);
        if (t.tex().color(u, v) == 0) return null;
        double[] g = t.tex().grid();
        return new At<>(t, u, v, g == null ? 0.01 : g[1], g == null ? 0.01 : g[3]);
    }
}
