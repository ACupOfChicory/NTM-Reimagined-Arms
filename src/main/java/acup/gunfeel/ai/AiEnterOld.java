package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * N13b's check, to go with its cleanup: the former going in (AiEntry's entering of one entry, watchIn, fell, through
 * and corner, main 239fbfe), run dry after core's on a copy of the entry. Its doings are journaled, not done (go,
 * stackUntil); its counters are its own.
 */
final class AiEnterOld {
    static int cornerAims, heldAfter;
    static final List<String> journal = new ArrayList<>();

    private AiEnterOld() {
    }

    private static long cell(double x, double y, double z) {
        return BlockPos.asLong(Mth.floor(x), Mth.floor(y + 0.2), Mth.floor(z));
    }

    static AiEntry.@Nullable Look entering(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiBot bot, int i, long tick) {
        // who of it came through the way in, and one killed in there (looked at once a tick)
        if (op.deadSeen != tick) watchIn(op, plan, tick);
        Long in = op.inAt.get(bot);
        if (in == null) {
            // not in yet, one of it killed in there a moment ago: held by the way in, the gun on its killer
            if (op.phase != AiEntryBase.GO || op.downIn == Long.MIN_VALUE || tick - op.downIn > AiEntryBase.HOLD_AFTER || op.killer == null) return null;
            long at = AiEntryBase.place(op, i);
            journal.add("go " + at + " 0.35 " + op.exposed);
            if (bot.mover.goalIs(at) && bot.mover.arrived()) journal.add("stackUntil " + (tick + 5));
            return new AiEntry.Look(op.killer, AiThoughts.Why.ENTRY_HELD);
        }
        // in: one of it killed in there, the gun on where the shot came from (the stands: one in the other corner,
        // looking at its own, shot 6-16 ticks after the first)
        if (op.downIn != Long.MIN_VALUE && tick - op.downIn <= AiEntryBase.HOLD_AFTER && op.killer != null) return new AiEntry.Look(op.killer, AiThoughts.Why.ENTRY_KILLER);
        if (tick - in > AiEntryBase.ENTER_AIM) return null;
        Vec3 at = corner(op, plan, i);
        if (at == null) return null;
        // on to its place inside as the entry has it (whatever turned its mind)
        if (op.phase == AiEntryBase.GO && !op.done.contains(bot)) {
            long to = op.inner.length > 0 ? op.inner[i % op.inner.length] : plan.mid[op.room];
            journal.add("go " + to + " 0.5 " + PathSearch.Cost.NONE);
        }
        if (tick == in) cornerAims++;
        return new AiEntry.Look(at, AiThoughts.Why.ENTRY_CORNER);
    }

    /** who of the entry came through the way in, and the first of it killed in there (once a tick, and before the dead leave it) */
    static void watchIn(Op<AiBot, Vec3> op, AiRooms.Plan plan, long tick) {
        op.deadSeen = tick;
        for (AiBot m : op.members) {
            if (!AiSquads.live(m)) fell(op, plan, m, tick);
            else if (!op.inAt.containsKey(m) && through(op, plan, m)) op.inAt.put(m, tick);
        }
    }

    private static void fell(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiBot m, long tick) {
        if (op.downIn != Long.MIN_VALUE || !op.inAt.containsKey(m)) return;
        op.downIn = tick;
        var by = m.mob.getLastHurtByMob();
        // (its killer not known, or down too: its side's corner, else where it fell)
        op.killer = by != null && by.isAlive() ? by.getEyePosition() : corner(op, plan, op.members.indexOf(m));
        if (op.killer == null) op.killer = m.mob.position().add(0, 1.1, 0);
        if (op.phase == AiEntryBase.GO && op.inAt.size() < op.members.size()) heldAfter++;
    }

    /** whether it is through the way in: in the room, or on the way's own cells */
    private static boolean through(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiBot b) {
        long c = cell(b.mob.getX(), b.mob.getY(), b.mob.getZ());
        if (plan.room(c) == op.room) return true;
        AiRooms.Way w = op.way;
        if (w != null) for (long x : w.cells) if (BlockPos.getX(x) == BlockPos.getX(c) && BlockPos.getZ(x) == BlockPos.getZ(c) && Math.abs(BlockPos.getY(x) - BlockPos.getY(c)) <= 1) return true;
        return false;
    }

    static @Nullable Vec3 corner(Op<AiBot, Vec3> op, AiRooms.Plan plan, int i) {
        AiRooms.Way w = op.way;
        if (w == null || i >= 2 || op.inner.length == 0) return null;
        long start = op.inner[i % op.inner.length], mouth = op.room == w.b ? w.cells[w.cells.length - 1] : w.cells[0];
        int in = w.in(op.room), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int side = Integer.signum((BlockPos.getX(start) - BlockPos.getX(mouth)) * lx + (BlockPos.getZ(start) - BlockPos.getZ(mouth)) * lz);
        if (side == 0) return null;
        long c = start;
        for (int k = 0; k < 16; k++) {
            long n = BlockPos.asLong(BlockPos.getX(c) + lx * side, BlockPos.getY(c), BlockPos.getZ(c) + lz * side);
            if (plan.room(n) != op.room) break;
            c = n;
        }
        if (c == start) return null;
        double l = Math.abs(BlockPos.getX(c) - BlockPos.getX(start)) + Math.abs(BlockPos.getZ(c) - BlockPos.getZ(start));
        double along = l * 2 / 3, deep = l / 3;
        double x = BlockPos.getX(start) + 0.5 + lx * side * along, z = BlockPos.getZ(start) + 0.5 + lz * side * along;
        if (plan.room(cell(x + Dirs.DX[in] * deep, BlockPos.getY(start), z + Dirs.DZ[in] * deep)) == op.room) {
            x += Dirs.DX[in] * deep;
            z += Dirs.DZ[in] * deep;
        }
        return new Vec3(x, BlockPos.getY(start) + 1.1, z);
    }
}
