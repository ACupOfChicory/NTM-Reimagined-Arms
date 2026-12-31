package acup.ntmarms.fire;

import net.minecraft.core.BlockPos;

/**
 * 1.21.1's: the fires' block light (FireBlockLight) kept out of solid blocks. The game's smooth lighting takes a
 * neighbour with no light at all for a solid one and puts the lit face's own light in its place; with the fires' block
 * light in it and still no sky light, it was averaged in, and the foot of a wall by a fire went black in daylight. (26.2
 * puts the face's sky light in the place of such a neighbour's itself.)
 */
public final class FireSolidLight {
    private FireSolidLight() {
    }

    /** A block's packed light with the fires' in it, {@code solid}: it hides what is behind it on every side. */
    public static int lit(int packed, BlockPos p, boolean solid) {
        return packed == 0 && solid ? 0 : FireBlockLight.lit(packed, p);
    }
}
