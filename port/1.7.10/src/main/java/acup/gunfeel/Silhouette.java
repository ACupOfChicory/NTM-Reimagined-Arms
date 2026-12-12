package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.item.Item;

// Flat side view of an NTM gun for the HUD, like TaCZ's hud icons: the drawn parts of the
// first-person model rasterised on the CPU (orthographic, looking along -X of the aligned frame, muzzle to the right),
// light grey-white with simple diffuse shading, 2x supersampled.
public final class Silhouette {
    public static final int W = SilhouetteRaster.W, H = SilhouetteRaster.H;
    private static final Map<GunGeometry, DynamicTexture> TEXTURES = new IdentityHashMap<>();

    private Silhouette() {
    }

    // null until the gun has been drawn once in first person
    public static @Nullable DynamicTexture get(Item item) {
        GunGeometry geo = Arms.geometry(item);
        if (geo == null) return null;
        DynamicTexture t = TEXTURES.get(geo);
        if (t != null) return t;
        int[] pixels = SilhouetteRaster.rasterize(quads(geo));
        t = new DynamicTexture(W, H);
        System.arraycopy(pixels, 0, t.getTextureData(), 0, pixels.length);
        t.updateDynamicTexture();
        TEXTURES.put(geo, t);
        return t;
    }

    // the drawn quads in the aligned frame, 15 floats each: 4 corners (x, y, z) and the face normal (nx, ny, nz)
    static float[] quads(GunGeometry geo) {
        float[][] parts = new float[geo.model.groupObjects.size()][];
        int count = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1)) {
            parts[p] = GunGeometry.quads(geo.model.groupObjects.get(p).faces);
            normals(parts[p], GunGeometry.STRIDE);
            count += SilhouetteRaster.quadCount(parts[p], GunGeometry.STRIDE);
        }
        float[] out = new float[count * SilhouetteRaster.QUAD];
        int o = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1))
            o = SilhouetteRaster.appendQuads(parts[p], GunGeometry.STRIDE, place(geo, p), out, o);
        return out;
    }

    // the face's own normal at its first corner, where the raster reads it: the port's quads hold the places alone. The
    // raster takes it either way round; a face of no area shows nothing
    static void normals(float[] q, int stride) {
        for (int f = 0; f + 4 * stride <= q.length; f += 4 * stride) {
            int b = f + stride, c = f + 2 * stride;
            float ux = q[b] - q[f], uy = q[b + 1] - q[f + 1], uz = q[b + 2] - q[f + 2];
            float vx = q[c] - q[f], vy = q[c + 1] - q[f + 1], vz = q[c + 2] - q[f + 2];
            float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
            double l = Math.sqrt((double) x * x + (double) y * y + (double) z * z);
            q[f + 5] = l == 0 ? 1F : (float) (x / l);
            q[f + 6] = l == 0 ? 0F : (float) (y / l);
            q[f + 7] = l == 0 ? 0F : (float) (z / l);
        }
    }

    // the part where NTM draws it at rest (e.g. a shell sunk into the receiver), in the aligned frame
    private static Matrix4f place(GunGeometry geo, int part) {
        Matrix4f m = new Matrix4f().set(geo.toAligned);
        return geo.partRest[part] != null ? m.mul(geo.partRest[part]) : m;
    }
}
