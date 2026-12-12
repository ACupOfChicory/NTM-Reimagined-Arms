package acup.gunfeel;

import net.minecraft.entity.Entity;

/**
 * Stub: what a mob's renderer draws between {@link #begin} and {@link #end}, taken for its hitboxes, is the hitboxes'
 * part; MixinEntityMeshHits tells it of each entity the world draws.
 */
public final class NtmMeshHits {
    private static int depth;

    private NtmMeshHits() {
    }

    /** {@code entity} is about to be drawn, the matrix laid from (camX, camY, camZ) */
    public static void begin(Entity entity, double camX, double camY, double camZ, float partial) {
        depth++;
    }

    public static void end() {
        depth--;
    }

    public static boolean measuring() {
        return depth > 0;
    }

    public static void flush() {
    }

    public static void clear() {
        depth = 0;
    }
}
