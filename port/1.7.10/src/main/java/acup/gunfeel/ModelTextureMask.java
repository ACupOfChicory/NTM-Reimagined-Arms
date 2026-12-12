package acup.gunfeel;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import acup.gunfeel.mixins.early.DownloadedTextureAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.util.ResourceLocation;

/**
 * The opaque pixels of the texture a model is drawn with (26.2's ModelTextureMask) and the shapes cut by them, each
 * made once. 1.7.10 names no texture on a draw: the one the game's TextureManager bound last is it
 * (MixinTextureManager). The pixels are read back from the card, once a texture: that covers resource packs, skins and
 * the textures a mod makes alike.
 */
public final class ModelTextureMask {
    // a larger one (an atlas) is taken without a mask
    private static final int MAX_PIXELS = 1 << 22;

    /** a texture's mask (null: none to cut by) and what it cut */
    static final class Mask {
        final @Nullable MaskAlpha alpha;
        // a skin: its picture has come from the net and lies on the card in place of the default one
        private final boolean uploaded;
        private final Map<ModelBox, ModelCubeGeometry> cubes = new IdentityHashMap<>();
        final Map<Object, ModelSurfaceGeometry> groups = new IdentityHashMap<>();

        private Mask(@Nullable MaskAlpha alpha, boolean uploaded) {
            this.alpha = alpha;
            this.uploaded = uploaded;
        }

        ModelCubeGeometry cube(ModelBox box) {
            ModelCubeGeometry g = cubes.get(box);
            if (g == null) cubes.put(box, g = ModelCubes.bake(box, alpha));
            return g;
        }
    }

    /** what the game's TextureManager bound last; written each bind */
    public static @Nullable ResourceLocation bound;

    private static final Map<ResourceLocation, Mask> MASKS = new HashMap<>();
    private static Mask whole = new Mask(null, false);

    private ModelTextureMask() {
    }

    /** no mask: the shapes as they are */
    static Mask whole() {
        return whole;
    }

    /** the mask of the texture bound now */
    static Mask current() {
        ResourceLocation at = bound;
        if (at == null) return whole;
        ITextureObject texture = Minecraft.getMinecraft().getTextureManager().getTexture(at);
        if (texture == null) return whole;
        boolean uploaded = texture instanceof DownloadedTextureAccess skin && skin.gunfeel$uploaded();
        Mask m = MASKS.get(at);
        if (m == null || m.uploaded != uploaded) MASKS.put(at, m = new Mask(read(texture.getGlTextureId()), uploaded));
        return m;
    }

    private static @Nullable MaskAlpha read(int texture) {
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (was != texture) GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        try {
            int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (w <= 0 || h <= 0 || (long) w * h > MAX_PIXELS) return null;
            ByteBuffer pixels = BufferUtils.createByteBuffer(w * h * 4);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            int[] argb = new int[w * h];
            for (int i = 0; i < argb.length; i++) argb[i] = pixels.get(i * 4 + 3) << 24;
            return MaskAlpha.alpha(w, h, argb);
        } finally {
            if (was != texture) GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        }
    }

    static void clear() {
        MASKS.clear();
        whole = new Mask(null, false);
    }
}
