package acup.gunfeel.ai;

import java.util.List;

/**
 * N08's check (temporary): core's slits (AiBunkerBase) against the former code's (AiBunkerSlitsOld), in order, field
 * by field by the raw bits; their wedges (sees) on a grid round each, the points on its edges among them; the former
 * code's branches counted. Removed with the check.
 */
final class AiN08Alike {
    enum Branch { GLAZED, NO_LINTEL, THICK_MAX, NO_GROUND, NOT_OPEN, ROW, NO_SIDE, NO_AIM, SIDE_SEEN }

    /** on for the stands' run (AiCheck), else null */
    static AiN08Alike on;

    final long[] branches = new long[Branch.values().length];
    long plans, slits, points, differ;
    String first = "";

    void branch(Branch b) {
        branches[b.ordinal()]++;
    }

    private void differs(String what) {
        if (differ == 0) first = what;
        differ++;
    }

    private static long b(double v) {
        return Double.doubleToRawLongBits(v);
    }

    void compare(List<AiBunkerSlitsOld.Slit> was, List<AiBunkerBase.Slit> now) {
        plans++;
        if (was.size() != now.size()) {
            differs("count " + was.size() + " against " + now.size());
            return;
        }
        for (int i = 0; i < was.size(); i++) {
            AiBunkerSlitsOld.Slit o = was.get(i);
            AiBunkerBase.Slit n = now.get(i);
            slits++;
            boolean same = b(o.fx()) == b(n.fx()) && b(o.fz()) == b(n.fz()) && o.y() == n.y() && o.dir() == n.dir() && o.width() == n.width()
                    && o.thick() == n.thick() && b(o.tan()) == b(n.tan()) && o.front() == n.front() && java.util.Arrays.equals(o.sides(), n.sides())
                    && b(o.aim().x) == b(n.aim().x()) && b(o.aim().y) == b(n.aim().y()) && b(o.aim().z) == b(n.aim().z()) && o.room() == n.room();
            var of = o.face();
            var nf = n.face();
            same &= b(of.x) == b(nf.x()) && b(of.y) == b(nf.y()) && b(of.z) == b(nf.z());
            if (!same) {
                differs("slit " + i + ": " + o + " against " + n);
                continue;
            }
            // the wedge: along from behind the face to past its end, across past its edge, up and down; the edges exact
            int dx = Dirs.DX[o.dir()], dz = Dirs.DZ[o.dir()];
            double[] alongs = {-1, -1e-9, 0, 0.5, 1, 7.25, 31, 63.75, AiBunkerSlitsOld.RANGE, AiBunkerSlitsOld.RANGE + 1e-9, AiBunkerSlitsOld.RANGE + 2};
            for (double along : alongs) {
                double edge = o.width() * 0.5 + Math.max(0, along) * o.tan() + AiBunkerSlitsOld.MARGIN;
                double rise = 3 + Math.max(0, along) * 0.6;
                double[] lats = {0, 0.5, edge - 1e-9, edge, edge + 1e-9, edge + 1, -edge, -(edge + 1e-9)};
                double[] ys = {o.y(), o.y() + 0.5, o.y() - 0.5, o.y() + 1, o.y() - 1, o.y() + rise, o.y() - rise, o.y() + rise + 1e-9, o.y() + 4, o.y() - 4};
                for (double lat : lats)
                    for (double py : ys) {
                        double px = o.fx() + dx * along - dz * lat, pz = o.fz() + dz * along + dx * lat;
                        points++;
                        if (o.sees(px, py, pz) != n.sees(px, py, pz)) differs("sees at " + px + " " + py + " " + pz + " of slit " + i);
                    }
            }
        }
    }

    boolean agrees() {
        return plans > 0 && differ == 0;
    }

    boolean complete() {
        for (long n : branches) if (n == 0) return false;
        return true;
    }

    String info() {
        StringBuilder s = new StringBuilder();
        s.append(plans).append(" plans, ").append(slits).append(" slits, ").append(points).append(" points of the wedges, ").append(differ).append(" differ");
        if (differ > 0) s.append(" (first: ").append(first).append(')');
        s.append("; branches");
        for (Branch k : Branch.values()) s.append(' ').append(k.name().toLowerCase(java.util.Locale.ROOT)).append(' ').append(branches[k.ordinal()]);
        return s.toString();
    }
}
