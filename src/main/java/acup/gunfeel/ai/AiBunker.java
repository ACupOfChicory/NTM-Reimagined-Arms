package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;

import acup.gunfeel.ReaimTimes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A bunker's embrasures (stage 6, T8): a slit one block high at head height, in a wall with solid blocks over it and
 * under it, is a window no one goes in by (AiRooms.Window). From in there a foe sees out only along a wedge: as wide
 * as the slit at its outer face and wider by the slit's width for each block of the wall's thickness. A side that knows
 * of a foe in a building with such slits keeps out of their wedges: a cell in one costs a step AVOID times over (AiMover's
 * second cost), so its ways go round by the blind side. Its base of fire, keeping the place under fire, fires at the
 * slit (AiSoldier.suppress). One with a grenade goes up to the wall beside the slit, out of its wedge, steps before it,
 * throws the grenade in through it (one with glue: it bursts where it first hits, in the room) and steps back beside it.
 * Then the fight goes on as before (the way in at the back: AiEntry). One throw a side at a time.
 */
public final class AiBunker {
    /** the server setting: AI soldiers keep out of a bunker's embrasures' fire and throw grenades in through them */
    public static final String KEY = "aiBunker";
    /** off only for the stands' "before" */
    static boolean on = true;
    /** the stands: throws begun, grenades in through a slit, throwers that stepped out and found no throw */
    public static int begun, frags, noThrow;
    /** the stands: throws ended before a grenade: the thrower down, too long going, its way failed, the foe gone from the slit's room */
    public static final int[] lost = new int[4];
    /** the stands: the last throw's place beside the slit and where the thrower was when it ended */
    public static String lastSide = "-", lastBurst = "-";

    /** a slit's wall this thick at most, its wedge this long, half a mob's width the wedge is kept clear of (AiBunkerBase) */
    static final int THICK_MAX = AiBunkerBase.THICK_MAX;
    static final double RANGE = AiBunkerBase.RANGE, MARGIN = AiBunkerBase.MARGIN;
    /** a throw goes this many cells into the room through the slit; the thrower's place so many past its end (AiBunkerBase) */
    static final int DEEP = AiBunkerBase.DEEP, SIDE = AiBunkerBase.SIDE;
    /** a step into a slit's wedge costs this much more; a foe out of sight this long, this far; worked out again this often (AiBunkerBase) */
    static final float AVOID = AiBunkerBase.AVOID;
    static final int KNOWN = AiBunkerBase.KNOWN;
    static final double NEAR = AiBunkerBase.NEAR;
    static final int AGAIN = AiBunkerBase.AGAIN;
    /** before the slit near enough its cell's middle to throw, blocks */
    static final double OUT_NEAR = 0.35;
    /** the thrower has this long to get beside the slit, this long to step out and throw, ticks; tries so many throws */
    static final int GO_MAX = 600, OUT_MAX = 60, OUT_EVERY = 5, OUT_TRIES = 4;
    /** after a throw, the next one of its side this long after at the soonest, ticks */
    static final int NEXT = 200;
    /** a throw: through a wall this thick at least, at a foe lost no longer ago than this (ticks), from no further than
     *  this from the place beside the slit (blocks) */
    static final int THROW_THICK = 2, THROW_KNOWN = 200, THROW_FAR = 32;

    private static final class Op {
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

    private static final int GO = 0, OUT = 1, WAIT = 2, OVER = 3;

    /** a level's: what its sides know of the slits (AiBunkerBase.PerLevelBase, core's) and the throws at them */
    private static final class PerLevel extends AiBunkerBase.PerLevelBase {
        final Map<String, Op> ops = new HashMap<>();
        /** each side's next throw at the soonest */
        final Map<String, Long> next = new HashMap<>();
    }

    /** the level's map (TacticalMap) */
    private static final AiBunkerBase.Staff STAFF = level -> TacticalMap.of((ServerLevel) level);

    private AiBunker() {
    }

    static boolean on() {
        return on && ReaimTimes.flag(KEY, true);
    }

