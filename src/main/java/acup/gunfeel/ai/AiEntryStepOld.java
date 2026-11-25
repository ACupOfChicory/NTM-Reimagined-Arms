package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * N12b's check, gone with its cleanup: AiEntry's former step, place, go and frag, as they were (e3b56d0), run dry on
 * a copy of an entry after core's AiEntryBase.step (AiN12bAlike). What they did to the soldier and the world goes to
 * a journal, not done; what they read after core had written is answered as core was: arrived after the step out,
 * mayPlan, the throw planned and the grenade thrown (AiEntryBase.arrivedWas, mayPlanWas, throwWas, thrownWas). The
 * slicing's step and the corner are N13's: core's answers. in() (N12a's, core's) is counted, not run again.
 */
final class AiEntryStepOld {
    private static final int STACK = AiEntryBase.STACK, SLICE = AiEntryBase.SLICE, FRAG = AiEntryBase.FRAG, WAIT = AiEntryBase.WAIT,
            GO = AiEntryBase.GO, OVER = AiEntryBase.OVER;
    static final int FRAG_EVERY = 5, FRAG_TRIES = 4;

    static int frags, noThrow, fragsFought, ins;
    static long fragLast;
    static final List<String> fates = new ArrayList<>();
    /** what it did, in order */
    static final List<String> journal = new ArrayList<>();
    /** core's answers (AiN12bAlike sets them) */
    static @Nullable Vec3 cornerWas, sliceWas;
    static int insPhase = -1;

    private AiEntryStepOld() {
    }

    private static long cell(double x, double y, double z) {
        return BlockPos.asLong(Mth.floor(x), Mth.floor(y + 0.2), Mth.floor(z));
    }

    private static void fate(String s) {
        fates.add(s);
    }

    static @Nullable Vec3 step(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (op.phase == OVER || op.done.contains(bot)) return null;
        int i = op.members.indexOf(bot);
        if (i < 0) {
            // in the room already, or the others are past waiting: as before
            if (op.phase >= GO || plan.room(cell(bot.mob.getX(), bot.mob.getY(), bot.mob.getZ())) == op.room) return null;
            if (op.phase != STACK || op.members.size() >= op.places.size()) {
                // no place beside the way in left: it stays where it is, its gun on the way in, till they go in
                // (it does not walk in before them, nor into the grenade)
                // if (!bot.mover.idle()) bot.mover.stop(): its idle read is core's mover's after core's, so the whole as one
                journal.add("halt");
                return op.door;
            }
            i = op.members.size();
            op.members.add(bot);
        }
        int k = op.phase == SLICE ? op.slicers.indexOf(bot) : -1;
        if (k >= 0) {
            journal.add("sliceStep " + k);
            return sliceWas;
        }
        if (op.phase == GO) {
            long to = op.inner.length > 0 ? op.inner[i % op.inner.length] : plan.mid[op.room];
            go(bot, to, 0.5);
            if (bot.mover.arrived() || bot.mover.failed()) op.done.add(bot);
            // the dead corners by the wall with the opening, not seen from round it: the first two each to its own
            // (after its own grenade too: one it left alive may be there)
            journal.add("corner " + i);
            Vec3 at = cornerWas;
            if (at != null) return at;
        } else if (op.phase == FRAG && bot == op.thrower) frag(op, s, bot, level, tick);
        else {
            long at = place(op, i);
            go(bot, at, 0.35, op.exposed);
            // at its place beside the way in: the gun held up close till they go (AiPose.STACK)
            if (bot.mover.goalIs(at) && bot.mover.arrived()) journal.add("stackUntil " + (tick + 5));
        }
        return op.door;
    }

    /** where one of the entry waits: beside the way in; a grenade going in, a cell further from it along the wall */
    private static long place(Op<AiBot, Vec3> op, int i) {
        return op.places.get(i)[op.phase == FRAG || op.phase == WAIT ? 1 : 0];
    }

    private static void go(AiBot bot, long cell, double radius) {
        go(bot, cell, radius, PathSearch.Cost.NONE);
    }

    /** to it by the way costs makes cheapest; the goal's read is core's mover's before core's go (the same here: core wrote no goal it had not) */
    private static void go(AiBot bot, long cell, double radius, PathSearch.Cost costs) {
        journal.add("go " + cell + " " + Double.doubleToRawLongBits(radius) + " " + System.identityHashCode(costs));
    }

    /** the thrower: out before the way in, its door opened, the grenade in; then back beside it as its arm goes over */
    static void frag(Op<AiBot, Vec3> op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        AiRooms.Way way = op.way;
        if (way == null) return;
        journal.add("costs NONE; goTo " + op.front + " " + Double.doubleToRawLongBits(0.15) + " " + Double.doubleToRawLongBits(op.offX) + " " + Double.doubleToRawLongBits(op.offZ));
        if (AiEntryBase.arrivedWas != 1) return;
        Mob m = bot.mob;
        for (long at : way.cells) journal.add("open " + at);
        if ((tick - op.phaseAt) % FRAG_EVERY != 0 || AiEntryBase.mayPlanWas != 1) return;
        @SuppressWarnings("unchecked")
        AiGrenadesBase.Throw<Vec3> t = (AiGrenadesBase.Throw<Vec3>) AiEntryBase.throwWas;
        journal.add("planStick " + Double.doubleToRawLongBits(m.getX()) + " " + Double.doubleToRawLongBits(m.getY() + m.getEyeHeight()) + " " + Double.doubleToRawLongBits(m.getZ()) + " " + op.aim);
        if (t == null) {
            if (++op.tries >= FRAG_TRIES) {
                noThrow++;
                fate("stepped out and threw none");
                ins++;
                insPhase = op.phase;
            }
            return;
        }
        journal.add("threwInto " + t + " " + AiEntry.STAFF.powder());
        op.fragId = AiEntryBase.thrownWas.id();
        frags++;
        if (op.fragPlace) fragsFought++;
        fate(op.fragPlace ? "thrown (a room fought in)" : "thrown");
        AiEntryBase.phase(op, WAIT, tick);
        go(bot, op.places.get(op.members.indexOf(bot))[1], 0.35);
    }
}
