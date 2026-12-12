package acup.gunfeel;

import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.mixins.early.TextureMapAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.util.ResourceLocation;

/**
 * A sprite's pixels, its first frame (26.2: SpriteContents). 1.7.10 forgets them once they are on the atlas, all but the
 * animated ones': they are read from the sprite's file again, once. Any thread.
 */
record SpritePixels(int width, int height, int[] argb) {
    private static final SpritePixels NONE = new SpritePixels(1, 1, new int[1]);
    private static final Map<TextureAtlasSprite, SpritePixels> READ = new ConcurrentHashMap<>();

    static @Nullable SpritePixels of(TextureAtlasSprite sprite) {
        SpritePixels p = READ.computeIfAbsent(sprite, SpritePixels::read);
        return p == NONE ? null : p;
    }

    static void clear() {
        READ.clear();
    }

    /** the sprite's name, its domain written out: "minecraft:stone" */
    static ResourceLocation name(TextureAtlasSprite sprite) {
        return new ResourceLocation(sprite.getIconName());
    }

    static boolean missing(TextureAtlasSprite sprite) {
        return "missingno".equals(sprite.getIconName());
    }

    private static SpritePixels read(TextureAtlasSprite sprite) {
        ResourceLocation name = name(sprite);
        if (!missing(sprite)) {
            // an atlas of blocks or of items: the sprite does not say which
            boolean items = item(sprite);
            for (String folder : new String[] {items ? "items" : "blocks", items ? "blocks" : "items"}) {
                var file = new ResourceLocation(name.getResourceDomain(), "textures/" + folder + "/" + name.getResourcePath() + ".png");
                try (var in = Minecraft.getMinecraft().getResourceManager().getResource(file).getInputStream()) {
                    BufferedImage image = ImageIO.read(in);
                    if (image == null) continue;
                    return frame(image);
                } catch (java.io.IOException | RuntimeException e) {
                    // the other folder, or a sprite some mod draws itself
                }
            }
        }
        // what the sprite still holds (an animated one; drawn by code)
        if (sprite.getFrameCount() > 0) {
            int[][] frame = sprite.getFrameTextureData(0);
            int w = sprite.getIconWidth(), h = sprite.getIconHeight();
            if (frame != null && frame.length > 0 && frame[0] != null && frame[0].length == w * h && w > 0) return new SpritePixels(w, h, frame[0].clone());
        }
        GunFeel.LOGGER.debug("No pixels for sprite {}: counted as solid", name);
        return NONE;
    }

    /** the first frame of a sprite's file: an animation's are one under the other, each as high as it is wide */
    static SpritePixels frame(BufferedImage image) {
        int w = image.getWidth(), h = Math.min(image.getHeight(), w);
        return new SpritePixels(w, h, image.getRGB(0, 0, w, h, null, 0, w));
    }

    private static boolean item(TextureAtlasSprite sprite) {
        Object items = TextureNames.present(TextureMap.locationItemsTexture);
        return items instanceof TextureMap map && ((TextureMapAccess) map).gunfeel$sprites().get(sprite.getIconName()) == sprite;
    }

    boolean transparent(int x, int y) {
        return argb[y * width + x] >>> 24 == 0;
    }

    // the pixel under atlas coordinates (u, v), -1: the sprite has no size there
    private static int at(SpritePixels p, TextureAtlasSprite s, float u, float v) {
        int x = pixel(u, s.getMinU(), s.getMaxU(), p.width), y = pixel(v, s.getMinV(), s.getMaxV(), p.height);
        return x < 0 || y < 0 ? -1 : y * p.width + x;
    }

    /** which pixel the atlas coordinate is on, of n between from and to; -1 for a sprite of no size */
    static int pixel(float at, float from, float to, int n) {
        float d = to - from;
        return d == 0F ? -1 : GameMath.clamp((int) ((at - from) / d * n), 0, n - 1);
    }

    /** the sprite's pixel colour at atlas coordinates (u, v), ARGB (0 = not readable) */
    static int color(TextureAtlasSprite sprite, float u, float v) {
        // the purple and black "missing" texture: no colour
        SpritePixels p = missing(sprite) ? null : of(sprite);
        int at = p == null ? -1 : at(p, sprite, u, v);
        return at < 0 ? 0 : p.argb[at];
    }

    /** the sprite's pixel at atlas coordinates (u, v) is shown */
    static boolean opaque(TextureAtlasSprite sprite, float u, float v) {
        SpritePixels p = of(sprite);
        int at = p == null ? -1 : at(p, sprite, u, v);
        return at < 0 || p.argb[at] >>> 24 != 0;
    }
}
