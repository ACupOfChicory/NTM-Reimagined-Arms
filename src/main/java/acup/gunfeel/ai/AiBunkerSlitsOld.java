package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * N08's check (temporary): the former AiBunker.Slit and slits word for word (but the lines marked alike: the branches
 * counted), run dry beside core's (AiN08Alike). Removed with the check.
 */
final class AiBunkerSlitsOld {
    static final int THICK_MAX = 4;
    static final double RANGE = 64;
    static final double MARGIN = 0.3;
    static final int DEEP = 2;
    static final int SIDE = 2;

    private AiBunkerSlitsOld() {
    }

    /**
     * An embrasure: one or more slits side by side. Its outer face's middle (fx, fz), the floor it is seen from (y, the
     * room's), out of the room (dir), wide and thick (blocks), the wedge's widening a block (w / t); the cells before it
     * (front), beside it out of the wedge against the wall (sides), the place a grenade is thrown at (aim), its room.
     */
    record Slit(double fx, double fz, int y, int dir, int width, int thick, double tan, long front, long[] sides, Vec3 aim, int room) {
        /** whether this point (its floor y) is in the wedge, MARGIN wider */
        boolean sees(double px, double py, double pz) {
            int dx = Dirs.DX[dir], dz = Dirs.DZ[dir];
            double along = (px - fx) * dx + (pz - fz) * dz;
            if (along < 0 || along > RANGE) return false;
            double lat = Math.abs((px - fx) * -dz + (pz - fz) * dx);
            return lat <= width * 0.5 + along * tan + MARGIN && Math.abs(py - y) <= 3 + along * 0.6;
        }

        /** the middle of the slit's outer face, at head height */
        Vec3 face() {
            return new Vec3(fx, y + 1.5, fz);
        }
    }

