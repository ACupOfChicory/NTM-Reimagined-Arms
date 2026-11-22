package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * N09b's check, gone with its cleanup: AiBunker's throws as they were before N09b, word for word but for the lines
 * marked "alike": its soldier's doings (moveFiring, note, threwInto) and the grenade put on the slit's line written to a
 * journal, not done; the grenade the one core's step threw; core's answer to mayPlan (it takes the tick's one); near
 * through core's (N09a's, checked). Its own throws per level and stands' counts, called right after core's at each of
 * AiBunker's facades (AiN09bAlike compares). AiGrenades.planStick runs twice (its time: the bench's only).
 */
final class AiBunkerThrowOld {
    static final double OUT_NEAR = 0.35;
    static final int GO_MAX = 600, OUT_MAX = 60, OUT_EVERY = 5, OUT_TRIES = 4;
    static final int NEXT = 200;
    static final int THROW_THICK = 2, THROW_KNOWN = 200, THROW_FAR = 32;
    static int begun, frags, noThrow;
    static final int[] lost = new int[4];
    static String lastSide = "-", lastBurst = "-";

    static final String[] NAMES = {"down", "team", "next_wait", "other", "fault", "cannot", "none_near", "far", "mate_nearer", "begun", "foe_gone", "go_long", "way_failed", "going", "not_every", "plan_taken", "tries_out", "no_throw_yet", "ready", "out_long", "reloading", "out_failed", "stepping_out", "unsafe", "thrown", "burst", "waiting"};
    static final int DOWN = 0, TEAM = 1, NEXT_WAIT = 2, OTHER = 3, FAULT = 4, CANNOT = 5, NONE_NEAR = 6, FAR = 7, MATE_NEARER = 8, BEGUN = 9, FOE_GONE = 10, GO_LONG = 11, WAY_FAILED = 12, GOING = 13, NOT_EVERY = 14, PLAN_TAKEN = 15, TRIES_OUT = 16, NO_THROW_YET = 17, READY = 18, OUT_LONG = 19, RELOADING = 20, OUT_FAILED = 21, STEPPING_OUT = 22, UNSAFE = 23, THROWN = 24, BURST = 25, WAITING = 26;
    /** the branches taken (alike) */
    static final long[] br = new long[NAMES.length];

    static List<String> J() {
        return AiN09bAlike.on.old;
    }

    static final class Op {
        final String team;
        final AiBunkerBase.Slit slit;
        final AiRooms.Plan plan;
        final AiBot thrower;
        final long side;
        int phase = GO, tries, fragId = -1;
        long phaseAt;
        /** the throw from before the slit, worked out at the wall beside it: out, throw, back */
        AiGrenades.@Nullable Throw ready;
        @Nullable Vec3 at;

        Op(String team, AiBunkerBase.Slit slit, AiRooms.Plan plan, AiBot thrower, long side, long tick) {
            this.team = team;
            this.slit = slit;
            this.plan = plan;
            this.thrower = thrower;
            this.side = side;
            this.phaseAt = tick;
        }
    }

    static final int GO = 0, OUT = 1, WAIT = 2, OVER = 3;

    static final class PerLevel {
        final Map<String, Op> ops = new HashMap<>();
        final Map<String, Long> next = new HashMap<>();
    }

    static final Map<ServerLevel, PerLevel> LEVELS = new WeakHashMap<>();

