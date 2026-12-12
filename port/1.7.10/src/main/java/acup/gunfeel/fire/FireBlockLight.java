package acup.gunfeel.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;

/**
 * The fires' light: mixed into the blocks' light as the game reads it, the sections round a light built again when it
 * changes. Its numbers are core's {@link FireHeldLights} (the lights held to blocks and whole levels, a light's level at
 * a block, the sections to build again); here the game's: its level, its packed light, the renderer that builds a
 * section again.
 * <p>
 * A block takes the world's light or the fires', whichever is the more; sky light is left as it is. Every reader of
 * 1.7.10 asks one method (getLightBrightnessForSkyBlocks), the world's for mobs, particles and tile entities, a chunk
 * cache's for a chunk's faces: MixinFireLight (and Angelica's own cache: MixinFireLightSlice).
 */
public final class FireBlockLight {
    // the level the lights are in
    private static Object world;
    // the game's sections built again
    private static final FireHeldLights.Sections BUILD = (x, y, z) -> Minecraft.getMinecraft().renderGlobal.markBlocksForUpdate(x << 4, y << 4, z << 4,
            (x << 4) + 15, (y << 4) + 15, (z << 4) + 15);

    private FireBlockLight() {
    }

    /** A packed light (the sky's level in bits 20 to 23, the blocks' in 4 to 7) with the fires' at a block in it; any thread. */
    public static int lit(int packed, int x, int y, int z) {
        return FireHeldLights.none() ? packed : with(packed, FireHeldLights.level(x, y, z));
    }

    static int with(int packed, int fires) {
        return fires > (packed >> 4 & 15) ? packed & ~0xF0 | fires << 4 : packed;
    }

    /** The client's tick: {@code on}, our light lights the world (the new fire drawn). */
    static void tick(boolean on) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityLivingBase eye = mc.renderViewEntity;
        if (mc.theWorld != world) {
            // another level (or none): the lights were the old one's
            FireHeldLights.drop(false);
            world = mc.theWorld;
        }
        if (mc.theWorld == null || eye == null) return;
        if (!on) {
            if (FireHeldLights.lit()) FireHeldLights.drop(true);
        } else if (FireHeldLights.due()) FireHeldLights.look();
        FireHeldLights.flush(eye.posX, eye.posY, eye.posZ, BUILD);
    }

    /** All lights out: {@code rebuild}, their sections built again (else only forgotten: the level is going). */
    static void drop(boolean rebuild) {
        FireHeldLights.drop(rebuild);
    }
}
