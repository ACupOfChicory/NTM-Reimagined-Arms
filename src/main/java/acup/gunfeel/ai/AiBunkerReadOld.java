package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * N09a's check, gone with its cleanup: AiBunker's reading as it was before N09a, word for word but for the lines marked
 * "alike" (branch counts; the on() guards, which the facades check before either), its own cache per level, called at
 * the same points as core's (AiBunker's facades) so the two caches go in step.
 */
final class AiBunkerReadOld {
    static final int KNOWN = 1200;
    static final double NEAR = 64;
    static final int AGAIN = 20;
    static final float AVOID = 9F;

    static final int PLAN_KEPT = 0, PLAN_SAME = 1, PLAN_READ = 2, PLAN_FAULT = 3, NEAR_KEPT = 4, NEAR_ANEW = 5, TOO_LONG = 6, FAR = 7, NO_PLAN = 8, OUTSIDE = 9, OTHER_ROOM = 10, TWICE = 11, ASIDE_OUT = 12, ASIDE_NONE = 13, ASIDE_FOUND = 14, SLIT_NONE = 15, SLIT_FOUND = 16;
    static final String[] NAMES = {"plan_kept", "plan_same", "plan_read", "plan_fault", "near_kept", "near_anew", "too_long", "far", "no_plan", "outside", "other_room", "twice", "aside_out", "aside_none", "aside_found", "slit_none", "slit_found"};
    static final long[] b = new long[NAMES.length];

    static final class PerLevel {
        final Map<AiRooms.Plan, List<AiBunkerBase.Slit>> slits = new WeakHashMap<>();
        final Map<Long, Object[]> plans = new HashMap<>();
        final Map<Integer, Object[]> near = new HashMap<>();
    }

    static final Map<ServerLevel, PerLevel> LEVELS = new WeakHashMap<>();

    static PerLevel of(ServerLevel level) {
        return LEVELS.computeIfAbsent(level, k -> new PerLevel());
    }

    private AiBunkerReadOld() {
    }

    /** the building the cell is in (read again every AGAIN ticks at most), or null */
    static AiRooms.@Nullable Plan plan(PerLevel l, CellSource src, long cell, long tick) {
        Object[] p = l.plans.get(cell);
        if (p != null && tick - (long) p[0] < AGAIN * 5) { b[PLAN_KEPT]++; return (AiRooms.Plan) p[1]; } // alike: branch count
        if (l.plans.size() > 256) l.plans.values().removeIf(o -> tick - (long) o[0] >= AGAIN * 5);
        // a building read lately for another cell of it: the same one (a foe walking about in it is no new reading)
        for (Object[] o : l.plans.values())
            if (tick - (long) o[0] < AGAIN * 5 && o[1] instanceof AiRooms.Plan known && known.room(cell) != AiRooms.OUTSIDE) {
                l.plans.put(cell, new Object[] {o[0], known});
                b[PLAN_SAME]++; // alike: branch count
                return known;
            }
        AiRooms.Plan plan;
        try {
            plan = AiRooms.of(src, cell);
            b[PLAN_READ]++; // alike: branch count
        } catch (RuntimeException e) {
            AiRooms.fault("reading a bunker", cell, e);
            b[PLAN_FAULT]++; // alike: branch count
            plan = null;
        }
        l.plans.put(cell, new Object[] {tick, plan});
        return plan;
    }

    static List<AiBunkerBase.Slit> slitsOf(PerLevel l, CellSource src, AiRooms.Plan plan) {
        return l.slits.computeIfAbsent(plan, p -> AiBunker.slits(src, p));
    }

    /** where a contact is (in sight) or was (lost a while ago), as a cell; MIN_VALUE: too long ago */
    static long where(TargetMemory.Contact c, long tick) {
        boolean seen = c.state == TargetMemory.State.VISIBLE || c.state == TargetMemory.State.GLIMPSED;
        if (!seen && tick - c.lostTick > KNOWN) return Long.MIN_VALUE;
        double x = seen ? c.x : c.lostX, y = seen ? c.y : c.lostY, z = seen ? c.z : c.lostZ;
        return BlockPos.asLong(Mth.floor(x), Mth.floor(y + 0.2), Mth.floor(z));
    }

    /** the slits of the buildings its foes are in (known lately, near): {slit, the plan} */
    @SuppressWarnings("unchecked")
    static List<Object[]> near(PerLevel l, ServerLevel level, AiBot bot, long tick) {
        Object[] got = l.near.get(bot.mob.getId());
        if (got != null && tick - (long) got[0] < AGAIN) { b[NEAR_KEPT]++; return (List<Object[]>) got[1]; } // alike: branch count
        b[NEAR_ANEW]++; // alike: branch count
        if (l.near.size() > 512) l.near.values().removeIf(o -> tick - (long) o[0] >= AGAIN);
        List<Object[]> out = new ArrayList<>();
        CellSource src = TacticalMap.of(level);
        java.util.Set<AiBunkerBase.Slit> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (TargetMemory.Contact c : bot.memory.contacts()) {
            long cell = where(c, tick);
            if (cell == Long.MIN_VALUE) b[TOO_LONG]++; // alike: branch count
            else if (bot.mob.distanceToSqr(BlockPos.getX(cell), BlockPos.getY(cell), BlockPos.getZ(cell)) > NEAR * NEAR) b[FAR]++; // alike: branch count
            if (cell == Long.MIN_VALUE || bot.mob.distanceToSqr(BlockPos.getX(cell), BlockPos.getY(cell), BlockPos.getZ(cell)) > NEAR * NEAR) continue;
            AiRooms.Plan plan = plan(l, src, cell, tick);
            if (plan == null) { b[NO_PLAN]++; continue; } // alike: branch count
            int room = plan.room(cell);
            if (room == AiRooms.OUTSIDE) { b[OUTSIDE]++; continue; } // alike: branch count
            // the slits of the room the foe is in: another room's fire is not its
            for (AiBunkerBase.Slit s : slitsOf(l, src, plan)) {
                if (s.room() != room) b[OTHER_ROOM]++; // alike: branch count
                else if (seen.contains(s)) b[TWICE]++; // alike: branch count
                if (s.room() == room && seen.add(s)) out.add(new Object[] {s, plan, c.lostTick, c.state});
            }
        }
        l.near.put(bot.mob.getId(), new Object[] {tick, out});
        return out;
    }

