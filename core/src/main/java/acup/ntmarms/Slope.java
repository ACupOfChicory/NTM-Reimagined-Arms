package acup.ntmarms;

import org.jspecify.annotations.Nullable;

/**
 * The surface a bullet met where it is no side of a block: a unit's length out of a model's sloping face, towards where
 * the bullet came from. A hit names one of the block's six sides alone, the nearest; of a face sloping by more than half a
 * right angle that side may lie along the bullet's way ({@link Ricochet#side}).
 */
public record Slope(double x, double y, double z) {
    /** a face as flat as this is a side of the block: what the model's numbers lose, a hundredth of a degree */
    private static final double FLAT = 1.7e-4;

    /** of a normal of any length; null: a flat face, one of the six sides says all of it */
    public static @Nullable Slope of(double nx, double ny, double nz) {
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (!(l > 0) || l == Double.POSITIVE_INFINITY) return null;
        double x = nx / l, y = ny / l, z = nz / l;
        int off = (Math.abs(x) > FLAT ? 1 : 0) + (Math.abs(y) > FLAT ? 1 : 0) + (Math.abs(z) > FLAT ? 1 : 0);
        return off > 1 ? new Slope(x, y, z) : null;
    }

    /** flying this way it goes into the surface or along it, not off it */
    public boolean into(double vx, double vy, double vz) {
        return !(x * vx + y * vy + z * vz > 0);
    }
}
