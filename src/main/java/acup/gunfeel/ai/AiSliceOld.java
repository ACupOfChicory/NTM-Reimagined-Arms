package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * N13a's check, to go with its cleanup: AiEntry's former slicing (slice, band, arc, edge, far, depthIn, sliceStep), as
 * it was (main 2520a8b), run dry on a copy of an entry after core's (AiN13aAlike). What sliceStep did to the soldier
 * goes to a journal, not done: the creep to its next place (its goalIs, costs and goTo, core's creep) and the halt.
 * failed() and arrived() come after the creep, and nothing writes after them in the step, so it reads what core read.
 * Its fates and slicePoints are its own.
 */
final class AiSliceOld {
    static final int SLICE_POINTS = 4, SLICE_DWELL = 10, SLICE_NEW = 2;
    static final double SLICE_FAR = 6;
    static final boolean SLICE_LINE = false;
    static final int SLICE_CELLS = 96;

    static int slicePoints;
    static final List<String> fates = new ArrayList<>();
    /** what it did, in order */
    static final List<String> journal = new ArrayList<>();

    private AiSliceOld() {
    }

    private static Vec3 mid(long cell, double up) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + up, BlockPos.getZ(cell) + 0.5);
    }

    /**
     * The slicing's places for those of the stack at each end of the opening (one a side): from where on the outer
     * side, SLICE_FAR blocks off at most, the room's cells are seen through it, picked so each shows SLICE_NEW or more
     * none before did, gone through from the furthest from the opening to the nearest; the gun at each on what it
     * shows first. Where none is off the opening's line (a passage along the wall it is in): none (SLICE_LINE). False
     * when there is none to do (a turn, a big room, nothing seen from round it).
     */
    static boolean slice(Op<AiBot, Vec3> op, ServerLevel level) {
        AiRooms.Plan plan = op.plan;
        AiRooms.Way w = op.way;
        if (plan == null || w == null || w.turn >= 0 || op.room < 0 || plan.size[op.room] > SLICE_CELLS || op.members.isEmpty()) return false;
        long end = op.room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(op.room), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int ex = BlockPos.getX(end), ez = BlockPos.getZ(end);
        int[] band = band(w, end, in);
        boolean[] sides = new boolean[3];
        for (int i = 0; i < op.members.size(); i++) {
            AiBot b = op.members.get(i);
            int lat = (Mth.floor(b.mob.getX()) - ex) * lx + (Mth.floor(b.mob.getZ()) - ez) * lz;
            int side = lat > band[1] ? 1 : lat < band[0] ? -1 : 0;
            if (side == 0 || sides[side + 1]) continue;
            sides[side + 1] = true;
            arc(op, level, b, side, SLICE_POINTS);
        }
        // (none off the opening's line, as in a passage along its wall: none, not a look from the line, the lane of fire of
        // those in there; looked into so on the stands, more fell by it, none in there was seen more)
        if (op.slicers.isEmpty() && SLICE_LINE) arc(op, level, op.members.get(0), 0, 1);
        op.arcAt = new int[op.slicers.size()];
        op.arcSince = new long[op.slicers.size()];
        java.util.Arrays.fill(op.arcSince, Long.MIN_VALUE);
        return !op.slicers.isEmpty();
    }

    /**
     * across the opening, the sideways reach of its cells (from end, along the left of in): one wide 0..0, two or three
     * wide all its lanes (Way.cells are its lanes one after another)
     */
    private static int[] band(AiRooms.Way w, long end, int in) {
        int lx = -Dirs.DZ[in], lz = Dirs.DX[in], lo = 0, hi = 0;
        for (long c : w.cells) {
            int dx = BlockPos.getX(c) - BlockPos.getX(end), dz = BlockPos.getZ(c) - BlockPos.getZ(end);
            // (the cells level with end across the way: its lanes' ends on the room's side)
            if (dx * Dirs.DX[in] + dz * Dirs.DZ[in] != 0) continue;
            int lat = dx * lx + dz * lz;
            lo = Math.min(lo, lat);
            hi = Math.max(hi, lat);
        }
        return new int[] {lo, hi};
    }

    /** one's places round the opening on its side (0: on the opening's line), at most points of them; none, none added */
    private static void arc(Op<AiBot, Vec3> op, ServerLevel level, AiBot bot, int side, int points) {
        AiRooms.Plan plan = op.plan;
        AiRooms.Way w = op.way;
        long end = op.room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(op.room), out = Dirs.opposite(in), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int ex = BlockPos.getX(end), ey = BlockPos.getY(end), ez = BlockPos.getZ(end);
        long[] cells = plan.cells()[op.room];
        VoxelRay.Source src = AiBots.voxels(level);
        Vec3 mouth = mid(end, 1.0);
        int[] band = band(w, end, in);
        // the places on its side, each with the room's cells it sees
        List<long[]> spots = new ArrayList<>();
        List<java.util.BitSet> sees = new ArrayList<>();
        int r = (int) SLICE_FAR;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int depth = dx * Dirs.DX[out] + dz * Dirs.DZ[out], lat = dx * lx + dz * lz;
                // (off the opening's line where there is room for it: that is the lane of fire of one in there
                // waiting for it, and the thrower's)
                boolean line = lat >= band[0] && lat <= band[1];
                if (depth < 1 || (side == 0 ? !line : line || lat * side < 0) || dx * dx + dz * dz > SLICE_FAR * SLICE_FAR) continue;
                int x = ex + dx, z = ez + dz;
                long c = BlockPos.asLong(x, ey, z);
                if (plan.room(c) == op.room || !Voxel.open(src.voxel(x, ey, z)) || !Voxel.open(src.voxel(x, ey + 1, z)) || Voxel.open(src.voxel(x, ey - 1, z)))
                    continue;
                // (the room's cells it sees, not the opening's middle: from a wide angle that is behind its jamb)
                double eyeY = ey + 1.62;
                java.util.BitSet seen = new java.util.BitSet(cells.length);
                for (int k = 0; k < cells.length; k++) {
                    Vec3 t = mid(cells[k], 1.0);
                    if (VoxelRay.clear(src, x + 0.5, eyeY, z + 0.5, t.x, t.y, t.z, Voxel.SIGHT)) seen.set(k);
                }
                if (seen.isEmpty()) continue;
                spots.add(new long[] {c, depth, lat});
                sees.add(seen);
            }
        // the ones that show most none before did, at most points
        java.util.BitSet all = new java.util.BitSet(cells.length);
        List<Integer> picked = new ArrayList<>();
        while (picked.size() < points) {
            int best = -1, most = SLICE_NEW - 1;
            for (int k = 0; k < spots.size(); k++) {
                if (picked.contains(k)) continue;
                java.util.BitSet n = (java.util.BitSet) sees.get(k).clone();
                n.andNot(all);
                if (n.cardinality() > most) {
                    most = n.cardinality();
                    best = k;
                }
            }
            if (best < 0) break;
            picked.add(best);
            all.or(sees.get(best));
        }
        if (picked.isEmpty()) return;
        // far to near: the furthest from the opening first (it shows a sliver of the room, from where one in there sees a
        // sliver of it), by the jamb last; at one distance the widest angle first
        picked.sort((a, b) -> {
            long[] pa = spots.get(a), pb = spots.get(b);
            int c = Long.compare(pb[1] * pb[1] + pb[2] * pb[2], pa[1] * pa[1] + pa[2] * pa[2]);
            return c != 0 ? c : Double.compare(Math.abs(Math.atan2(pb[2], pb[1])), Math.abs(Math.atan2(pa[2], pa[1])));
        });
        long[] arc = new long[picked.size()];
        Vec3[] aims = new Vec3[picked.size()];
        java.util.BitSet shown = new java.util.BitSet(cells.length);
        for (int k = 0; k < arc.length; k++) {
            int q = picked.get(k);
            arc[k] = spots.get(q)[0];
            java.util.BitSet n = (java.util.BitSet) sees.get(q).clone();
            n.andNot(shown);
            if (n.isEmpty()) n = sees.get(q);
            shown.or(sees.get(q));
            // (on the opening's line: the gun on the far end of what it shows, where the corners are; round it, on the edge
            // of what it shows new nearest the wall the opening is in: one waiting by that wall comes into sight there,
            // straight ahead, not in the corner of the eye)
            n = side == 0 ? far(n, cells, mouth) : edge(n, cells, end, in);
            double sx = 0, sy = 0, sz = 0;
            for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1)) {
                Vec3 t = mid(cells[b], 1.2);
                sx += t.x;
                sy += t.y;
                sz += t.z;
            }
            int m = n.cardinality();
            aims[k] = new Vec3(sx / m, sy / m, sz / m);
        }
        StringBuilder f = new StringBuilder("slicing, side " + side + ":");
        for (int k = 0; k < arc.length; k++)
            f.append(String.format(java.util.Locale.ROOT, " %d %d (aim %.1f %.1f)", BlockPos.getX(arc[k]), BlockPos.getZ(arc[k]), aims[k].x, aims[k].z));
        if (fates.size() < 256) fates.add(f.toString());
        op.slicers.add(bot);
        op.arcs.add(arc);
        op.arcAims.add(aims);
    }

    /** of the cells seen, those nearest the wall the opening is in (the fewest steps in from it), alone */
    private static java.util.BitSet edge(java.util.BitSet n, long[] cells, long end, int in) {
        int least = Integer.MAX_VALUE;
        for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1))
            least = Math.min(least, depthIn(cells[b], end, in));
        java.util.BitSet near = new java.util.BitSet();
        for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1))
            if (depthIn(cells[b], end, in) == least) near.set(b);
        return near;
    }

    private static int depthIn(long c, long end, int in) {
        return (BlockPos.getX(c) - BlockPos.getX(end)) * Dirs.DX[in] + (BlockPos.getZ(c) - BlockPos.getZ(end)) * Dirs.DZ[in];
    }

    /** of the cells seen, the one furthest to the side of the opening (a corner by its wall), alone */
    private static java.util.BitSet far(java.util.BitSet n, long[] cells, Vec3 mouth) {
        int best = n.nextSetBit(0);
        double most = -1;
        for (int b = best; b >= 0; b = n.nextSetBit(b + 1)) {
            Vec3 t = mid(cells[b], 0);
            double d = Math.abs(t.x - mouth.x) + Math.abs(t.z - mouth.z);
            if (d > most) {
                most = d;
                best = b;
            }
        }
        java.util.BitSet one = new java.util.BitSet();
        one.set(best);
        return one;
    }

    /** one slicing: to its next place, slowly, its gun on what that shows; a while there, then on */
    static Vec3 sliceStep(Op<AiBot, Vec3> op, int k, AiBot bot, long tick) {
        long[] arc = op.arcs.get(k);
        Vec3[] aims = op.arcAims.get(k);
        int a = op.arcAt[k];
        if (a >= arc.length) {
            journal.add("halt");
            return aims[aims.length - 1];
        }
        // (its goalIs, the costs and the goTo: core's creep; journaled, not done)
        journal.add("creep " + arc[a]);
        if (bot.mover.failed()) {
            op.arcAt[k]++;
            op.arcSince[k] = Long.MIN_VALUE;
        } else if (bot.mover.arrived()) {
            if (op.arcSince[k] == Long.MIN_VALUE) {
                op.arcSince[k] = tick;
                slicePoints++;
            } else if (tick - op.arcSince[k] >= SLICE_DWELL) {
                op.arcAt[k]++;
                op.arcSince[k] = Long.MIN_VALUE;
            }
        }
        return aims[Math.min(a, aims.length - 1)];
    }
}
