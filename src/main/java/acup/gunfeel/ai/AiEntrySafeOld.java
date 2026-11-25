package acup.gunfeel.ai;

import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ai.AiEntryBase.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * N11's check, to go with its cleanup: AiEntry's choice of a thrower, its safe, keeps, holds and going as they were
 * before they went into core (AiEntryBase), run dry after core's by AiN11Alike: its own why and branch counts, the
 * tick's mayPlan as core got it.
 */
final class AiEntrySafeOld {
    static final int OVER = AiEntryBase.OVER, WAIT = AiEntryBase.WAIT;
    static final double HE_HURTS = AiEntryBase.HE_HURTS, POWDER_HURTS = AiEntryBase.POWDER_HURTS, FOUGHT_REACH = AiEntryBase.FOUGHT_REACH;
    /** the former code's why (from core's at the start) */
    static final int[] WHY = new int[5];
    /** its branches taken: door, no plan this tick, a throw found, none, the spared read again, safe, keeps one of it, keeps another, holds no grenade, holds no burst foreseen, holds yes */
    static final long[] B = new long[11];

    private AiEntrySafeOld() {
    }

    static boolean holds(AiBot bot, ServerLevel level) {
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
        if (ops == null) return false;
        Mob m = bot.mob;
        int team = Integer.MIN_VALUE;
        boolean any = false;
        for (Op<AiBot, Vec3> op : ops.values()) {
            if (op.phase < OVER && (op.members.contains(bot) || op.thrower == bot)) return false;
            any |= op.phase == WAIT;
        }
        if (!any) return false;
        for (Op<AiBot, Vec3> op : ops.values()) {
            if (op.phase != WAIT) continue;
            // its side's entry (the side, not the grenade's owner: one shot down after its throw is no owner of it)
            if (team == Integer.MIN_VALUE) team = AiSquads.team(bot).hashCode();
            if (op.team != team) continue;
            Entity g = level.getEntity(op.fragId);
            if (g == null || g.isRemoved()) {
                B[8]++;
                continue;
            }
            Vec3 b = AiGrenades.predicted(level, g);
            if (b == null) {
                B[9]++;
                b = op.aim;
            }
            if (m.distanceToSqr(b) < op.hurts * op.hurts && AiGrenades.shielded(AiBots.voxels(level), m.getX(), m.getY(), m.getZ(), m.getBbHeight(), b)) {
                B[10]++;
                return true;
            }
        }
        return false;
    }

    /** whether it is one of an entry going on (or its thrower): not held by another's grenade (AiBunker.holds) */
    static boolean going(AiBot bot, ServerLevel level) {
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
        if (ops == null) return false;
        for (Op<AiBot, Vec3> op : ops.values()) if (op.phase < OVER && (op.members.contains(bot) || op.thrower == bot)) return true;
        return false;
    }

    /**
     * The one of the entry that throws: it has a grenade, and (the way in open) a throw from before the opening is
     * found before it steps out; behind a shut door none can be found yet, it opens the door first. Null: no grenade.
     */
    static @Nullable AiBot thrower(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        AiRooms.Way way = op.way;
        if (!AiEntry.fragOn() || op.aim == Vec3.ZERO || way == null) return null;
        op.hurts = AiEntry.powderOn() ? POWDER_HURTS : HE_HURTS;
        for (AiBot b : op.members) {
            if (b.grenades <= 0 || b.gunner.reloading() || b.prone.lying() || op.tried.contains(b)) continue;
            if (way.door) {
                B[0]++;
                return b;
            }
            if (!AiN11Alike.mayPlan()) {
                B[1]++;
                return null;
            }
            VoxelRay.Source src = AiBots.voxels(level);
            Vec3 from = AiEntry.midOf(op.front, 0).add(op.offX, 0, op.offZ);
            boolean found = AiGrenades.planStick(level, from.x, from.y + b.mob.getEyeHeight(), from.z, op.aim, at -> {
                AiN11Alike.oldCalls++;
                return safe(op, level, src, b.mob, at);
            }) != null;
            B[found ? 2 : 3]++;
            return found ? b : null;
        }
        return null;
    }

