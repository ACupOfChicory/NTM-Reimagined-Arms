package acup.gunfeel.smoke.client;

import acup.gunfeel.smoke.SmokeFogBase;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;

/** Client: how lit smoke in a cell is, 0..1 (core's curve, SmokeFogBase.brightness, of the cell's light here). */
public final class SmokeLight {
    // how much darker the sky is now: of the world and tick it was worked out for
    private static World of;
    private static long at;
    private static int darker;

    private SmokeLight() {
    }

    /** The brighter of the cell's block light and its sky light at this time of day. */
    public static float brightness(World level, int x, int y, int z) {
        long now = level.getTotalWorldTime();
        // not skylightSubtracted: a client's world sets it once, as it is made
        if (level != of || now != at) {
            of = level;
            at = now;
            darker = level.calculateSkylightSubtracted(1F);
        }
        int sky = level.getSavedLightValue(EnumSkyBlock.Sky, x, y, z) - darker, block = level.getSavedLightValue(EnumSkyBlock.Block, x, y, z);
        return SmokeFogBase.brightness(Math.max(sky, block));
    }

    /** the world let go */
    static void clear() {
        of = null;
    }
}