    // ------------------------------------------------------------------ keeping out of the wedges

    /** AiMover's second cost for it: a step into a wedge of its foes' slits AVOID more; NONE with none */
    static PathSearch.Cost avoid(AiBot bot, ServerLevel level, long tick) {
        List<Object[]> near = near(of(level), level, bot, tick);
        if (near.isEmpty()) return PathSearch.Cost.NONE;
        AiBunkerBase.Slit[] s = new AiBunkerBase.Slit[near.size()];
        for (int i = 0; i < s.length; i++) s[i] = (AiBunkerBase.Slit) near.get(i)[0];
        return (x, y, z) -> {
            for (AiBunkerBase.Slit o : s) if (o.sees(x + 0.5, y, z + 0.5)) return AVOID;
            return 0F;
        };
    }

    /** how far it looks round for a cell out of the wedges, blocks */
    static final int ASIDE = 12;

    /**
     * With no cover, standing in a wedge of a slit its foes are behind: the nearest cell out of all of them it can stand
     * on (about its height, within ASIDE), or MIN_VALUE (out of them already, or none).
     */
    static long aside(ServerLevel level, AiBot bot, long tick) {
        List<Object[]> near = near(of(level), level, bot, tick);
        if (near.isEmpty()) return Long.MIN_VALUE;
        Mob m = bot.mob;
        boolean in = false;
        for (Object[] o : near) if (((AiBunkerBase.Slit) o[0]).sees(m.getX(), m.getY(), m.getZ())) in = true;
        if (!in) { b[ASIDE_OUT]++; return Long.MIN_VALUE; } // alike: branch count
        CellSource src = TacticalMap.of(level);
        int bx = Mth.floor(m.getX()), by = Mth.floor(m.getY()), bz = Mth.floor(m.getZ());
        long best = Long.MIN_VALUE;
        double bd = Double.MAX_VALUE;
        for (int dx = -ASIDE; dx <= ASIDE; dx++)
            for (int dz = -ASIDE; dz <= ASIDE; dz++) {
                double d = dx * dx + dz * dz;
                if (d >= bd || d > ASIDE * ASIDE) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    int x = bx + dx, y = by + dy, z = bz + dz;
                    if (!AiBunkerBase.stands(src, x, y, z)) continue;
                    boolean seen = false;
                    for (Object[] o : near) if (((AiBunkerBase.Slit) o[0]).sees(x + 0.5, y, z + 0.5)) seen = true;
                    if (seen) continue;
                    bd = d;
                    best = BlockPos.asLong(x, y, z);
                    break;
                }
            }
        b[best == Long.MIN_VALUE ? ASIDE_NONE : ASIDE_FOUND]++; // alike: branch count
        return best;
    }

    /** whether the mob stands in a wedge of a slit its side's foes are behind (the stands) */
    static boolean inWedge(ServerLevel level, AiBot bot, long tick) {
        for (Object[] o : near(of(level), level, bot, tick)) if (((AiBunkerBase.Slit) o[0]).sees(bot.mob.getX(), bot.mob.getY(), bot.mob.getZ())) return true;
        return false;
    }

    /**
     * Where its burst at a foe gone out of sight goes: the slit of that foe's building it stands in the wedge of (it
     * sees it), or null (none: at the place, as before).
     */
    static @Nullable Vec3 slitFor(ServerLevel level, AiBot bot, TargetMemory.Contact c, long tick) {
        PerLevel l = of(level);
        long cell = where(c, tick);
        if (cell == Long.MIN_VALUE) return null;
        Vec3 best = null;
        double bd = Double.MAX_VALUE;
        for (Object[] o : near(l, level, bot, tick)) {
            AiBunkerBase.Slit s = (AiBunkerBase.Slit) o[0];
            AiRooms.Plan plan = (AiRooms.Plan) o[1];
            if (plan.room(cell) == AiRooms.OUTSIDE || !s.sees(bot.mob.getX(), bot.mob.getY(), bot.mob.getZ())) continue;
            Vec3 f = AiBunker.face(s);
            double d = f.distanceToSqr(bot.mob.position());
            if (d < bd) {
                bd = d;
                best = f;
            }
        }
        b[best == null ? SLIT_NONE : SLIT_FOUND]++; // alike: branch count
        return best;
    }
}