    /**
     * Whether a burst here harms none of the thrower's own: it is in the room (over one of its cells); those of the
     * entry are all of them off it behind the wall at their places beside the way in (AiGrenades.shielded, standing);
     * any other of its side is out of the reach its blast hurts in (op.hurts) or all of it behind blocks from it where
     * it is (and is held there till the burst: sheltered); none to be spared (spared) in the room, nor in that reach
     * unless behind blocks.
     */
    static boolean safe(Op<AiBot, Vec3> op, ServerLevel level, VoxelRay.Source src, Mob thrower, Vec3 b) {
        AiRooms.Plan plan = op.plan;
        if (plan == null || plan.room(BlockPos.asLong(Mth.floor(b.x), BlockPos.getY(plan.mid[op.room]), Mth.floor(b.z))) != op.room) {
            WHY[0]++;
            return false;
        }
        double s2 = op.hurts * op.hurts;
        for (AiBot o : AiBots.bots(level)) {
            if (!o.mob.isAlive() || o.mob != thrower && !AiTeams.own(thrower, o.mob)) continue;
            int i = op.members.indexOf(o);
            if (i >= 0) {
                if (!shielded(src, op.places.get(i)[1], o.mob, b)) {
                    WHY[1]++;
                    return false;
                }
            } else if (o.mob.distanceToSqr(b) < s2 && !AiGrenades.shielded(src, o.mob.getX(), o.mob.getY(), o.mob.getZ(), o.mob.getBbHeight(), b)) {
                WHY[2]++;
                return false;
            }
        }
        for (Player p : level.players())
            if (!p.isSpectator() && p.isAlive() && AiTeams.own(thrower, p) && p.distanceToSqr(b) < s2
                    && !AiGrenades.shielded(src, p.getX(), p.getY(), p.getZ(), p.getBbHeight(), b)) {
                WHY[3]++;
                return false;
            }
        // one to be spared (a villager, a tamed pet, one named: spared) in the room or in the blast's reach (those by
        // the room found once a tick: a throw's plan asks here for many a point)
        long now = level.getGameTime();
        if (op.sparedAt != now) {
            op.sparedAt = now;
            B[4]++;
            op.spared.clear();
            Vec3 mid = AiEntry.midOf(plan.mid[op.room], 0);
            double reach = Math.max(op.hurts, FOUGHT_REACH) + Math.sqrt(plan.size[op.room]) + 2;
            for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(mid, mid).inflate(reach)))
                if (e.isAlive() && AiEntry.spared(e)) op.spared.add(EntityBody.of(e));
        }
        for (acup.gunfeel.host.Body sb : op.spared) {
            net.minecraft.world.entity.LivingEntity e = (net.minecraft.world.entity.LivingEntity) EntityBody.entity(sb);
            boolean in = plan.room(AiEntry.cellOf(e.getX(), e.getY(), e.getZ())) == op.room;
            if (in || e.distanceToSqr(b) < s2 && !AiGrenades.shielded(src, e.getX(), e.getY(), e.getZ(), e.getBbHeight(), b)) {
                WHY[4]++;
                return false;
            }
        }
        B[5]++;
        return true;
    }

    static boolean shielded(VoxelRay.Source src, long slot, Mob m, Vec3 burst) {
        return AiGrenades.shielded(src, BlockPos.getX(slot) + 0.5, BlockPos.getY(slot), BlockPos.getZ(slot) + 0.5, m.getDimensions(Pose.STANDING).height(), burst, false);
    }

    /**
     * Whether this is a grenade thrown into a room before an entry that does this mob no harm where it is: one of the
     * entry, its place beside the way in all behind the wall from where it will burst; another of its side, out of
     * the reach its blast hurts in (op.hurts) or all of it behind blocks where it is (held there: sheltered). It does
     * not run from that one.
     */
    static boolean keeps(ServerLevel level, AiBot bot, int grenade, Vec3 burst, VoxelRay.Source src) {
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
        if (ops == null) return false;
        for (Op<AiBot, Vec3> op : ops.values()) {
            if (op.fragId != grenade) continue;
            int i = op.members.indexOf(bot);
            if (i >= 0) {
                B[6]++;
                return shielded(src, op.places.get(i)[1], bot.mob, burst);
            }
            B[7]++;
            return bot.mob.distanceToSqr(burst) >= op.hurts * op.hurts || AiGrenades.shielded(src, bot.mob.getX(), bot.mob.getY(), bot.mob.getZ(), bot.mob.getBbHeight(), burst);
        }
        return false;
    }
}
