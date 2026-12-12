package acup.gunfeel;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.mixins.early.TextureMapAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;

/**
 * The pixels of the block atlas' sprites (26.2: SpriteContents). 1.7.10 forgets them once they are on the card, so a
 * sprite's file is read again, its first frame, when it is first asked about; one that cannot be read is taken as solid
 * and without a colour. Which sprite a face has is found by where its texture coordinates lie on the atlas.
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
        if (missing(s)) return UNREAD;
        ResourceLocation name = new ResourceLocation(s.getIconName());
        ResourceLocation file = new ResourceLocation(name.getResourceDomain(), "textures/blocks/" + name.getResourcePath() + ".png");
        try (InputStream in = Minecraft.getMinecraft().getResourceManager().getResource(file).getInputStream()) {
            BufferedImage image = ImageIO.read(in);
            if (image == null) return UNREAD;
            return frame(image);
        } catch (IOException | RuntimeException e) {
            GunFeel.LOGGER.debug("The pixels of {} cannot be read: taken as solid", file, e);
            return UNREAD;
        }
    }

    /** the first frame of a sprite's file: an animation is a column of square frames */
    static Pixels frame(BufferedImage image) {
        int w = image.getWidth(), h = Math.min(image.getHeight(), w);
        int[] argb = image.getRGB(0, 0, w, h, null, 0, w);
        boolean clear = false;
        for (int c : argb) if (c >>> 24 == 0) {
            clear = true;
            break;
        }
        return new Pixels(w, h, argb, clear);
    }

    /** which pixel the atlas coordinate is on, of n between from and to; -1 for a sprite of no size */
    static int pixel(float at, float from, float to, int n) {
        float d = to - from;
        return d == 0F ? -1 : Math.clamp((int) ((at - from) / d * n), 0, n - 1);
    }

    /** the sprite's pixel at the atlas point is shown */
    public static boolean opaque(TextureAtlasSprite s, float u, float v) {
        Pixels p = pixels(s);
        int x = pixel(u, s.getMinU(), s.getMaxU(), p.width()), y = pixel(v, s.getMinV(), s.getMaxV(), p.height());
        return x < 0 || y < 0 || !p.transparent(x, y);
    }

    /** the sprite's pixel at the atlas point, ARGB (0: not known) */
    public static int color(TextureAtlasSprite s, float u, float v) {
        Pixels p = pixels(s);
        if (p == UNREAD) return 0;
        int x = pixel(u, s.getMinU(), s.getMaxU(), p.width()), y = pixel(v, s.getMinV(), s.getMaxV(), p.height());
        return x < 0 || y < 0 ? 0 : p.argb()[y * p.width() + x];
    }
}
