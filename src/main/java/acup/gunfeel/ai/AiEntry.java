package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Going into a room after a target lost in it (stage 4.5c): the ones that go after it do not walk in through the
 * doorway one after another. They come up beside it, out of the line through it, behind the wall (AiRooms.Way's cells
 * beside the opening); one of them with a grenade steps out before the opening, throws it in and steps back behind
 * the wall (a grenade with glue: it sticks where it first hits, so it comes back off no wall; thrown only where its
 * burst is in the room and harms none of its own: those of the entry behind the wall, the rest out of its reach or
 * behind blocks); it has gone off, and they go in together, each to its own side of the way in. From there on they
 * search as before. One entry a side, a target and a room; all of it is over in AiEntryBase.ENTRY_MAX ticks at most. Into a
 * trench's stretch they go so through the turn before it (AiTrenches): beside it in the stretch behind, the thrower
 * steps into the turn.
 */
public final class AiEntry {
    /** a room a foe fell in takes a grenade only this small (cells), every cell of it this near where it goes (blocks), none of its side this near where the foe fell nor in it */
    static final int FOUGHT_CELLS = AiEntryBase.FOUGHT_CELLS;
    static final double FOUGHT_REACH = AiEntryBase.FOUGHT_REACH, FOUGHT_OWN = AiEntryBase.FOUGHT_OWN;
    /** a room fought in: whether its grenade goes in, worked out again this often while they stack, ticks */
    static final int FRAG_AGAIN = AiEntryBase.FRAG_AGAIN;

    /** one a grenade into a room is kept from (AiEntryBase.spared) */
    static boolean spared(net.minecraft.world.entity.LivingEntity e) {
        return AiEntryBase.spared(EntityBody.of(e));
    }

    /** a grenade is thrown this many cells into the room, straight in through the opening */
    static final int DEEP = AiEntryBase.DEEP;
    /**
     * The others of its side (not of the entry), and those to be spared, are kept this far from the burst unless all of
     * them is behind blocks (AiBunker's and AiHatch's grenades too): as far as the filling's blast hurts a mob in NTM, twice its reach (he 15, AiGrenades.SAFE;
     * powder 10). A stand: one of the side 9.6 blocks off, in the open through the doorway, lost 9.5.
     */
    static final double HE_HURTS = AiEntryBase.HE_HURTS, POWDER_HURTS = AiEntryBase.POWDER_HURTS;
    /** the stands: why a throw was not found: none lands in the room, one of the entry not behind the wall, another of its side in reach, a player */
    public static final int[] why = AiEntryBase.why;

    /** an opening this wide at most is gone into so; wider, it is no doorway */
    static final int WIDE = AiEntryBase.WIDE;
    /** the building is read again for a side and a target this often at most, ticks */
    static final int AGAIN = AiEntryBase.AGAIN;

    private static final int STACK = AiEntryBase.STACK, SLICE = AiEntryBase.SLICE, FRAG = AiEntryBase.FRAG, WAIT = AiEntryBase.WAIT, HOLD = AiEntryBase.HOLD,
            GO = AiEntryBase.GO, OVER = AiEntryBase.OVER;

    /** what core's entry asks of 26.2 */
    static final AiEntryBase.Staff<Vec3> STAFF = new AiEntryBase.Staff<>() {
        @Override public CellSource map(Object level) { return TacticalMap.of((ServerLevel) level); }
        @Override public VoxelRay.Source voxels(Object level) { return AiBots.voxels((ServerLevel) level); }
        @Override public acup.gunfeel.host.EntityView entities(Object level) { return acup.gunfeel.host.Worlds.entities(level); }
        @Override public AiGrenadesBase.Vectors<Vec3> vectors() { return AiGrenades.VECTORS; }
        @Override public Vec3 zero() { return Vec3.ZERO; }
        @Override public boolean hidden() { return AiEntryBase.hidden(); }
        @Override public boolean sliceOn() { return AiEntryBase.sliceOn(); }
        @Override public boolean fragOn() { return AiEntryBase.fragOn(AiGrenades.on); }
        @Override public boolean powder() { return AiEntryBase.powder(); }

        @Override
        public AiGrenadesBase.@Nullable Throw<Vec3> planStick(Object level, double x, double eye, double z, Vec3 at, java.util.function.Predicate<Vec3> safe) {
            return AiGrenades.planStickBase((ServerLevel) level, x, eye, z, at, safe);
        }

        @Override
        public void go(AiBotBase b, long cell, double radius, PathSearch.Cost costs) {
            AiBot bot = (AiBot) b;
            if (bot.mover.goalIs(cell)) return;
            bot.mover.costs(costs);
            bot.mover.goTo(cell, radius, AiSoldier.RUN);
        }

        @Override
        public void goOut(AiBotBase b, long front, double ox, double oz) {
            AiBot bot = (AiBot) b;
            bot.mover.costs(PathSearch.Cost.NONE);
            bot.mover.goTo(front, 0.15, AiSoldier.RUN, ox, oz);
        }

        @Override
        public void halt(AiBotBase b) {
            AiBot bot = (AiBot) b;
            if (!bot.mover.idle()) bot.mover.stop();
        }

        @Override public void open(Object level, AiBotBase b, long cell) { AiDoors.open((ServerLevel) level, ((AiBot) b).mob, BlockPos.of(cell)); }

        @Override
        public acup.gunfeel.host.Body threwInto(Object s, AiBotBase b, Object level, AiGrenadesBase.Throw<Vec3> t, boolean powder, long tick) {
            return AiBunker.STAFF.threwInto((AiSoldier) s, (AiBot) b, level, t, powder, tick);
        }

        @Override public void stack(AiBotBase b, long until) { b.stackUntil = until; }

        @Override
        public void creep(AiBotBase b, long cell) {
            AiBot bot = (AiBot) b;
            if (bot.mover.goalIs(cell)) return;
            bot.mover.costs(PathSearch.Cost.NONE);
            bot.mover.goTo(cell, 0.35, AiSoldier.CREEP);
        }
    };

