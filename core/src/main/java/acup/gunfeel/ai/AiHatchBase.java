package acup.gunfeel.ai;

import java.util.function.LongPredicate;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.PosLong;
import acup.gunfeel.host.BlockTable;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.WorldView;

/**
 * A shaft's geometry for AiHatch's way down one (26.2): the ladder's rungs, where one on it steps off, the way up a
 * shaft a foe was lost up, and the first shaft on a path with its hatch, its foot and the cells round it. Read only: the
 * world through its WorldView, the cells through the level's tactical map (asked for where none are read yet). Server
 * thread.
 */
public final class AiHatchBase {
    /** none: a cell or a hatch not found (PosLong never packs it: x -2^25, past the world's edge) */
    public static final long NONE = Long.MIN_VALUE;

    /** how far up or down a ladder its top or foot is looked for, blocks */
    public static final int LADDER_REACH = 12;
    /** a ladder up this long at most is looked for its top, blocks (NTM's bunker shaft is sixty) */
    public static final int UP_REACH = 96;
    /** a ladder looked for this far across from one at the foot of a shaft a foe was lost up, blocks */
    public static final int UP_NEAR = 8;
    /** a foe this far under it at least, blocks; a ladder of this many rungs at least on the way */
    public static final int DEEP = 4, RUNGS = 3;
    /** a foe lost this near the shaft's foot across is one down it, blocks */
    public static final double FOE_NEAR = 32;
    /** a grenade dropped down a shaft: thrown at this share of a throw */
    public static final float DROP_FORCE = 0.4F;
    /** the others wait this far off the shaft while it goes down, blocks */
    public static final int BACK = 4;

    /** what the host gives: the level's world and its tactical map */
    public interface Staff {
        WorldView view(Object level);

        TacticalMapBase map(Object level);
    }

    /** a shaft on a way: the cell before it (its rim), its top and foot rungs, the cell its way goes on to at its foot, the hatch over it (NONE: none) */
    public static final class Shaft {
        public final long rim, top, foot, out, hatch;
        public final int rungs;
        public final long back;

        Shaft(long rim, long top, long foot, long out, long hatch, int rungs, long back) {
            this.rim = rim;
            this.top = top;
            this.foot = foot;
            this.out = out;
            this.hatch = hatch;
            this.rungs = rungs;
            this.back = back;
        }
    }

    /** the check against the former code (the stands, with its cleanup), or null */
    static @Nullable Check check;

    /** the check's hook: each entry 26.2 calls compared with the former code's, the map's wants journaled */
    interface Check {
        long offLadder(Staff staff, Object level, Body mob, int way, int reach);

        long wayUp(Staff staff, Object level, Body m, TargetMemory.Contact k);

        @Nullable Shaft shaft(Staff staff, Object level, long[] cells, long goal);

        boolean down(Shaft sh, TargetMemory.Contact k);

        void wanted(int x, int y, int z, int radiusXZ, int radiusY);
    }

    private AiHatchBase() {
    }

    private static void want(TacticalMapBase map, int x, int y, int z, int radiusXZ, int radiusY) {
        Check k = check;
        if (k != null) k.wanted(x, y, z, radiusXZ, radiusY);
        map.want(x, y, z, radiusXZ, radiusY);
    }

    /** a ladder's rung, or a trapdoor open over one (the game climbs both) */
    static boolean rung(WorldView view, int x, int y, int z) {
        int s = view.state(x, y, z);
        if (view.climbable(s)) return true;
        int door = view.doorState(s);
        return (door & BlockTable.HATCH) != 0 && (door & BlockTable.OPEN) != 0 && view.climbable(view.state(x, y - 1, z));
    }

    /**
     * Where one on a ladder steps off it: at its top a cell to stand in beside where the rungs end (out of a hatch on
     * to the ground), else, the way up shut, its foot. NONE: none known (the map not read there yet)
     */
    public static long offLadder(Staff staff, Object level, Body mob) {
        return offLadder(staff, level, mob, 0, LADDER_REACH);
    }

    /**
     * The same, the way given: up (1: its top only), down (-1: its foot only), or either (0: its top first), within
     * reach blocks. The map asked for at the top when it has no cells there yet (a long shaft's top is out of the map
     * its foot was read in)
     */
    public static long offLadder(Staff staff, Object level, Body mob, int way, int reach) {
        Check k = check;
        if (k != null) return k.offLadder(staff, level, mob, way, reach);
        return offLadderOf(staff, level, mob, way, reach);
    }