    /**
     * The level-unload stand (LevelLeakStand): every map of the level's state filled, as a fight at a bunker leaves it
     * (a building read, its slit, a soldier's near, a throw under way with a live soldier its thrower), without one; the
     * unload must let it go with the level.
     */
    public static void leakProbe(ServerLevel level) {
        PerLevel l = of(level);
        AiBot bot = AiBots.bots(level).iterator().next();
        long cell = bot.mob.blockPosition().asLong();
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap rooms = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        rooms.put(cell, 0);
        AiRooms.Plan plan = new AiRooms.Plan(new int[] {1}, new long[] {cell}, new AiRooms.Way[0], false, rooms, new byte[1], new long[0], new long[0], new AiRooms.Window[0]);
        AiBunkerBase.Slit slit = new AiBunkerBase.Slit(0.5, 0.5, 0, 2, 1, 2, 1, cell, new long[] {cell}, new acup.gunfeel.Vec3d(0.5, 0, 0.5), 0);
        long tick = level.getGameTime();
        l.plans.put(cell, new Object[] {tick, plan});
        l.slits.put(plan, List.of(slit));
        l.near.put(bot.mob.getId(), new Object[] {tick, List.<Object[]>of(new Object[] {slit, plan, tick, TargetMemory.State.VISIBLE})});
        // a side no soldier is of: none of them ends it before the unload
        l.ops.put("leak_probe", new Op("leak_probe", slit, plan, bot, cell, tick));
        l.next.put("leak_probe", tick);
    }

    public static void forget(ServerLevel level) {
        AiBunkerBase.LEVELS.remove(level);
        AiN09Alike.forget(level);
    }

    private static PerLevel of(ServerLevel level) {
        return (PerLevel) AiBunkerBase.LEVELS.computeIfAbsent(level, k -> new PerLevel());
    }

    private static @Nullable PerLevel known(ServerLevel level) {
        return (PerLevel) AiBunkerBase.LEVELS.get(level);
    }

