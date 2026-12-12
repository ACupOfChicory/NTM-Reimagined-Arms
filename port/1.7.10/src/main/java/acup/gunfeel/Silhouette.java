package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;

/**
 * Flat side view of an NTM gun for the HUD, like TaCZ's hud icons (26.2's Silhouette): the drawn parts of the
 * first-person model rasterised once on the CPU (orthographic, along -X of the aligned frame, muzzle to the right),
 * light grey-white with simple diffuse shading (core's SilhouetteRaster).
 */
public final class Silhouette {
    public static final int W = SilhouetteRaster.W, H = SilhouetteRaster.H;
    private static final Map<GunGeometry, ResourceLocation> TEXTURES = new IdentityHashMap<>();

    private Silhouette() {
    }

    /** null until the gun has been drawn once in first person */
    public static @Nullable ResourceLocation get(Item item) {
        GunGeometry geo = Arms.geometry(item);
        if (geo == null) return null;
        ResourceLocation id = TEXTURES.get(geo);
        if (id != null) return id;
        int[] pixels = SilhouetteRaster.rasterize(quads(geo));
        DynamicTexture texture = new DynamicTexture(W, H);
        System.arraycopy(pixels, 0, texture.getTextureData(), 0, W * H);
        texture.updateDynamicTexture();
        String name = GunFeelClient.gunId(item).replace(':', '/') + (geo.variant > 0 ? "_" + geo.variant : "");
        id = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("ntmgunfeel_hud/" + name, texture);
        TEXTURES.put(geo, id);
        return id;
    }

    // the drawn quads in the aligned frame, SilhouetteRaster.QUAD floats each: the corners and the face's normal
    static float[] quads(GunGeometry geo) {
        int count = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1))
            count += SilhouetteRaster.quadCount(GunGeometry.quads(geo.model.groupObjects.get(p).faces), GunGeometry.STRIDE);
        float[] out = new float[count * SilhouetteRaster.QUAD];
        int o = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1)) {
            float[] q = normals(GunGeometry.quads(geo.model.groupObjects.get(p).faces), GunGeometry.STRIDE);
            o = SilhouetteRaster.appendQuads(q, GunGeometry.STRIDE, place(geo, p), out, o);
        }
        return out;
    }

    /** GunGeometry's quads are positions only: each face's normal, across its diagonals, at its first corner */
    static float[] normals(float[] q, int stride) {
        for (int f = 0; f + 4 * stride <= q.length; f += 4 * stride) {
            int a = f, b = f + stride, c = f + 2 * stride, d = f + 3 * stride;
            float ux = q[c] - q[a], uy = q[c + 1] - q[a + 1], uz = q[c + 2] - q[a + 2];
            float vx = q[d] - q[b], vy = q[d + 1] - q[b + 1], vz = q[d + 2] - q[b + 2];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            // a face of no area: any normal, it covers no pixel
            q[f + 5] = l == 0 ? 0 : nx / l;
            q[f + 6] = l == 0 ? 1 : ny / l;
            q[f + 7] = l == 0 ? 0 : nz / l;
        }
        return q;
    }

    // the part where NTM draws it at rest (e.g. a shell sunk into the receiver), in the aligned frame
    private static Matrix4f place(GunGeometry geo, int part) {
        Matrix4f m = new Matrix4f().set(geo.toAligned);
        return geo.partRest[part] != null ? m.mul(geo.partRest[part]) : m;
    }
}
