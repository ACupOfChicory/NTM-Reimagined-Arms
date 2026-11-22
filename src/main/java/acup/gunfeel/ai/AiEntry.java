package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ReaimTimes;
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
 * Going into a room after a target lost in it (stage 4.5c): the ones that go after it do not walk in through the
 * doorway one after another. They come up beside it, out of the line through it, behind the wall (AiRooms.Way's cells
 * beside the opening); one of them with a grenade steps out before the opening, throws it in and steps back behind
 * the wall (a grenade with glue: it sticks where it first hits, so it comes back off no wall; thrown only where its
 * burst is in the room and harms none of its own: those of the entry behind the wall, the rest out of its reach or
 * behind blocks); it has gone off, and they go in together, each to its own side of the way in. From there on they
 * search as before. One entry a side, a target and a room; all of it is over in ENTRY_MAX ticks at most. Into a
 * trench's stretch they go so through the turn before it (AiTrenches): beside it in the stretch behind, the thrower
 * steps into the turn.
 */
public final class AiEntry {
    /** the server setting: AI soldiers stack up beside a doorway and go in together */
    public static final String KEY = "aiEntry";
    /** off only for the stands' "before" */
    static boolean on = true;
    /** the server setting: a grenade goes into the room before they do */
    public static final String FRAG_KEY = "aiEntryGrenade";
    /** the server setting: its filling, he (NTM's high explosive) or powder (weaker: a smaller burst, its own may be nearer) */
    public static final String FILLING_KEY = "aiEntryGrenadeFilling";
    /** off only for the stands' "before" */
    static boolean frag = true;
    /** the stands: entries begun, grenades thrown in before one, throwers that stepped out and did not throw */
    public static int entries, frags, noThrow, noFragFought;
    /** the stands: of frags, those into a room fought in (the entry weighed as one, no foe known alive gone after by it) */
    public static int fragsFought;
    /** a room a foe fell in takes a grenade only this small (cells), every cell of it this near where it goes (blocks), none of its side this near where the foe fell nor in it */
    static final int FOUGHT_CELLS = AiEntryBase.FOUGHT_CELLS;
    static final double FOUGHT_REACH = AiEntryBase.FOUGHT_REACH, FOUGHT_OWN = AiEntryBase.FOUGHT_OWN;
    /** a room fought in: whether its grenade goes in, worked out again this often while they stack, ticks */
    static final int FRAG_AGAIN = AiEntryBase.FRAG_AGAIN;

    /** one a grenade into a room is kept from (AiEntryBase.spared) */
    static boolean spared(net.minecraft.world.entity.LivingEntity e) {
        boolean now = AiEntryBase.spared(EntityBody.of(e));
        AiN10Alike a = AiN10Alike.on;
        if (a != null) a.spared(e, now);
        return now;
    }



    /** the stands: those of an entry in its room while its grenade was out and not burst yet (in before their own blast) */
    public static int inBeforeBlast;
    /** the stands: those of an entry off their place beside the way in (OFF_PLACE) while its grenade was out, past WAIT_GRACE ticks of the wait */
    public static int offBeforeBlast;
    static final double OFF_PLACE = 2.5;
    static final int WAIT_GRACE = 20;
    /** the stands: entries gone in before all of them were beside the way in; all there, and none had a throw found from before it */
    public static int unstacked, noPlan;
    /** the stands: throwers lost before the throw (down, no way out before the opening, out of time) and handed on to another of it */
    public static int throwerLost, handedOn;
    /** the stands: how each entry's grenade went, in order (the stand takes them per round) */
    public static final List<String> fates = new ArrayList<>();
    /** the stands: told of each entry's first thrower as its step out begins (the trench stand downs it there); null: none */
    public static java.util.function.@Nullable Consumer<AiBot> firstThrower;
    /** a grenade is thrown this many cells into the room, straight in through the opening */
    static final int DEEP = AiEntryBase.DEEP;
    /** the thrower has this long to step out and throw; a throw is worked out this often and this many times; ticks */
    static final int FRAG_MAX = 60, FRAG_EVERY = 5, FRAG_TRIES = 4;
    /**
     * The others of its side (not of the entry), and those to be spared, are kept this far from the burst unless all of
     * them is behind blocks (AiBunker's and AiHatch's grenades too): as far as the filling's blast hurts a mob in NTM, twice its reach (he 15, AiGrenades.SAFE;
     * powder 10). A stand: one of the side 9.6 blocks off, in the open through the doorway, lost 9.5.
     */
    static final double HE_HURTS = AiGrenades.SAFE, POWDER_HURTS = 10;
    /** the stands: why a throw was not found: none lands in the room, one of the entry not behind the wall, another of its side in reach, a player */
    public static final int[] why = new int[5];

    /** an opening this wide at most is gone into so; wider, it is no doorway */
    static final int WIDE = AiEntryBase.WIDE;
    /** the building is read again for a side and a target this often at most, ticks */
    static final int AGAIN = AiEntryBase.AGAIN;
    /** beside the way in they wait this long for a second one, and this long at most to get there; ticks */
    static final int WAIT_SECOND = 100, STACK_MAX = 400;
    /** in they go this long at most; an entry and what it knew is let go after this; ticks */
    static final int GO_MAX = 100, ENTRY_MAX = AiEntryBase.ENTRY_MAX;

    private static final int STACK = AiEntryBase.STACK, SLICE = AiEntryBase.SLICE, FRAG = AiEntryBase.FRAG, WAIT = AiEntryBase.WAIT, HOLD = AiEntryBase.HOLD,
            GO = AiEntryBase.GO, OVER = AiEntryBase.OVER;
    /**
     * Slicing the pie: before a grenade or going in, those of the stack at its ends step round the opening on its outer
     * side, far to near, at most SLICE_POINTS places SLICE_FAR blocks off at most, each showing cells of the room none of
     * the earlier did, its gun on them, SLICE_DWELL ticks at each; never on the opening's line (the thrower's). A foe seen,
     * or a shot at them, ends it: they fight as ever, the entry goes on with what is known (a grenade in). All of it
     * SLICE_MAX ticks at most. The rays once, as it begins.
     */
    static final int SLICE_POINTS = 4, SLICE_DWELL = 10, SLICE_MAX = 160, SLICE_NEW = 2;
    static final double SLICE_FAR = 6;
    /** where none is off the opening's line, a look from on it (off: the stands found it costs more than it shows) */
    static final boolean SLICE_LINE = false;
    /** the server setting: the opening looked into from round it before they go in */
    public static final String SLICE_KEY = "aiEntrySlice";
    /** off only for the stands' "before" */
    static boolean slice = true;
    /** the stands: slicings begun, places stood at, foes seen in the room by them */
    public static int slices, slicePoints, sliceSeen;
    /**
     * a foe in the room that shot one of the side down at its way in (TargetMemory.Contact.mateDown), no grenade to go in
     * first: they hold beside it, out of its line, and fight what shows; in when none goes after that foe for HOLD_STALE
     * ticks (forgotten, or seen and fought), or after HOLD_MAX
     */
    static final int HOLD_STALE = 40, HOLD_MAX = 400;
    /** the stands: entries held so, and gone in after their HOLD_MAX */
    public static int held, heldOut;