    private static Vec3 mid(long cell, double up) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + up, BlockPos.getZ(cell) + 0.5);
    }

    // ------------------------------------------------------------------ reading

    /** the embrasures of a building (AiBunkerBase.slits) */
    static List<AiBunkerBase.Slit> slits(CellSource src, AiRooms.Plan plan) {
        return AiBunkerBase.slits(src, plan);
    }

    /** the middle of the slit's outer face, at head height (as AiBunkerBase.Slit.face, the game's vector) */
    static Vec3 face(AiBunkerBase.Slit s) {
        return new Vec3(s.fx(), s.y() + 1.5, s.fz());
    }

    /** the slits of the buildings its foes are in (AiBunkerBase.near): {slit, the plan, the foe's lostTick, its state} */
    private static List<Object[]> near(PerLevel l, ServerLevel level, AiBot bot, long tick) {
        List<Object[]> now = AiBunkerBase.near(STAFF, l, level, bot, tick);
        AiN09Alike a = AiN09Alike.on;
        if (a != null) a.near(AiBunkerReadOld.near(AiBunkerReadOld.of(level), level, bot, tick), now);
        return now;
    }

    // ------------------------------------------------------------------ keeping out of the wedges

    /** AiMover's second cost for it: a step into a wedge of its foes' slits AVOID more; NONE with none (AiBunkerBase.avoid) */
    static PathSearch.Cost avoid(AiBot bot, ServerLevel level, long tick) {
        if (!on()) return PathSearch.Cost.NONE;
        PathSearch.Cost now = AiBunkerBase.avoid(STAFF, of(level), level, bot, tick);
        AiN09Alike a = AiN09Alike.on;
        if (a != null) a.avoid(AiBunkerReadOld.avoid(bot, level, tick), now, bot);
        return now;
    }

    /** how far it looks round for a cell out of the wedges, blocks */
    static final int ASIDE = AiBunkerBase.ASIDE;

    /** the nearest cell out of the wedges it stands in, or MIN_VALUE (AiBunkerBase.aside) */
    static long aside(ServerLevel level, AiBot bot, long tick) {
        if (!on()) return Long.MIN_VALUE;
        long now = AiBunkerBase.aside(STAFF, of(level), level, bot, tick);
        AiN09Alike a = AiN09Alike.on;
        if (a != null) a.aside(AiBunkerReadOld.aside(level, bot, tick), now);
        return now;
    }

    /** whether the mob stands in a wedge of a slit its side's foes are behind (the stands; AiBunkerBase.inWedge) */
    static boolean inWedge(ServerLevel level, AiBot bot, long tick) {
        boolean now = AiBunkerBase.inWedge(STAFF, of(level), level, bot, tick);
        AiN09Alike a = AiN09Alike.on;
        if (a != null) a.inWedge(AiBunkerReadOld.inWedge(level, bot, tick), now);
        return now;
    }

    /** where its burst at a foe gone out of sight goes: a slit's face, or null (AiBunkerBase.slitFor) */
    static @Nullable Vec3 slitFor(ServerLevel level, AiBot bot, TargetMemory.Contact c, long tick) {
        if (!on()) return null;
        Vec3 now = AiBunkerBase.slitFor(STAFF, of(level), level, bot, c, tick, Vec3::new);
        AiN09Alike a = AiN09Alike.on;
        if (a != null) a.slitFor(AiBunkerReadOld.slitFor(level, bot, c, tick), now);
        return now;
    }

    // ------------------------------------------------------------------ the throw

    /**
     * A soldier, this tick: whether it is its side's thrower at a slit (it goes, throws, steps back; nothing else). The
     * one of its squad with a grenade nearest a slit of its foe's building begins a throw, one a side at a time.
     */
    static boolean step(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (!on()) return false;
        PerLevel l = of(level);
        String team = AiSquads.team(bot);
        Op op = l.ops.get(team);
        if (op != null && op.phase != OVER && !AiSquads.live(op.thrower)) {
            lost[0]++;
            lastSide = where(op);
        }
        if (op != null && op.phase != OVER && AiSquads.live(op.thrower) && !op.team.equals(AiSquads.team(op.thrower))) end(l, op, tick);
        if (op != null && (op.phase == OVER || !AiSquads.live(op.thrower))) {
            l.ops.remove(team);
            op = null;
        }
        if (op == null) {
            if (tick < l.next.getOrDefault(team, Long.MIN_VALUE) || (tick + bot.mob.getId()) % 10 != 0) return false;
            op = begin(l, bot, level, team, tick);
            if (op == null) return false;
        }
        if (op.thrower != bot) return false;
        try {
            return advance(l, op, s, bot, level, tick);
        } catch (RuntimeException e) {
            AiRooms.fault("a throw at a slit", op.slit.front(), e);
            end(l, op, tick);
            return false;
        }
    }

    private static @Nullable Op begin(PerLevel l, AiBot bot, ServerLevel level, String team, long tick) {
        if (!AiGrenades.on || bot.grenades <= 0 || AiWater.swims(bot.mob) || !AiSquads.mayMove(bot) || AiMedic.waits(bot) || bot.confidence.fallsBack(tick)
                || AiCrossing.of(bot) != null) return null;
        List<Object[]> near = new ArrayList<>();
        // a grenade only through a bunker's slit (a wall THROW_THICK thick at least: an open window of a house is none) at
        // a foe known lately
        for (Object[] o : near(l, level, bot, tick)) {
            boolean seen = o[3] == TargetMemory.State.VISIBLE || o[3] == TargetMemory.State.GLIMPSED;
            if (((AiBunkerBase.Slit) o[0]).thick() >= THROW_THICK && (seen || tick - (long) o[2] <= THROW_KNOWN)) near.add(o);
        }
        if (near.isEmpty()) return null;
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
        if (slit == null || plan == null || best > THROW_FAR * THROW_FAR) return null;
        // the one of its squad with a grenade nearest that place throws
        AiSquads.Squad sq = AiSquads.of(bot);
        if (sq != null)
            for (AiBot b : sq.bots)
                if (b != bot && AiSquads.live(b) && b.grenades > 0 && b.mob.distanceToSqr(mid(side, 0)) < best) return null;
        begun++;
        Op op = new Op(team, slit, plan, bot, side, tick);
        l.ops.put(team, op);
        if (bot.brain instanceof AiSoldier so) so.note(bot, tick, "to the wall beside a slit, out of its fire, to throw a grenade in");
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

    private static String where(Op op) {
        return String.format(java.util.Locale.ROOT, "side %d %d %d, the thrower at %.1f %.1f %.1f", BlockPos.getX(op.side), BlockPos.getY(op.side), BlockPos.getZ(op.side),
                op.thrower.mob.getX(), op.thrower.mob.getY(), op.thrower.mob.getZ());
    }

    private static void end(PerLevel l, Op op, long tick) {
        op.phase = OVER;
        l.ops.remove(op.team);
        l.next.put(op.team, tick + NEXT);
    }

    private static void phase(Op op, int phase, long tick) {
        op.phase = phase;
        op.phaseAt = tick;
    }

    private static boolean advance(PerLevel l, Op op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        AiBunkerBase.Slit sl = op.slit;
        Vec3 face = face(sl);
        // the foe gone from the slit's room (or forgotten): no throw
        if (op.phase == GO || op.phase == OUT) {
            boolean still = false;
            // by its place: the building is read again now and then, its slits made anew
            for (Object[] o : near(l, level, bot, tick)) if (((AiBunkerBase.Slit) o[0]).front() == sl.front()) still = true;
            if (!still) {
                lost[3]++;
                end(l, op, tick);
                return false;
            }
        }
        switch (op.phase) {
            case GO -> {
                if (tick - op.phaseAt > GO_MAX || bot.mover.goalIs(op.side) && bot.mover.failed()) {
                    lost[tick - op.phaseAt > GO_MAX ? 1 : 2]++;
                    lastSide = where(op);
                    end(l, op, tick);
                    return false;
                }
                s.moveFiring(bot, op.side, AiSoldier.RUN, face, tick, "to the wall beside a slit, out of its fire", AiThoughts.Why.BUNKER);
                if (!bot.mover.goalIs(op.side) || !bot.mover.arrived()) return true;
                // at the wall: the throw from before the slit worked out here, out of its fire; none, again a little later
                if ((tick - op.phaseAt) % OUT_EVERY != 0 || !AiGrenades.mayPlan(level, tick)) return true;
                Mob m = bot.mob;
                VoxelRay.Source src = AiBots.voxels(level);
                Vec3 out = mid(sl.front(), 0);
                op.ready = AiGrenades.planStick(level, out.x, out.y + m.getEyeHeight(), out.z, new Vec3(sl.aim().x(), sl.aim().y(), sl.aim().z()), at -> safe(op, level, src, m, at));
                if (op.ready == null) {
                    if (++op.tries >= OUT_TRIES) {
                        noThrow++;
                        end(l, op, tick);
                        return false;
                    }
                    return true;
                }
                phase(op, OUT, tick);
                return true;
            }
            case OUT -> {
                if (tick - op.phaseAt > OUT_MAX || bot.gunner.reloading() || bot.mover.goalIs(sl.front()) && bot.mover.failed()) {
                    noThrow++;
                    end(l, op, tick);
                    return false;
                }
                s.moveFiring(bot, sl.front(), AiSoldier.RUN, face, tick, "steps out before the slit to throw a grenade in", AiThoughts.Why.BUNKER, OUT_NEAR * 0.5);
                // thrown the moment it is there (near enough the cell's middle for the throw worked out from it)
                Vec3 out = mid(sl.front(), 0);
                double dx = bot.mob.getX() - out.x, dz = bot.mob.getZ() - out.z;
                if (dx * dx + dz * dz > OUT_NEAR * OUT_NEAR || op.ready == null) return true;
                // its own there now as when it was worked out: none come near the burst since (going in at the back)
                VoxelRay.Source vs = AiBots.voxels(level);
                if (!safe(op, level, vs, bot.mob, op.ready.burst())) {
                    noThrow++;
                    end(l, op, tick);
                    return false;
                }
                // the hand put before the slit, on its middle line (a slit is a block wide: from the hand a quarter block to
                // the right, as a grenade leaves it, the stick hits its side and bursts in it, at the wall), turned from
                // there to the burst worked out
                Vec3 b = op.ready.burst(), f = face(sl);
                double ax = sl.aim().x() - f.x, az = sl.aim().z() - f.z, al = Math.sqrt(ax * ax + az * az);
                ax /= al;
                az /= al;
                double along = (bot.mob.getX() - out.x) * ax + (bot.mob.getZ() - out.z) * az;
                double hx = out.x + ax * along, hz = out.z + az * along;
                float yaw = (float) Math.toDegrees(Math.atan2(b.z - hz, b.x - hx)) - 90F;
                AiGrenades.Throw t = new AiGrenades.Throw(yaw, op.ready.pitch(), b, op.ready.share());
                Entity thrown = s.threwInto(bot, level, t, EnumGrenadeFilling.HE, tick);
                thrown.setPos(hx, thrown.getY(), hz);
                thrown.setOldPosAndRot();
                op.fragId = thrown.getId();
                frags++;
                phase(op, WAIT, tick);
                return true;
            }
            case WAIT -> {
                Entity g = level.getEntity(op.fragId);
                if (g != null && !g.isRemoved()) op.at = g.position();
                if (g == null || g.isRemoved() || tick - op.phaseAt > AiGrenades.FUSE + 10) {
                    lastBurst = String.format(java.util.Locale.ROOT, "planned %.1f %.1f %.1f, last seen %s", op.ready.burst().x, op.ready.burst().y, op.ready.burst().z,
                            op.at == null ? "-" : String.format(java.util.Locale.ROOT, "%.1f %.1f %.1f", op.at.x, op.at.y, op.at.z));
                    end(l, op, tick);
                    return false;
                }
                s.moveFiring(bot, op.side, AiSoldier.RUN, face, tick, "back beside the slit, its grenade in", AiThoughts.Why.BUNKER);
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
    private static boolean safe(Op op, ServerLevel level, VoxelRay.Source src, Mob thrower, Vec3 b) {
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

    private static boolean shielded(VoxelRay.Source src, long cell, Mob m, Vec3 burst) {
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
                && !inWedge(level, bot, level.getGameTime());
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