    static long offLadderOf(Staff staff, Object level, Body mob, int way, int reach) {
        TacticalMapBase map = staff.map(level);
        WorldView view = staff.view(level);
        int x = mob.blockX(), z = mob.blockZ(), y0 = mob.blockY();
        if (way >= 0) {
            int top = y0;
            while (top < y0 + reach && rung(view, x, top, z)) top++;
            // (the rungs' end within reach only: a rung reach up is no top, though a cell)
            if ((top > y0 || !rung(view, x, y0, z)) && !rung(view, x, top, z)) {
                long out = exit(map, x, top, z);
                if (out != NONE) return out;
                if (top - y0 > LADDER_REACH) want(map, x, top, z, 8, 4);
            }
        }
        if (way <= 0)
            for (int y = y0; y > y0 - reach && y > view.minY(); y--) {
                if (!rung(view, x, y - 1, z) && walkable(map, x, y, z)) {
                    // a cell beside its floor: the column's own is where the next comes down (one stood in it, the one
                    // over it was sent there and hung on the ladder over it for good)
                    long aside = besideFoot(PosLong.block(x, y, z), c -> walkable(map, PosLong.blockX(c), PosLong.blockY(c), PosLong.blockZ(c)), NONE);
                    return aside != NONE ? aside : PosLong.block(x, y, z);
                }
            }
        return NONE;
    }

    /**
     * A shaft's floor under a cell in its column: down its rungs to the cell over no rung, one to stand in (a path to a
     * foe beside its foot ends a rung or two up the column, its goal near enough across and up); the cell itself if
     * none within LADDER_REACH
     */
    public static long floor(long foot, LongPredicate rung, LongPredicate stand) {
        int x = PosLong.blockX(foot), z = PosLong.blockZ(foot);
        for (int y = PosLong.blockY(foot); y > PosLong.blockY(foot) - LADDER_REACH; y--) {
            if (!rung.test(PosLong.block(x, y, z))) break;
            if (!rung.test(PosLong.block(x, y - 1, z))) return stand.test(PosLong.block(x, y, z)) ? PosLong.block(x, y, z) : foot;
        }
        return foot;
    }

    /**
     * A cell to stand in beside a shaft's floor, off its column: on the floor's height first, else a step up or down;
     * the nearest across to toward of them (NONE: any, the sides in turn). NONE: none
     */
    public static long besideFoot(long floor, LongPredicate stand, long toward) {
        int x = PosLong.blockX(floor), y = PosLong.blockY(floor), z = PosLong.blockZ(floor);
        int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        long best = NONE;
        double bestD = Double.MAX_VALUE;
        for (int dy : new int[] {0, 1, -1}) {
            for (int[] d : side) {
                long c = PosLong.block(x + d[0], y + dy, z + d[1]);
                if (!stand.test(c)) continue;
                double e = toward == NONE ? 0 : Math.hypot(PosLong.blockX(c) - PosLong.blockX(toward), PosLong.blockZ(c) - PosLong.blockZ(toward));
                if (e < bestD) {
                    bestD = e;
                    best = c;
                }
            }
            if (best != NONE) return best;
        }
        return NONE;
    }