    private AiEntry() {
    }

    /**
     * The level-unload stand (LevelLeakStand): the level's entries filled as an entry under way leaves them (a room read,
     * a soldier of it, one to be spared, its places weighed and kept for the plan), without one; the unload must let it go
     * with the level.
     */
    public static void leakProbe(ServerLevel level) {
        AiEntryBase.leakProbe(STAFF, level, AiBots.bots(level).iterator().next(), level.getGameTime());
    }

    public static void forget(ServerLevel level) {
        AiEntryBase.forget(level);
    }

    /**
     * A soldier that goes after a lost target (AiSoldier.search), this tick: where it looks while the entry has it
     * (the way in), or null: it searches as before (no room there, it is in already, the entry is over).
     */
    static @Nullable Vec3 step(AiSoldier s, AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        return AiEntryBase.search(STAFF, s, bot, level, c, tick);
    }

    /**
     * Whether the target was lost in a room an entry is, or would be, made into, the entry not over, with a grenade to
     * throw in first: its squad's flanker does not go round to where it sees the place (in a room that is through the
     * way in, ahead of the entry and in the grenade's reach).
     */
    static boolean roomed(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        return AiEntryBase.roomed(STAFF, bot, level, c, tick);
    }

    /** whether an entry has (or would have) a way into the room the target was lost in: it goes in by its drill (AiHatch's way round hands over here) */
    static boolean wayIn(AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        return AiEntryBase.entryOn() && AiEntryBase.wayIn(STAFF, bot, level, c, tick);
    }

    /** where one going in looks (at its corner, or at the killer of one of it killed in there) and why */
    record Look(Vec3 at, AiThoughts.Why why) implements AiSoldierBase.Look<Vec3> {
    }

    /** one of an entry going in, this tick, no foe in its sight: where it looks (its corner, or its killed one's killer), or null (AiEntryBase.entering) */
    static @Nullable Look entering(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        Vec3 at = AiEntryBase.entering(STAFF, bot, level, tick);
        if (at == null) return null;
        byte why = AiEntryBase.lookWhy;
        return new Look(at, why == AiEntryBase.CORNER ? AiThoughts.Why.ENTRY_CORNER : why == AiEntryBase.HELD ? AiThoughts.Why.ENTRY_HELD : AiThoughts.Why.ENTRY_KILLER);
    }

    /**
     * One of an entry going to its throw (FRAG), this tick, a foe not in its sight (AiSoldier.decide): the throw through,
     * whatever else it heard or lost sight of; where it looks, or null (not one of such an entry, or not its thrower now).
     * A sound or a foe gone from sight turned its mind to them and none led it to the opening: the grenade was given up
     * at FRAG_MAX, handed on to one that never got the opening either, and in they went with none, into the foe's fire.
     * Each of the entry moves it on (a lost thrower's grenade handed on); its thrower steps out and throws, unless shot
     * at since its throw began.
     */
    static @Nullable Vec3 throwing(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        return AiEntryBase.throwing(STAFF, s, bot, level, tick);
    }

    /**
     * One of an entry whose grenade is thrown and not burst yet: its place beside the way in, out of the blast, kept
     * whatever it sees (one in sight of a foe round the turn would step into the blast to fight); else null.
     */
    static @Nullable Long sheltered(AiBot bot, ServerLevel level) {
        return AiEntryBase.sheltered(STAFF, bot, level);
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
        return AiEntryBase.holds(STAFF, bot, level);
    }

    /** whether it is one of an entry going on (or its thrower): not held by another's grenade (AiBunker.holds) */
    static boolean going(AiBot bot, ServerLevel level) {
        return AiEntryBase.going(bot, level);
    }

    /** the room it goes into, now (AiEntryBase.primedNow), its plan and room; else null */
    static AiEntryBase.@Nullable Primed primed(AiBot bot, long tick) {
        return AiEntryBase.primedNow(bot.serverLevel(), bot, tick);
    }

    /** a grenade thrown into a room before an entry that does this mob no harm where it is (AiEntryBase.keeps) */
    static boolean keeps(ServerLevel level, AiBot bot, int grenade, Vec3 burst, VoxelRay.Source src) {
        return AiEntryBase.keeps(level, bot, grenade, burst, src, AiGrenades.VECTORS);
    }

    /** the stands: this one's part in an entry (its phase, its number, the thrower, its place to wait at), "-" if none */
    static String describe(ServerLevel level, AiBot bot) {
        return AiEntryBase.describe(level, bot);
    }
}
