package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.function.BiPredicate;

import org.junit.jupiter.api.Test;

/** An atlas kept past a resource reload: the game closes its sprites' pictures then, and reading one throws. */
class MeshTexturesTest {
    private static final class Sprite {
        boolean closed;

        boolean clear() {
            if (closed) throw new IllegalStateException("Image is not allocated");
            return true;
        }
    }

    private static final AtlasGrid.Access<Sprite> ACCESS = new AtlasGrid.Access<>() {
        @Override public float u0(Sprite s) { return 0; }
        @Override public float u1(Sprite s) { return 1; }
        @Override public float v0(Sprite s) { return 0; }
        @Override public float v1(Sprite s) { return 1; }
        @Override public boolean opaque(Sprite s, float u, float v) { return !s.clear(); }
        @Override public int color(Sprite s, float u, float v) { return 0; }
    };

    private final MeshTextures<String, Sprite, MeshTex> textures = new MeshTextures<>();
    private Sprite atlas = new Sprite();

    private MeshTex blocks() {
        return textures.textures().computeIfAbsent("blocks", k -> new AtlasGrid<>(List.of(atlas), ACCESS));
    }

    private void reload() {
        atlas.closed = true;
        atlas = new Sprite();
    }

    @Test void theAtlasIsReadAnewAfterAReload() {
        assertFalse(blocks().opaque(.5F, .5F));
        textures.sprites().put(atlas, blocks());
        reload();
        assertThrows(IllegalStateException.class, () -> blocks().opaque(.5F, .5F), "the kept one is read into a closed picture");
        textures.clear();
        assertFalse(blocks().opaque(.5F, .5F));
        assertTrue(textures.sprites().isEmpty());
    }

    @Test void aMachineBegunBeforeDoesNotPutTheOldOnesBack() {
        var taking = textures.textures(); // the worker's, from the capture's start
        var old = blocks();
        reload();
        textures.clear();
        taking.put("blocks", old);
        taking.put("late", old);
        assertTrue(textures.textures().isEmpty());
        assertFalse(blocks().opaque(.5F, .5F));
    }

    @Test void spritesWindowsGoToo() {
        var access = new SpriteWindows.Access<Sprite, Sprite, String>() {
            int reads;
            @Override public String name(Sprite s) { return "press"; }
            @Override public String namespace(String name) { return "hbm"; }
            @Override public String path(String name) { return "block/models/press"; }
            @Override public Sprite contents(Sprite s) { return s; }
            @Override public int width(Sprite c) { return 1; }
            @Override public int height(Sprite c) { return 1; }
            @Override public boolean isTransparent(Sprite c, int x, int y) { reads++; return c.clear(); }
            @Override public float u0(Sprite s) { return 0; }
            @Override public float u1(Sprite s) { return 1; }
            @Override public float v0(Sprite s) { return 0; }
            @Override public float v1(Sprite s) { return 1; }
            @Override public MeshTex tex(Sprite s) { return new AtlasGrid<>(List.of(s), ACCESS); }
        };
        var windows = new SpriteWindows<>(access, (MeshTex of, BiPredicate<Float, Float> empty) -> new MeshPixels.Window(of, empty) { });
        windows.spriteWindow(atlas);
        windows.spriteWindow(atlas);
        assertEquals(1, access.reads);
        windows.clear();
        windows.spriteWindow(atlas);
        assertEquals(2, access.reads);
    }
}
