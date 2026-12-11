package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;

import acup.gunfeel.LevelMap;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.EntityView;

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

    private AiHatchBase() {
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
                if (top - y0 > LADDER_REACH) map.want(x, top, z, 8, 4);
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
            map.want(x, top, z, 8, 4);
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

    /** what the operation reads of the game beside the geometry's Staff */
    interface Ops extends Staff {
        /** 26.2: AiBots.voxels(level); goes with the bots' voxels */
        VoxelRay.Source voxels(Object level);

        /** 26.2: Worlds.entities(level) */
        EntityView entities(Object level);

        /** 26.2: AiGrenades.on */
        boolean grenadesOn();

        /** 26.2: AiEntryBase.frag */
        boolean entryFrag();

        /** 26.2: AiSmokeBase.on, then AiSmoke.ready(), then SmokeClouds.enabled(); goes with the smoke (N19) */
        boolean smokeReady();
    }

    static final int GATHER = 0, FRAG = 1, DOWN = 2, OVER = 3, HELD = 4, CONTAIN = 5, BYPASS = 6;
    /** a soldier down the ladder this long at most (and so many ticks a rung more), ticks */
    static final int CLIMB_BASE = 200, CLIMB_RUNG = 12;
    /** the next one starts down once the one before is this many rungs under the top, blocks */
    static final int SPACING = 4;
    /** none of it thought of its way down this long (all of it fighting): given up, ticks */
    static final int STALE = 200;
    /** a grenade down: it gets to the foot so many ticks before its fuse is out at least; thrown down at this share of a throw */
    static final int FUSE_LEFT = 10;
    /** a foe or a shot this near the foot across is at it, blocks; a loud sound this near in time to its own frag's burst is that, ticks */
    static final int FOOT_NEAR = 8, OWN_BLAST = 5;
    static final int HEARD_RECENT = 40;
    /**
     * Another way to the foe than down this shaft (held, or too deep for a frag): a way found with BYPASS_COST on each
     * cell of the shaft's column, none of them on it, at most BYPASS_TIMES as long as the way down it or BYPASS_MORE
     * cells more. Then the squad's paths keep off the column for BYPASS_MEMORY (it searches on round), and none goes
     * down it; shot at on the way round after BYPASS_GRACE, the way round is given up for the shaft again, once an op.
     */
    static final float BYPASS_COST = 1000F;
    static final int BYPASS_TIMES = 3, BYPASS_MORE = 60, BYPASS_MEMORY = 2400, BYPASS_GRACE = 100;
    /**
     * the way round's search, nodes at most: the mover's MAX_NODES was all spent on the ground round the hatch (a way
     * round sixty blocks off is a wide fan of cells), and the way down the shaft came back for want of more. Once an op
     */
    static final int BYPASS_NODES = 4 * AiMoverBase.MAX_NODES;
    /** map sections wanted at a time for a way round (the mover wants 8) */
    static final int BYPASS_WANT = 32;
    /** the stands: ways round on a map not built yet, given up (shot at on it); none (no way, too long) */
    public static int bypassMissing, bypassDropped;
    public static final int[] bypassNone = new int[2];
    /** the stands: no grenade thrown (a deep shaft, none with one), of those too deep a shaft */
    public static int noFrag, deepNoFrag;
    /** the stands: the last way round looked for, told */
    static String bypassLast = "-";
    /** off only for the stands' "before" (the shaft taken as it was) */
    static boolean bypassOn = true;

    static final LevelMap<PerLevel<?, ?>> LEVELS = new LevelMap<>();

    @SuppressWarnings("unchecked")
    static <B extends AiBotBase, H> PerLevel<B, H> of(Object level) {
        // a level is one version's: one B and one H in it all its life
        return (PerLevel<B, H>) LEVELS.computeIfAbsent(level, k -> new PerLevel<>());
    }

    @SuppressWarnings("unchecked")
    static <B extends AiBotBase, H> @Nullable PerLevel<B, H> get(Object level) {
        // a level is one version's: one B and one H in it all its life
        return (PerLevel<B, H>) LEVELS.get(level);
    }

    static void forget(Object level) {
        LEVELS.remove(level);
    }

    /** safe's players, let go of after each answer, an early one too; the server's thread only */
    private static Body[] PLAYERS = new Body[16];

    private static Vec3d mid(long cell, double up) {
        return new Vec3d(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + up, PosLong.blockZ(cell) + 0.5);
    }

    private static double distanceToSqr(Body b, Vec3d point) {
        double dx = b.x() - point.x(), dy = b.y() - point.y(), dz = b.z() - point.z();
        return dx * dx + dy * dy + dz * dz;
    }

    static final class Op<B extends AiBotBase, H> {
        final String team;
        final Shaft shaft;
        /** its hatch (Shaft.hatch), made once: null for none */
        final @Nullable H hatch;
        final List<B> members;
        final @Nullable B guard;
        final long made;
        /** when one of it last thought of it */
        long lastStep;
        int phase = GATHER, fragId = -1;
        long phaseAt;
        /** when each was sent down the ladder */
        final Map<B, Long> sent = new HashMap<>();
        @Nullable B thrower, holder;
        final Set<B> downs = new HashSet<>();
        /** sent and called back up the ladder (the foot held, it was over the shaft's middle) */
        final Set<B> backing = new HashSet<>();
        /** the smoke's: dropped down this shaft already, by whom, when; the last tick a sign of the foot held came */
        boolean smoked;
        @Nullable B smoker;
        /** the smoke goes down first (none held yet): the shaft too deep for a frag */
        boolean first;
        long blastAt = Long.MIN_VALUE / 2, smokeAt = Long.MIN_VALUE, lastSign = Long.MIN_VALUE, signTick = Long.MIN_VALUE;
        int spacing = SPACING;
        /** where the foe was lost, and the way there down the shaft's length in cells (a way round is weighed by it); a way round looked for */
        long goal = Long.MIN_VALUE;
        int through;
        boolean bypassTried;
        /** the map about a way round not built yet: the first look, and the next */
        long bypassFirst = Long.MIN_VALUE, bypassNext = Long.MIN_VALUE;

        Op(String team, Shaft shaft, @Nullable H hatch, List<B> members, @Nullable B guard, long tick) {
            // (the others wait at shaft.back, BACK off the hatch: none stands over it when it is lifted)
            this.team = team;
            this.shaft = shaft;
            this.hatch = hatch;
            this.members = members;
            this.guard = guard;
            this.made = phaseAt = lastStep = tick;
        }

        List<B> order() {
            List<B> o = new ArrayList<>(members);
            o.remove(guard);
            return o;
        }
    }

    /** a team's way round a shaft: its column, till when, since when */
    record Bypass(long top, int x, int z, int y0, int y1, long until, long made) {
        boolean on(int cx, int cy, int cz) {
            return cx == x && cz == z && cy >= y0 && cy <= y1;
        }
    }

    static final class PerLevel<B extends AiBotBase, H> {
        final Map<String, Op<B, H>> ops = new HashMap<>();
        final Map<String, Long> next = new HashMap<>();
        /** shafts found held at their foot (by the top's cell), when last: a way down there begins held */
        final Map<Long, Long> held = new HashMap<>();
        /** of those, shafts that cost one going down, when: none goes down them again for COSTLY_MEMORY but under smoke */
        final Map<Long, Long> costly = new HashMap<>();
        /** each team's way round a shaft, and the shaft it gave a way round up on (none round it again) */
        final Map<String, Bypass> bypass = new HashMap<>();
        final Map<String, Long> switched = new HashMap<>();
    }

    static <B extends AiBotBase, H> void phase(Op<B, H> op, int phase, long tick) {
        op.phase = phase;
        op.phaseAt = tick;
    }

    static boolean at(AiBotBase b, long cell, double r) {
        Vec3d m = mid(cell, 0);
        double dx = b.body.x() - m.x(), dz = b.body.z() - m.z();
        return dx * dx + dz * dz <= r * r && Math.abs(b.body.y() - m.y()) <= 1.2;
    }

    /** sent down the ladder, not at its foot yet, not given up on */
    static <B extends AiBotBase, H> boolean climbing(Op<B, H> op, B b, long tick) {
        Long sent = op.sent.get(b);
        return sent != null && !op.downs.contains(b) && !op.backing.contains(b) && tick - sent <= CLIMB_BASE + CLIMB_RUNG * op.shaft.rungs;
    }

    static <B extends AiBotBase, H> boolean anyClimbing(Op<B, H> op, long tick) {
        for (B b : op.members) if (AiSquadsBase.alive(b) && climbing(op, b, tick)) return true;
        return false;
    }

    /** it looks for a foe down this shaft */
    static boolean looksDown(AiBotBase b, Shaft sh) {
        for (TargetMemory.Contact k : b.memory.contacts()) if (down(sh, k)) return true;
        return false;
    }

    /**
     * A sign, by its own senses, that the shaft's foot is held, or -1: (0) one of it on the ladder hurt by someone
     * under it, or down there; (1) one of it up by the hatch sees a foe at the foot, or heard a shot there just now; (2)
     * the first at the foot put down before the next is down
     */
    static <B extends AiBotBase, H> int sign(Op<B, H> op, long tick) {
        Shaft sh = op.shaft;
        double fx = PosLong.blockX(sh.foot) + 0.5, fy = PosLong.blockY(sh.foot), fz = PosLong.blockZ(sh.foot) + 0.5;
        for (B b : op.members) {
            Long sent = op.sent.get(b);
            boolean onIt = sent != null && !op.downs.contains(b) && !op.backing.contains(b);
            if (onIt) {
                if (!b.body.alive()) return 0;
                var n = b.memory.noise();
                if (b.memory.shotTick() >= tick - 1 && n != null && n.hurt && n.y < b.body.y()) return 0;
                continue;
            }
            if (sent != null || !AiSquadsBase.alive(b)) continue;
            for (TargetMemory.Contact k : b.memory.contacts())
                if (k.state == TargetMemory.State.VISIBLE && near(k.x, k.y, k.z, fx, fy, fz)) return 1;
            var n = b.memory.noise();
            if (n != null && n.loud && tick - n.tick <= HEARD_RECENT && Math.abs(n.tick - op.blastAt) > OWN_BLAST && near(n.x, n.y, n.z, fx, fy, fz)) return 1;
        }
        if (op.holder != null && op.smokeAt == Long.MIN_VALUE && op.holder.body.alive() && op.holder.memory.shotTick() >= tick - HEARD_RECENT
                && op.downs.size() < op.members.size() && op.downs.size() <= 1) return 2;
        if (op.holder != null && !op.holder.body.alive() && op.downs.size() < op.members.size()) {
            for (B b : op.members) if (b != op.holder && AiSquadsBase.alive(b) && !op.downs.contains(b)) return 2;
        }
        return -1;
    }

    /**
     * A way round the shaft for this team, from start to goal, BYPASS_COST on its column: found (and kept for the team)
     * or not. A team that gave up a way round this shaft looks for none.
     */
    static <B extends AiBotBase, H> boolean bypass(Staff staff, PerLevel<B, H> l, Object level, String team, Shaft sh, long start, long goal, int through, long tick) {
        return bypassFind(staff, l, level, team, sh, start, goal, through, tick) > 0;
    }

    /** as bypass: 1 found, 0 none, -1 none on the map as built so far (the sections missing wanted: soon again) */
    static <B extends AiBotBase, H> int bypassFind(Staff staff, PerLevel<B, H> l, Object level, String team, Shaft sh, long start, long goal, int through, long tick) {
        if (!bypassOn || Long.valueOf(sh.top).equals(l.switched.get(team))) return 0;
        Bypass by = new Bypass(sh.top, PosLong.blockX(sh.top), PosLong.blockZ(sh.top), PosLong.blockY(sh.foot) + 1, PosLong.blockY(sh.top) - 1, tick + BYPASS_MEMORY, tick);
        PathSearch.Result r = PathSearch.find(staff.map(level), start, goal, 1.5, BYPASS_NODES, (x, y, z) -> by.on(x, y, z) ? BYPASS_COST : 0F, true);
        boolean on = false;
        for (long cell : r.cells) if (by.on(PosLong.blockX(cell), PosLong.blockY(cell), PosLong.blockZ(cell))) on = true;
        bypassLast = String.format(java.util.Locale.ROOT, "reached %s, %d cells (down the shaft %d), %d expanded, on the column %s", r.reached, r.cells.length, through, r.expanded, on);
        if ((!r.reached || on) && r.missing.length > 0) {
            // the map round about not built yet (it is built about the mobs): what is missing wanted
            TacticalMapBase map = staff.map(level);
            int k = 0;
            for (long key : r.missing) {
                if (k++ >= BYPASS_WANT) break;
                map.want(PosLong.sectionToBlock(PosLong.sectionX(key), 8), PosLong.sectionToBlock(PosLong.sectionY(key), 8),
                        PosLong.sectionToBlock(PosLong.sectionZ(key), 8), 8, 8);
            }
            bypassMissing++;
            return -1;
        }
        if (!r.reached || on) {
            bypassNone[0]++;
            return 0;
        }
        if (r.cells.length > Math.max(BYPASS_TIMES * through, through + BYPASS_MORE)) {
            bypassNone[1]++;
            return 0;
        }
        l.bypass.put(team, by);
        return 1;
    }

    /**
     * AiMover's cost for one of a team going round a shaft: BYPASS_COST on its column. Shot at by someone after
     * BYPASS_GRACE, away from the column (on its way round), the way round is given up: the shaft again, once.
     */
    static PathSearch.Cost avoid(AiBotBase bot, Object level, long tick) {
        PerLevel<?, ?> l = get(level);
        if (l == null || l.bypass.isEmpty()) return PathSearch.Cost.NONE;
        String team = AiSquadsBase.teamOf(bot);
        Bypass by = l.bypass.get(team);
        if (by == null) return PathSearch.Cost.NONE;
        if (tick >= by.until) {
            l.bypass.remove(team);
            return PathSearch.Cost.NONE;
        }
        double dx = bot.body.x() - by.x - 0.5, dz = bot.body.z() - by.z - 0.5;
        if (bot.memory.shotTick() > by.made + BYPASS_GRACE && dx * dx + dz * dz > 4) {
            l.bypass.remove(team);
            l.switched.put(team, by.top);
            l.next.remove(team);
            bypassDropped++;
            return PathSearch.Cost.NONE;
        }
        return (x, y, z) -> by.on(x, y, z) ? BYPASS_COST : 0F;
    }

    /** one of it sent down this shaft is fallen */
    static <B extends AiBotBase, H> boolean lost(Op<B, H> op) {
        for (B b : op.members) if (op.sent.containsKey(b) && !b.body.alive()) return true;
        return false;
    }

    /** at the shaft's foot: this near it across, not over it more than a few blocks */
    static boolean near(double x, double y, double z, double fx, double fy, double fz) {
        double dx = x - fx, dz = z - fz;
        return y <= fy + 3 && dx * dx + dz * dz <= FOOT_NEAR * FOOT_NEAR;
    }

    /** too deep for a frag down it: it bursts in the air (the fuse out before the foot) */
    static boolean deep(Shaft sh) {
        return fallTicks(PosLong.blockY(sh.top) + 1.5 - PosLong.blockY(sh.foot)) + FUSE_LEFT > AiGrenadesBase.FUSE;
    }

    /** the smoke first: one of it (not the guard, not over the hatch) has some, and one of it lost the foe down this shaft */
    static <B extends AiBotBase, H> boolean smokeFirst(Ops staff, Op<B, H> op) {
        if (!staff.smokeReady()) return false;
        boolean lost = false;
        for (B b : op.members) if (AiSquadsBase.alive(b) && looksDown(b, op.shaft)) lost = true;
        if (!lost) return false;
        op.smoker = null;
        for (B b : op.members)
            if (b != op.guard && AiSquadsBase.alive(b) && b.smokes > 0 && !overColumn(op.shaft, b)) {
                op.smoker = b;
                return true;
            }
        return false;
    }

    /** the one to drop a grenade down, or null: none down this shaft (too deep for the fuse, its own in reach, none with one) */
    static <B extends AiBotBase, H> @Nullable B thrower(Ops staff, Op<B, H> op) {
        Shaft sh = op.shaft;
        if (!staff.grenadesOn() || !staff.entryFrag()) {
            noFrag++;
            return null;
        }
        double fall = PosLong.blockY(sh.top) + 1.5 - PosLong.blockY(sh.foot);
        if (fallTicks(fall) + FUSE_LEFT > AiGrenadesBase.FUSE) {
            deepNoFrag++;
            noFrag++;
            return null;
        }
        B best = null;
        double bd = Double.MAX_VALUE;
        for (B b : op.members) {
            if (b == op.guard || !AiSquadsBase.alive(b) || b.grenades <= 0 || overColumn(op.shaft, b)) continue;
            double d = distanceToSqr(b.body, mid(sh.rim, 0));
            if (d < bd) {
                bd = d;
                best = b;
            }
        }
        if (best == null) noFrag++;
        return best;
    }

    /**
     * None of its own side in the grenade's reach at the shaft's foot unshielded, now; the thrower aside: it is off
     * the rim BACK blocks long before the fuse is out (its grenade at the foot in a few ticks, bursting at FUSE)
     */
    static <B extends AiBotBase, H> boolean safe(Ops staff, Op<B, H> op, Object level, B thrower) {
        Vec3d burst = mid(op.shaft.foot, 0.2);
        VoxelRay.Source src = staff.voxels(level);
        double s2 = AiEntryBase.HE_HURTS * AiEntryBase.HE_HURTS;
        for (AiBotBase b : AiBotsBase.bots(level))
            if (b != thrower && b.body.alive() && AiTeamsBase.own(b.body, op.members.get(0).body) && distanceToSqr(b.body, burst) < s2
                    && !AiGrenadesBase.shielded(src, b.body.x(), b.body.y(), b.body.z(), b.body.bbHeight(), burst.x(), burst.y(), burst.z())) return false;
        EntityView view = staff.entities(level);
        int n = view.players(PLAYERS);
        if (n < 0) {
            PLAYERS = new Body[-n * 2];
            n = view.players(PLAYERS);
        }
        try {
            for (int i = 0; i < n; i++) {
                Body p = PLAYERS[i];
                if (p.alive() && !p.spectator() && AiTeamsBase.own(p, op.members.get(0).body) && distanceToSqr(p, burst) < s2
                        && !AiGrenadesBase.shielded(src, p.x(), p.y(), p.z(), p.bbHeight(), burst.x(), burst.y(), burst.z())) return false;
            }
        } finally {
            java.util.Arrays.fill(PLAYERS, 0, n, null);
        }
        return true;
    }

    /** one of its side stands over the shaft (on its hatch shut): lifted, the hatch would drop it down */
    static <B extends AiBotBase, H> boolean over(Op<B, H> op) {
        for (B b : op.members) if (AiSquadsBase.alive(b) && overColumn(op.shaft, b)) return true;
        return false;
    }

    /** one of it but this one over the hatch */
    static <B extends AiBotBase, H> boolean overOthers(Op<B, H> op, B but) {
        for (B b : op.members) if (b != but && AiSquadsBase.alive(b) && overColumn(op.shaft, b)) return true;
        return false;
    }

    static boolean overColumn(Shaft sh, AiBotBase b) {
        double x = PosLong.blockX(sh.top) + 0.5, z = PosLong.blockZ(sh.top) + 0.5;
        return Math.abs(b.body.x() - x) < 0.8 && Math.abs(b.body.z() - z) < 0.8 && b.body.y() >= PosLong.blockY(sh.top);
    }

    /** whether this is its side's grenade down a shaft and it out of the shaft: it does not run */
    static boolean keeps(Object level, AiBotBase bot, int grenade) {
        PerLevel<?, ?> l = get(level);
        if (l == null) return false;
        for (Op<?, ?> op : l.ops.values())
            if (op.fragId == grenade && op.phase != OVER) return bot.body.y() >= PosLong.blockY(op.shaft.top) + 1;
        return false;
    }

    /** its side's way down now, as words (the stands' traces) */
    static String describe(Object level, String team, long now) {
        PerLevel<?, ?> l = get(level);
        Op<?, ?> op = l == null ? null : l.ops.get(team);
        if (op == null) return "none";
        return "phase " + op.phase + " members " + op.members.size() + " sent " + op.sent.size() + " downs " + op.downs.size() + " last " + (now - op.lastStep) + " rim "
                + PosLong.shortString(op.shaft.rim) + " back " + PosLong.shortString(op.shaft.back) + " top " + PosLong.shortString(op.shaft.top) + " foot "
                + PosLong.shortString(op.shaft.foot);
    }

    /** whether it is going down a shaft with its side now (the stands) */
    static boolean going(Object level, AiBotBase bot, long now) {
        PerLevel<?, ?> l = get(level);
        if (l == null) return false;
        for (Op<?, ?> op : l.ops.values()) if (op.phase != OVER && now - op.lastStep <= STALE && op.members.contains(bot) && !op.downs.contains(bot)) return true;
        return false;
    }
}
