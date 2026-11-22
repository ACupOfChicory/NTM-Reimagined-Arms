package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.Body;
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
    /** the throw's (AiBunkerBase) */
    static final double OUT_NEAR = AiBunkerBase.OUT_NEAR;
    static final int GO_MAX = AiBunkerBase.GO_MAX, OUT_MAX = AiBunkerBase.OUT_MAX, OUT_EVERY = AiBunkerBase.OUT_EVERY, OUT_TRIES = AiBunkerBase.OUT_TRIES;
    static final int NEXT = AiBunkerBase.NEXT;
    static final int THROW_THICK = AiBunkerBase.THROW_THICK, THROW_KNOWN = AiBunkerBase.THROW_KNOWN, THROW_FAR = AiBunkerBase.THROW_FAR;

    /** the level's map (TacticalMap), the soldier's doings and what 26.2 keeps still (AiBunkerBase.Throws) */
    static final AiBunkerBase.Throws<AiBot, AiSoldier, Vec3> STAFF = new AiBunkerBase.Throws<>() {
        @Override public CellSource map(Object level) { return TacticalMap.of((ServerLevel) level); }
        @Override public VoxelRay.Source voxels(Object level) { return AiBots.voxels((ServerLevel) level); }
        @Override public acup.gunfeel.host.EntityView entities(Object level) { return acup.gunfeel.host.Worlds.entities(level); }
        @Override public boolean grenadesOn() { return AiGrenades.on; }
        @Override public boolean entryGoing(AiBot bot, Object level) { return AiEntry.going(bot, (ServerLevel) level); }
        @Override public boolean hatchGoing(AiBot bot) { return AiHatch.going(bot); }
        @Override public boolean waits(AiBot bot) { return AiMedic.waits(bot); }
        @Override public boolean crossing(AiBot bot) { return AiCrossing.of(bot) != null; }
        @Override public @Nullable AiSoldier soldier(AiBot bot) { return bot.brain instanceof AiSoldier so ? so : null; }
        @Override public double run() { return AiSoldier.RUN; }

        @Override
        public void moveFiring(AiSoldier s, AiBot bot, long cell, double speed, Vec3 look, long tick, String what, double near) {
            AiN09bAlike a = AiN09bAlike.on;
            if (a != null) a.core.add(AiN09bAlike.move(bot, cell, speed, look, tick, what, near));
            s.moveFiring(bot, cell, speed, look, tick, what, AiThoughts.Why.BUNKER, near);
        }

        @Override
        public Body threwInto(AiSoldier s, AiBot bot, Object level, AiGrenadesBase.Throw<Vec3> t, long tick) {
            Body thrown = EntityBody.of(s.threwInto(bot, (ServerLevel) level, new AiGrenades.Throw(t.yaw(), t.pitch(), t.burst(), t.share()), EnumGrenadeFilling.HE, tick));
            AiN09bAlike a = AiN09bAlike.on;
            if (a != null) {
                a.core.add(AiN09bAlike.threw(bot, t.yaw(), t.pitch(), t.burst(), t.share(), tick));
                a.thrown = thrown;
            }
            return thrown;
        }

        @Override
        public void note(AiSoldier s, AiBot bot, long tick, String what) {
            AiN09bAlike a = AiN09bAlike.on;
            if (a != null) a.core.add(AiN09bAlike.note(bot, tick, what));
            s.note(bot, tick, what);
        }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3> planStick(Object level, double x, double eye, double z, Vec3 at, java.util.function.Predicate<Vec3> safe) {
            return AiGrenades.planStickBase((ServerLevel) level, x, eye, z, at, safe);
        }

        @Override public Vec3 position(Body b) { return EntityBody.entity(b).position(); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return AiGrenades.VECTORS; }
    };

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
        AiBunkerBase.PerLevelBase l = of(level);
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
        l.ops.put("leak_probe", new AiBunkerBase.Op("leak_probe", slit, plan, bot, cell, tick));
        l.next.put("leak_probe", tick);
    }

    public static void forget(ServerLevel level) {
        AiBunkerBase.LEVELS.remove(level);
        AiBunkerThrowOld.LEVELS.remove(level);
    }

    private static AiBunkerBase.PerLevelBase of(ServerLevel level) {
        return AiBunkerBase.of(level);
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
    static List<Object[]> near(AiBunkerBase.PerLevelBase l, ServerLevel level, AiBot bot, long tick) {
        return AiBunkerBase.near(STAFF, l, level, bot, tick);
    }

    // ------------------------------------------------------------------ keeping out of the wedges

    /** AiMover's second cost for it: a step into a wedge of its foes' slits AVOID more; NONE with none (AiBunkerBase.avoid) */
    static PathSearch.Cost avoid(AiBot bot, ServerLevel level, long tick) {
        if (!on()) return PathSearch.Cost.NONE;
        return AiBunkerBase.avoid(STAFF, of(level), level, bot, tick);
    }

    /** how far it looks round for a cell out of the wedges, blocks */
    static final int ASIDE = AiBunkerBase.ASIDE;

    /** the nearest cell out of the wedges it stands in, or MIN_VALUE (AiBunkerBase.aside) */
    static long aside(ServerLevel level, AiBot bot, long tick) {
        if (!on()) return Long.MIN_VALUE;
        return AiBunkerBase.aside(STAFF, of(level), level, bot, tick);
    }

    /** whether the mob stands in a wedge of a slit its side's foes are behind (the stands; AiBunkerBase.inWedge) */
    static boolean inWedge(ServerLevel level, AiBot bot, long tick) {
        return AiBunkerBase.inWedge(STAFF, of(level), level, bot, tick);
    }

    /** where its burst at a foe gone out of sight goes: a slit's face, or null (AiBunkerBase.slitFor) */
    static @Nullable Vec3 slitFor(ServerLevel level, AiBot bot, TargetMemory.Contact c, long tick) {
        if (!on()) return null;
        return AiBunkerBase.slitFor(STAFF, of(level), level, bot, c, tick, Vec3::new);
    }

    // ------------------------------------------------------------------ the throw (AiBunkerBase)

    /** a soldier, this tick: whether it is its side's thrower at a slit (AiBunkerBase.step) */
    static boolean step(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (!on()) return false;
        AiN09bAlike a = AiN09bAlike.on;
        if (a == null) return AiBunkerBase.step(STAFF, AiBunkerBase.CONTROL, s, bot, level, tick);
        a.before(level, tick);
        boolean now = AiBunkerBase.step(STAFF, a.control, s, bot, level, tick);
        a.step(AiBunkerThrowOld.step(s, bot, level, tick), now, level, bot);
        return now;
    }

    /** whether it is a thrower at a slit now (the stands; AiBunkerBase.throwing) */
    static boolean throwing(AiBot bot) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return false;
        boolean now = AiBunkerBase.throwing(level, bot);
        AiN09bAlike a = AiN09bAlike.on;
        if (a != null) a.same("throwing", AiBunkerThrowOld.throwing(bot), now);
        return now;
    }

    /** another of the thrower's side holding till its grenade bursts (AiBunkerBase.holds) */
    static boolean holds(AiBot bot, ServerLevel level) {
        boolean now = AiBunkerBase.holds(STAFF, bot, level, level.getGameTime());
        AiN09bAlike a = AiN09bAlike.on;
        if (a != null) a.same("holds", AiBunkerThrowOld.holds(bot, level), now);
        return now;
    }

    /** its side's grenade in through a slit: it does not run (AiBunkerBase.keeps) */
    static boolean keeps(ServerLevel level, AiBot bot, int grenade, Vec3 burst, VoxelRay.Source src) {
        boolean now = AiBunkerBase.keeps(level, bot, grenade, burst, src, AiGrenades.VECTORS);
        AiN09bAlike a = AiN09bAlike.on;
        if (a != null) a.same("keeps", AiBunkerThrowOld.keeps(level, bot, grenade, burst, src), now);
        return now;
    }
}
