package acup.ntmarms;

import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * What of a turret a bullet can meet. NTM's big turrets are solid only as high as their half-block plate, the gun a
 * block or two over it is air: behind a wall one block high it shoots and cannot be shot at. Here the seen housing is a
 * square column round the turret's axis, as wide as its carriage, from the plate to the top of the gun. It is not a
 * block: only bullets, beams and blasts ask for it, one walks and builds through it as before.
 */
public record TurretBody(double x0, double y0, double z0, double x1, double y1, double z1) {
    /** half the column's width, its bottom and its top over the block's own */
    private record Size(double half, double bottom, double top) {
    }

    // NTM's models: the carriage's sides and the highest of the gun and its housing at rest
    private static final Map<String, Size> SIZES = Map.ofEntries(
            Map.entry("sentry", new Size(0.45, 1, 1.88)),
            Map.entry("friendly", new Size(0.66, 0.5, 1.81)),
            Map.entry("chekhov", new Size(0.66, 0.5, 1.81)),
            Map.entry("jeremy", new Size(0.66, 0.5, 1.75)),
            Map.entry("richard", new Size(0.66, 0.5, 2.06)),
            Map.entry("fritz", new Size(0.66, 0.5, 2.12)),
            Map.entry("howard", new Size(0.75, 0.5, 2.66)),
            Map.entry("tauon", new Size(0.66, 0.5, 1.88)),
            Map.entry("maxwell", new Size(0.75, 0.5, 2.75)));

    /** the column of {@code turret} (NTM's name of the block) with its axis at (x, z), its block's bottom at y; null: none */
    public static @Nullable TurretBody of(String turret, double x, double y, double z) {
        Size s = TurretNames.known(turret) ? SIZES.get(TurretNames.plain(turret)) : null;
        return s == null ? null : new TurretBody(x - s.half, y + s.bottom, z - s.half, x + s.half, y + s.top, z + s.half);
    }

    /** where a path goes in: the share of it flown by then, and the side, by the game's numbers (down, up, north, south, west, east) */
    public record Entry(double at, int face) {
    }

    /**
     * Where the path from (ax, ay, az) to (bx, by, bz) enters the column; null: it does not, or it starts inside. A
     * turret's own shots start inside and so never meet it.
     */
    public @Nullable Entry enters(double ax, double ay, double az, double bx, double by, double bz) {
        double[] from = {ax, ay, az}, way = {bx - ax, by - ay, bz - az}, low = {x0, y0, z0}, high = {x1, y1, z1};
        double in = Double.NEGATIVE_INFINITY, out = Double.POSITIVE_INFINITY;
        int face = -1;
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(way[axis]) < 1e-12) {
                if (from[axis] < low[axis] || from[axis] > high[axis]) return null;
                continue;
            }
            boolean up = way[axis] > 0;
            double near = ((up ? low : high)[axis] - from[axis]) / way[axis], far = ((up ? high : low)[axis] - from[axis]) / way[axis];
            if (near > in) {
                in = near;
                face = FACES[axis][up ? 0 : 1];
            }
            out = Math.min(out, far);
        }
        return in < 0 || in > 1 || in > out ? null : new Entry(in, face);
    }

    // by the axis: the side met going up it, going down it
    private static final int[][] FACES = {{4, 5}, {0, 1}, {2, 3}};

    /** the solid part under it, NTM's own block or its four cells; {@code y}: the block's bottom */
    public TurretBody plate(double y) {
        double x = (x0 + x1) / 2, z = (z0 + z1) / 2, half = x1 - x0 < 1 ? 0.5 : 1;
        return new TurretBody(x - half, y, z - half, x + half, y0, z + half);
    }

    /** how far (x, y, z) is from the column's nearest point */
    public double distance(double x, double y, double z) {
        return Math.sqrt(distanceSqr(x, y, z));
    }

    /** the same squared, of any box */
    private double distanceSqr(double x, double y, double z) {
        double dx = gap(x, x0, x1), dy = gap(y, y0, y1), dz = gap(z, z0, z1);
        return dx * dx + dy * dy + dz * dz;
    }

    private static double gap(double at, double low, double high) {
        return at < low ? low - at : at > high ? at - high : 0;
    }

    // ---------------------------------------------------------------- what a blast brings

    /** NTM's weapon blast of {@code damage} that far from its middle: even, nothing at {@code range} */
    public static double weaponBlast(double damage, double distance, double range) {
        return distance > range || !(range > 0) ? 0 : damage * (1 - distance / range);
    }

    /** the factor of the game's own blasts */
    public static final double GAME = 7;

    public static double plainBlast(double distance, double range) {
        return plainBlast(distance, range, GAME);
    }

    /** the game's own blast, NTM's bombs and machines too, on what stands in the open; {@code range}: twice its power */
    public static double plainBlast(double distance, double range, double factor) {
        if (distance > range || !(range > 0)) return 0;
        double impact = 1 - distance / range;
        return (impact * impact + impact) / 2 * factor * range + 1;
    }
}
