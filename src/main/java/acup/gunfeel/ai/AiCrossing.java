package acup.gunfeel.ai;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.ai.AiCrossingBase.Report;
import acup.gunfeel.ai.AiCrossingBase.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * A river between a squad and its foe, by the field manuals (stage 6, T7 made over; FM 3-21.8 3-123..3-131, 3-168..3-171;
 * BU 018, 212). A squad does not cross a water obstacle of its own will. With a foe across one (AiCrossingBase.SWIMS cells or
 * more to swim on its way there, or the foe out of its sight across it) and no order to cross, it keeps to its bank:
 * none of it begins a swim; two of its riflemen go along the bank a way each side looking for a place to cross (a
 * bridge, a ford, water narrow enough to swim), and it reports the foe across the river and the places found to its
 * staff ({@link #reports}: AiCommander reads them). The staff orders the crossing and its place ({@link #task}); a
 * dry way over (a bridge, a ford) is walked as any way. An ordered crossing goes by the drill: all to the near bank at
 * the place; the near side's security (its base of fire, its marksman, a rifleman) stays and covers; the far side's
 * security, a pair, crosses first and holds the far bank, one of it a few blocks further on to watch; then the rest,
 * by pairs; the near side's security last, at the same place; all over, it holds the far bank till it is let go. Smoke
 * onto the far bank when the crossing is watched (AiCrossingDrillBase.watched: under fire, its own fire heard, a foe known at the
 * far bank). Shot at swimming: to the nearer rally point in the line of the fire (the near bank
 * if the fire is from across the river and it is not half over yet, else on). Kept by side and target, as the squads are
 * made again every second. The watch is core's AiCrossingBase, the drill and the step AiCrossingDrillBase; here are the
 * setting, the staff's order and this version's soldiers. Server thread.
 */
public final class AiCrossing {
    /** the server setting: squads keep to their bank of a river without an order, report it, and cross by the drill when ordered */
    public static final String KEY = "aiCrossing";
    /** off only for the stands' "before" */
    static boolean on = true;
    /** the stands' orders, by side (till the staff's AiCommander.crossing is in) */
    static final Map<String, Task> STAND_ORDERS = new HashMap<>();

    private AiCrossing() {
    }

    static boolean on() {
        return on && ReaimTimes.flag(KEY, true);
    }

    /** the watch and the drill (AiCrossingBase, AiCrossingDrillBase) on this version's map, soldiers and staff */
    static final AiCrossingBase.Staff<AiBot> STAFF = new AiCrossingBase.Staff<>() {
        @Override public boolean on() { return AiCrossing.on(); }

        @Override public CellSource map(Object level) { return TacticalMap.of((ServerLevel) level); }

        @Override public void reported(Object level, String team) { AiCommander.reported((ServerLevel) level, team); }

        @Override
        public PathSearch.Result find(CellSource map, long start, long end, int nodes) {
            return PathSearch.find(map, start, end, 1.5, nodes, PathSearch.Cost.NONE, true);
        }

        @Override public @Nullable Task task(AiBot b, long tick) { return AiCrossing.task(b, tick); }

        @Override
        public void scout(AiBot b, long to, long far, long tick) {
            soldier(b).moveFiring(b, to, AiSoldier.WALK, centre(far), tick, "along the bank, looking for a place to cross", AiThoughts.Why.RECON);
        }

        @Override
        public void crossing(AiBot b, long cell, boolean run, boolean look, double lookX, double lookY, double lookZ, long tick, String what) {
            soldier(b).crossing(b, cell, run ? AiSoldier.RUN : AiSoldier.WALK, look ? new Vec3(lookX, lookY, lookZ) : null, tick, what);
        }

        @Override
        public void coverFire(AiBot b, double x, double y, double z, long tick, boolean lifted) {
            soldier(b).coverFire(b, new Vec3(x, y, z), tick, lifted);
        }

        @Override
        public boolean smokeOver(AiBot b, Object level, double x, double y, double z, long tick) {
            return b.brain instanceof AiSoldier o && o.smokeOver(b, (ServerLevel) level, new Vec3(x, y, z), tick);
        }

        @Override
        public boolean liveFoe(Object level, AiBot b, int id) {
            return ((ServerLevel) level).getEntity(id) instanceof LivingEntity e && e.isAlive() && AiTeams.enemy(b.mob, e);
        }

        @Override public long shotTick(AiBot b) { return b.gunner.shotTick(); }
    };

    /** the soldier whose step it is (AiSoldier.decide calls the step for its own bot) */
    private static AiSoldier soldier(AiBot b) {
        return (AiSoldier) b.brain;
    }

    /** crossings and watches let go (the stands) */
    public static void forget(ServerLevel level) {
        AiCrossingBase.forget(level);
    }

    static AiCrossingDrillBase.@Nullable Op<AiBot> of(AiBot bot) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return null;
        return AiCrossingDrillBase.of(level, bot);
    }

    /** its part in the drill (the stands), or null */
    static AiCrossingDrillBase.@Nullable Role role(AiBot bot) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return null;
        return AiCrossingDrillBase.role(level, bot);
    }

    /**
     * Whether its paths begin no swim now: in a crossing, unless it is sent over swimming (or swims back); at a bank
     * with no order, never; else under fire (AiWater.underFire, given).
     */
    static boolean dry(AiBot bot, boolean underFire) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return underFire;
        return AiCrossingDrillBase.dry(STAFF, level, bot, underFire);
    }

    /** its staff's order to cross (AiCommander.crossing), or the stands' for its side, or null */
    static @Nullable Task task(AiBot bot, long tick) {
        AiCommander.Order o = AiCommander.crossing(bot, tick);
        if (o != null && o.crossKind != null) return new Task(o.crossX, o.crossZ, o.crossKind, o.farX, o.farZ);
        return STAND_ORDERS.get(AiSquads.team(bot));
    }

    /** the side's fresh reports, one a squad at a bank (its staff reads them) */
    public static List<Report> reports(ServerLevel level, String team) {
        return AiCrossingBase.reports(level, team, level.getGameTime());
    }

    /** a report put in (a squad's own; the stands may put one as well) */
    public static void report(ServerLevel level, String team, Report r) {
        AiCrossingBase.report(STAFF, level, team, r);
    }

    /**
     * Its part in a crossing or a watch this tick (AiSoldier.decide, before its fight): AiCrossingDrillBase.step. Whether
     * it did that (else it fights as it will).
     */
    static boolean step(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        return AiCrossingDrillBase.step(STAFF, bot, level, tick);
    }

    static Vec3 centre(long cell) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + 1.1, BlockPos.getZ(cell) + 0.5);
    }
}
