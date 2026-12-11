package acup.gunfeel;

/**
 * The order of a one-cell box's 12 edges as the game's walk gives them (26.2's BoxEdges): each edge's six values as 0
 * (the axis's first coordinate) or 1 (its second).
 */
public final class BoxEdgeOrder {
    private BoxEdgeOrder() {
    }

    /** the order of {@code e} (72 values, the game's walk) over the box's corners; null: a value is not on them */
    public static int[] learn(double[] e, double x0, double x1, double y0, double y1, double z0, double z1) {
        int[] o = new int[72];
        for (int i = 0; i < 72; i++) {
            double lo = i % 3 == 0 ? x0 : i % 3 == 1 ? y0 : z0, hi = i % 3 == 0 ? x1 : i % 3 == 1 ? y1 : z1;
            if (Double.compare(e[i], lo) == 0) o[i] = 0;
            else if (Double.compare(e[i], hi) == 0) o[i] = 1;
            else return null;
        }
        return o;
    }
}
