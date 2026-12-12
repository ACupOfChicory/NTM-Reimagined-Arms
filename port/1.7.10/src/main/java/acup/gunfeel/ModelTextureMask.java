package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.util.ResourceLocation;

/** Stub: the opaque pixels a mob's shapes are cut by are the hitboxes' part; until it is here the shapes are whole. */
public final class ModelTextureMask {
    private static int generation;

    private ModelTextureMask() {
    }

    public static @Nullable MaskAlpha mask(@Nullable ResourceLocation texture) {
        return null;
    }

    public static int generation() {
        return generation;
    }

    public static void clear() {
        generation++;
    }
}
