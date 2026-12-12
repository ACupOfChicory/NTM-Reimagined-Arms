package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

import org.joml.Matrix4fc;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

/**
 * Stub: the triangles NTM's renderers draw, and the block models' around a hit, are the meshes' part. Until it is here
 * none are found: a hole is cut on the block's own faces (BlockQuads), a machine drawn by a renderer gets none. Of it
 * are here the types holes are told in and an atlas sprite as a texture.
 */
public final class RenderedMesh {
    private static final Map<TextureAtlasSprite, Tex> SPRITES = new IdentityHashMap<>();

    private RenderedMesh() {
    }

    public interface Tex extends MeshTex {
    }

    public static final Tex OPAQUE = new Solid(false);
    /** glass: taken as solid, so holes stay on it */
    public static final Tex GLASS_TEX = new Solid(true);

    private static final class Solid implements Tex {
        private final boolean glass;

        Solid(boolean glass) {
            this.glass = glass;
        }

        @Override public boolean opaque(float u, float v) { return true; }
        @Override public boolean seeThrough() { return false; }
        @Override public boolean glass() { return glass; }
    }

    static class Window extends MeshPixels.Window implements Tex {
        Window(Tex of, @Nullable BiPredicate<Float, Float> empty) {
            super(of, empty);
        }
    }

    public record Tri(double[] p, float[] uv, Tex tex, boolean oneSided, boolean moving, @Nullable Anchor anchor, @Nullable BlockAt block) implements MeshTri {
        public boolean meets(AxisAlignedBB box) {
            double x0 = Math.min(p[0], Math.min(p[3], p[6])), x1 = Math.max(p[0], Math.max(p[3], p[6]));
            double y0 = Math.min(p[1], Math.min(p[4], p[7])), y1 = Math.max(p[1], Math.max(p[4], p[7]));
            double z0 = Math.min(p[2], Math.min(p[5], p[8])), z1 = Math.max(p[2], Math.max(p[5], p[8]));
            return x1 >= box.minX && x0 <= box.maxX && y1 >= box.minY && y0 <= box.maxY && z1 >= box.minZ && z0 <= box.maxZ;
        }
    }

    public record PartKey(Object type, Class<?> code, List<Object> from, int n) {
    }

    public record Anchor(BlockAt be, PartKey key, Matrix4fc pose) {
    }

    public record PartPose(Matrix4fc pose, float @Nullable [][] planes) {
    }

    public static @Nullable Map<PartKey, PartPose> poses(World level, BlockAt pos, long frame) {
        return null;
    }

    public static List<Tri> within(World level, AxisAlignedBB box) {
        return List.of();
    }

    public static List<Tri> models(World level, AxisAlignedBB box, BlockAt own, AxisAlignedBB cell, boolean[] reaches, Set<Tri> plain) {
        return List.of();
    }

    public static void clear() {
        SPRITES.clear();
    }

    public static String texName(Tex tex) {
        if (tex == OPAQUE) return "OPAQUE(no texture read)";
        if (tex == GLASS_TEX) return "GLASS";
        for (Map.Entry<TextureAtlasSprite, Tex> e : SPRITES.entrySet()) if (e.getValue() == tex) return "sprite " + e.getKey().getIconName();
        return tex.getClass().getSimpleName() + (tex.seeThrough() ? "(see-through)" : "");
    }

    /** a sprite of the block atlas, atlas coordinates */
    static Tex atlasSprite(@Nullable TextureAtlasSprite sprite) {
        return sprite == null ? OPAQUE : SPRITES.computeIfAbsent(sprite, s -> new Tex() {
            @Override public boolean opaque(float u, float v) { return MeshShapes.opaque(s, u, v); }
            @Override public int color(float u, float v) { return MeshShapes.color(s, u, v); }
            @Override public boolean seeThrough() { return BlockSprites.pixels(s).seeThrough(); }

            @Override
            public double[] grid() {
                BlockSprites.Pixels p = BlockSprites.pixels(s);
                return new double[] {s.getMinU(), (s.getMaxU() - s.getMinU()) / (double) p.width(), s.getMinV(),
                        (s.getMaxV() - s.getMinV()) / (double) p.height()};
            }
        });
    }
}