    static PerLevel of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, k -> new PerLevel());
    }

    static @Nullable PerLevel known(ServerLevel level) {
        return LEVELS.get(level);
    }

    private static Vec3 mid(long cell, double up) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + up, BlockPos.getZ(cell) + 0.5);
    }

    private AiBunkerThrowOld() {
    }

    // ------------------------------------------------------------------ the throw

    /**
     * A soldier, this tick: whether it is its side's thrower at a slit (it goes, throws, steps back; nothing else). The
     * one of its squad with a grenade nearest a slit of its foe's building begins a throw, one a side at a time.
     */
    static boolean step(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        PerLevel l = of(level); // alike: on() checked by the facade
        String team = AiSquads.team(bot);
        Op op = l.ops.get(team);
        if (op != null && op.phase != OVER && !AiSquads.live(op.thrower)) {
            lost[0]++;
            lastSide = where(op);
            br[DOWN]++; // alike: branch count
        }
        if (op != null && op.phase != OVER && AiSquads.live(op.thrower) && !op.team.equals(AiSquads.team(op.thrower))) { end(l, op, tick); br[TEAM]++; } // alike: branch count
        if (op != null && (op.phase == OVER || !AiSquads.live(op.thrower))) {
            l.ops.remove(team);
            op = null;
        }
        if (op == null) {
            if (tick < l.next.getOrDefault(team, Long.MIN_VALUE)) br[NEXT_WAIT]++; // alike: branch count
            if (tick < l.next.getOrDefault(team, Long.MIN_VALUE) || (tick + bot.mob.getId()) % 10 != 0) return false;
            op = begin(l, bot, level, team, tick);
            if (op == null) return false;
        }
        if (op.thrower != bot) { br[OTHER]++; return false; } // alike: branch count
        try {
            return advance(l, op, s, bot, level, tick);
        } catch (RuntimeException e) {
            AiRooms.fault("a throw at a slit", op.slit.front(), e);
            br[FAULT]++; // alike: branch count
            end(l, op, tick);
            return false;
        }
    }

    static @Nullable Op begin(PerLevel l, AiBot bot, ServerLevel level, String team, long tick) {
        if (!AiGrenades.on || bot.grenades <= 0 || AiWater.swims(bot.mob) || !AiSquads.mayMove(bot) || AiMedic.waits(bot) || bot.confidence.fallsBack(tick)
                || AiCrossing.of(bot) != null) { br[CANNOT]++; return null; } // alike: branch count
        List<Object[]> near = new ArrayList<>();
        // a grenade only through a bunker's slit (a wall THROW_THICK thick at least: an open window of a house is none) at
        // a foe known lately
        for (Object[] o : AiBunker.near(AiBunkerBase.of(level), level, bot, tick) /* alike: core's near, N09a's */) {
            boolean seen = o[3] == TargetMemory.State.VISIBLE || o[3] == TargetMemory.State.GLIMPSED;
            if (((AiBunkerBase.Slit) o[0]).thick() >= THROW_THICK && (seen || tick - (long) o[2] <= THROW_KNOWN)) near.add(o);
        }
        if (near.isEmpty()) { br[NONE_NEAR]++; return null; } // alike: branch count
        // the slit with a place beside it nearest it
        AiBunkerBase.Slit slit = null;
        AiRooms.Plan plan = null;
        long side = Long.MIN_VALUE;
        double best = Double.MAX_VALUE;
        for (Object[] o : near) {
            AiBunkerBase.Slit sl = (AiBunkerBase.Slit) o[0];
            for (long c : sl.sides()) {
                double d = bot.mob.distanceToSqr(mid(c, 0));
                if (d < best) {
                    best = d;
                    slit = sl;
                    plan = (AiRooms.Plan) o[1];
                    side = c;
                }
            }
        }
        if (slit == null || plan == null || best > THROW_FAR * THROW_FAR) { br[FAR]++; return null; } // alike: branch count
        // the one of its squad with a grenade nearest that place throws
        AiSquads.Squad sq = AiSquads.of(bot);
        if (sq != null)
            for (AiBot b : sq.bots)
                if (b != bot && AiSquads.live(b) && b.grenades > 0 && b.mob.distanceToSqr(mid(side, 0)) < best) { br[MATE_NEARER]++; return null; } // alike: branch count
        begun++;
        br[BEGUN]++; // alike: branch count
        Op op = new Op(team, slit, plan, bot, side, tick);
        l.ops.put(team, op);
        if (bot.brain instanceof AiSoldier so) J().add(AiN09bAlike.note(bot, tick, "to the wall beside a slit, out of its fire, to throw a grenade in")); // alike: journal
        return op;
    }

    /** whether it is a thrower at a slit now (the stands) */
    static boolean throwing(AiBot bot) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return false;
        PerLevel l = known(level);
        if (l == null) return false;
        for (Op op : l.ops.values()) if (op.thrower == bot && op.phase != OVER) return true;
        return false;
    }

    static String where(Op op) {
        return String.format(java.util.Locale.ROOT, "side %d %d %d, the thrower at %.1f %.1f %.1f", BlockPos.getX(op.side), BlockPos.getY(op.side), BlockPos.getZ(op.side),
                op.thrower.mob.getX(), op.thrower.mob.getY(), op.thrower.mob.getZ());
    }

    static void end(PerLevel l, Op op, long tick) {
        op.phase = OVER;
        l.ops.remove(op.team);
        l.next.put(op.team, tick + NEXT);
    }

    static void phase(Op op, int phase, long tick) {
        op.phase = phase;
        op.phaseAt = tick;
    }

    static boolean advance(PerLevel l, Op op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        AiBunkerBase.Slit sl = op.slit;
        Vec3 face = AiBunker.face(sl);
        // the foe gone from the slit's room (or forgotten): no throw
        if (op.phase == GO || op.phase == OUT) {
            boolean still = false;
            // by its place: the building is read again now and then, its slits made anew
            for (Object[] o : AiBunker.near(AiBunkerBase.of(level), level, bot, tick) /* alike: core's near, N09a's */) if (((AiBunkerBase.Slit) o[0]).front() == sl.front()) still = true;
            if (!still) {
                lost[3]++;
                br[FOE_GONE]++; // alike: branch count
                end(l, op, tick);
                return false;
            }
        }
        switch (op.phase) {
            case GO -> {
                if (tick - op.phaseAt > GO_MAX || bot.mover.goalIs(op.side) && bot.mover.failed()) {
                    lost[tick - op.phaseAt > GO_MAX ? 1 : 2]++;
                    if (tick - op.phaseAt > GO_MAX) br[GO_LONG]++; else br[WAY_FAILED]++; // alike: branch count
                    lastSide = where(op);
                    end(l, op, tick);
                    return false;
                }
                J().add(AiN09bAlike.move(bot, op.side, AiSoldier.RUN, face, tick, "to the wall beside a slit, out of its fire", 0.6)); // alike: journal
                if (!bot.mover.goalIs(op.side) || !bot.mover.arrived()) { br[GOING]++; return true; } // alike: branch count
                // at the wall: the throw from before the slit worked out here, out of its fire; none, again a little later
                if ((tick - op.phaseAt) % OUT_EVERY != 0) br[NOT_EVERY]++; // alike: branch count
                else if (!AiN09bAlike.on.planFree()) br[PLAN_TAKEN]++; // alike: branch count
                if ((tick - op.phaseAt) % OUT_EVERY != 0 || !AiN09bAlike.on.mayPlan()) return true; // alike: core's mayPlan, asked first
                Mob m = bot.mob;
                VoxelRay.Source src = AiBots.voxels(level);
                Vec3 out = mid(sl.front(), 0);
                op.ready = AiGrenades.planStick(level, out.x, out.y + m.getEyeHeight(), out.z, new Vec3(sl.aim().x(), sl.aim().y(), sl.aim().z()), at -> safe(op, level, src, m, at));
                if (op.ready == null) {
                    if (++op.tries >= OUT_TRIES) {
                        br[TRIES_OUT]++; // alike: branch count
                        noThrow++;
                        end(l, op, tick);
                        return false;
                    }
                    br[NO_THROW_YET]++; // alike: branch count
                    return true;
                }
                br[READY]++; // alike: branch count
                phase(op, OUT, tick);
                return true;
            }
            case OUT -> {
                if (tick - op.phaseAt > OUT_MAX || bot.gunner.reloading() || bot.mover.goalIs(sl.front()) && bot.mover.failed()) {
                    if (tick - op.phaseAt > OUT_MAX) br[OUT_LONG]++; else if (bot.gunner.reloading()) br[RELOADING]++; else br[OUT_FAILED]++; // alike: branch count
                    noThrow++;
                    end(l, op, tick);
                    return false;
                }
                J().add(AiN09bAlike.move(bot, sl.front(), AiSoldier.RUN, face, tick, "steps out before the slit to throw a grenade in", OUT_NEAR * 0.5)); // alike: journal
                // thrown the moment it is there (near enough the cell's middle for the throw worked out from it)
                Vec3 out = mid(sl.front(), 0);
                double dx = bot.mob.getX() - out.x, dz = bot.mob.getZ() - out.z;
                if (dx * dx + dz * dz > OUT_NEAR * OUT_NEAR || op.ready == null) { br[STEPPING_OUT]++; return true; } // alike: branch count
                // its own there now as when it was worked out: none come near the burst since (going in at the back)
                VoxelRay.Source vs = AiBots.voxels(level);
                if (!safe(op, level, vs, bot.mob, op.ready.burst())) {
                    br[UNSAFE]++; // alike: branch count
                    noThrow++;
                    end(l, op, tick);
                    return false;
                }
                // the hand put before the slit, on its middle line (a slit is a block wide: from the hand a quarter block to
                // the right, as a grenade leaves it, the stick hits its side and bursts in it, at the wall), turned from
                // there to the burst worked out
                Vec3 b = op.ready.burst(), f = AiBunker.face(sl);
                double ax = sl.aim().x() - f.x, az = sl.aim().z() - f.z, al = Math.sqrt(ax * ax + az * az);
                ax /= al;
                az /= al;
                double along = (bot.mob.getX() - out.x) * ax + (bot.mob.getZ() - out.z) * az;
                double hx = out.x + ax * along, hz = out.z + az * along;
                float yaw = (float) Math.toDegrees(Math.atan2(b.z - hz, b.x - hx)) - 90F;
                AiGrenades.Throw t = new AiGrenades.Throw(yaw, op.ready.pitch(), b, op.ready.share());
                J().add(AiN09bAlike.threw(bot, t.yaw(), t.pitch(), t.burst(), t.share(), tick)); // alike: journal
                Entity thrown = EntityBody.entity(AiN09bAlike.on.thrown); // alike: the grenade core's step threw
                J().add(AiN09bAlike.place(EntityBody.of(thrown), hx, thrown.getY(), hz)); // alike: journal
                J().add(AiN09bAlike.oldPos(EntityBody.of(thrown))); // alike: journal
                op.fragId = thrown.getId();
                frags++;
                br[THROWN]++; // alike: branch count
                phase(op, WAIT, tick);
                return true;
            }
            case WAIT -> {
                Entity g = level.getEntity(op.fragId);
                if (g != null && !g.isRemoved()) op.at = g.position();
                if (g == null || g.isRemoved() || tick - op.phaseAt > AiGrenades.FUSE + 10) {
                    lastBurst = String.format(java.util.Locale.ROOT, "planned %.1f %.1f %.1f, last seen %s", op.ready.burst().x, op.ready.burst().y, op.ready.burst().z,
                            op.at == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", op.at.x, op.at.y, op.at.z));
                    br[BURST]++; // alike: branch count
                    end(l, op, tick);
                    return false;
                }
                J().add(AiN09bAlike.move(bot, op.side, AiSoldier.RUN, face, tick, "back beside the slit, its grenade in", 0.6)); // alike: journal
                br[WAITING]++; // alike: branch count
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /**
     * Whether a burst here harms none of the thrower's own: in the bunker's room; the thrower back at its place beside
     * the slit, all of it behind the wall from there; any other of its side out of the reach its blast hurts in
     * (AiEntry.HE_HURTS) or behind blocks (and held there till the burst: holds).
     */
    static boolean safe(Op op, ServerLevel level, VoxelRay.Source src, Mob thrower, Vec3 b) {
        if (op.plan.room(BlockPos.asLong(Mth.floor(b.x), op.slit.y(), Mth.floor(b.z))) == AiRooms.OUTSIDE) return false;
        if (!shielded(src, op.side, thrower, b)) return false;
        double s2 = AiEntry.HE_HURTS * AiEntry.HE_HURTS;
        for (AiBot o : AiBots.bots(level)) {
            if (o.mob == thrower || !o.mob.isAlive() || !AiTeams.own(thrower, o.mob)) continue;
            if (o.mob.distanceToSqr(b) < s2 && !AiGrenades.shielded(src, o.mob.getX(), o.mob.getY(), o.mob.getZ(), o.mob.getBbHeight(), b)) return false;
        }
        for (Player p : level.players())
            if (!p.isSpectator() && p.isAlive() && AiTeams.own(thrower, p) && p.distanceToSqr(b) < s2
                    && !AiGrenades.shielded(src, p.getX(), p.getY(), p.getZ(), p.getBbHeight(), b)) return false;
        return true;
    }

    static boolean shielded(VoxelRay.Source src, long cell, Mob m, Vec3 burst) {
        return AiGrenades.shielded(src, BlockPos.getX(cell) + 0.5, BlockPos.getY(cell), BlockPos.getZ(cell) + 0.5, m.getDimensions(Pose.STANDING).height(), burst, false);
    }

    /**
     * Another of the side of a thrower at a slit whose grenade is in, not burst yet (not the thrower, nor one of an
     * entry or a way down a shaft going on): in the reach its blast hurts in, all of it behind blocks from the burst
     * where it stands, in no slit's wedge (there it steps aside: aside). It stays there till the burst, as by an
     * entry's grenade (AiEntry.holds); in the open there it runs (keeps, AiSoldier.dodge).
     */
    static boolean holds(AiBot bot, ServerLevel level) {
        PerLevel l = known(level);
        if (l == null || l.ops.isEmpty()) return false;
        Op op = l.ops.get(AiSquads.team(bot));
        if (op == null || op.phase != WAIT || op.thrower == bot || AiEntry.going(bot, level) || AiHatch.going(bot)) return false;
        Entity g = level.getEntity(op.fragId);
        if (g == null || g.isRemoved()) return false;
        Vec3 b = AiGrenades.predicted(level, g);
        if (b == null && op.ready != null) b = op.ready.burst();
        if (b == null) return false;
        Mob m = bot.mob;
        return m.distanceToSqr(b) < AiEntry.HE_HURTS * AiEntry.HE_HURTS && AiGrenades.shielded(AiBots.voxels(level), m.getX(), m.getY(), m.getZ(), m.getBbHeight(), b)
                && !AiBunker.inWedge(level, bot, level.getGameTime()); // alike: core's inWedge (N09a)
    }

    /** whether this is its side's grenade in through a slit and it the thrower (back beside the slit) or out of its harm: it does not run */
    static boolean keeps(ServerLevel level, AiBot bot, int grenade, Vec3 burst, VoxelRay.Source src) {
        PerLevel l = known(level);
        if (l == null) return false;
        for (Op op : l.ops.values()) {
            if (op.fragId != grenade) continue;
            if (op.thrower == bot) return bot.mob.distanceToSqr(mid(op.side, 0)) < 0.5 && shielded(src, op.side, bot.mob, burst);
            return bot.mob.distanceToSqr(burst) >= AiEntry.HE_HURTS * AiEntry.HE_HURTS
                    || AiGrenades.shielded(src, bot.mob.getX(), bot.mob.getY(), bot.mob.getZ(), bot.mob.getBbHeight(), burst);
        }
        return false;
    }
}
