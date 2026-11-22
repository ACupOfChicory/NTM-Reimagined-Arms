package acup.gunfeel.ai;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * N10's check, gone with its cleanup: AiEntry's former find (make, hide, fragFought, spared) and primed, word for word
 * but for the lines marked alike, run on the same entries right after core's (AiN10Alike puts the level's entries back
 * as they were before core's for it, and core's after).
 */
final class AiEntryFindOld {
    // the former constants (AiEntry's, now core's)
    static final int FOUGHT_CELLS = 64;
    static final double FOUGHT_REACH = 6, FOUGHT_OWN = 4;
    static final int FRAG_AGAIN = 10, DEEP = 4, WIDE = 2, AGAIN = 100, ENTRY_MAX = 1200, STACK_OUT = 4, SLICE_CELLS = 96, PRIMED = 100;
    static final float EXPOSED_COST = 4;
    static final int EXPOSED_FAR = 6;
    private static final int STACK = 0, SLICE = 1, FRAG = 2, WAIT = 3, HOLD = 4, GO = 5, OVER = 6;
    static final String[] NAMES = {"fighter", "spared", "fought_big", "fought_far", "fought_in", "fought_own", "fought_ok", "new", "expired", "moved", "moved_kept", "crowded", "shared", "live", "funnel", "fought_weighed", "fought_changed", "no_plan", "outside", "wide", "no_side", "farther", "no_way", "two_more", "not_hidden", "turn", "aim_end", "aim_past", "cached", "stack_big", "dear", "unseen", "from_end", "in_line", "no_best", "behind_free", "behind_taken", "still_seen", "primed"};
    static final int B_FIGHTER = 0, B_SPARED = 1, B_FOUGHT_BIG = 2, B_FOUGHT_FAR = 3, B_FOUGHT_IN = 4, B_FOUGHT_OWN = 5, B_FOUGHT_OK = 6, B_NEW = 7, B_EXPIRED = 8, B_MOVED = 9, B_MOVED_KEPT = 10, B_CROWDED = 11, B_SHARED = 12, B_LIVE = 13, B_FUNNEL = 14, B_FOUGHT_WEIGHED = 15, B_FOUGHT_CHANGED = 16, B_NO_PLAN = 17, B_OUTSIDE = 18, B_WIDE = 19, B_NO_SIDE = 20, B_FARTHER = 21, B_NO_WAY = 22, B_TWO_MORE = 23, B_NOT_HIDDEN = 24, B_TURN = 25, B_AIM_END = 26, B_AIM_PAST = 27, B_CACHED = 28, B_STACK_BIG = 29, B_DEAR = 30, B_UNSEEN = 31, B_FROM_END = 32, B_IN_LINE = 33, B_NO_BEST = 34, B_BEHIND_FREE = 35, B_BEHIND_TAKEN = 36, B_STILL_SEEN = 37, B_PRIMED = 38;
    /** the branches taken (alike) */
    static final long[] br = new long[NAMES.length];
    /** the former counters */
    static int stackMoved, stackSeen;

    private record Hidden(long[][] places, PathSearch.Cost cost) {
    }

    private static final Map<AiRooms.Plan, Map<Long, Hidden>> HIDDEN = new WeakHashMap<>();

    /** the former code's fates (the stands' lines) */
    static List<String> J() {
        return AiN10Alike.on.old;
    }

    private AiEntryFindOld() {
    }

    static boolean spared(net.minecraft.world.entity.LivingEntity e) {
        if (AiBots.fighter(e)) br[B_FIGHTER]++; // alike: branch count
        if (AiBots.fighter(e)) return false;
        if (!AiBots.fighter(e) && (e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager || e instanceof net.minecraft.world.entity.OwnableEntity o0 && o0.getOwnerReference() != null || e.hasCustomName())) br[B_SPARED]++; // alike: branch count
        return e instanceof net.minecraft.world.entity.npc.villager.AbstractVillager
                || e instanceof net.minecraft.world.entity.OwnableEntity o && o.getOwnerReference() != null
                || e.hasCustomName();
    }

