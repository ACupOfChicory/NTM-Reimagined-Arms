package acup.ntmarms.host;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.smoke.SmokeCloudSet;
import acup.ntmarms.smoke.SmokeKind;

/**
 * The ground under the gas as {@code GasPoisonBase} asks for it: the level's clouds, the water under a floor cell, the
 * biome there and the painting of a biome cell that turned (the time is {@link WorldView#gameTime}). The sums are core's; the biome,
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

    /**
     * The biome cell at a floor at {@code floorY} is poisoned already (26.2: GasPoison.poisoned; not where its chunk is
     * not loaded). A version with no biome to paint with has none.
     */
    default boolean poisoned(Object level, long cell, int floorY) {
        return false;
    }

    /**
     * Stirs the level's gas clouds ({@code gas}) or its smoke clouds (not {@code gas}: every kind that is not a gas) near
     * a bullet's path (x0..z1, not a blast) or a blast at x0, y0, z0 of reach x1, now: a, b are what the path's cells
     * and the cells beside it keep, or what the middle of the blast takes and how much of that the edge takes; returns
     * how many (26.2: SmokeClouds.stir(level, new Stir(0, blast, ..), GasKind::gas or k -> !GasKind.gas(k)), which goes
     * through the clouds, steps the stir ahead of each and tells the players).
     */
    int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b);

    /**
     * A cloud of that kind let out at x, y, z going dx, dy, dz, its id or -1 when it could not be (26.2:
     * SmokeClouds.spawn(level, new Vec3(..), new Vec3(..), kind, scale)).
     */
    int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale);

    GasGround MISSING = new GasGround() {
        @Override public @Nullable SmokeCloudSet<?> clouds(Object level) { throw new UnsupportedOperationException("no GasGround here"); }
        @Override public boolean dry(Object level, int x, int y, int z) { throw new UnsupportedOperationException("no GasGround here"); }
        @Override public boolean paint(Object level, long cell, int floorY) { throw new UnsupportedOperationException("no GasGround here"); }
        @Override public boolean poisoned(Object level, long cell, int floorY) { throw new UnsupportedOperationException("no GasGround here"); }
        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) { throw new UnsupportedOperationException("no GasGround here"); }
        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) { throw new UnsupportedOperationException("no GasGround here"); }
    };
}
