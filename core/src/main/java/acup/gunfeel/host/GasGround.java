package acup.gunfeel.host;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.smoke.SmokeCloudSet;

/**
 * The ground under the gas as {@code GasPoisonBase} asks for it: the level's clouds, the water under a floor cell, and
 * the painting of a biome cell that turned (the time is {@link WorldView#gameTime}). The sums are core's; the biome,
 * the chunks and the plants are the version's.
 */
public interface GasGround {
    /** The level's clouds, null when it has none (26.2: SmokeClouds.get). */
    @Nullable SmokeCloudSet<?> clouds(Object level);

    /** No fluid at the block (26.2: Level.getFluidState(new BlockPos(x, y, z)).isEmpty()). */
    boolean dry(Object level, int x, int y, int z);

    /**
     * Paints one biome cell (its key, {@code GasSoil.key}) poisoned around a floor at {@code floorY} and withers its
     * plants; false when nothing was painted (the biome is missing or the chunk is not loaded), and it is tried again
     * with the next sum (26.2: GasPoison.paint, as NTM paints its crater).
     */
    boolean paint(Object level, long cell, int floorY);

    GasGround MISSING = new GasGround() {
        @Override public @Nullable SmokeCloudSet<?> clouds(Object level) { throw new UnsupportedOperationException("no GasGround here"); }
        @Override public boolean dry(Object level, int x, int y, int z) { throw new UnsupportedOperationException("no GasGround here"); }
        @Override public boolean paint(Object level, long cell, int floorY) { throw new UnsupportedOperationException("no GasGround here"); }
    };
}