    /** what core's entry asks of 26.2 */
    static final AiEntryBase.Staff<Vec3> STAFF = new AiEntryBase.Staff<>() {
        @Override public CellSource map(Object level) { return TacticalMap.of((ServerLevel) level); }
        @Override public VoxelRay.Source voxels(Object level) { return AiBots.voxels((ServerLevel) level); }
        @Override public acup.gunfeel.host.EntityView entities(Object level) { return acup.gunfeel.host.Worlds.entities(level); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return AiGrenades.VECTORS; }
        @Override public Vec3 zero() { return Vec3.ZERO; }
        @Override public boolean hidden() { return AiEntry.hidden(); }
        @Override
        public void fate(String s) {
            AiEntry.fate(s);
            AiN10Alike a = AiN10Alike.on;
            if (a != null) a.core.add("fate " + s);
        }
    };

    private AiEntry() {
    }

    static boolean on() {
        return on && ReaimTimes.flag(KEY, true);
    }

    /**
     * The level-unload stand (LevelLeakStand): the level's entries filled as an entry under way leaves them (a room read,
     * a soldier of it, one to be spared, its places weighed and kept for the plan), without one; the unload must let it go
     * with the level.
     */
    public static void leakProbe(ServerLevel level) {
        AiBot bot = AiBots.bots(level).iterator().next();
        long cell = bot.mob.blockPosition().asLong();
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap rooms = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        rooms.defaultReturnValue(AiRooms.OUTSIDE);
        rooms.put(cell, 0);
        AiRooms.Plan plan = new AiRooms.Plan(new int[] {1}, new long[] {cell}, new AiRooms.Way[0], false, rooms, new byte[1], new long[0], new long[0], new AiRooms.Window[0]);
        AiEntryBase.Op<AiBot, Vec3> op = new AiEntryBase.Op<>(Vec3.ZERO);
        op.plan = plan;
        op.room = 0;
        op.made = op.phaseAt = level.getGameTime();
        op.members.add(bot);
        op.spared.add(EntityBody.of(bot.mob));
        op.places.add(new long[] {cell, cell});
        AiEntryBase.<AiBot, Vec3>opsMade(level).put(Long.MIN_VALUE, op);
        AiEntryBase.hide(STAFF, op, level, plan, new AiRooms.Way(new long[] {cell}, Dirs.N, 0, AiRooms.OUTSIDE, 1, false, new long[] {cell}, new long[] {cell}), 0);
    }

    public static void forget(ServerLevel level) {
        AiEntryBase.forget(level);
    }

    private static long cell(double x, double y, double z) {
        return BlockPos.asLong(Mth.floor(x), Mth.floor(y + 0.2), Mth.floor(z));
    }

