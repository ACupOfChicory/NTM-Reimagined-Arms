package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.function.LongPredicate;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * N17's check, to go with its cleanup: AiHatch's shaft geometry as it was before N17 (73d3e43), word for word, but for
 * the journal: each block read (the state, climbable, doorState: a trapdoor and its OPEN, the world's floor) written
 * down as core's WorldView calls are, and the map's wants written down, not made (core has made them). wayUp takes the
 * mob (the former took the bot for its mob only); the record's mid and onward are not here (nothing compared reads them).
 */
final class AiHatchOld {
    static final int LADDER_REACH = AiHatch.LADDER_REACH, UP_REACH = AiHatchBase.UP_REACH, UP_NEAR = AiHatchBase.UP_NEAR, DEEP = AiHatch.DEEP, RUNGS = AiHatch.RUNGS,
            BACK = AiHatch.BACK;
    static final double FOE_NEAR = AiHatch.FOE_NEAR;

    /** the block reads and the wants, in order */
    static final List<String> journal = new ArrayList<>(), wants = new ArrayList<>();

    record Shaft(long rim, long top, long foot, long out, @Nullable BlockPos hatch, int rungs, long back) {
    }

    private AiHatchOld() {
    }

    private static BlockState state(ServerLevel level, BlockPos p) {
        journal.add("state " + p.getX() + " " + p.getY() + " " + p.getZ());
        return level.getBlockState(p);
    }

    private static int minY(ServerLevel level) {
        journal.add("minY");
        return level.getMinY();
    }

    private static void want(int x, int y, int z, int radiusXZ, int radiusY) {
        wants.add(x + " " + y + " " + z + " " + radiusXZ + " " + radiusY);
    }

    /** a ladder's rung, or a trapdoor open over one (the game climbs both) */
    private static boolean rung(ServerLevel level, BlockPos p) {
        BlockState s = state(level, p);
        journal.add("climbable");
        if (s.is(BlockTags.CLIMBABLE)) return true;
        journal.add("doorState");
        if (!(s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN))) return false;
        BlockState under = state(level, p.below());
        journal.add("climbable");
        return under.is(BlockTags.CLIMBABLE);
    }

    private static boolean isHatch(ServerLevel level, BlockPos p) {
        BlockState s = state(level, p);
        journal.add("doorState");
        return s.getBlock() instanceof TrapDoorBlock;
    }

    private static boolean byHand(ServerLevel level, BlockPos p) {
        BlockState s = state(level, p);
        journal.add("doorState");
        return AiDoors.byHand(s);
    }

    static long offLadder(ServerLevel level, Mob mob) {
        return offLadder(level, mob, 0, LADDER_REACH);
    }

    static long offLadder(ServerLevel level, Mob mob, int way, int reach) {
        TacticalMap map = TacticalMap.of(level);
        int x = mob.getBlockX(), z = mob.getBlockZ(), y0 = mob.getBlockY();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        if (way >= 0) {
            int top = y0;
            while (top < y0 + reach && rung(level, p.set(x, top, z))) top++;
            // (the rungs' end within reach only: a rung reach up is no top, though a cell)
            if ((top > y0 || !rung(level, p.set(x, y0, z))) && !rung(level, p.set(x, top, z))) {
                long out = exit(map, x, top, z);
                if (out != Long.MIN_VALUE) return out;
                if (top - y0 > LADDER_REACH) want(x, top, z, 8, 4);
            }
        }
        if (way <= 0)
            for (int y = y0; y > y0 - reach && y > minY(level); y--) {
                if (!rung(level, p.set(x, y - 1, z)) && walkable(map, x, y, z)) {
                    // a cell beside its floor: the column's own is where the next comes down (one stood in it, the one
                    // over it was sent there and hung on the ladder over it for good)
                    long aside = besideFoot(BlockPos.asLong(x, y, z), c -> walkable(map, BlockPos.getX(c), BlockPos.getY(c), BlockPos.getZ(c)), Long.MIN_VALUE);
                    return aside != Long.MIN_VALUE ? aside : BlockPos.asLong(x, y, z);
                }
            }
        return Long.MIN_VALUE;
    }

    static long floor(long foot, LongPredicate rung, LongPredicate stand) {
        int x = BlockPos.getX(foot), z = BlockPos.getZ(foot);
        for (int y = BlockPos.getY(foot); y > BlockPos.getY(foot) - LADDER_REACH; y--) {
            if (!rung.test(BlockPos.asLong(x, y, z))) break;
            if (!rung.test(BlockPos.asLong(x, y - 1, z))) return stand.test(BlockPos.asLong(x, y, z)) ? BlockPos.asLong(x, y, z) : foot;
        }
        return foot;
    }

    static long besideFoot(long floor, LongPredicate stand, long toward) {
        int x = BlockPos.getX(floor), y = BlockPos.getY(floor), z = BlockPos.getZ(floor);
        int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        long best = Long.MIN_VALUE;
        double bestD = Double.MAX_VALUE;
        for (int dy : new int[] {0, 1, -1}) {
            for (int[] d : side) {
                long c = BlockPos.asLong(x + d[0], y + dy, z + d[1]);
                if (!stand.test(c)) continue;
                double e = toward == Long.MIN_VALUE ? 0 : Math.hypot(BlockPos.getX(c) - BlockPos.getX(toward), BlockPos.getZ(c) - BlockPos.getZ(toward));
                if (e < bestD) {
                    bestD = e;
                    best = c;
                }
            }
            if (best != Long.MIN_VALUE) return best;
        }
        return Long.MIN_VALUE;
    }

    private static long exit(TacticalMap map, int x, int y, int z) {
        if (walkable(map, x, y, z)) return BlockPos.asLong(x, y, z);
        int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : side) if (walkable(map, x + d[0], y, z + d[1])) return BlockPos.asLong(x + d[0], y, z + d[1]);
        return Long.MIN_VALUE;
    }

    static long wayUp(ServerLevel level, Mob m, TargetMemory.Contact k) {
        if (k.lostY < m.getY() + DEEP) return Long.MIN_VALUE;
        int fx = m.getBlockX(), fy = m.getBlockY(), fz = m.getBlockZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // nearest first: at its feet or a step beside (up it), else UP_NEAR off across (to its foot first)
        for (int d = 0; d <= UP_NEAR; d++)
            for (int dx = -d; dx <= d; dx++)
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != d) continue;
                    long w = wayUp(level, k, fx + dx, fy, fz + dz, d <= 1, p);
                    if (w != Long.MIN_VALUE) return w;
                }
        return Long.MIN_VALUE;
    }

    private static long wayUp(ServerLevel level, TargetMemory.Contact k, int x, int fy, int z, boolean at, BlockPos.MutableBlockPos p) {
        if (!rung(level, p.set(x, fy, z)) && !rung(level, p.set(x, fy + 1, z))) return Long.MIN_VALUE;
        int top = fy;
        while (top < fy + UP_REACH && (rung(level, p.set(x, top, z)) || top == fy)) top++;
        // the rungs end at top (the hatch's block, shut or open, or the ground's air): up there by the lost place
        if (top - fy < DEEP || k.lostY < top - 2 || k.lostY > top + 6) return Long.MIN_VALUE;
        double ox = k.lostX - x - 0.5, oz = k.lostZ - z - 0.5;
        if (ox * ox + oz * oz > FOE_NEAR * FOE_NEAR) return Long.MIN_VALUE;
        TacticalMap map = TacticalMap.of(level);
        // not at it yet: to its foot first, the rung's cell at the bot's height or a cell beside it
        if (!at) return walkable(map, x, fy, z) ? BlockPos.asLong(x, fy, z) : exit(map, x, fy, z);
        long out = exit(map, x, top, z);
        if (out == Long.MIN_VALUE) {
            // its top not read yet: the cell over the hatch, read now and gone for in a while
            want(x, top, z, 8, 4);
            out = exit(map, x, top + 1, z);
        }
        return out;
    }

    private static boolean walkable(TacticalMap map, int x, int y, int z) {
        SectionCells c = map.cellsAt(x, y, z);
        return c != null && c.find(x & 15, y & 15, z & 15) >= 0;
    }

    static long @Nullable [] run(long[] cells) {
        for (int i = 1; i + 1 < cells.length; i++) {
            long a = cells[i], b = cells[i + 1];
            if (BlockPos.getX(a) != BlockPos.getX(b) || BlockPos.getZ(a) != BlockPos.getZ(b) || BlockPos.getY(b) != BlockPos.getY(a) - 1) continue;
            int j = i + 1;
            while (j + 1 < cells.length && BlockPos.getX(cells[j + 1]) == BlockPos.getX(a) && BlockPos.getZ(cells[j + 1]) == BlockPos.getZ(a)
                    && BlockPos.getY(cells[j + 1]) < BlockPos.getY(cells[j]) && BlockPos.getY(cells[j + 1]) >= BlockPos.getY(cells[j]) - PathSearch.MAX_DROP) j++;
            // (a drop past rungs knocked out is still down the shaft: PathSearch.gapDown)
            if (BlockPos.getY(a) - BlockPos.getY(cells[j]) + 1 < RUNGS) {
                i = j;
                continue;
            }
            // the way on from its foot (none: the foe at the foot itself, the foot is the way out)
            return new long[] {cells[i - 1], a, cells[j], j + 1 < cells.length ? cells[j + 1] : cells[j]};
        }
        return null;
    }

    static @Nullable Shaft shaft(ServerLevel level, long[] cells, long goal) {
        long[] r = run(cells);
        if (r == null) return null;
        long rim = r[0], top = r[1];
        // the way come onto the shaft from straight over it (its hatch walked onto): the rim beside it instead, else
        // they gathered, dropped the smoke and watched from over the hatch, in the fire up the shaft
        if (BlockPos.getX(rim) == BlockPos.getX(top) && BlockPos.getZ(rim) == BlockPos.getZ(top)) rim = beside(level, rim, top);
        BlockPos hatch = null;
        for (int y = BlockPos.getY(top); y <= Math.max(BlockPos.getY(rim), BlockPos.getY(top) + 1); y++) {
            BlockPos p = new BlockPos(BlockPos.getX(top), y, BlockPos.getZ(top));
            if (isHatch(level, p)) hatch = p;
        }
        // none down a hatch a hand cannot lift (an iron one), nor any while the AI opens no doors
        if (hatch != null && (!PathSearch.doors || !byHand(level, hatch))) return null;
        long foot = r[2], out = r[3];
        // the way ending in the column (to a foe beside its foot): its foot the floor under it, its way out a cell beside
        // that (its foot a rung or two up, they hung over it short of it; and the one holding the way out stood in the
        // column, in the way of the next down)
        if (BlockPos.getX(out) == BlockPos.getX(foot) && BlockPos.getZ(out) == BlockPos.getZ(foot)) {
            TacticalMap map = TacticalMap.of(level);
            LongPredicate stand = c -> walkable(map, BlockPos.getX(c), BlockPos.getY(c), BlockPos.getZ(c));
            foot = floor(foot, c -> rung(level, BlockPos.of(c)), stand);
            long aside = besideFoot(foot, stand, goal);
            out = aside != Long.MIN_VALUE ? aside : foot;
        }
        return new Shaft(rim, top, foot, out, hatch, BlockPos.getY(top) - BlockPos.getY(foot) + 1, back(level, rim, top));
    }

    static boolean down(Shaft sh, TargetMemory.Contact k) {
        if (k.state == TargetMemory.State.VISIBLE) return false;
        double dx = k.lostX - BlockPos.getX(sh.foot) - 0.5, dz = k.lostZ - BlockPos.getZ(sh.foot) - 0.5;
        return k.lostY <= BlockPos.getY(sh.top) - DEEP && dx * dx + dz * dz <= FOE_NEAR * FOE_NEAR;
    }

    private static long beside(ServerLevel level, long rim, long top) {
        TacticalMap map = TacticalMap.of(level);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            long c = PathSearch.snap(map, BlockPos.getX(top) + d[0] + 0.5, BlockPos.getY(rim), BlockPos.getZ(top) + d[1] + 0.5);
            if (c != Long.MIN_VALUE && (BlockPos.getX(c) != BlockPos.getX(top) || BlockPos.getZ(c) != BlockPos.getZ(top)) && Math.abs(BlockPos.getY(c) - BlockPos.getY(rim)) <= 1) return c;
        }
        return rim;
    }

    private static long back(ServerLevel level, long rim, long top) {
        int dx = Integer.signum(BlockPos.getX(rim) - BlockPos.getX(top)), dz = Integer.signum(BlockPos.getZ(rim) - BlockPos.getZ(top));
        if (dx == 0 && dz == 0) return rim;
        TacticalMap map = TacticalMap.of(level);
        long c = PathSearch.snap(map, BlockPos.getX(top) + dx * BACK + 0.5, BlockPos.getY(rim), BlockPos.getZ(top) + dz * BACK + 0.5);
        return c == Long.MIN_VALUE ? rim : c;
    }
}