    private static boolean fragFought(Op<AiBot, Vec3> op, ServerLevel level, AiBot bot, long lost) { // alike: core's Op, the version's AiEntry
        AiRooms.Plan plan = op.plan;
        if (plan == null || op.room < 0 || plan.size[op.room] > FOUGHT_CELLS) br[B_FOUGHT_BIG]++; // alike: branch count
        if (plan == null || op.room < 0 || plan.size[op.room] > FOUGHT_CELLS) return false;
        for (long cell0 : plan.cells()[op.room]) if (Math.hypot(BlockPos.getX(cell0) + 0.5 - op.aim.x, BlockPos.getZ(cell0) + 0.5 - op.aim.z) > FOUGHT_REACH) { br[B_FOUGHT_FAR]++; break; } // alike: branch count
        for (long cell : plan.cells()[op.room])
            if (Math.hypot(BlockPos.getX(cell) + 0.5 - op.aim.x, BlockPos.getZ(cell) + 0.5 - op.aim.z) > FOUGHT_REACH) return false;
        Vec3 at = mid(lost, 0);
        double r = Math.max(FOUGHT_OWN, Math.sqrt(plan.size[op.room]) + FOUGHT_REACH);
        for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(r))) {
            if (!e.isAlive() || !AiTeams.own(bot.mob, e) && !spared(e)) continue;
            boolean in = plan.room(cell(e.getX(), e.getY(), e.getZ())) == op.room;
            if (in) br[B_FOUGHT_IN]++; // alike: branch count
            if (in) return false;
            // (the entry's own at their places beside the way in, a foe fallen by it: the throw itself keeps them out of its blast)
            if (e.position().distanceTo(at) <= FOUGHT_OWN && !member(op, e)) br[B_FOUGHT_OWN]++; // alike: branch count
            if (e.position().distanceTo(at) <= FOUGHT_OWN && !member(op, e)) return false;
        }
        br[B_FOUGHT_OK]++; // alike: branch count
        return true;
    }

    private static boolean member(Op<AiBot, Vec3> op, net.minecraft.world.entity.LivingEntity e) { // alike: core's Op, the version's AiEntry
        for (AiBot m : op.members) if (m.mob == e) return true;
        return false;
    }

    private static long cell(double x, double y, double z) {
        return BlockPos.asLong(Mth.floor(x), Mth.floor(y + 0.2), Mth.floor(z));
    }

    private static Vec3 mid(long cell, double up) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + up, BlockPos.getZ(cell) + 0.5);
    }

    private static long key(AiBot bot, TargetMemory.Contact c) {
        return (long) AiSquads.team(bot).hashCode() << 32 | c.id & 0xFFFFFFFFL;
    }

    static Op<AiBot, Vec3> find(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) { // alike: core's Op, the version's AiEntry
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.opsMade(level); // alike: core's Op, the version's AiEntry
        long key = key(bot, c), lost = cell(c.lostX, c.lostY, c.lostZ);
        Op<AiBot, Vec3> op = ops.get(key); // alike: core's Op, the version's AiEntry
        boolean moved = op != null && lost != op.lost && (op.plan == null || op.plan.room(lost) != op.room);
        if (op == null) br[B_NEW]++; else if (tick - op.made > ENTRY_MAX) br[B_EXPIRED]++; else if (moved && tick >= op.nextPlan && (op.phase == STACK || op.phase == OVER)) br[B_MOVED]++; else if (moved) br[B_MOVED_KEPT]++; // alike: branch count
        if (op == null || tick - op.made > ENTRY_MAX || moved && tick >= op.nextPlan && (op.phase == STACK || op.phase == OVER)) {
            if (ops.size() > 64) br[B_CROWDED]++; // alike: branch count
            if (ops.size() > 64) ops.values().removeIf(o -> tick - o.made > ENTRY_MAX);
            op = make(level, bot, lost, tick);
            op.team = (int) (key >> 32);
            // one entry a side and a way in: another target lost in the same room is gone after by the same ones
            if (op.way != null)
                for (Op<AiBot, Vec3> o : ops.values()) // alike: core's Op, the version's AiEntry
                    // (not one gone in already: a foe found in there after is a room to take again, its grenade first)
                    if (o != op && o.team == op.team && o.front == op.front && o.way != null && o.phase < GO && tick - o.made <= ENTRY_MAX) {
                        br[B_SHARED]++; // alike: branch count
                        op = o;
                        break;
                    }
            ops.put(key, op);
        }
        // a foe known of (alive) gone after by this entry: its drill as ever, a grenade in where one goes (the entry is
        // one a side, another target in the same room shares it)
        if (!c.place) {
            br[B_LIVE]++; // alike: branch count
            op.liveAt = tick;
            if (c.mateDown != Long.MIN_VALUE) br[B_FUNNEL]++; // alike: branch count
            if (c.mateDown != Long.MIN_VALUE) op.funnelAt = tick;
        }
        // a room fought in (the foe known of fallen there): whether a grenade goes in, worked out again while they
        // stack (those of its side or to be spared step in and out), on the entry it has (one made while the foe was
        // alive, by AiSoldier's flank check, is the same entry)
        else if (op.way != null && op.phase == STACK && (op.fragSeen == Long.MIN_VALUE || tick - op.fragSeen >= FRAG_AGAIN)) {
            br[B_FOUGHT_WEIGHED]++; // alike: branch count
            boolean first = op.fragSeen == Long.MIN_VALUE, no = !fragFought(op, level, bot, lost);
            op.fragSeen = tick;
            if (!first && no != op.noFrag) br[B_FOUGHT_CHANGED]++; // alike: branch count
            if (first || no != op.noFrag)
                J().add("fate " + "a room fought in: " + (no ? "no grenade" : "a grenade may go in") + ", room cells " + (op.plan == null || op.room < 0 ? -1 : op.plan.size[op.room])); // alike: core's Op, the version's AiEntry
            op.noFrag = no;
        }
        return op;
    }

    private static Op<AiBot, Vec3> make(ServerLevel level, AiBot bot, long lost, long tick) { // alike: core's Op, the version's AiEntry
        Op<AiBot, Vec3> op = new Op<>(Vec3.ZERO); // alike: core's Op, the version's AiEntry
        op.made = op.phaseAt = tick;
        op.nextPlan = tick + AGAIN;
        op.lost = lost;
        AiRooms.Plan plan = AiTrenches.place(TacticalMap.of(level), lost);
        if (plan == null) br[B_NO_PLAN]++; // alike: branch count
        if (plan == null) return op;
        int room = plan.room(lost);
        if (room == AiRooms.OUTSIDE) br[B_OUTSIDE]++; // alike: branch count
        if (room == AiRooms.OUTSIDE) return op;
        double best = Double.MAX_VALUE;
        for (AiRooms.Way w : plan.waysOf(room)) {
            long[] out = w.beside(w.other(room));
            if (w.width > WIDE) br[B_WIDE]++; else if (out.length == 0 || w.cells.length == 0) br[B_NO_SIDE]++; // alike: branch count
            if (w.width > WIDE || out.length == 0 || w.cells.length == 0) continue;
            double d = mid(out[0], 0).distanceToSqr(bot.mob.position());
            if (d >= best && !(w.width > WIDE || out.length == 0 || w.cells.length == 0)) br[B_FARTHER]++; // alike: branch count
            if (d >= best) continue;
            best = d;
            op.way = w;
        }
        AiRooms.Way w = op.way;
        if (w == null) br[B_NO_WAY]++; // alike: branch count
        if (w == null) return op;
        op.plan = plan;
        op.room = room;
        op.slots = w.beside(w.other(room));
        // two more behind those where the wall goes on; a grenade going in, each is a cell further from the way in
        long[] far = w.far(w.other(room)), far2 = w.far2(w.other(room));
        for (int i = 0; i < op.slots.length; i++) op.places.add(new long[] {op.slots[i], far[i]});
        for (int i = 0; i < op.slots.length; i++) if (far[i] != op.slots[i] && far2[i] != far[i]) br[B_TWO_MORE]++; // alike: branch count
        for (int i = 0; i < op.slots.length; i++)
            if (far[i] != op.slots[i] && far2[i] != far[i]) op.places.add(new long[] {far[i], far2[i]});
        op.inner = w.beside(room);
        if (!AiEntry.hidden()) br[B_NOT_HIDDEN]++; // alike: branch count
        if (AiEntry.hidden()) hide(op, level, plan, w, room); // alike: core's Op, the version's AiEntry
        // looked at from beside it: the opening's cell at the far end from the room; before it, the cell a thrower steps
        // out to (at a trench's turn, the turn)
        long end = room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(room);
        op.door = mid(end, 1.1);
        op.front = w.front(room);
        // the thrower stands so that its hand (a quarter of a block to its right), not its middle, is before the opening's
        // middle; in a trench's turn, one wide, in its middle (off it, the hand is at the wall)
        if (w.turn >= 0) br[B_TURN]++; // alike: branch count
        if (w.turn < 0) {
            op.offX = 0.25 * Dirs.DZ[in];
            op.offZ = -0.25 * Dirs.DX[in];
        }
        // where a grenade goes: straight in through the opening, DEEP cells into the room (the room's corners by the wall
        // with the way in cannot be thrown at from before it; the burst reaches them)
        // (round a turn two wide, from the cell thrown from, over the rest of the turn)
        long first = w.turn >= 0 ? op.front : room == w.b ? w.cells[w.cells.length - 1] : w.cells[0];
        for (int k = 1, got = 0; k <= DEEP + 1 && got < DEEP; k++) {
            long c = BlockPos.asLong(BlockPos.getX(first) + Dirs.DX[in] * k, BlockPos.getY(first), BlockPos.getZ(first) + Dirs.DZ[in] * k);
            if (plan.room(c) != room) {
                if (got > 0 || w.turn < 0) br[B_AIM_END]++; else br[B_AIM_PAST]++; // alike: branch count
                if (got > 0 || w.turn < 0) break;
                continue;
            }
            op.aim = mid(c, 0);
            got++;
        }
        return op;
    }

    private static void hide(Op<AiBot, Vec3> op, ServerLevel level, AiRooms.Plan plan, AiRooms.Way w, int room) { // alike: core's Op, the version's AiEntry
        long key = (op.front * 31) ^ room;
        Hidden h;
        synchronized (HIDDEN) {
            h = HIDDEN.computeIfAbsent(plan, p -> new HashMap<>()).get(key);
        }
        if (h != null && h.places.length == op.places.size()) {
            br[B_CACHED]++; // alike: branch count
            for (int i = 0; i < h.places.length; i++) op.places.set(i, h.places[i].clone());
            op.exposed = h.cost;
            return;
        }
        hide0(op, level, plan, w, room);
        long[][] kept = new long[op.places.size()][];
        for (int i = 0; i < kept.length; i++) kept[i] = op.places.get(i).clone();
        synchronized (HIDDEN) {
            HIDDEN.get(plan).put(key, new Hidden(kept, op.exposed));
        }
    }

    private static void hide0(Op<AiBot, Vec3> op, ServerLevel level, AiRooms.Plan plan, AiRooms.Way w, int room) { // alike: core's Op, the version's AiEntry
        if (room < 0 || plan.size[room] > SLICE_CELLS) br[B_STACK_BIG]++; // alike: branch count
        if (room < 0 || plan.size[room] > SLICE_CELLS) {
            J().add("fate " + "stack: the room too big to weigh what it sees (" + (room < 0 ? -1 : plan.size[room]) + " cells)"); // alike: core's Op, the version's AiEntry
            return;
        }
        long[] cells = plan.cells()[room];
        VoxelRay.Source src = AiBots.voxels(level);
        long end = room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        // before the opening, the cells seen from the room: dear on the ways to the stack (they come round to it, not
        // across what the room sees)
        int out = Dirs.opposite(w.in(room)), ex = BlockPos.getX(end), ey = BlockPos.getY(end), ez = BlockPos.getZ(end);
        it.unimi.dsi.fastutil.longs.LongOpenHashSet dear = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (int dx = -EXPOSED_FAR; dx <= EXPOSED_FAR; dx++)
            for (int dz = -EXPOSED_FAR; dz <= EXPOSED_FAR; dz++) {
                if (dx * Dirs.DX[out] + dz * Dirs.DZ[out] < 1 || dx * dx + dz * dz > EXPOSED_FAR * EXPOSED_FAR) continue;
                long c = BlockPos.asLong(ex + dx, ey, ez + dz);
                if (plan.room(c) == room || !stand(src, c)) continue;
                if (seen(src, cells, c, 1) > 0) dear.add(c);
            }
        if (!dear.isEmpty()) br[B_DEAR]++; // alike: branch count
        if (!dear.isEmpty()) op.exposed = (x, y, z) -> y == ey && dear.contains(BlockPos.asLong(x, y, z)) ? EXPOSED_COST : 0F;
        Vec3 mouth = mid(end, 1.1);
        java.util.Set<Long> taken = new java.util.HashSet<>();
        for (int i = 0; i < op.places.size(); i++) {
            long[] pl = op.places.get(i);
            int seen = seen(src, cells, pl[0]);
            if (seen == 0 && !taken.contains(pl[0])) br[B_UNSEEN]++; // alike: branch count
            if (seen == 0 && taken.add(pl[0])) continue;
            // on along the wall: the way from the place to the one behind it (else away from the opening)
            int dx = Integer.signum(BlockPos.getX(pl[1]) - BlockPos.getX(pl[0])), dz = Integer.signum(BlockPos.getZ(pl[1]) - BlockPos.getZ(pl[0]));
            if (dx == 0 && dz == 0) {
                dx = Integer.signum(BlockPos.getX(pl[0]) - BlockPos.getX(end));
                dz = Integer.signum(BlockPos.getZ(pl[0]) - BlockPos.getZ(end));
                br[B_FROM_END]++; // alike: branch count
                if (dx != 0 && dz != 0) dz = 0;
            }
            long best = taken.contains(pl[0]) ? Long.MIN_VALUE : pl[0], c = pl[0];
            int least = taken.contains(pl[0]) ? Integer.MAX_VALUE : seen;
            for (int k = 0; k < STACK_OUT && least > 0; k++) {
                long n = BlockPos.offset(c, dx, 0, dz);
                if (!stand(src, n) || plan.room(n) >= 0 && plan.room(n) == room) break;
                c = n;
                if (taken.contains(c) || inLine(op, i, c, mouth)) br[B_IN_LINE]++; // alike: branch count
                if (taken.contains(c) || inLine(op, i, c, mouth)) continue;
                int sn = seen(src, cells, c);
                if (sn < least) {
                    least = sn;
                    best = c;
                }
            }
            if (best == Long.MIN_VALUE) br[B_NO_BEST]++; // alike: branch count
            if (best == Long.MIN_VALUE) continue;
            if (best != pl[0]) {
                // (where it steps back to for the grenade: on beyond it, a cell of its own out of the room; else there)
                long behind = BlockPos.offset(best, dx, 0, dz);
                boolean free = stand(src, behind) && plan.room(behind) != room && !taken.contains(behind);
                for (long[] o : op.places) free &= o == pl || o[0] != behind;
                pl[0] = best;
                pl[1] = free ? behind : best;
                if (free) br[B_BEHIND_FREE]++; else br[B_BEHIND_TAKEN]++; // alike: branch count
                stackMoved++;
            }
            if (least > 0) br[B_STILL_SEEN]++; // alike: branch count
            if (least > 0) stackSeen++;
            taken.add(pl[0]);
        }
        StringBuilder f = new StringBuilder("stack:");
        for (long[] pl : op.places) f.append(' ').append(BlockPos.getX(pl[0])).append(' ').append(BlockPos.getZ(pl[0])).append(" seen by ").append(seen(src, cells, pl[0])).append(';');
        J().add("fate " + f + " before the opening dear " + dear.size()); // alike: core's Op, the version's AiEntry
    }

    private static boolean stand(VoxelRay.Source src, long c) {
        int x = BlockPos.getX(c), y = BlockPos.getY(c), z = BlockPos.getZ(c);
        return Voxel.open(src.voxel(x, y, z)) && Voxel.open(src.voxel(x, y + 1, z)) && !Voxel.open(src.voxel(x, y - 1, z));
    }

    private static int seen(VoxelRay.Source src, long[] cells, long at) {
        return seen(src, cells, at, Integer.MAX_VALUE);
    }

    private static int seen(VoxelRay.Source src, long[] cells, long at, int enough) {
        double ax = BlockPos.getX(at) + 0.5, ay = BlockPos.getY(at), az = BlockPos.getZ(at) + 0.5;
        int n = 0;
        for (long r : cells) {
            double rx = BlockPos.getX(r) + 0.5, ry = BlockPos.getY(r), rz = BlockPos.getZ(r) + 0.5;
            if ((VoxelRay.clear(src, rx, ry + 1.5, rz, ax, ay + 1.5, az, Voxel.SIGHT) || VoxelRay.clear(src, rx, ry + 1.0, rz, ax, ay + 1.0, az, Voxel.SIGHT)) && ++n >= enough) break;
        }
        return n;
    }

    private static boolean inLine(Op<AiBot, Vec3> op, int upTo, long c, Vec3 mouth) { // alike: core's Op, the version's AiEntry
        double cx = BlockPos.getX(c) + 0.5, cz = BlockPos.getZ(c) + 0.5;
        for (int j = 0; j < upTo; j++) {
            long p = op.places.get(j)[0];
            double px = BlockPos.getX(p) + 0.5, pz = BlockPos.getZ(p) + 0.5, vx = mouth.x - px, vz = mouth.z - pz, len = vx * vx + vz * vz;
            if (len < 1e-6) continue;
            double t = ((cx - px) * vx + (cz - pz) * vz) / len;
            if (t <= 0 || t >= 1) continue;
            double ox = px + vx * t - cx, oz = pz + vz * t - cz;
            if (ox * ox + oz * oz < 0.5 * 0.5) return true;
        }
        return false;
    }

    static AiEntryBase.@Nullable Primed primed(AiBot bot, long tick) { // alike: core's Op, the version's AiEntry
        if (!AiEntry.primedOn || !(bot.mob.level() instanceof ServerLevel level) || !AiEntry.on() || !ReaimTimes.flag(AiEntry.PRIMED_KEY, true)) return null; // alike: core's Op, the version's AiEntry
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level); // alike: core's Op, the version's AiEntry
        if (ops == null) return null;
        for (Op<AiBot, Vec3> o : ops.values()) if (o.phase == GO && o.plan != null && tick - o.phaseAt <= PRIMED && o.members.contains(bot)) { br[B_PRIMED]++; break; } // alike: branch count
        for (Op<AiBot, Vec3> op : ops.values()) // alike: core's Op, the version's AiEntry
            if (op.phase == GO && op.plan != null && tick - op.phaseAt <= PRIMED && op.members.contains(bot)) return new AiEntryBase.Primed(op.plan, op.room); // alike: core's Op, the version's AiEntry
        return null;
    }
}