    /** a cell to stand in where a ladder's rungs end at y (its top), or beside it; NONE: none */
    private static long exit(TacticalMapBase map, int x, int y, int z) {
        if (walkable(map, x, y, z)) return PosLong.block(x, y, z);
        int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : side) if (walkable(map, x + d[0], y, z + d[1])) return PosLong.block(x + d[0], y, z + d[1]);
        return NONE;
    }

    /**
     * A foe lost up a shaft: the shaft's way out at its top, where one at its foot goes first (the search from there on,
     * as on any ground; a ladder UP_NEAR off across: its foot first), or NONE. Up a shaft: a ladder's column at its
     * feet or a step beside, the bot DEEP under its top at least, the place it was lost at the top's height (a little
     * under it to a few over) and this near the top across, FOE_NEAR: the way to that place is up this shaft
     */
    public static long wayUp(Staff staff, Object level, Body m, TargetMemory.Contact k) {
        Check c = check;
        if (c != null) return c.wayUp(staff, level, m, k);
        return wayUpOf(staff, level, m, k);
    }

    static long wayUpOf(Staff staff, Object level, Body m, TargetMemory.Contact k) {
        if (k.lostY < m.y() + DEEP) return NONE;
        int fx = m.blockX(), fy = m.blockY(), fz = m.blockZ();
        WorldView view = staff.view(level);
        // nearest first: at its feet or a step beside (up it), else UP_NEAR off across (to its foot first)
        for (int d = 0; d <= UP_NEAR; d++)
            for (int dx = -d; dx <= d; dx++)
                for (int dz = -d; dz <= d; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != d) continue;
                    long w = wayUp(staff, level, view, k, fx + dx, fy, fz + dz, d <= 1);
                    if (w != NONE) return w;
                }
        return NONE;
    }

    /** the way up the ladder at x z (its foot about y): its way out at the top when at it, else its foot's cell */
    private static long wayUp(Staff staff, Object level, WorldView view, TargetMemory.Contact k, int x, int fy, int z, boolean at) {
        if (!rung(view, x, fy, z) && !rung(view, x, fy + 1, z)) return NONE;
        int top = fy;
        while (top < fy + UP_REACH && (rung(view, x, top, z) || top == fy)) top++;
        // the rungs end at top (the hatch's block, shut or open, or the ground's air): up there by the lost place
        if (top - fy < DEEP || k.lostY < top - 2 || k.lostY > top + 6) return NONE;
        double ox = k.lostX - x - 0.5, oz = k.lostZ - z - 0.5;
        if (ox * ox + oz * oz > FOE_NEAR * FOE_NEAR) return NONE;
        TacticalMapBase map = staff.map(level);
        // not at it yet: to its foot first, the rung's cell at the bot's height or a cell beside it
        if (!at) return walkable(map, x, fy, z) ? PosLong.block(x, fy, z) : exit(map, x, fy, z);
        long out = exit(map, x, top, z);
        if (out == NONE) {
            // its top not read yet: the cell over the hatch, read now and gone for in a while
            want(map, x, top, z, 8, 4);
            out = exit(map, x, top + 1, z);
        }
        return out;
    }

    private static boolean walkable(TacticalMapBase map, int x, int y, int z) {
        SectionCells c = map.cellsAt(x, y, z);
        return c != null && c.find(x & 15, y & 15, z & 15) >= 0;
    }

    /** the first run of RUNGS rungs at least straight down on a path, with a cell before it: {the cell before, its top, its foot, the cell after (its foot if none)}, or null */
    public static long @Nullable [] run(long[] cells) {
        for (int i = 1; i + 1 < cells.length; i++) {
            long a = cells[i], b = cells[i + 1];
            if (PosLong.blockX(a) != PosLong.blockX(b) || PosLong.blockZ(a) != PosLong.blockZ(b) || PosLong.blockY(b) != PosLong.blockY(a) - 1) continue;
            int j = i + 1;
            while (j + 1 < cells.length && PosLong.blockX(cells[j + 1]) == PosLong.blockX(a) && PosLong.blockZ(cells[j + 1]) == PosLong.blockZ(a)
                    && PosLong.blockY(cells[j + 1]) < PosLong.blockY(cells[j]) && PosLong.blockY(cells[j + 1]) >= PosLong.blockY(cells[j]) - PathSearch.MAX_DROP) j++;
            // (a drop past rungs knocked out is still down the shaft: PathSearch.gapDown)
            if (PosLong.blockY(a) - PosLong.blockY(cells[j]) + 1 < RUNGS) {
                i = j;
                continue;
            }
            // the way on from its foot (none: the foe at the foot itself, the foot is the way out)
            return new long[] {cells[i - 1], a, cells[j], j + 1 < cells.length ? cells[j + 1] : cells[j]};
        }
        return null;
    }

    /** the first shaft on a path (run), its hatch: at its top cell (one shut is a floor walked onto) or over it, up to the rim's height */
    public static @Nullable Shaft shaft(Staff staff, Object level, long[] cells, long goal) {
        Check k = check;
        if (k != null) return k.shaft(staff, level, cells, goal);
        return shaftOf(staff, level, cells, goal);
    }

    static @Nullable Shaft shaftOf(Staff staff, Object level, long[] cells, long goal) {
        long[] r = run(cells);
        if (r == null) return null;
        long rim = r[0], top = r[1];
        // the way come onto the shaft from straight over it (its hatch walked onto): the rim beside it instead, else
        // they gathered, dropped the smoke and watched from over the hatch, in the fire up the shaft
        if (PosLong.blockX(rim) == PosLong.blockX(top) && PosLong.blockZ(rim) == PosLong.blockZ(top)) rim = beside(staff.map(level), rim, top);
        WorldView view = staff.view(level);
        long hatch = NONE;
        for (int y = PosLong.blockY(top); y <= Math.max(PosLong.blockY(rim), PosLong.blockY(top) + 1); y++)
            if ((view.doorState(view.state(PosLong.blockX(top), y, PosLong.blockZ(top))) & BlockTable.HATCH) != 0) hatch = PosLong.block(PosLong.blockX(top), y, PosLong.blockZ(top));
        // none down a hatch a hand cannot lift (an iron one), nor any while the AI opens no doors
        if (hatch != NONE && (!PathSearch.doors || !AiDoorsBase.byHand(view.doorState(view.state(PosLong.blockX(hatch), PosLong.blockY(hatch), PosLong.blockZ(hatch))))))
            return null;
        long foot = r[2], out = r[3];
        // the way ending in the column (to a foe beside its foot): its foot the floor under it, its way out a cell beside
        // that (its foot a rung or two up, they hung over it short of it; and the one holding the way out stood in the
        // column, in the way of the next down)
        if (PosLong.blockX(out) == PosLong.blockX(foot) && PosLong.blockZ(out) == PosLong.blockZ(foot)) {
            TacticalMapBase map = staff.map(level);
            LongPredicate stand = c -> walkable(map, PosLong.blockX(c), PosLong.blockY(c), PosLong.blockZ(c));
            foot = floor(foot, c -> rung(view, PosLong.blockX(c), PosLong.blockY(c), PosLong.blockZ(c)), stand);
            long aside = besideFoot(foot, stand, goal);
            out = aside != NONE ? aside : foot;
        }
        return new Shaft(rim, top, foot, out, hatch, PosLong.blockY(top) - PosLong.blockY(foot) + 1, back(staff, level, rim, top));
    }

    /** a foe lost out of sight down this shaft: under its top, this near its foot across */
    public static boolean down(Shaft sh, TargetMemory.Contact k) {
        Check c = check;
        if (c != null) return c.down(sh, k);
        return downOf(sh, k);
    }

    static boolean downOf(Shaft sh, TargetMemory.Contact k) {
        if (k.state == TargetMemory.State.VISIBLE) return false;
        double dx = k.lostX - PosLong.blockX(sh.foot) - 0.5, dz = k.lostZ - PosLong.blockZ(sh.foot) - 0.5;
        return k.lostY <= PosLong.blockY(sh.top) - DEEP && dx * dx + dz * dz <= FOE_NEAR * FOE_NEAR;
    }

    /** a cell to stand on beside the shaft's top about the rim's height (the rim itself if none) */
    static long beside(TacticalMapBase map, long rim, long top) {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] d : dirs) {
            long c = PathSearch.snap(map, PosLong.blockX(top) + d[0] + 0.5, PosLong.blockY(rim), PosLong.blockZ(top) + d[1] + 0.5);
            if (c != NONE && (PosLong.blockX(c) != PosLong.blockX(top) || PosLong.blockZ(c) != PosLong.blockZ(top)) && Math.abs(PosLong.blockY(c) - PosLong.blockY(rim)) <= 1) return c;
        }
        return rim;
    }

    /** where the others wait while the grenade goes down: BACK blocks off the shaft out past its rim (the rim if no cell there) */
    static long back(Staff staff, Object level, long rim, long top) {
        int dx = Integer.signum(PosLong.blockX(rim) - PosLong.blockX(top)), dz = Integer.signum(PosLong.blockZ(rim) - PosLong.blockZ(top));
        if (dx == 0 && dz == 0) return rim;
        TacticalMapBase map = staff.map(level);
        long c = PathSearch.snap(map, PosLong.blockX(top) + dx * BACK + 0.5, PosLong.blockY(rim), PosLong.blockZ(top) + dz * BACK + 0.5);
        return c == NONE ? rim : c;
    }

    /** ticks a grenade dropped down at DROP_FORCE takes to fall so far (the game's throwable: gravity, then drag) */
    public static int fallTicks(double fall) {
        double y = 0, v = -DROP_FORCE * 1.5;
        for (int t = 1; t <= 400; t++) {
            y += v;
            v = v * AiGrenadesBase.DRAG - AiGrenadesBase.GRAVITY;
            if (-y >= fall) return t;
        }
        return Integer.MAX_VALUE / 2;
    }
}
