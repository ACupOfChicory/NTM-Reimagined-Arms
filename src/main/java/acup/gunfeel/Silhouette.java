package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.Map;

import com.hbm.render.loader.GroupObject;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

// Flat side view of an NTM gun for the HUD, like TaCZ's hud icons: the drawn parts of the
// first-person model rasterised on the CPU (orthographic, looking along -X of the aligned frame, muzzle to the right),
// light grey-white with simple diffuse shading, 2x supersampled.
public final class Silhouette {
    public static final int W = SilhouetteRaster.W, H = SilhouetteRaster.H;
    private static final Map<GunGeometry, Identifier> TEXTURES = new IdentityHashMap<>();

    private Silhouette() {
    }

    // null until the gun has been drawn once in first person
    public static Identifier get(Item item) {
        GunGeometry geo = Arms.geometry(item);
        if (geo == null) return null;
        Identifier id = TEXTURES.get(geo);
        if (id != null) return id;
        Identifier key = BuiltInRegistries.ITEM.getKey(item);
        id = Identifier.fromNamespaceAndPath("ntmgunfeel", "hud/" + key.getNamespace() + "/" + key.getPath() + (geo.variant > 0 ? "_" + geo.variant : ""));
        NativeImage image = render(geo);
        //? if >=26 {
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
        //?} else {
        /*Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
        *///?}
        TEXTURES.put(geo, id);
        return id;
    }

    static NativeImage render(GunGeometry geo) {
        return rasterize(quads(geo));
    }

    // the drawn quads in the aligned frame, 15 floats each: 4 corners (x, y, z) and the face normal (nx, ny, nz)
    static float[] quads(GunGeometry geo) {
        int count = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1))
            count += SilhouetteRaster.quadCount(geo.model.groups[p].quads(false), GroupObject.STRIDE);
        float[] out = new float[count * SilhouetteRaster.QUAD];
        int o = 0;
        for (int p = geo.parts.nextSetBit(0); p >= 0; p = geo.parts.nextSetBit(p + 1)) {
            float[] q = geo.model.groups[p].quads(false);
            org.joml.Matrix4f place = place(geo, p);
            o = SilhouetteRaster.appendQuads(q, GroupObject.STRIDE, place, out, o);
        }
        return out;
    }

    // the picture of quads (QUAD floats each: corners and normal, aligned frame)
    static NativeImage rasterize(float[] quads) {
        int[] pixels = SilhouetteRaster.rasterize(quads);
        NativeImage image = new NativeImage(W, H, true);
        for (int y = 0; y < H; y++) {
            for (int x = 0; x < W; x++) {
                //? if >=26 {
                image.setPixel(x, y, pixels[y * W + x]);
                //?} else {
                /*image.setPixelRGBA(x, y, net.minecraft.util.FastColor.ABGR32.fromArgb32(pixels[y * W + x])); // 1.21.1: ABGR
                *///?}
            }
        }
        return image;
    }

    // the part where NTM draws it at rest (e.g. a shell sunk into the receiver), in the aligned frame
    private static org.joml.Matrix4f place(GunGeometry geo, int part) {
        org.joml.Matrix4f m = new org.joml.Matrix4f().set(geo.toAligned);
        return geo.partRest[part] != null ? m.mul(geo.partRest[part]) : m;
    }
}
