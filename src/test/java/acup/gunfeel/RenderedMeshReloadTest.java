package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** A block atlas read for a machine drawn with ready blocks (the foundry mould), then resources loaded anew. */
class RenderedMeshReloadTest {
    private static final Identifier BLOCKS = Identifier.parse("minecraft:textures/atlas/blocks.png");

    private static final class Sprite extends TextureAtlasSprite {
        SpriteContents contents;

        private Sprite() {
            super(null, null, 0, 0, 0, 0, 0);
        }

        @Override public SpriteContents contents() { return contents; }
        @Override public float getU0() { return 0; }
        @Override public float getU1() { return 1; }
        @Override public float getV0() { return 0; }
        @Override public float getV1() { return 1; }
    }

    // one sprite over the whole atlas, its one pixel clear
    private static Sprite sprite() throws Exception {
        var image = new NativeImage(1, 1, false);
        image.setPixel(0, 0, 0);
        SpriteContents contents = PortRenderedMeshTest.allocate(SpriteContents.class);
        PortRenderedMeshTest.field(SpriteContents.class, "originalImage").set(contents, image);
        PortRenderedMeshTest.field(SpriteContents.class, "name").set(contents, Identifier.parse("hbm:block/mould"));
        PortRenderedMeshTest.field(SpriteContents.class, "width").set(contents, 1);
        PortRenderedMeshTest.field(SpriteContents.class, "height").set(contents, 1);
        Sprite sprite = PortRenderedMeshTest.allocate(Sprite.class);
        sprite.contents = contents;
        return sprite;
    }

    private static NativeImage image(Sprite sprite) throws Exception {
        return (NativeImage) PortRenderedMeshTest.field(SpriteContents.class, "originalImage").get(sprite.contents);
    }

    private static RenderedMesh.Tex atlas(Sprite sprite) throws Exception {
        var atlas = PortRenderedMeshTest.allocate(TextureAtlas.class);
        PortRenderedMeshTest.field(TextureAtlas.class, "texturesByName").set(atlas, Map.of(Identifier.parse("hbm:block/mould"), sprite));
        var constructor = Class.forName("acup.gunfeel.RenderedMesh$AtlasTex").getDeclaredConstructor(TextureAtlas.class);
        constructor.setAccessible(true);
        return (RenderedMesh.Tex) constructor.newInstance(atlas);
    }

    @SuppressWarnings("unchecked")
    private static MeshTextures<Identifier, TextureAtlasSprite, RenderedMesh.Tex> kept() throws Exception {
        return (MeshTextures<Identifier, TextureAtlasSprite, RenderedMesh.Tex>) PortRenderedMeshTest.field(RenderedMesh.class, "TEXTURES").get(null);
    }

    @Test void theOldAtlasIsLetGoAndAClosedPictureDoesNotThrow() throws Exception {
        Sprite old = sprite();
        kept().textures().put(BLOCKS, atlas(old));
        var block = RenderedMesh.atlasSprite(old);
        assertFalse(kept().textures().get(BLOCKS).opaque(.5F, .5F));
        assertFalse(block.opaque(.5F, .5F));

        image(old).close();
        assertThrows(IllegalStateException.class, () -> old.contents.isTransparent(0, 0, 0), "what the game answers for a closed one");
        // a shot between the atlas closing and the models' change
        assertTrue(kept().textures().get(BLOCKS).opaque(.5F, .5F));
        assertTrue(block.opaque(.5F, .5F));

        RenderedMesh.reloaded();
        assertTrue(kept().textures().isEmpty());
        assertTrue(kept().sprites().isEmpty());
        Sprite now = sprite();
        assertFalse(atlas(now).opaque(.5F, .5F));
        assertFalse(RenderedMesh.atlasSprite(now).opaque(.5F, .5F));
        RenderedMesh.reloaded();
        image(now).close();
    }
}