    private static Vec3 mid(long cell, double up) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + up, BlockPos.getZ(cell) + 0.5);
    }

    /** whether a mob stands in the cell: its feet and head free, a floor under it */
    private static boolean stands(CellSource src, int x, int y, int z) {
        return Voxel.open(src.voxel(x, y, z)) && Voxel.open(src.voxel(x, y + 1, z)) && Voxel.floor(src.voxel(x, y - 1, z));
    }

    /** a block a mob does not see nor walk through */
    private static boolean wall(int v) {
        return !Voxel.open(v) && Voxel.sight(v);
    }

    /** the embrasures of a building: its open windows with a wall over them, side by side ones as one */
    static List<Slit> slits(CellSource src, AiRooms.Plan plan) {
        // each open window one high: {x, y (the floor), z, dir, thick, room}
        List<int[]> one = new ArrayList<>();
        PathSearch.Reader reader = new PathSearch.Reader(src);
        for (AiRooms.Window w : plan.windows) {
            if (w.glazed()) { AiN08Alike.on.branch(AiN08Alike.Branch.GLAZED); continue; } // alike: counted
            int wx = BlockPos.getX(w.block()), hy = BlockPos.getY(w.block()), wz = BlockPos.getZ(w.block()), dx = Dirs.DX[w.dir()], dz = Dirs.DZ[w.dir()];
            if (!wall(src.voxel(wx, hy + 1, wz))) { AiN08Alike.on.branch(AiN08Alike.Branch.NO_LINTEL); continue; } // alike: counted
            int t = 1;
            while (t < THICK_MAX) {
                int bx = wx + dx * t, bz = wz + dz * t;
                int head = src.voxel(bx, hy, bz);
                if (!Voxel.open(head) || Voxel.sight(head) || Voxel.open(src.voxel(bx, hy - 1, bz)) || !wall(src.voxel(bx, hy + 1, bz))) break;
                t++;
            }
            if (t == THICK_MAX) AiN08Alike.on.branch(AiN08Alike.Branch.THICK_MAX); // alike: counted
            // seen out of onto ground one stands on (a slit onto earth, under ground, is none), out in the open: a hole
            // into another room, of this building or under any roof, is none
            int ox = wx + dx * t, oz = wz + dz * t;
            if (!stands(src, ox, hy - 1, oz)) { AiN08Alike.on.branch(AiN08Alike.Branch.NO_GROUND); continue; } // alike: counted
            long o = BlockPos.asLong(ox, hy - 1, oz);
            if (plan.room(o) != AiRooms.OUTSIDE || (reader.flags(ox, hy - 1, oz) & SectionCells.ROOF) != 0) { AiN08Alike.on.branch(AiN08Alike.Branch.NOT_OPEN); continue; } // alike: counted
            one.add(new int[] {wx, hy - 1, wz, w.dir(), t, w.room()});
        }
        List<Slit> out = new ArrayList<>();
        boolean[] used = new boolean[one.size()];
        for (int i = 0; i < one.size(); i++) {
            if (used[i]) continue;
            int[] a = one.get(i);
            int dir = a[3], dx = Dirs.DX[dir], dz = Dirs.DZ[dir], px = -dz, pz = dx;
            // side by side along the wall, the same floor, the same way out
            List<int[]> row = new ArrayList<>();
            row.add(a);
            used[i] = true;
            for (boolean grew = true; grew;) {
                grew = false;
                for (int j = 0; j < one.size(); j++) {
                    if (used[j]) continue;
                    int[] b = one.get(j);
                    if (b[3] != dir || b[1] != a[1]) continue;
                    for (int[] r : row)
                        if (b[0] == r[0] + px && b[2] == r[2] + pz || b[0] == r[0] - px && b[2] == r[2] - pz) {
                            row.add(b);
                            used[j] = true;
                            grew = true;
                            break;
                        }
                }
            }
            if (row.size() > 1) AiN08Alike.on.branch(AiN08Alike.Branch.ROW); // alike: counted
            int w = row.size(), t = Integer.MAX_VALUE;
            double cx = 0, cz = 0;
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            int[] loB = a, hiB = a;
            for (int[] r : row) {
                t = Math.min(t, r[4]);
                cx += r[0] + 0.5;
                cz += r[2] + 0.5;
                int along = r[0] * px + r[2] * pz;
                if (along < lo) {
                    lo = along;
                    loB = r;
                }
                if (along > hi) {
                    hi = along;
                    hiB = r;
                }
            }
            cx /= w;
            cz /= w;
            int y = a[1];
            double fx = cx + dx * (t - 0.5), fz = cz + dz * (t - 0.5);
            // before it, the middle slit's; beside it, SIDE cells past each end against the wall (the next one out is in its
            // line: a body half a block wide there is shot from in the room)
            int[] m = row.get(0);
            for (int[] r : row) if (Math.abs(r[0] + 0.5 - cx) + Math.abs(r[2] + 0.5 - cz) < Math.abs(m[0] + 0.5 - cx) + Math.abs(m[2] + 0.5 - cz)) m = r;
            long front = BlockPos.asLong(m[0] + dx * t, y, m[2] + dz * t);
            List<Long> sides = new ArrayList<>(2);
            int[][] ends = {{loB[0] - px * SIDE, loB[2] - pz * SIDE}, {hiB[0] + px * SIDE, hiB[2] + pz * SIDE}};
            for (int[] e : ends) {
                int sx = e[0] + dx * t, sz = e[1] + dz * t;
                if (stands(src, sx, y, sz)) sides.add(BlockPos.asLong(sx, y, sz));
                else AiN08Alike.on.branch(AiN08Alike.Branch.NO_SIDE); // alike: counted
            }
            // a grenade's place: straight in, DEEP cells into the room (fewer if the room is shallower): where the one firing
            // out of it stands, not the far end of the room (a man a few blocks from a burst may live)
            Vec3 aim = null;
            for (int k = 1; k <= DEEP; k++) {
                long c = BlockPos.asLong(m[0] - dx * k, y, m[2] - dz * k);
                if (plan.room(c) == AiRooms.OUTSIDE) break;
                aim = mid(c, 0);
            }
            if (aim == null) { AiN08Alike.on.branch(AiN08Alike.Branch.NO_AIM); continue; } // alike: counted
            long[] s = new long[sides.size()];
            for (int k = 0; k < s.length; k++) s[k] = sides.get(k);
            out.add(new Slit(fx, fz, y, dir, w, t, (double) w / t, front, s, aim, m[5]));
        }
        // a place beside one slit in the wedge of any (a wide slit in a thin wall, another slit next to it): none
        List<Slit> kept = new ArrayList<>(out.size());
        for (Slit o : out) {
            long[] ok = java.util.Arrays.stream(o.sides).filter(c -> {
                for (Slit q : out) if (q.sees(BlockPos.getX(c) + 0.5, BlockPos.getY(c), BlockPos.getZ(c) + 0.5)) return false;
                return true;
            }).toArray();
            if (ok.length != o.sides.length) AiN08Alike.on.branch(AiN08Alike.Branch.SIDE_SEEN); // alike: counted
            kept.add(ok.length == o.sides.length ? o : new Slit(o.fx, o.fz, o.y, o.dir, o.width, o.thick, o.tan, o.front, ok, o.aim, o.room));
        }
        return kept;
    }

}