    private static Vec3 mid(long cell, double up) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + up, BlockPos.getZ(cell) + 0.5);
    }

    /**
     * A soldier that goes after a lost target (AiSoldier.search), this tick: where it looks while the entry has it
     * (the way in), or null: it searches as before (no room there, it is in already, the entry is over).
     */
    static @Nullable Vec3 step(AiSoldier s, AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        try {
            Op<AiBot, Vec3> op = find(bot, level, c, tick);
            AiRooms.Plan plan = op.plan;
            if (plan == null || op.way == null) return null;
            advance(op, level, tick);
            return step(op, plan, s, bot, level, tick);
        } catch (RuntimeException e) {
            failed(bot, level, c, tick, e);
            return null;
        }
    }

    /** a fault in an entry: put aside (AiEntryBase.failed) */
    private static void failed(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick, RuntimeException e) {
        AiEntryBase.failed(STAFF, bot, level, c, tick, e);
    }


    /**
     * Whether the target was lost in a room an entry is, or would be, made into, the entry not over, with a grenade to
     * throw in first: its squad's flanker does not go round to where it sees the place (in a room that is through the
     * way in, ahead of the entry and in the grenade's reach).
     */
    static boolean roomed(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        if (!frag || !AiGrenades.on || !ReaimTimes.flag(FRAG_KEY, true)) return false;
        try {
            Op<AiBot, Vec3> op = find(bot, level, c, tick);
            if (op.way == null || op.phase >= GO) return false;
            // no grenade to throw in: one in the room ahead of them spoils nothing
            if (bot.grenades > 0) return true;
            for (AiBot m : op.members) if (m.grenades > 0) return true;
            return false;
        } catch (RuntimeException e) {
            failed(bot, level, c, tick, e);
            return false;
        }
    }

    /** whether an entry has (or would have) a way into the room the target was lost in: it goes in by its drill (AiHatch's way round hands over here) */
    static boolean wayIn(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        if (!on()) return false;
        try {
            Op<AiBot, Vec3> op = find(bot, level, c, tick);
            return op.way != null && op.phase != OVER;
        } catch (RuntimeException e) {
            failed(bot, level, c, tick, e);
            return false;
        }
    }

    /** the side's entry after this target (AiEntryBase.find) */
    private static Op<AiBot, Vec3> find(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        AiN10Alike a = AiN10Alike.on;
        return a == null ? AiEntryBase.find(STAFF, bot, level, c, tick) : a.find(bot, level, c, tick);
    }

    /**
     * Going in, the first ENTER_AIM ticks after the way in: its gun and eyes on the dead corner of its side (corner),
     * whatever it heard or was hit by from where it does not see (AiSoldier.decide; a foe in sight it fights). The
     * stands (slice, X1589): of 49 killed in the room by one by the side wall, 17 were looking away as it came into
     * sight (a noise, a hit, an answer had turned them), 21 had not noticed it, it fired first in 45.
     */
    static final int ENTER_AIM = 20;
    /**
     * One of it killed in there going in: those not in yet hold by the way in HOLD_AFTER ticks, their guns on where the
     * shot came from (not in one by one after it into the same gun: the stands, the second killed 6 to 14 ticks after)
     */
    static final int HOLD_AFTER = 60;
    /** when an entry last went in (GO) */
    private static long goLast = Long.MIN_VALUE;
    /** the stands: the corner looked at going in, holds by the way in after one killed in there */
    public static int cornerAims, heldAfter;

    /** where one going in looks (at its corner, or at the killer of one of it killed in there) and why */
    record Look(Vec3 at, AiThoughts.Why why) {
    }

    /** one of an entry going in, this tick, no foe in its sight: where it looks (its corner, or its killed one's killer), or null */
    static @Nullable Look entering(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (goLast == Long.MIN_VALUE || tick < goLast || tick - goLast > GO_MAX + ENTER_AIM + HOLD_AFTER) return null;
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
        if (ops == null) return null;
        for (Op<AiBot, Vec3> op : ops.values()) {
            if (op.phase != GO && op.phase != OVER || op.plan == null || tick - op.phaseAt > GO_MAX + ENTER_AIM + HOLD_AFTER) continue;
            int i = op.members.indexOf(bot);
            if (i < 0) continue;
            try {
                // (it may be of an older entry too, over: the next one's turn)
                Look look = entering(op, op.plan, bot, i, tick);
                if (look != null) return look;
            } catch (RuntimeException e) {
                AiRooms.fault("going in", op.lost, e);
                phase(op, OVER, tick);
            }
        }
        return null;
    }

    private static @Nullable Look entering(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiBot bot, int i, long tick) {
        // who of it came through the way in, and one killed in there (looked at once a tick)
        if (op.deadSeen != tick) watchIn(op, plan, tick);
        Long in = op.inAt.get(bot);
        if (in == null) {
            // not in yet, one of it killed in there a moment ago: held by the way in, the gun on its killer
            if (op.phase != GO || op.downIn == Long.MIN_VALUE || tick - op.downIn > HOLD_AFTER || op.killer == null) return null;
            long at = place(op, i);
            go(bot, at, 0.35, op.exposed);
            if (bot.mover.goalIs(at) && bot.mover.arrived()) bot.stackUntil = tick + 5;
            return new Look(op.killer, AiThoughts.Why.ENTRY_HELD);
        }
        // in: one of it killed in there, the gun on where the shot came from (the stands: one in the other corner,
        // looking at its own, shot 6-16 ticks after the first)
        if (op.downIn != Long.MIN_VALUE && tick - op.downIn <= HOLD_AFTER && op.killer != null) return new Look(op.killer, AiThoughts.Why.ENTRY_KILLER);
        if (tick - in > ENTER_AIM) return null;
        Vec3 at = corner(op, plan, i);
        if (at == null) return null;
        // on to its place inside as the entry has it (whatever turned its mind)
        if (op.phase == GO && !op.done.contains(bot)) {
            long to = op.inner.length > 0 ? op.inner[i % op.inner.length] : plan.mid[op.room];
            go(bot, to, 0.5);
        }
        if (tick == in) cornerAims++;
        return new Look(at, AiThoughts.Why.ENTRY_CORNER);
    }

    /** who of the entry came through the way in, and the first of it killed in there (once a tick, and before the dead leave it) */
    private static void watchIn(Op<AiBot, Vec3> op, AiRooms.Plan plan, long tick) {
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
        if (op.phase == GO && op.inAt.size() < op.members.size()) heldAfter++;
    }

    /** whether it is through the way in: in the room, or on the way's own cells */
    private static boolean through(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiBot b) {
        long c = cell(b.mob.getX(), b.mob.getY(), b.mob.getZ());
        if (plan.room(c) == op.room) return true;
        AiRooms.Way w = op.way;
        if (w != null) for (long x : w.cells) if (BlockPos.getX(x) == BlockPos.getX(c) && BlockPos.getZ(x) == BlockPos.getZ(c) && Math.abs(BlockPos.getY(x) - BlockPos.getY(c)) <= 1) return true;
        return false;
    }

    /** when an entry last went to its throw (FRAG): none for longer than a throw and a hand-over, none is throwing */
    private static long fragLast = Long.MIN_VALUE;

    /**
     * One of an entry going to its throw (FRAG), this tick, a foe not in its sight (AiSoldier.decide): the throw through,
     * whatever else it heard or lost sight of; where it looks, or null (not one of such an entry, or not its thrower now).
     * A sound or a foe gone from sight turned its mind to them and none led it to the opening: the grenade was given up
     * at FRAG_MAX, handed on to one that never got the opening either, and in they went with none, into the foe's fire.
     * Each of the entry moves it on (a lost thrower's grenade handed on); its thrower steps out and throws, unless shot
     * at since its throw began.
     */
    static @Nullable Vec3 throwing(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (fragLast == Long.MIN_VALUE || tick < fragLast || tick - fragLast > FRAG_MAX + HAND_MAX + 20) return null;
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
        if (ops == null) return null;
        for (Op<AiBot, Vec3> op : ops.values()) {
            if (op.phase != FRAG || !op.members.contains(bot) || tick - op.made > ENTRY_MAX) continue;
            try {
                advance(op, level, tick);
                // (shot at since its throw began: not out into that fire; it takes cover as ever, and at FRAG_MAX the
                // grenade goes to another of it)
                if (op.phase != FRAG || op.thrower != bot || bot.memory.shotTick() >= op.phaseAt) return null;
                frag(op, s, bot, level, tick);
                return op.door;
            } catch (RuntimeException e) {
                AiRooms.fault("an entry's throw", op.lost, e);
                phase(op, OVER, tick);
                return null;
            }
        }
        return null;
    }

    /**
     * One of an entry whose grenade is thrown and not burst yet: its place beside the way in, out of the blast, kept
     * whatever it sees (one in sight of a foe round the turn would step into the blast to fight); else null.
     */
    static @Nullable Long sheltered(AiBot bot, ServerLevel level) {
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
        if (ops == null) return null;
        for (Op<AiBot, Vec3> op : ops.values()) {
            if (op.phase != WAIT) continue;
            int i = op.members.indexOf(bot);
            // (the wait goes on by those sheltering too: with all of the squad in the entry, none else thinks for it)
            if (i >= 0) {
                advance(op, level, level.getGameTime());
                if (op.phase != WAIT) return null;
                i = op.members.indexOf(bot);
            }
            if (i >= 0 && i < op.places.size()) return op.places.get(i)[1];
        }
        return null;
    }

    /**
     * Another of the side of an entry whose grenade is out, not burst yet (not of that entry): in the reach the blast
     * hurts in, all of it behind blocks from the burst where it stands. It stays there, whatever it sees, till the
     * burst: a search led one that stood behind the house's wall along it into the line through the doorway, out
     * of cover in the reach, and a blast through the doorway hurt it (the stands). In the open there it runs from the
     * grenade instead (keeps, AiSoldier.dodge). One of an entry of its own going on is not held: its drill goes on (a
     * thrower stopped so would be lost before its throw).
     */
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
            if (g == null || g.isRemoved()) continue;
            Vec3 b = AiGrenades.predicted(level, g);
            if (b == null) b = op.aim;
            if (m.distanceToSqr(b) < op.hurts * op.hurts && AiGrenades.shielded(AiBots.voxels(level), m.getX(), m.getY(), m.getZ(), m.getBbHeight(), b)) return true;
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

    private static @Nullable Vec3 step(Op<AiBot, Vec3> op, AiRooms.Plan plan, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (op.phase == OVER || op.done.contains(bot)) return null;
        int i = op.members.indexOf(bot);
        if (i < 0) {
            // in the room already, or the others are past waiting: as before
            if (op.phase >= GO || plan.room(cell(bot.mob.getX(), bot.mob.getY(), bot.mob.getZ())) == op.room) return null;
            if (op.phase != STACK || op.members.size() >= op.places.size()) {
                // no place beside the way in left: it stays where it is, its gun on the way in, till they go in
                // (it does not walk in before them, nor into the grenade)
                if (!bot.mover.idle()) bot.mover.stop();
                return op.door;
            }
            i = op.members.size();
            op.members.add(bot);
        }
        int k = op.phase == SLICE ? op.slicers.indexOf(bot) : -1;
        if (k >= 0) return sliceStep(op, k, bot, tick);
        if (op.phase == GO) {
            long to = op.inner.length > 0 ? op.inner[i % op.inner.length] : plan.mid[op.room];
            go(bot, to, 0.5);
            if (bot.mover.arrived() || bot.mover.failed()) op.done.add(bot);
            // the dead corners by the wall with the opening, not seen from round it: the first two each to its own
            // (after its own grenade too: one it left alive may be there)
            Vec3 at = corner(op, plan, i);
            if (at != null) return at;
        } else if (op.phase == FRAG && bot == op.thrower) frag(op, s, bot, level, tick);
        else {
            long at = place(op, i);
            go(bot, at, 0.35, op.exposed);
            // at its place beside the way in: the gun held up close till they go (AiPose.STACK)
            if (bot.mover.goalIs(at) && bot.mover.arrived()) bot.stackUntil = tick + 5;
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

    /** to it by the way costs makes cheapest (the cells seen from the room dear, on the way to the stack) */
    private static void go(AiBot bot, long cell, double radius, PathSearch.Cost costs) {
        if (bot.mover.goalIs(cell)) return;
        bot.mover.costs(costs);
        bot.mover.goTo(cell, radius, AiSoldier.RUN);
    }


    /** the entry's next part, when its time has come (whoever of it thinks first this tick) */
    private static void advance(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (op.plan != null && (op.phase == GO || op.phase == OVER) && tick - op.phaseAt <= GO_MAX + ENTER_AIM + HOLD_AFTER) watchIn(op, op.plan, tick);
        op.members.removeIf(b -> !AiSquads.live(b));
        switch (op.phase) {
            case STACK -> {
                if (op.members.isEmpty()) {
                    // none on its way yet (or all down): the wait starts with the first
                    op.phaseAt = tick;
                    return;
                }
                boolean all = true;
                for (int i = 0; i < op.members.size(); i++) {
                    AiBot b = op.members.get(i);
                    all &= b.mover.goalIs(op.places.get(i)[0]) && b.mover.arrived();
                }
                long waited = tick - op.phaseAt;
                if (!(all && (op.members.size() >= Math.min(2, op.slots.length) || waited >= WAIT_SECOND) || waited >= STACK_MAX)) return;
                // a foe gone after in there a moment ago: its grenade first, the slicing after it; else the slicing
                // first (a foe it shows: the grenade then)
                if (all && !live(op, tick) && sliceNow(op, level, tick)) return;
                decide(op, level, tick, all);
            }
            case SLICE -> {
                boolean over = tick - op.phaseAt > SLICE_MAX, going = false;
                for (int k = 0; k < op.slicers.size(); k++) {
                    AiBot b = op.slicers.get(k);
                    if (!AiSquads.live(b)) continue;
                    // a foe in its sight or a shot at it: the slicing is over, they fight as ever
                    if (b.memory.shotTick() >= op.phaseAt || seen(op, b)) {
                        over = true;
                        break;
                    }
                    if (op.arcAt[k] < op.arcs.get(k).length) going = true;
                }
                if (!over && going) return;
                for (AiBot b : op.slicers) if (AiSquads.live(b)) aimAtSeen(op, b);
                if (!op.decided) decide(op, level, tick, true);
                else if (op.sliceFoe) again(op, level, tick);
                else phase(op, GO, tick);
            }
            default -> advanceRest(op, level, tick);
        }
    }

    /** a foe known of gone after by it a moment ago, since the room was last weighed as one fought in (not a room fought in only) */
    private static boolean live(Op<AiBot, Vec3> op, long tick) {
        return op.liveAt != Long.MIN_VALUE && op.liveAt >= op.fragSeen && tick - op.liveAt <= FRAG_AGAIN;
    }

    /** the slicing begun, if not done yet and there is one to do; false: none (on to what comes next) */
    private static boolean sliceNow(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (op.sliced) return false;
        op.sliced = true;
        if (!slice() || !slice(op, level)) return false;
        slices++;
        phase(op, SLICE, tick);
        return true;
    }

    /** in: through the slicing first, if not done yet */
    private static void go(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (!sliceNow(op, level, tick)) phase(op, GO, tick);
    }

    /**
     * The stack out of sight of the room: a place beside the opening seen from a cell of it (a foe by the side wall
     * across the room sees one flush with the wall beside an opening two wide, a slant through it) goes on along the
     * wall away from it, STACK_OUT cells at most, to the first seen from none; none such, the least seen. Each place
     * its own cell, none in the line from another's to the opening. Once, as the entry is made; glass hides nothing.
     */
    public static final String STACK_KEY = "aiEntryStackHidden";
    static boolean stackHidden = true;
    /** the stands: entries all of whose went in, and their ticks from in to all of them in their places there */
    public static int goes;
    public static long goTicks;

    static boolean hidden() {
        return stackHidden && ReaimTimes.flag(STACK_KEY, true);
    }

    /**
     * Going in, the first PRIMED ticks of it: one of it waits for a foe in there (one its grenade did not finish, one
     * in a corner not seen from before the opening), and one in the room it sees is noticed as one looked for
     * (Senses.look, primed): no slower in the corner of its eye, sooner, but not at once (a player there gets the time a
     * man takes, Senses.PRIMED_MIN). The stands: a foe the blast left alive seen 10-12 ticks from the opening, not
     * noticed in them, shot first; with no grenade (slice, X1589) 21 of 49 killed in the room had not noticed it.
     */
    static final int PRIMED = AiEntryBase.PRIMED;
    public static final String PRIMED_KEY = "aiEntryPrimed";
    static boolean primedOn = true;
    /** the stands: foes in the room noticed going in after its grenade, looking for them (whether or not the sooner did it) */
    public static int primedNoticed;

    /** the room it goes into, now (PRIMED), its plan and room; else null */
    static AiEntryBase.@Nullable Primed primed(AiBot bot, long tick) {
        if (!primedOn || !(bot.mob.level() instanceof ServerLevel level) || !on() || !ReaimTimes.flag(PRIMED_KEY, true)) return null;
        AiEntryBase.Primed now = AiEntryBase.primed(level, bot, tick);
        AiN10Alike a = AiN10Alike.on;
        if (a != null) a.primed(bot, tick, now);
        return now;
    }


    static boolean slice() {
        return slice && ReaimTimes.flag(SLICE_KEY, true);
    }

    /** a room this big at most is sliced (its cells looked at from each place round the opening, once) */
    static final int SLICE_CELLS = AiEntryBase.SLICE_CELLS;

    /**
     * The slicing's places for those of the stack at each end of the opening (one a side): from where on the outer
     * side, SLICE_FAR blocks off at most, the room's cells are seen through it, picked so each shows SLICE_NEW or more
     * none before did, gone through from the furthest from the opening to the nearest; the gun at each on what it
     * shows first. Where none is off the opening's line (a passage along the wall it is in): none (SLICE_LINE). False
     * when there is none to do (a turn, a big room, nothing seen from round it).
     */
    private static boolean slice(Op<AiBot, Vec3> op, ServerLevel level) {
        AiRooms.Plan plan = op.plan;
        AiRooms.Way w = op.way;
        if (plan == null || w == null || w.turn >= 0 || op.room < 0 || plan.size[op.room] > SLICE_CELLS || op.members.isEmpty()) return false;
        long end = op.room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(op.room), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int ex = BlockPos.getX(end), ez = BlockPos.getZ(end);
        int[] band = band(w, end, in);
        boolean[] sides = new boolean[3];
        for (int i = 0; i < op.members.size(); i++) {
            AiBot b = op.members.get(i);
            int lat = (Mth.floor(b.mob.getX()) - ex) * lx + (Mth.floor(b.mob.getZ()) - ez) * lz;
            int side = lat > band[1] ? 1 : lat < band[0] ? -1 : 0;
            if (side == 0 || sides[side + 1]) continue;
            sides[side + 1] = true;
            arc(op, level, b, side, SLICE_POINTS);
        }
        // (none off the opening's line, as in a passage along its wall: none, not a look from the line, the lane of fire of
        // those in there; looked into so on the stands, more fell by it, none in there was seen more)
        if (op.slicers.isEmpty() && SLICE_LINE) arc(op, level, op.members.get(0), 0, 1);
        op.arcAt = new int[op.slicers.size()];
        op.arcSince = new long[op.slicers.size()];
        java.util.Arrays.fill(op.arcSince, Long.MIN_VALUE);
        return !op.slicers.isEmpty();
    }

    /**
     * across the opening, the sideways reach of its cells (from end, along the left of in): one wide 0..0, two or three
     * wide all its lanes (Way.cells are its lanes one after another)
     */
    private static int[] band(AiRooms.Way w, long end, int in) {
        int lx = -Dirs.DZ[in], lz = Dirs.DX[in], lo = 0, hi = 0;
        for (long c : w.cells) {
            int dx = BlockPos.getX(c) - BlockPos.getX(end), dz = BlockPos.getZ(c) - BlockPos.getZ(end);
            // (the cells level with end across the way: its lanes' ends on the room's side)
            if (dx * Dirs.DX[in] + dz * Dirs.DZ[in] != 0) continue;
            int lat = dx * lx + dz * lz;
            lo = Math.min(lo, lat);
            hi = Math.max(hi, lat);
        }
        return new int[] {lo, hi};
    }

    /** one's places round the opening on its side (0: on the opening's line), at most points of them; none, none added */
    private static void arc(Op<AiBot, Vec3> op, ServerLevel level, AiBot bot, int side, int points) {
        AiRooms.Plan plan = op.plan;
        AiRooms.Way w = op.way;
        long end = op.room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(op.room), out = Dirs.opposite(in), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int ex = BlockPos.getX(end), ey = BlockPos.getY(end), ez = BlockPos.getZ(end);
        long[] cells = plan.cells()[op.room];
        VoxelRay.Source src = AiBots.voxels(level);
        Vec3 mouth = mid(end, 1.0);
        int[] band = band(w, end, in);
        // the places on its side, each with the room's cells it sees
        List<long[]> spots = new ArrayList<>();
        List<java.util.BitSet> sees = new ArrayList<>();
        int r = (int) SLICE_FAR;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int depth = dx * Dirs.DX[out] + dz * Dirs.DZ[out], lat = dx * lx + dz * lz;
                // (off the opening's line where there is room for it: that is the lane of fire of one in there
                // waiting for it, and the thrower's)
                boolean line = lat >= band[0] && lat <= band[1];
                if (depth < 1 || (side == 0 ? !line : line || lat * side < 0) || dx * dx + dz * dz > SLICE_FAR * SLICE_FAR) continue;
                int x = ex + dx, z = ez + dz;
                long c = BlockPos.asLong(x, ey, z);
                if (plan.room(c) == op.room || !Voxel.open(src.voxel(x, ey, z)) || !Voxel.open(src.voxel(x, ey + 1, z)) || Voxel.open(src.voxel(x, ey - 1, z)))
                    continue;
                // (the room's cells it sees, not the opening's middle: from a wide angle that is behind its jamb)
                double eyeY = ey + 1.62;
                java.util.BitSet seen = new java.util.BitSet(cells.length);
                for (int k = 0; k < cells.length; k++) {
                    Vec3 t = mid(cells[k], 1.0);
                    if (VoxelRay.clear(src, x + 0.5, eyeY, z + 0.5, t.x, t.y, t.z, Voxel.SIGHT)) seen.set(k);
                }
                if (seen.isEmpty()) continue;
                spots.add(new long[] {c, depth, lat});
                sees.add(seen);
            }
        // the ones that show most none before did, at most points
        java.util.BitSet all = new java.util.BitSet(cells.length);
        List<Integer> picked = new ArrayList<>();
        while (picked.size() < points) {
            int best = -1, most = SLICE_NEW - 1;
            for (int k = 0; k < spots.size(); k++) {
                if (picked.contains(k)) continue;
                java.util.BitSet n = (java.util.BitSet) sees.get(k).clone();
                n.andNot(all);
                if (n.cardinality() > most) {
                    most = n.cardinality();
                    best = k;
                }
            }
            if (best < 0) break;
            picked.add(best);
            all.or(sees.get(best));
        }
        if (picked.isEmpty()) return;
        // far to near: the furthest from the opening first (it shows a sliver of the room, from where one in there sees a
        // sliver of it), by the jamb last; at one distance the widest angle first
        picked.sort((a, b) -> {
            long[] pa = spots.get(a), pb = spots.get(b);
            int c = Long.compare(pb[1] * pb[1] + pb[2] * pb[2], pa[1] * pa[1] + pa[2] * pa[2]);
            return c != 0 ? c : Double.compare(Math.abs(Math.atan2(pb[2], pb[1])), Math.abs(Math.atan2(pa[2], pa[1])));
        });
        long[] arc = new long[picked.size()];
        Vec3[] aims = new Vec3[picked.size()];
        java.util.BitSet shown = new java.util.BitSet(cells.length);
        for (int k = 0; k < arc.length; k++) {
            int q = picked.get(k);
            arc[k] = spots.get(q)[0];
            java.util.BitSet n = (java.util.BitSet) sees.get(q).clone();
            n.andNot(shown);
            if (n.isEmpty()) n = sees.get(q);
            shown.or(sees.get(q));
            // (on the opening's line: the gun on the far end of what it shows, where the corners are; round it, on the edge
            // of what it shows new nearest the wall the opening is in: one waiting by that wall comes into sight there,
            // straight ahead, not in the corner of the eye)
            n = side == 0 ? far(n, cells, mouth) : edge(n, cells, end, in);
            double sx = 0, sy = 0, sz = 0;
            for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1)) {
                Vec3 t = mid(cells[b], 1.2);
                sx += t.x;
                sy += t.y;
                sz += t.z;
            }
            int m = n.cardinality();
            aims[k] = new Vec3(sx / m, sy / m, sz / m);
        }
        StringBuilder f = new StringBuilder("slicing, side " + side + ":");
        for (int k = 0; k < arc.length; k++)
            f.append(String.format(java.util.Locale.ROOT, " %d %d (aim %.1f %.1f)", BlockPos.getX(arc[k]), BlockPos.getZ(arc[k]), aims[k].x, aims[k].z));
        fate(f.toString());
        op.slicers.add(bot);
        op.arcs.add(arc);
        op.arcAims.add(aims);
    }

    /** of the cells seen, those nearest the wall the opening is in (the fewest steps in from it), alone */
    private static java.util.BitSet edge(java.util.BitSet n, long[] cells, long end, int in) {
        int least = Integer.MAX_VALUE;
        for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1))
            least = Math.min(least, depthIn(cells[b], end, in));
        java.util.BitSet near = new java.util.BitSet();
        for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1))
            if (depthIn(cells[b], end, in) == least) near.set(b);
        return near;
    }

    private static int depthIn(long c, long end, int in) {
        return (BlockPos.getX(c) - BlockPos.getX(end)) * Dirs.DX[in] + (BlockPos.getZ(c) - BlockPos.getZ(end)) * Dirs.DZ[in];
    }

    /** of the cells seen, the one furthest to the side of the opening (a corner by its wall), alone */
    private static java.util.BitSet far(java.util.BitSet n, long[] cells, Vec3 mouth) {
        int best = n.nextSetBit(0);
        double most = -1;
        for (int b = best; b >= 0; b = n.nextSetBit(b + 1)) {
            Vec3 t = mid(cells[b], 0);
            double d = Math.abs(t.x - mouth.x) + Math.abs(t.z - mouth.z);
            if (d > most) {
                most = d;
                best = b;
            }
        }
        java.util.BitSet one = new java.util.BitSet();
        one.set(best);
        return one;
    }

    /** one slicing: to its next place, slowly, its gun on what that shows; a while there, then on */
    private static Vec3 sliceStep(Op<AiBot, Vec3> op, int k, AiBot bot, long tick) {
        long[] arc = op.arcs.get(k);
        Vec3[] aims = op.arcAims.get(k);
        int a = op.arcAt[k];
        if (a >= arc.length) {
            if (!bot.mover.idle()) bot.mover.stop();
            return aims[aims.length - 1];
        }
        if (!bot.mover.goalIs(arc[a])) {
            bot.mover.costs(PathSearch.Cost.NONE);
            bot.mover.goTo(arc[a], 0.35, AiSoldier.CREEP);
        }
        if (bot.mover.failed()) {
            op.arcAt[k]++;
            op.arcSince[k] = Long.MIN_VALUE;
        } else if (bot.mover.arrived()) {
            if (op.arcSince[k] == Long.MIN_VALUE) {
                op.arcSince[k] = tick;
                slicePoints++;
            } else if (tick - op.arcSince[k] >= SLICE_DWELL) {
                op.arcAt[k]++;
                op.arcSince[k] = Long.MIN_VALUE;
            }
        }
        return aims[Math.min(a, aims.length - 1)];
    }

    /** a foe in its sight now */
    private static boolean seen(Op<AiBot, Vec3> op, AiBot b) {
        for (TargetMemory.Contact c : b.memory.contacts()) if (c.state == TargetMemory.State.VISIBLE) return true;
        return false;
    }

    /** a foe it saw in the room: a grenade goes in (thrown as ever, straight in: its burst takes the room) */
    private static void aimAtSeen(Op<AiBot, Vec3> op, AiBot b) {
        if (op.plan == null) return;
        for (TargetMemory.Contact c : b.memory.contacts()) {
            if (c.state != TargetMemory.State.VISIBLE || op.plan.room(cell(c.x, c.y + 0.2, c.z)) != op.room) continue;
            if (!op.sliceFoe) sliceSeen++;
            op.sliceFoe = true;
        }
    }

    /**
     * going in, the first two each to its side: the gun on the dead corner of its side, the middle of the room's part
     * not seen from before the opening (between the wall the opening is in, the side wall and the line at 45 degrees
     * from the opening: two thirds of the way along the wall, a third as far in), not the corner's cell (one there stands
     * off the wall: the stands, 30 degrees off its gun); else null
     */
    private static @Nullable Vec3 corner(Op<AiBot, Vec3> op, AiRooms.Plan plan, int i) {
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

    /**
     * the slicing after the grenade showed a foe in there alive: another grenade if one of them has one and a throw is
     * found, else held by the way in while it is in their sight (not in at it)
     */
    private static void again(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        boolean armed = false;
        for (AiBot b : op.members) armed |= b.grenades > 0;
        op.thrower = armed ? thrower(op, level, tick) : null;
        if (op.thrower != null) {
            fate("the slicing showed a foe in there: a grenade again");
            op.tries = 0;
            op.handing = Long.MIN_VALUE;
            phase(op, FRAG, tick);
            return;
        }
        held++;
        op.funnelAt = tick;
        fate("the slicing showed a foe in there: held by the way in");
        phase(op, HOLD, tick);
    }

    /** one of the entry has a foe in the room in its sight */
    private static boolean inSight(Op<AiBot, Vec3> op) {
        if (op.plan == null) return false;
        for (AiBot b : op.members)
            for (TargetMemory.Contact c : b.memory.contacts())
                if (c.state == TargetMemory.State.VISIBLE && op.plan.room(cell(c.x, c.y + 0.2, c.z)) == op.room) return true;
        return false;
    }

    /** after the stack (and its slicing): a grenade in, or in without one (or held by the way in) */
    private static void decide(Op<AiBot, Vec3> op, ServerLevel level, long tick, boolean all) {
        op.decided = true;
        // (in before all were beside it: late already, no slicing after)
        if (!all) op.sliced = true;
        entries++;
        int[] w0 = why.clone();
        boolean live = live(op, tick) || op.sliceFoe;
        boolean noFrag = op.noFrag && !live;
        op.fragPlace = op.fragSeen != Long.MIN_VALUE && !live;
        op.thrower = all && !noFrag ? thrower(op, level, tick) : null;
        if (noFrag) {
            noFragFought++;
            fate("a room fought in, no grenade: too big, or one of its side or one to be spared there");
        } else if (!all) {
            unstacked++;
            fate("in before all were beside it (" + op.members.size() + " there)");
        } else if (op.thrower == null) {
            noPlan++;
            fate("no throw found: none in the room " + (why[0] - w0[0]) + ", one of it not behind the wall " + (why[1] - w0[1]) + ", another of its side " + (why[2] - w0[2])
                    + ", a player " + (why[3] - w0[3]) + ", one to be spared " + (why[4] - w0[4]) + "; with a grenade " + armed(op));
        }
        if (op.thrower != null) phase(op, FRAG, tick);
        else in(op, level, tick);
        if (op.thrower != null && firstThrower != null) firstThrower.accept(op.thrower);
    }

    private static void advanceRest(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        switch (op.phase) {
            case FRAG -> {
                if (op.handing != Long.MIN_VALUE) {
                    hand(op, level, tick);
                    return;
                }
                AiBot t = op.thrower;
                boolean down = t == null || !AiSquads.live(t), stuck = !down && t.mover.goal() == op.front && t.mover.failed(), late = tick - op.phaseAt > FRAG_MAX;
                if (down || stuck || late) {
                    // the thrower lost before its throw (shot stepping out, no way out before the opening, out of time):
                    // another of it with a grenade throws, if one has a throw; only then in without one
                    throwerLost++;
                    if (t != null) op.tried.add(t);
                    op.tries = 0;
                    op.thrower = null;
                    op.handing = tick;
                    op.why0 = why.clone();
                    op.lostHow = down ? "down" : stuck ? "with no way out" : "out of time";
                    hand(op, level, tick);
                }
            }
            case WAIT -> {
                // (the stands: one of it in the room before its own grenade has burst)
                if (op.plan != null)
                    for (AiBot b : op.members)
                        if (!op.inEarly.contains(b) && op.plan.room(cell(b.mob.getX(), b.mob.getY(), b.mob.getZ())) == op.room) {
                            op.inEarly.add(b);
                            inBeforeBlast++;
                        }
                if (tick - op.phaseAt > WAIT_GRACE)
                    for (int i = 0; i < op.members.size() && i < op.places.size(); i++) {
                        AiBot b = op.members.get(i);
                        long c = op.places.get(i)[1];
                        double dx = b.mob.getX() - BlockPos.getX(c) - 0.5, dz = b.mob.getZ() - BlockPos.getZ(c) - 0.5;
                        if (!op.offEarly.contains(b) && dx * dx + dz * dz > OFF_PLACE * OFF_PLACE) {
                            op.offEarly.add(b);
                            offBeforeBlast++;
                        }
                    }
                Entity g = level.getEntity(op.fragId);
                if (g == null || g.isRemoved() || tick - op.phaseAt > AiGrenades.FUSE + 10) go(op, level, tick);
            }
            case HOLD -> {
                // (a foe of the room in sight of one of them: still held)
                if (inSight(op)) op.funnelAt = tick;
                boolean stale = tick - op.funnelAt > HOLD_STALE, late = tick - op.phaseAt > HOLD_MAX;
                if (late) heldOut++;
                if (stale || late) {
                    fate("held by the way in " + (tick - op.phaseAt) + " ticks, in: " + (late ? "out of time" : "the foe no more gone after"));
                    go(op, level, tick);
                }
            }
            case GO -> {
                if (op.done.containsAll(op.members) || tick - op.phaseAt > GO_MAX) {
                    // (the stands: from in to all of it there, those it went in with)
                    if (op.done.containsAll(op.members) && !op.members.isEmpty()) {
                        goTicks += tick - op.phaseAt;
                        goes++;
                    }
                    phase(op, OVER, tick);
                }
            }
            default -> {
            }
        }
    }

    private static void phase(Op<AiBot, Vec3> op, int phase, long tick) {
        op.phase = phase;
        op.phaseAt = tick;
        if (phase == FRAG) fragLast = tick;
        if (phase == GO) goLast = tick;
    }

    /** a lost thrower's grenade to another of the entry: looked for as soon as a throw may be worked out this tick, for HAND_MAX at most */
    static final int HAND_MAX = 20;

    private static void hand(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        int armed = 0;
        for (AiBot b : op.members) if (b.grenades > 0 && !op.tried.contains(b)) armed++;
        if (armed > 0 && !AiGrenades.planFree(level, tick) && tick - op.handing < HAND_MAX) return;
        op.thrower = armed > 0 ? thrower(op, level, tick) : null;
        // a soldier reloading or lying may be ready in a moment
        if (op.thrower == null && armed > 0 && tick - op.handing < HAND_MAX && why[0] == op.why0[0] && why[1] == op.why0[1] && why[2] == op.why0[2] && why[3] == op.why0[3] && why[4] == op.why0[4]) return;
        op.handing = Long.MIN_VALUE;
        if (op.thrower != null) {
            handedOn++;
            fate("thrower " + op.lostHow + ", handed on");
            phase(op, FRAG, tick);
            return;
        }
        fate("thrower " + op.lostHow + ", in without one: " + (armed == 0 ? "none else with a grenade" : "no throw found: none in the room " + (why[0] - op.why0[0])
                + ", one of it not behind the wall " + (why[1] - op.why0[1]) + ", another of its side " + (why[2] - op.why0[2]) + ", a player " + (why[3] - op.why0[3]) + ", one to be spared " + (why[4] - op.why0[4])));
        in(op, level, tick);
    }

    /** in with no grenade: at once, or held beside the way in while a foe that shot one of them down there is gone after */
    private static void in(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        if (op.funnelAt != Long.MIN_VALUE && tick - op.funnelAt <= HOLD_STALE) {
            held++;
            fate("held by the way in: a foe in there shot one of them down, no grenade");
            phase(op, HOLD, tick);
        } else go(op, level, tick);
    }

    private static void fate(String s) {
        if (fates.size() < 256) fates.add(s);
    }

    /** of the entry, those with a grenade, as words (the stands) */
    private static String armed(Op<AiBot, Vec3> op) {
        int n = 0;
        for (AiBot b : op.members) if (b.grenades > 0) n++;
        return n + " of " + op.members.size();
    }

    private static boolean powder() {
        return ReaimTimes.text(FILLING_KEY, "he").trim().equalsIgnoreCase("powder");
    }

    /**
     * The one of the entry that throws: it has a grenade, and (the way in open) a throw from before the opening is
     * found before it steps out; behind a shut door none can be found yet, it opens the door first. Null: no grenade.
     */
    private static @Nullable AiBot thrower(Op<AiBot, Vec3> op, ServerLevel level, long tick) {
        AiRooms.Way way = op.way;
        if (!frag || !AiGrenades.on || !ReaimTimes.flag(FRAG_KEY, true) || op.aim == Vec3.ZERO || way == null) return null;
        op.hurts = powder() ? POWDER_HURTS : HE_HURTS;
        for (AiBot b : op.members) {
            if (b.grenades <= 0 || b.gunner.reloading() || b.prone.lying() || op.tried.contains(b)) continue;
            if (way.door) return b;
            if (!AiGrenades.mayPlan(level, tick)) return null;
            VoxelRay.Source src = AiBots.voxels(level);
            Vec3 from = mid(op.front, 0).add(op.offX, 0, op.offZ);
            return AiGrenades.planStick(level, from.x, from.y + b.mob.getEyeHeight(), from.z, op.aim, at -> safe(op, level, src, b.mob, at)) != null ? b : null;
        }
        return null;
    }

    /** the thrower: out before the way in, its door opened, the grenade in; then back beside it as its arm goes over */
    private static void frag(Op<AiBot, Vec3> op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        AiRooms.Way way = op.way;
        if (way == null) return;
        bot.mover.costs(PathSearch.Cost.NONE);
        bot.mover.goTo(op.front, 0.15, AiSoldier.RUN, op.offX, op.offZ);
        if (!bot.mover.arrived()) return;
        Mob m = bot.mob;
        for (long at : way.cells) AiDoors.open(level, m, BlockPos.of(at));
        if ((tick - op.phaseAt) % FRAG_EVERY != 0 || !AiGrenades.mayPlan(level, tick)) return;
        VoxelRay.Source src = AiBots.voxels(level);
        AiGrenades.Throw t = AiGrenades.planStick(level, m.getX(), m.getY() + m.getEyeHeight(), m.getZ(), op.aim, at -> safe(op, level, src, m, at));
        if (t == null) {
            if (++op.tries >= FRAG_TRIES) {
                noThrow++;
                fate("stepped out and threw none");
                in(op, level, tick);
            }
            return;
        }
        op.fragId = s.threwInto(bot, level, t, powder() ? EnumGrenadeFilling.POWDER : EnumGrenadeFilling.HE, tick).getId();
        frags++;
        if (op.fragPlace) fragsFought++;
        fate(op.fragPlace ? "thrown (a room fought in)" : "thrown");
        phase(op, WAIT, tick);
        go(bot, op.places.get(op.members.indexOf(bot))[1], 0.35);
    }

    /**
     * Whether a burst here harms none of the thrower's own: it is in the room (over one of its cells); those of the
     * entry are all of them off it behind the wall at their places beside the way in (AiGrenades.shielded, standing);
     * any other of its side is out of the reach its blast hurts in (op.hurts) or all of it behind blocks from it where
     * it is (and is held there till the burst: sheltered); none to be spared (spared) in the room, nor in that reach
     * unless behind blocks.
     */
    private static boolean safe(Op<AiBot, Vec3> op, ServerLevel level, VoxelRay.Source src, Mob thrower, Vec3 b) {
        AiRooms.Plan plan = op.plan;
        if (plan == null || plan.room(BlockPos.asLong(Mth.floor(b.x), BlockPos.getY(plan.mid[op.room]), Mth.floor(b.z))) != op.room) {
            why[0]++;
            return false;
        }
        double s2 = op.hurts * op.hurts;
        for (AiBot o : AiBots.bots(level)) {
            if (!o.mob.isAlive() || o.mob != thrower && !AiTeams.own(thrower, o.mob)) continue;
            int i = op.members.indexOf(o);
            if (i >= 0) {
                if (!shielded(src, op.places.get(i)[1], o.mob, b)) {
                    why[1]++;
                    return false;
                }
            } else if (o.mob.distanceToSqr(b) < s2 && !AiGrenades.shielded(src, o.mob.getX(), o.mob.getY(), o.mob.getZ(), o.mob.getBbHeight(), b)) {
                why[2]++;
                return false;
            }
        }
        for (Player p : level.players())
            if (!p.isSpectator() && p.isAlive() && AiTeams.own(thrower, p) && p.distanceToSqr(b) < s2
                    && !AiGrenades.shielded(src, p.getX(), p.getY(), p.getZ(), p.getBbHeight(), b)) {
                why[3]++;
                return false;
            }
        // one to be spared (a villager, a tamed pet, one named: spared) in the room or in the blast's reach (those by
        // the room found once a tick: a throw's plan asks here for many a point)
        long now = level.getGameTime();
        if (op.sparedAt != now) {
            op.sparedAt = now;
            op.spared.clear();
            Vec3 mid = mid(plan.mid[op.room], 0);
            double reach = Math.max(op.hurts, FOUGHT_REACH) + Math.sqrt(plan.size[op.room]) + 2;
            for (net.minecraft.world.entity.LivingEntity e : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new net.minecraft.world.phys.AABB(mid, mid).inflate(reach)))
                if (e.isAlive() && spared(e)) op.spared.add(EntityBody.of(e));
        }
        for (acup.gunfeel.host.Body sb : op.spared) {
            net.minecraft.world.entity.LivingEntity e = (net.minecraft.world.entity.LivingEntity) EntityBody.entity(sb);
            boolean in = plan.room(cell(e.getX(), e.getY(), e.getZ())) == op.room;
            if (in || e.distanceToSqr(b) < s2 && !AiGrenades.shielded(src, e.getX(), e.getY(), e.getZ(), e.getBbHeight(), b)) {
                why[4]++;
                return false;
            }
        }
        return true;
    }

    private static boolean shielded(VoxelRay.Source src, long slot, Mob m, Vec3 burst) {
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
            if (i >= 0) return shielded(src, op.places.get(i)[1], bot.mob, burst);
            return bot.mob.distanceToSqr(burst) >= op.hurts * op.hurts || AiGrenades.shielded(src, bot.mob.getX(), bot.mob.getY(), bot.mob.getZ(), bot.mob.getBbHeight(), burst);
        }
        return false;
    }

    /** the stands: this one's part in an entry (its phase, its number, the thrower, its place to wait at), "-" if none */
    static String describe(ServerLevel level, AiBot bot) {
        Map<Long, Op<AiBot, Vec3>> ops = AiEntryBase.ops(level);
        if (ops == null) return "-";
        for (Op<AiBot, Vec3> op : ops.values()) {
            int i = op.members.indexOf(bot);
            if (i < 0 && op.thrower != bot) continue;
            long p = i >= 0 && i < op.places.size() ? op.places.get(i)[1] : Long.MIN_VALUE;
            return String.format(java.util.Locale.ROOT, "entry[phase %d at %d, #%d of %d%s, grenade %d, wait at %s, front %d %d]", op.phase, op.phaseAt, i, op.members.size(),
                    op.thrower == bot ? ", thrower" : "", op.fragId, p == Long.MIN_VALUE ? "-" : BlockPos.getX(p) + " " + BlockPos.getZ(p),
                    BlockPos.getX(op.front), BlockPos.getZ(op.front));
        }
        return "-";
    }
}
