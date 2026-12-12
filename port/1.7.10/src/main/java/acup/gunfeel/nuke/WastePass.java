package acup.gunfeel.nuke;

import org.jspecify.annotations.Nullable;

/**
 * The wasteland pass's blast (MiniNukeCloud.lay) while it goes off: an ExplosionVNT that breaks and hurts nothing, after
 * the real blast. The hooks on an NTM blast going off (suppression, the water's plume, the gas and the smoke blown
 * away) leave it out, so a nuke is felt once, at its own size. Server thread only.
 */
public final class WastePass {
    private static @Nullable Object now;

    private WastePass() {
    }

    /** runs {@code explode} with {@code blast} marked as the pass */
    static void run(Object blast, Runnable explode) {
        Object was = now;
        now = blast;
        try {
            explode.run();
        } finally {
            now = was;
        }
    }

    /** whether {@code blast} is the wasteland pass going off */
    public static boolean is(@Nullable Object blast) {
        return blast != null && blast == now;
    }
}
