package acup.gunfeel;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.mixins.early.TextureMapAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;

/**
 * The block atlas' sprites for the bullets' holes: which one a face has, found by where its texture coordinates lie on
 * the atlas, and its pixels (SpritePixels; one that cannot be read is taken as solid).
 */
public final class BlockSprites {
    /** A sprite's first frame, ARGB, row by row. */
    record Pixels(int width, int height, int[] argb, boolean seeThrough) {
        boolean transparent(int x, int y) {
            return argb[y * width + x] >>> 24 == 0;
        }
    }

    private static final Pixels UNREAD = new Pixels(16, 16, solid(256), false);
    private static final int GRID = 64;

    private static final Map<TextureAtlasSprite, Pixels> PIXELS = new IdentityHashMap<>();
    /** the sprites over each cell of the atlas, GRID x GRID; null: not made since the atlas was loaded */
    private static @Nullable List<TextureAtlasSprite> @Nullable [] cells;

    private BlockSprites() {
    }

    private static int[] solid(int n) {
        int[] a = new int[n];
        java.util.Arrays.fill(a, 0xFF000000);
        return a;
    }

    /** the atlas was loaded anew (TextureStitchEvent.Post) */
    static void clear() {
        PIXELS.clear();
        cells = null;
    }

    private static TextureMap atlas() {
        return Minecraft.getMinecraft().getTextureMapBlocks();
    }

    /** the sprite the atlas point is on, or null */
    static @Nullable TextureAtlasSprite at(float u, float v) {
        if (!(u >= 0F && u <= 1F && v >= 0F && v <= 1F)) return null;
        List<TextureAtlasSprite>[] c = cells;
        if (c == null) cells = c = grid(((TextureMapAccess) atlas()).gunfeel$sprites().values());
        List<TextureAtlasSprite> here = c[cell(v) * GRID + cell(u)];
        if (here == null) return null;
        for (TextureAtlasSprite s : here) if (u >= s.getMinU() && u <= s.getMaxU() && v >= s.getMinV() && v <= s.getMaxV()) return s;
        return null;
    }

    private static int cell(float k) {
        return Math.clamp((int) (k * GRID), 0, GRID - 1);
    }

    @SuppressWarnings("unchecked")
    private static List<TextureAtlasSprite>[] grid(Iterable<TextureAtlasSprite> sprites) {
        List<TextureAtlasSprite>[] c = new List[GRID * GRID];
        for (TextureAtlasSprite s : sprites)
            for (int y = cell(s.getMinV()); y <= cell(s.getMaxV()); y++)
                for (int x = cell(s.getMinU()); x <= cell(s.getMaxU()); x++) {
                    int i = y * GRID + x;
                    if (c[i] == null) c[i] = new ArrayList<>(4);
                    c[i].add(s);
                }
        return c;
    }

    /** the purple and black texture of what has none: a sprite that was not found lies where that one does */
    static boolean missing(@Nullable TextureAtlasSprite s) {
        if (s == null) return true;
        TextureAtlasSprite none = atlas().getAtlasSprite("missingno");
        return s == none || s.getMinU() == none.getMinU() && s.getMinV() == none.getMinV();
    }

    static Pixels pixels(TextureAtlasSprite s) {
        Pixels p = PIXELS.get(s);
        if (p == null) PIXELS.put(s, p = read(s));
        return p;
    }

    private static Pixels read(TextureAtlasSprite s) {
        SpritePixels p = missing(s) ? null : SpritePixels.of(s);
        return p == null ? UNREAD : of(p);
    }

    static Pixels of(SpritePixels p) {
        boolean clear = false;
        for (int c : p.argb()) if (c >>> 24 == 0) {
            clear = true;
            break;
        }
        return new Pixels(p.width(), p.height(), p.argb(), clear);
    }
}
