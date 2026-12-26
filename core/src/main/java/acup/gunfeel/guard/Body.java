package acup.gunfeel.guard;

import acup.gunfeel.HeadProfiles;
import acup.gunfeel.Vec3d;

/** a mob or a player at a moment on the server: its box, and how far past it its drawn body may reach */
public record Body(double minX, double minY, double minZ, double maxX, double maxY, double maxZ, double reach) {
    /** an arm held out; a body lying down, longer than its box; one whose model is not known */
    public static final double HAND = 0.7, LYING = 1.5, UNKNOWN = 1.5;
    /** NTM widens what a bullet may hit by this, and so does the client's test of its own bullet */
    private static final double WIDER = 0.3;

    /** a player's: an ordinary human body, whatever their client draws */
    public static double player(boolean lying) {
        return lying ? LYING : HAND;
    }

    /** one whose model is not known, or a part of a large one */
    public static double unknown(double width, double height) {
        return Math.max(UNKNOWN, Math.max(width, height) / 2);
    }

    /**
     * A mob's, by the model kept of its kind (ntmgunfeel-heads.json), whichever way it is turned.
     *
     * @param type   the kind's name
     * @param baby   it is a young one: some kinds have a model of their own for them
     * @param grown  its size against its kind's usual one, for a model of its own
     * @param sized  its width against its kind's: a young one of a grown one's model, a large slime
     */
    public static double mob(String type, boolean baby, double grown, double sized, double width, double height, boolean lying) {
        double[] model = baby ? HeadProfiles.extent(type + "#baby") : null;
        double scale = model != null ? grown : sized;
        if (model == null) model = HeadProfiles.extent(type);
        double reach = model == null ? unknown(width, height)
                : Math.max(HAND, WIDER + Math.max(model[0] * scale - width / 2, Math.max(model[1] * scale - height, -model[2] * scale)));
        return lying ? Math.max(LYING, reach) : reach;
    }

    /** where it stands: the middle of the box's floor */
    public Vec3d feet() {
        return new Vec3d((minX + maxX) / 2, minY, (minZ + maxZ) / 2);
    }

    /** the point within the body here, and {@code margin} more */
    public boolean holds(Vec3d p, double margin) {
        return holds(p, this, margin);
    }

    /**
     * The point within the body somewhere on the line from here to {@code to}, a tick's move: the client draws it going
     * between the places it was told.
     */
    boolean holds(Vec3d p, Body to, double margin) {
        double m = margin + Math.max(reach, to.reach);
        double[] at = { 0, 1 };
        return within(p.x(), minX, maxX, to.minX, to.maxX, m, at) && within(p.y(), minY, maxY, to.minY, to.maxY, m, at)
                && within(p.z(), minZ, maxZ, to.minZ, to.maxZ, m, at);
    }

    // the part of the move, at[0]..at[1], in which p lies between the two sides on this axis; false: none left
    private static boolean within(double p, double min, double max, double toMin, double toMax, double m, double[] at) {
        return above(p - min + m, min - toMin, at) && above(max + m - p, toMax - max, at);
    }

    // a + b t >= 0 for t in at
    private static boolean above(double a, double b, double[] at) {
        if (b == 0) return a >= 0;
        double t = -a / b;
        if (b > 0) at[0] = Math.max(at[0], t);
        else at[1] = Math.min(at[1], t);
        return at[0] <= at[1];
    }

    double jump(Body to) {
        double x = to.minX + to.maxX - minX - maxX, y = to.minY - minY, z = to.minZ + to.maxZ - minZ - maxZ;
        return Math.sqrt(x * x / 4 + y * y + z * z / 4);
    }
}
