package acup.gunfeel;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/** Stub: the shapes made of the blocks' models are the meshes' part; of it only the sprites' pixels are here (BlockSprites). */
public final class MeshShapes {
    private MeshShapes() {
    }

    public static boolean opaque(TextureAtlasSprite sprite, float u, float v) {
        return BlockSprites.opaque(sprite, u, v);
    }

    public static int color(TextureAtlasSprite sprite, float u, float v) {
        return BlockSprites.color(sprite, u, v);
    }
}
