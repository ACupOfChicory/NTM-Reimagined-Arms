package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.GameMath;
import acup.gunfeel.LevelMap;
import acup.gunfeel.PosLong;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.host.Worlds;

/**
 * An entry into a room after a target lost in it (26.2's AiEntry, stage 4.5c): what an entry is and keeps (Op), the
 * level's entries by side and target, the way in found and the places beside it, those places moved out of the room's
 * sight, whether a grenade goes into a room fought in, who is to be spared, the room one going in waits for a foe in
 * (primed). Its parts and doings are still the version's (AiEntry), on these.
 */
public final class AiEntryBase {
    /** the server setting: AI soldiers stack up beside a doorway and go in together */
    public static final String KEY = "aiEntry";
    /** the server setting: a grenade goes into the room before they do */
    public static final String FRAG_KEY = "aiEntryGrenade";
    /** the server setting: its filling, he (NTM's high explosive) or powder (weaker: a smaller burst, its own may be nearer) */
    public static final String FILLING_KEY = "aiEntryGrenadeFilling";
    /** the server setting: the opening looked into from round it before they go in */
    public static final String SLICE_KEY = "aiEntrySlice";
    /**
     * The server setting: the stack out of sight of the room: a place beside the opening seen from a cell of it (a foe
     * by the side wall across the room sees one flush with the wall beside an opening two wide, a slant through it) goes
     * on along the wall away from it, STACK_OUT cells at most, to the first seen from none; none such, the least seen.
     * Each place its own cell, none in the line from another's to the opening. Once, as the entry is made; glass hides
     * nothing.
     */
    public static final String STACK_KEY = "aiEntryStackHidden";
    /**
     * The server setting: going in, the first PRIMED ticks of it, one of it waits for a foe in there (one its grenade did
     * not finish, one in a corner not seen from before the opening), and one in the room it sees is noticed as one looked
     * for (Senses.look, primed): no slower in the corner of its eye, sooner, but not at once (a player there gets the time
     * a man takes, Senses.PRIMED_MIN). The stands: a foe the blast left alive seen 10-12 ticks from the opening, not
     * noticed in them, shot first; with no grenade (slice, X1589) 21 of 49 killed in the room had not noticed it.
     */
    public static final String PRIMED_KEY = "aiEntryPrimed";
    /** off only for the stands' "before": the entry, its grenade, its slicing, its looking for a foe going in */
    public static boolean on = true, frag = true, slice = true, primedOn = true;
    /** the stands: foes in the room noticed going in after its grenade, looking for them (whether or not the sooner did it) */
    public static int primedNoticed;

    /** the entry on (its flag and its server setting) */
    public static boolean entryOn() {
        return on && ReaimTimes.flag(KEY, true);
    }

    /** whether an entry throws a grenade at all (its settings, with the AI's grenades on) */
    public static boolean fragOn(boolean grenades) {
        return frag && grenades && ReaimTimes.flag(FRAG_KEY, true);
    }

    /** the opening looked into from round it (its settings) */
    public static boolean sliceOn() {
        return slice && ReaimTimes.flag(SLICE_KEY, true);
    }

    /** the grenade's filling is powder (the setting; he by default) */
    public static boolean powder() {
        return ReaimTimes.text(FILLING_KEY, "he").trim().equalsIgnoreCase("powder");
    }

    /** the stack out of sight of the room (the setting) */
    public static boolean hidden() {
        return ReaimTimes.flag(STACK_KEY, true);
    }

    /** the room it goes into now (primed), its settings on and it on a server's level; else null */
    public static @Nullable Primed primedNow(@Nullable Object level, AiBotBase bot, long tick) {
        if (!primedOn || level == null || !entryOn() || !ReaimTimes.flag(PRIMED_KEY, true)) return null;
        return primed(level, bot, tick);
    }
    /** what an entry asks of the version: its map and voxels of a level, its entities, its vectors V and their zero */
    interface Staff<V> {
        /** 26.2: TacticalMap.of */
        CellSource map(Object level);
        /** 26.2: AiBots.voxels; goes with AiBots */
        VoxelRay.Source voxels(Object level);
        /** the level's entities (26.2: Worlds.entities) */
        EntityView entities(Object level);
        AiGrenadesBase.Vectors<V> vectors();
        /** the zero the version's entries begin with (26.2: Vec3.ZERO, the one object: a throw is none while its aim is it) */
        V zero();
        /** 26.2: AiEntry.hidden (its settings); goes with the rest of AiEntry */
        boolean hidden();
        /** 26.2: AiEntryBase.sliceOn() */
        boolean sliceOn();
        /** 26.2: AiEntryBase.fragOn(AiGrenades.on) */
        boolean fragOn();
        /** 26.2: AiEntryBase.powder() */
        boolean powder();
        /** 26.2: AiGrenades.planStickBase (timed there); goes with AiGrenades */
        AiGrenadesBase.@Nullable Throw<V> planStick(Object level, double x, double eye, double z, V at, java.util.function.Predicate<V> safe);
        /** 26.2: AiEntry's go: its goal not this cell, the costs and a run there (AiSoldier.RUN); goes with AiSoldier */
        void go(AiBotBase bot, long cell, double radius, PathSearch.Cost costs);
        /** 26.2: frag's step out: no costs, a run to the cell before the way in, off its middle by (ox, oz) */
        void goOut(AiBotBase bot, long front, double ox, double oz);
        /** 26.2: its walk stopped unless idle */
        void halt(AiBotBase bot);
        /** 26.2: AiDoors.open at the cell (a door on the way in) */
        void open(Object level, AiBotBase bot, long cell);
        /** 26.2: AiSoldier.threwInto, the filling powder or HE; the grenade thrown; goes with AiSoldier */
        Body threwInto(Object s, AiBotBase bot, Object level, AiGrenadesBase.Throw<V> t, boolean powder, long tick);
        /** 26.2: bot.stackUntil = until (the gun held up close at its place, AiPose.STACK) */
        void stack(AiBotBase bot, long until);
        /** 26.2: its goal not this cell, no costs and a creep there (AiSoldier.CREEP, radius 0.35): a slicing's next place */
        void creep(AiBotBase bot, long cell);
    }

    /** a room a foe fell in takes a grenade only this small (cells), every cell of it this near where it goes (blocks), none of its side this near where the foe fell nor in it */
    static final int FOUGHT_CELLS = 64;
    static final double FOUGHT_REACH = 6, FOUGHT_OWN = 4;
    /** a room fought in: whether its grenade goes in, worked out again this often while they stack, ticks */
    static final int FRAG_AGAIN = 10;
    /** a grenade is thrown this many cells into the room, straight in through the opening */
    static final int DEEP = 4;
    /** an opening this wide at most is gone into so; wider, it is no doorway */
    static final int WIDE = 2;
    /** the building is read again for a side and a target this often at most, ticks */
    static final int AGAIN = 100;
    /** an entry and what it knew is let go after this; ticks */
    static final int ENTRY_MAX = 1200;
    static final int STACK = 0, SLICE = 1, FRAG = 2, WAIT = 3, HOLD = 4, GO = 5, OVER = 6;
    /** the stack out of sight of the room: so many cells along the wall at most (hide) */
    static final int STACK_OUT = 4;
    /** a room weighed for what it sees (the stack, the slicing) this big at most, cells */
    static final int SLICE_CELLS = 96;
    /**
     * Slicing the pie: before a grenade or going in, those of the stack at its ends step round the opening on its outer
     * side, far to near, at most SLICE_POINTS places SLICE_FAR blocks off at most, each showing cells of the room none of
     * the earlier did, its gun on them, SLICE_DWELL ticks at each; never on the opening's line (the thrower's). A foe seen,
     * or a shot at them, ends it: they fight as ever, the entry goes on with what is known (a grenade in). All of it
     * SLICE_MAX ticks at most. The rays once, as it begins.
     */
    static final int SLICE_POINTS = 4, SLICE_DWELL = 10, SLICE_NEW = 2;
    static final double SLICE_FAR = 6;
    /** where none is off the opening's line, a look from on it (off: the stands found it costs more than it shows) */
    static final boolean SLICE_LINE = false;
    /** the stands: places stood at by those slicing; of the server's thread */
    public static int slicePoints;
    /** going in, the first PRIMED ticks of it: one of it waits for a foe in there (primed) */
    static final int PRIMED = 100;
    /** the ways to the stack: a cell before the opening seen from the room costs this many more, EXPOSED_FAR blocks off at most */
    static final float EXPOSED_COST = 4;
    static final int EXPOSED_FAR = 6;
    /** the stands: places moved out of sight, places left in it (none out of it near enough); of the server's thread */
    public static int stackMoved, stackSeen;

    /** an entry: its room and way in, its phase and the ones of it; its vectors the version's V, its ones B */
    static final class Op<B extends AiBotBase, V> {
        AiRooms.@Nullable Plan plan;
        AiRooms.@Nullable Way way;
        int room = AiRooms.OUTSIDE, phase = STACK, fragId = -1, tries, team;
        long made, phaseAt, nextPlan, lost, front = Long.MIN_VALUE;
        @Nullable B thrower;
        /** those of it that were to throw and could not (down, no way out, out of time): not asked again */
        final List<B> tried = new ArrayList<>(2);
        /** its thrower lost: since when another is looked for (MIN_VALUE: not), and why's counts then */
        long handing = Long.MIN_VALUE;
        int[] why0 = {};
        String lostHow = "";
        V aim;
        double hurts;
        /**
         * an entry into a room a foe fell in (no one known there now) whose grenade is not to go in: the room too big,
         * one of its side or one to be spared there; worked out again every FRAG_AGAIN ticks while it stacks
         */
        boolean noFrag;
        /** when noFrag was last worked out; when one of the side last went after a foe known of (alive) by this entry */
        long fragSeen = Long.MIN_VALUE, liveAt = Long.MIN_VALUE;
        /** when one of the side last went after a foe by this entry known by one of theirs it shot down (MIN_VALUE: none) */
        long funnelAt = Long.MIN_VALUE;
        /** its slicing: done (or none to do); those slicing, their places in order, the gun's aim at each, how far on, since when there */
        boolean sliced, sliceFoe, decided;
        /** the ways to the stack: cells before the opening seen from the room dear (none: as any) */
        PathSearch.Cost exposed = PathSearch.Cost.NONE;
        final List<B> slicers = new ArrayList<>(2);
        final List<long[]> arcs = new ArrayList<>(2);
        final List<V[]> arcAims = new ArrayList<>(2);
        int[] arcAt = {};
        long[] arcSince = {};
        /** its grenade (if one goes) is one into a room fought in (the stands) */
        boolean fragPlace;
        /** those to be spared by the room (spared), found at the tick sparedAt (the version's safe) */
        final List<Body> spared = new ArrayList<>(2);
        long sparedAt = Long.MIN_VALUE;
        long[] slots = {}, inner = {};
        /** where each of the entry waits, by its number: {beside the way in, a grenade going in} */
        final List<long[]> places = new ArrayList<>(4);
        double offX, offZ;
        final List<B> members = new ArrayList<>(2), done = new ArrayList<>(2);
        V door;
        /** the stands: those of it counted in the room before its grenade burst */
        final List<B> inEarly = new ArrayList<>(2), offEarly = new ArrayList<>(2);
        /** going in: when each of it came through the way in (into the room or onto the way's cells) */
        final Map<B, Long> inAt = new HashMap<>(4);
        /** one of it killed in there going in: when (the first), where its killer was; the tick the dead were last looked for */
        long downIn = Long.MIN_VALUE, deadSeen = Long.MIN_VALUE;
        @Nullable V killer;

        Op(V zero) {
            aim = zero;
            door = zero;
        }
    }

    /** each level's entries, by side and target (key) */
    static final LevelMap<Map<Long, Op<?, ?>>> OPS = new LevelMap<>();

    /** a level's entries (none: null), as the version's */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static <B extends AiBotBase, V> @Nullable Map<Long, Op<B, V>> ops(Object level) {
        return (Map) OPS.get(level);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static <B extends AiBotBase, V> Map<Long, Op<B, V>> opsMade(Object level) {
        return (Map) OPS.computeIfAbsent(level, l -> new HashMap<>());
    }

    private AiEntryBase() {
    }

    public static void forget(Object level) {
        OPS.remove(level);
    }

    static long cell(double x, double y, double z) {
        return PosLong.block(GameMath.floor(x), GameMath.floor(y + 0.2), GameMath.floor(z));
    }

    /** the middle of the cell's floor, up so far, as the version's vector (26.2's AiEntry.mid) */
    static <V> V mid(AiGrenadesBase.Vectors<V> v, long cell, double up) {
        return v.make(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + up, PosLong.blockZ(cell) + 0.5);
    }

    /**
     * One a grenade into a room before an entry is kept from (after a foe known alive or into a room fought in): a
     * villager or trader, a tamed pet, one given a name; no fighter (an AI mob, a player, a stand's target), not a wild
     * animal (a cow in the barn does not shelter the one hiding there).
     */
    static boolean spared(Body e) {
        if (AiBotsBase.fighter(e)) return false;
        return e.villager() || e.ownerReferenced() || e.customNamed();
    }

    /** the living near a point: a buffer, grown when short (EntityView.near's -(n)), emptied after each use */
    private static Body[] NEAR = new Body[16];

    /** a grenade into a room fought in: a shut room the burst covers, and none of the thrower's side nor one to be spared in it or by where the foe fell */
    static <B extends AiBotBase, V> boolean fragFought(Staff<V> staff, Op<B, V> op, Object level, B bot, long lost) {
        AiRooms.Plan plan = op.plan;
        if (plan == null || op.room < 0 || plan.size[op.room] > FOUGHT_CELLS) return false;
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        double aimX = vec.x(op.aim), aimZ = vec.z(op.aim);
        for (long cell : plan.cells()[op.room])
            if (Math.hypot(PosLong.blockX(cell) + 0.5 - aimX, PosLong.blockZ(cell) + 0.5 - aimZ) > FOUGHT_REACH) return false;
        // where the foe fell: the middle of its cell's floor (26.2's mid(lost, 0), the 0 a double)
        double ax = PosLong.blockX(lost) + 0.5, ay = PosLong.blockY(lost) + 0.0, az = PosLong.blockZ(lost) + 0.5;
        double r = Math.max(FOUGHT_OWN, Math.sqrt(plan.size[op.room]) + FOUGHT_REACH);
        EntityView view = staff.entities(level);
        // (the game's AABB(at, at).inflate(r): its min and max at, then r off each side)
        int n = view.near(EntityView.LIVING, ax - r, ay - r, az - r, ax + r, ay + r, az + r, NEAR);
        if (n < 0) {
            NEAR = new Body[-n * 2];
            n = view.near(EntityView.LIVING, ax - r, ay - r, az - r, ax + r, ay + r, az + r, NEAR);
        }
        try {
            for (int i = 0; i < n; i++) {
                Body e = NEAR[i];
                if (!e.alive() || !AiTeamsBase.own(bot.body, e) && !spared(e)) continue;
                boolean in = plan.room(cell(e.x(), e.y(), e.z())) == op.room;
                if (in) return false;
                // (the entry's own at their places beside the way in, a foe fallen by it: the throw itself keeps them out of its blast)
                if (Math.sqrt(distanceSqr(e.x(), e.y(), e.z(), ax, ay, az)) <= FOUGHT_OWN && !member(op, e)) return false;
            }
        } finally {
            java.util.Arrays.fill(NEAR, 0, n, null);
        }
        return true;
    }

    /** how far an entry's grenade hurts: an HE one (AiGrenadesBase.SAFE), a powder one; blocks */
    static final double HE_HURTS = AiGrenadesBase.SAFE, POWDER_HURTS = 10;
    /** the stands: throws found unsafe, by why: out of the room, one of the entry not shielded, another of its side, a player of it, one to be spared; of the server's thread */
    public static final int[] why = new int[5];
    /** its players: a buffer, grown when short (EntityView.players' -(n)), emptied after each use */
    private static Body[] PLAYERS = new Body[16];

    /**
     * The one of the entry that throws: it has a grenade, and (the way in open) a throw from before the opening is
     * found before it steps out; behind a shut door none can be found yet, it opens the door first. Null: no grenade.
     * (op.hurts is set once past the first test, even with none in the entry; mayPlan's no ends the search.)
     */
    static <B extends AiBotBase, V> @Nullable B thrower(Staff<V> staff, Op<B, V> op, Object level, long tick) {
        AiRooms.Way way = op.way;
        if (!staff.fragOn() || op.aim == staff.zero() || way == null) return null;
        op.hurts = staff.powder() ? POWDER_HURTS : HE_HURTS;
        for (B b : op.members) {
            if (b.grenades <= 0 || b.gunner().reloading() || b.prone().lying() || op.tried.contains(b)) continue;
            if (way.door) return b;
            if (!AiGrenadesBase.mayPlan(level, tick)) return null;
            VoxelRay.Source src = staff.voxels(level);
            AiGrenadesBase.Vectors<V> vec = staff.vectors();
            // (26.2: mid(op.front, 0).add(op.offX, 0, op.offZ), then its y and the eye)
            V m = mid(vec, op.front, 0);
            double fx = vec.x(m) + op.offX, fy = vec.y(m) + 0.0, fz = vec.z(m) + op.offZ;
            return staff.planStick(level, fx, fy + b.body.eyeHeight(), fz, op.aim, at -> safe(staff, op, level, src, b.body, at)) != null ? b : null;
        }
        return null;
    }

    /**
     * Whether a burst here harms none of the thrower's own: it is in the room (over one of its cells); those of the
     * entry are all of them off it behind the wall at their places beside the way in (AiGrenades.shielded, standing);
     * any other of its side is out of the reach its blast hurts in (op.hurts) or all of it behind blocks from it where
     * it is, as tall as it is now (and is held there till the burst: holds); none to be spared (spared) in the room,
     * nor in that reach unless behind blocks.
     */
    static <B extends AiBotBase, V> boolean safe(Staff<V> staff, Op<B, V> op, Object level, VoxelRay.Source src, Body thrower, V b) {
        AiRooms.Plan plan = op.plan;
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        double bx = vec.x(b), by = vec.y(b), bz = vec.z(b);
        if (plan == null || plan.room(PosLong.block(GameMath.floor(bx), PosLong.blockY(plan.mid[op.room]), GameMath.floor(bz))) != op.room) {
            why[0]++;
            return false;
        }
        double s2 = op.hurts * op.hurts;
        for (AiBotBase o : AiBotsBase.bots(level)) {
            if (!o.body.alive() || o.body != thrower && !AiTeamsBase.own(thrower, o.body)) continue;
            int i = indexOf(op.members, o);
            if (i >= 0) {
                if (!shielded(src, op.places.get(i)[1], o.body, bx, by, bz)) {
                    why[1]++;
                    return false;
                }
            } else if (distanceSqr(bx, by, bz, o.body.x(), o.body.y(), o.body.z()) < s2
                    && !AiGrenadesBase.shielded(src, o.body.x(), o.body.y(), o.body.z(), o.body.bbHeight(), bx, by, bz)) {
                why[2]++;
                return false;
            }
        }
        // (26.2: level.players(); EntityView.players gives those watching only too, left out here as there)
        EntityView view = staff.entities(level);
        int n = view.players(PLAYERS);
        if (n < 0) {
            PLAYERS = new Body[-n * 2];
            n = view.players(PLAYERS);
        }
        try {
            for (int i = 0; i < n; i++) {
                Body p = PLAYERS[i];
                if (!p.spectator() && p.alive() && AiTeamsBase.own(thrower, p) && distanceSqr(bx, by, bz, p.x(), p.y(), p.z()) < s2
                        && !AiGrenadesBase.shielded(src, p.x(), p.y(), p.z(), p.bbHeight(), bx, by, bz)) {
                    why[3]++;
                    return false;
                }
            }
        } finally {
            java.util.Arrays.fill(PLAYERS, 0, n, null);
        }
        // one to be spared (a villager, a tamed pet, one named: spared) in the room or in the blast's reach (those by
        // the room found once a tick: a throw's plan asks here for many a point)
        long now = Worlds.of(level).gameTime();
        if (op.sparedAt != now) {
            op.sparedAt = now;
            op.spared.clear();
            long c = plan.mid[op.room];
            double mx = PosLong.blockX(c) + 0.5, my = PosLong.blockY(c) + 0.0, mz = PosLong.blockZ(c) + 0.5;
            double reach = Math.max(op.hurts, FOUGHT_REACH) + Math.sqrt(plan.size[op.room]) + 2;
            // (the game's AABB(mid, mid).inflate(reach), the living in it, those watching only left out as there)
            int k = view.near(EntityView.LIVING, mx - reach, my - reach, mz - reach, mx + reach, my + reach, mz + reach, NEAR);
            if (k < 0) {
                NEAR = new Body[-k * 2];
                k = view.near(EntityView.LIVING, mx - reach, my - reach, mz - reach, mx + reach, my + reach, mz + reach, NEAR);
            }
            try {
                for (int i = 0; i < k; i++) {
                    Body e = NEAR[i];
                    if (e.alive() && spared(e)) op.spared.add(e);
                }
            } finally {
                java.util.Arrays.fill(NEAR, 0, k, null);
            }
        }
        for (Body e : op.spared) {
            boolean in = plan.room(cell(e.x(), e.y(), e.z())) == op.room;
            if (in || distanceSqr(bx, by, bz, e.x(), e.y(), e.z()) < s2 && !AiGrenadesBase.shielded(src, e.x(), e.y(), e.z(), e.bbHeight(), bx, by, bz)) {
                why[4]++;
                return false;
            }
        }
        return true;
    }

    /** one of the entry at its place beside the way in, standing (as tall as it is standing, whatever it is now) */
    private static boolean shielded(VoxelRay.Source src, long slot, Body m, double bx, double by, double bz) {
        return AiGrenadesBase.shielded(src, PosLong.blockX(slot) + 0.5, PosLong.blockY(slot), PosLong.blockZ(slot) + 0.5, m.height(Stance.STAND), bx, by, bz, false);
    }

    /** its index in the list, by the object (List.indexOf by equals: a bot's is its own) */
    private static int indexOf(List<? extends AiBotBase> l, AiBotBase b) {
        return l.indexOf(b);
    }

    /**
     * Whether this is a grenade thrown into a room before an entry that does this mob no harm where it is: one of the
     * entry, its place beside the way in all behind the wall from where it will burst; another of its side, out of
     * the reach its blast hurts in (op.hurts) or all of it behind blocks where it is, as tall as it is now (held there:
     * holds). It does not run from that one. The first entry with that grenade answers (the map's order).
     */
    static <V> boolean keeps(Object level, AiBotBase bot, int grenade, V burst, VoxelRay.Source src, AiGrenadesBase.Vectors<V> vec) {
        Map<Long, Op<AiBotBase, V>> ops = ops(level);
        if (ops == null) return false;
        double bx = vec.x(burst), by = vec.y(burst), bz = vec.z(burst);
        for (Op<AiBotBase, V> op : ops.values()) {
            if (op.fragId != grenade) continue;
            int i = indexOf(op.members, bot);
            if (i >= 0) return shielded(src, op.places.get(i)[1], bot.body, bx, by, bz);
            return distanceSqr(bx, by, bz, bot.body.x(), bot.body.y(), bot.body.z()) >= op.hurts * op.hurts
                    || AiGrenadesBase.shielded(src, bot.body.x(), bot.body.y(), bot.body.z(), bot.body.bbHeight(), bx, by, bz);
        }
        return false;
    }

    /**
     * Another of the side of an entry whose grenade is out, not burst yet (not of that entry): in the reach the blast
     * hurts in, all of it behind blocks from the burst where it stands, as tall as it is now. It stays there, whatever
     * it sees, till the burst: a search led one that stood behind the house's wall along it into the line through the
     * doorway, out of cover in the reach, and a blast through the doorway hurt it (the stands). In the open there it
     * runs from the grenade instead (keeps, AiSoldier.dodge). One of an entry of its own going on is not held: its
     * drill goes on (a thrower stopped so would be lost before its throw). Its side is read once, at the first entry
     * waiting for its burst.
     */
    @SuppressWarnings("unchecked")
    static <V> boolean holds(Staff<V> staff, AiBotBase bot, Object level) {
        Map<Long, Op<AiBotBase, V>> ops = ops(level);
        if (ops == null) return false;
        Body m = bot.body;
        int team = Integer.MIN_VALUE;
        boolean any = false;
        for (Op<AiBotBase, V> op : ops.values()) {
            if (op.phase < OVER && (op.members.contains(bot) || op.thrower == bot)) return false;
            any |= op.phase == WAIT;
        }
        if (!any) return false;
        for (Op<AiBotBase, V> op : ops.values()) {
            if (op.phase != WAIT) continue;
            // its side's entry (the side, not the grenade's owner: one shot down after its throw is no owner of it)
            if (team == Integer.MIN_VALUE) team = AiSquadsBase.teamOf(bot).hashCode();
            if (op.team != team) continue;
            // (26.2: level.getEntity(id), null or isRemoved; byId is that lookup, removed() its isRemoved)
            Body g = staff.entities(level).byId(op.fragId);
            if (g == null || g.removed()) continue;
            V b = (V) AiGrenadesBase.predicted(level, g);
            if (b == null) b = op.aim;
            AiGrenadesBase.Vectors<V> vec = staff.vectors();
            double bx = vec.x(b), by = vec.y(b), bz = vec.z(b);
            if (distanceSqr(bx, by, bz, m.x(), m.y(), m.z()) < op.hurts * op.hurts && AiGrenadesBase.shielded(staff.voxels(level), m.x(), m.y(), m.z(), m.bbHeight(), bx, by, bz)) return true;
        }
        return false;
    }

    /** whether it is one of an entry going on (or its thrower): not held by another's grenade (AiBunker.holds) */
    static boolean going(AiBotBase bot, Object level) {
        Map<Long, Op<AiBotBase, Object>> ops = ops(level);
        if (ops == null) return false;
        for (Op<AiBotBase, Object> op : ops.values()) if (op.phase < OVER && (op.members.contains(bot) || op.thrower == bot)) return true;
        return false;
    }

    /** the game's Vec3 a.distanceToSqr(b): b less a (its javap: the other's less its own), squared and summed in its order (distanceTo: its root) */
    static double distanceSqr(double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        return dx * dx + dy * dy + dz * dz;
    }

    private static boolean member(Op<?, ?> op, Body e) {
        for (AiBotBase m : op.members) if (m.body == e) return true;
        return false;
    }

    static long key(AiBotBase bot, TargetMemory.Contact c) {
        return (long) AiSquadsBase.teamOf(bot).hashCode() << 32 | c.id & 0xFFFFFFFFL;
    }

    /**
     * A fault in an entry: it does not stop the server. The entry for this side and target is put aside (one with no
     * room, kept as any other: none is made again for a while), the soldier searches as before; a line in the debug
     * log (AiRooms.fault).
     */
    static <B extends AiBotBase, V> void failed(Staff<V> staff, B bot, Object level, TargetMemory.Contact c, long tick, RuntimeException e) {
        long lost = cell(c.lostX, c.lostY, c.lostZ);
        AiRooms.fault("going into a room", lost, e);
        Op<B, V> none = new Op<>(staff.zero());
        none.made = none.phaseAt = tick;
        none.nextPlan = tick + AGAIN;
        none.lost = lost;
        AiEntryBase.<B, V>opsMade(level).put(key(bot, c), none);
    }

    /**
     * A soldier (s, the version's AiSoldier) that goes after a lost target, this tick: where it looks while the entry
     * has it (the way in), or null: it searches as before (no room there, it is in already, the entry is over). A fault
     * puts the entry aside ({@link #failed}).
     */
    static <B extends AiBotBase, V> @Nullable V search(Staff<V> staff, Object s, B bot, Object level, TargetMemory.Contact c, long tick) {
        try {
            Op<B, V> op = find(staff, bot, level, c, tick);
            AiRooms.Plan plan = op.plan;
            if (plan == null || op.way == null) return null;
            advance(staff, op, level, tick);
            return step(staff, op, plan, s, bot, level, tick);
        } catch (RuntimeException e) {
            failed(staff, bot, level, c, tick, e);
            return null;
        }
    }

    /**
     * Whether the target was lost in a room an entry is, or would be, made into, the entry not over, with a grenade to
     * throw in first (its settings: staff.fragOn): its squad's flanker does not go round to where it sees the place (in
     * a room that is through the way in, ahead of the entry and in the grenade's reach).
     */
    static <B extends AiBotBase, V> boolean roomed(Staff<V> staff, B bot, Object level, TargetMemory.Contact c, long tick) {
        if (!staff.fragOn()) return false;
        try {
            Op<B, V> op = find(staff, bot, level, c, tick);
            if (op.way == null || op.phase >= GO) return false;
            // no grenade to throw in: one in the room ahead of them spoils nothing
            if (bot.grenades > 0) return true;
            for (B m : op.members) if (m.grenades > 0) return true;
            return false;
        } catch (RuntimeException e) {
            failed(staff, bot, level, c, tick, e);
            return false;
        }
    }

    /** whether an entry has (or would have) a way into the room the target was lost in, the entry not over */
    static <B extends AiBotBase, V> boolean wayIn(Staff<V> staff, B bot, Object level, TargetMemory.Contact c, long tick) {
        try {
            Op<B, V> op = find(staff, bot, level, c, tick);
            return op.way != null && op.phase != OVER;
        } catch (RuntimeException e) {
            failed(staff, bot, level, c, tick, e);
            return false;
        }
    }

    /** the stands: this one's part in an entry (its phase, its number, the thrower, its place to wait at), "-" if none */
    static String describe(Object level, AiBotBase bot) {
        Map<Long, Op<AiBotBase, Object>> ops = ops(level);
        if (ops == null) return "-";
        for (Op<AiBotBase, Object> op : ops.values()) {
            int i = op.members.indexOf(bot);
            if (i < 0 && op.thrower != bot) continue;
            long p = i >= 0 && i < op.places.size() ? op.places.get(i)[1] : Long.MIN_VALUE;
            return String.format(java.util.Locale.ROOT, "entry[phase %d at %d, #%d of %d%s, grenade %d, wait at %s, front %d %d]", op.phase, op.phaseAt, i, op.members.size(),
                    op.thrower == bot ? ", thrower" : "", op.fragId, p == Long.MIN_VALUE ? "-" : PosLong.blockX(p) + " " + PosLong.blockZ(p),
                    PosLong.blockX(op.front), PosLong.blockZ(op.front));
        }
        return "-";
    }

    /**
     * The level-unload stand (LevelLeakStand): the level's entries filled as an entry under way leaves them (a room read,
     * a soldier of it, one to be spared, its places weighed and kept for the plan), without one; the unload must let it go
     * with the level. bot: one of the level's AI mobs.
     */
    static <B extends AiBotBase, V> void leakProbe(Staff<V> staff, Object level, B bot, long tick) {
        long cell = PosLong.block(bot.body.blockX(), bot.body.blockY(), bot.body.blockZ());
        it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap rooms = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
        rooms.defaultReturnValue(AiRooms.OUTSIDE);
        rooms.put(cell, 0);
        AiRooms.Plan plan = new AiRooms.Plan(new int[] {1}, new long[] {cell}, new AiRooms.Way[0], false, rooms, new byte[1], new long[0], new long[0], new AiRooms.Window[0]);
        Op<B, V> op = new Op<>(staff.zero());
        op.plan = plan;
        op.room = 0;
        op.made = op.phaseAt = tick;
        op.members.add(bot);
        op.spared.add(bot.body);
        op.places.add(new long[] {cell, cell});
        AiEntryBase.<B, V>opsMade(level).put(Long.MIN_VALUE, op);
        hide(staff, op, level, plan, new AiRooms.Way(new long[] {cell}, Dirs.N, 0, AiRooms.OUTSIDE, 1, false, new long[] {cell}, new long[] {cell}), 0);
    }

    /** the side's entry after this target (made, made anew, or shared with another of the same way in) */
    static <B extends AiBotBase, V> Op<B, V> find(Staff<V> staff, B bot, Object level, TargetMemory.Contact c, long tick) {
        Map<Long, Op<B, V>> ops = opsMade(level);
        long key = key(bot, c), lost = cell(c.lostX, c.lostY, c.lostZ);
        Op<B, V> op = ops.get(key);
        // (news only where it was lost there since this entry was made: two of the side that lost it in two places before
        // would each make the entry anew after the other's, and none of it ever got in)
        boolean moved = op != null && lost != op.lost && c.placedTick > op.made && (op.plan == null || op.plan.room(lost) != op.room);
        if (op == null || tick - op.made > ENTRY_MAX || moved && tick >= op.nextPlan && (op.phase == STACK || op.phase == OVER)) {
            if (ops.size() > 64) ops.values().removeIf(o -> tick - o.made > ENTRY_MAX);
            op = make(staff, level, bot, lost, tick);
            op.team = (int) (key >> 32);
            // one entry a side and a way in: another target lost in the same room is gone after by the same ones
            if (op.way != null)
                for (Op<B, V> o : ops.values())
                    // (not one gone in already: a foe found in there after is a room to take again, its grenade first)
                    if (o != op && o.team == op.team && o.front == op.front && o.way != null && o.phase < GO && tick - o.made <= ENTRY_MAX) {
                        op = o;
                        break;
                    }
            ops.put(key, op);
        }
        // a foe known of (alive) gone after by this entry: its drill as ever, a grenade in where one goes (the entry is
        // one a side, another target in the same room shares it)
        if (!c.place) {
            op.liveAt = tick;
            if (c.mateDown != Long.MIN_VALUE) op.funnelAt = tick;
        }
        // a room fought in (the foe known of fallen there): whether a grenade goes in, worked out again while they
        // stack (those of its side or to be spared step in and out), on the entry it has (one made while the foe was
        // alive, by AiSoldier's flank check, is the same entry)
        else if (op.way != null && op.phase == STACK && (op.fragSeen == Long.MIN_VALUE || tick - op.fragSeen >= FRAG_AGAIN)) {
            boolean first = op.fragSeen == Long.MIN_VALUE, no = !fragFought(staff, op, level, bot, lost);
            op.fragSeen = tick;
            if (first || no != op.noFrag)
                fate("a room fought in: " + (no ? "no grenade" : "a grenade may go in") + ", room cells " + (op.plan == null || op.room < 0 ? -1 : op.plan.size[op.room]));
            op.noFrag = no;
        }
        return op;
    }

    /** the room the target was lost in, the nearest way into it one or two wide with a place beside it, and the places */
    static <B extends AiBotBase, V> Op<B, V> make(Staff<V> staff, Object level, B bot, long lost, long tick) {
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        Op<B, V> op = new Op<>(staff.zero());
        op.made = op.phaseAt = tick;
        op.nextPlan = tick + AGAIN;
        op.lost = lost;
        AiRooms.Plan plan = AiTrenches.place(staff.map(level), lost);
        if (plan == null) return op;
        int room = plan.room(lost);
        if (room == AiRooms.OUTSIDE) return op;
        double best = Double.MAX_VALUE;
        for (AiRooms.Way w : plan.waysOf(room)) {
            long[] out = w.beside(w.other(room));
            if (w.width > WIDE || out.length == 0 || w.cells.length == 0) continue;
            // the game's mid(out[0], 0).distanceToSqr(its place)
            double d = distanceSqr(PosLong.blockX(out[0]) + 0.5, PosLong.blockY(out[0]) + 0.0, PosLong.blockZ(out[0]) + 0.5, bot.body.x(), bot.body.y(), bot.body.z());
            if (d >= best) continue;
            best = d;
            op.way = w;
        }
        AiRooms.Way w = op.way;
        if (w == null) return op;
        op.plan = plan;
        op.room = room;
        op.slots = w.beside(w.other(room));
        // two more behind those where the wall goes on; a grenade going in, each is a cell further from the way in
        long[] far = w.far(w.other(room)), far2 = w.far2(w.other(room));
        for (int i = 0; i < op.slots.length; i++) op.places.add(new long[] {op.slots[i], far[i]});
        for (int i = 0; i < op.slots.length; i++)
            if (far[i] != op.slots[i] && far2[i] != far[i]) op.places.add(new long[] {far[i], far2[i]});
        op.inner = w.beside(room);
        if (staff.hidden()) hide(staff, op, level, plan, w, room);
        // looked at from beside it: the opening's cell at the far end from the room; before it, the cell a thrower steps
        // out to (at a trench's turn, the turn)
        long end = room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(room);
        op.door = mid(vec, end, 1.1);
        op.front = w.front(room);
        // the thrower stands so that its hand (a quarter of a block to its right), not its middle, is before the opening's
        // middle; in a trench's turn, one wide, in its middle (off it, the hand is at the wall)
        if (w.turn < 0) {
            op.offX = 0.25 * Dirs.DZ[in];
            op.offZ = -0.25 * Dirs.DX[in];
        }
        // where a grenade goes: straight in through the opening, DEEP cells into the room (the room's corners by the wall
        // with the way in cannot be thrown at from before it; the burst reaches them)
        // (round a turn two wide, from the cell thrown from, over the rest of the turn)
        long first = w.turn >= 0 ? op.front : room == w.b ? w.cells[w.cells.length - 1] : w.cells[0];
        for (int k = 1, got = 0; k <= DEEP + 1 && got < DEEP; k++) {
            long c = PosLong.block(PosLong.blockX(first) + Dirs.DX[in] * k, PosLong.blockY(first), PosLong.blockZ(first) + Dirs.DZ[in] * k);
            if (plan.room(c) != room) {
                if (got > 0 || w.turn < 0) break;
                continue;
            }
            op.aim = mid(vec, c, 0);
            got++;
        }
        return op;
    }

    /** hide()'s work for a plan's way in to a room, kept while the plan is: the places as moved, the ways' cost */
    private record Hidden(long[][] places, PathSearch.Cost cost) {
    }

    private static final Map<AiRooms.Plan, Map<Long, Hidden>> HIDDEN = new WeakHashMap<>();

    /**
     * The stack out of sight of the room: a place beside the opening seen from a cell of it (a foe by the side wall
     * across the room sees one flush with the wall beside an opening two wide, a slant through it) goes on along the
     * wall away from it, STACK_OUT cells at most, to the first seen from none; none such, the least seen. Each place
     * its own cell, none in the line from another's to the opening. Once, as the entry is made; glass hides nothing.
     */
    static <V> void hide(Staff<V> staff, Op<?, V> op, Object level, AiRooms.Plan plan, AiRooms.Way w, int room) {
        long key = (op.front * 31) ^ room;
        Hidden h;
        synchronized (HIDDEN) {
            h = HIDDEN.computeIfAbsent(plan, p -> new HashMap<>()).get(key);
        }
        if (h != null && h.places.length == op.places.size()) {
            for (int i = 0; i < h.places.length; i++) op.places.set(i, h.places[i].clone());
            op.exposed = h.cost;
            return;
        }
        hide0(staff, op, level, plan, w, room);
        long[][] kept = new long[op.places.size()][];
        for (int i = 0; i < kept.length; i++) kept[i] = op.places.get(i).clone();
        synchronized (HIDDEN) {
            HIDDEN.get(plan).put(key, new Hidden(kept, op.exposed));
        }
    }

    private static <V> void hide0(Staff<V> staff, Op<?, V> op, Object level, AiRooms.Plan plan, AiRooms.Way w, int room) {
        if (room < 0 || plan.size[room] > SLICE_CELLS) {
            fate("stack: the room too big to weigh what it sees (" + (room < 0 ? -1 : plan.size[room]) + " cells)");
            return;
        }
        long[] cells = plan.cells()[room];
        VoxelRay.Source src = staff.voxels(level);
        long end = room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        // before the opening, the cells seen from the room: dear on the ways to the stack (they come round to it, not
        // across what the room sees)
        int out = Dirs.opposite(w.in(room)), ex = PosLong.blockX(end), ey = PosLong.blockY(end), ez = PosLong.blockZ(end);
        it.unimi.dsi.fastutil.longs.LongOpenHashSet dear = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (int dx = -EXPOSED_FAR; dx <= EXPOSED_FAR; dx++)
            for (int dz = -EXPOSED_FAR; dz <= EXPOSED_FAR; dz++) {
                if (dx * Dirs.DX[out] + dz * Dirs.DZ[out] < 1 || dx * dx + dz * dz > EXPOSED_FAR * EXPOSED_FAR) continue;
                long c = PosLong.block(ex + dx, ey, ez + dz);
                if (plan.room(c) == room || !stand(src, c)) continue;
                if (seen(src, cells, c, 1) > 0) dear.add(c);
            }
        if (!dear.isEmpty()) op.exposed = (x, y, z) -> y == ey && dear.contains(PosLong.block(x, y, z)) ? EXPOSED_COST : 0F;
        // the opening's mouth (26.2's mid(end, 1.1)): only its x and z are read
        double mouthX = PosLong.blockX(end) + 0.5, mouthZ = PosLong.blockZ(end) + 0.5;
        java.util.Set<Long> taken = new java.util.HashSet<>();
        for (int i = 0; i < op.places.size(); i++) {
            long[] pl = op.places.get(i);
            int seen = seen(src, cells, pl[0]);
            if (seen == 0 && taken.add(pl[0])) continue;
            // on along the wall: the way from the place to the one behind it (else away from the opening)
            int dx = Integer.signum(PosLong.blockX(pl[1]) - PosLong.blockX(pl[0])), dz = Integer.signum(PosLong.blockZ(pl[1]) - PosLong.blockZ(pl[0]));
            if (dx == 0 && dz == 0) {
                dx = Integer.signum(PosLong.blockX(pl[0]) - PosLong.blockX(end));
                dz = Integer.signum(PosLong.blockZ(pl[0]) - PosLong.blockZ(end));
                if (dx != 0 && dz != 0) dz = 0;
            }
            long best = taken.contains(pl[0]) ? Long.MIN_VALUE : pl[0], c = pl[0];
            int least = taken.contains(pl[0]) ? Integer.MAX_VALUE : seen;
            for (int k = 0; k < STACK_OUT && least > 0; k++) {
                long n = PosLong.block(PosLong.blockX(c) + dx, PosLong.blockY(c), PosLong.blockZ(c) + dz);
                if (!stand(src, n) || plan.room(n) >= 0 && plan.room(n) == room) break;
                c = n;
                if (taken.contains(c) || inLine(op, i, c, mouthX, mouthZ)) continue;
                int sn = seen(src, cells, c);
                if (sn < least) {
                    least = sn;
                    best = c;
                }
            }
            if (best == Long.MIN_VALUE) continue;
            if (best != pl[0]) {
                // (where it steps back to for the grenade: on beyond it, a cell of its own out of the room; else there)
                long behind = PosLong.block(PosLong.blockX(best) + dx, PosLong.blockY(best), PosLong.blockZ(best) + dz);
                boolean free = stand(src, behind) && plan.room(behind) != room && !taken.contains(behind);
                for (long[] o : op.places) free &= o == pl || o[0] != behind;
                pl[0] = best;
                pl[1] = free ? behind : best;
                stackMoved++;
            }
            if (least > 0) stackSeen++;
            taken.add(pl[0]);
        }
        StringBuilder f = new StringBuilder("stack:");
        for (long[] pl : op.places) f.append(' ').append(PosLong.blockX(pl[0])).append(' ').append(PosLong.blockZ(pl[0])).append(" seen by ").append(seen(src, cells, pl[0])).append(';');
        fate(f + " before the opening dear " + dear.size());
    }

    /** a soldier may stand there: room for it, ground under it */
    static boolean stand(VoxelRay.Source src, long c) {
        int x = PosLong.blockX(c), y = PosLong.blockY(c), z = PosLong.blockZ(c);
        return Voxel.open(src.voxel(x, y, z)) && Voxel.open(src.voxel(x, y + 1, z)) && !Voxel.open(src.voxel(x, y - 1, z));
    }

    /** the room's cells that see one standing there (its chest or head, from theirs) */
    static int seen(VoxelRay.Source src, long[] cells, long at) {
        return seen(src, cells, at, Integer.MAX_VALUE);
    }

    /** the same, counted up to enough at most */
    static int seen(VoxelRay.Source src, long[] cells, long at, int enough) {
        double ax = PosLong.blockX(at) + 0.5, ay = PosLong.blockY(at), az = PosLong.blockZ(at) + 0.5;
        int n = 0;
        for (long r : cells) {
            double rx = PosLong.blockX(r) + 0.5, ry = PosLong.blockY(r), rz = PosLong.blockZ(r) + 0.5;
            if ((VoxelRay.clear(src, rx, ry + 1.5, rz, ax, ay + 1.5, az, Voxel.SIGHT) || VoxelRay.clear(src, rx, ry + 1.0, rz, ax, ay + 1.0, az, Voxel.SIGHT)) && ++n >= enough) break;
        }
        return n;
    }

    /** a place there would stand in the line from one of the places before it to the opening (its gun on it) */
    static boolean inLine(Op<?, ?> op, int upTo, long c, double mouthX, double mouthZ) {
        double cx = PosLong.blockX(c) + 0.5, cz = PosLong.blockZ(c) + 0.5;
        for (int j = 0; j < upTo; j++) {
            long p = op.places.get(j)[0];
            double px = PosLong.blockX(p) + 0.5, pz = PosLong.blockZ(p) + 0.5, vx = mouthX - px, vz = mouthZ - pz, len = vx * vx + vz * vz;
            if (len < 1e-6) continue;
            double t = ((cx - px) * vx + (cz - pz) * vz) / len;
            if (t <= 0 || t >= 1) continue;
            double ox = px + vx * t - cx, oz = pz + vz * t - cz;
            if (ox * ox + oz * oz < 0.5 * 0.5) return true;
        }
        return false;
    }

    /** the room it goes into, now (PRIMED), its plan and room; else null (the version asks its settings first) */
    static @Nullable Primed primed(Object level, AiBotBase bot, long tick) {
        Map<Long, Op<?, ?>> ops = OPS.get(level);
        if (ops == null) return null;
        for (Op<?, ?> op : ops.values())
            if (op.phase == GO && op.plan != null && tick - op.phaseAt <= PRIMED && op.members.contains(bot)) return new Primed(op.plan, op.room);
        return null;
    }

    record Primed(AiRooms.Plan plan, int room) {
        boolean in(Body e) {
            return plan.room(cell(e.x(), e.y(), e.z())) == room;
        }
    }

    // ---- the drill's clock (N12a): its parts, as the time comes, with no doings of the soldiers ----

    /** all of the slicing this long at most, ticks */
    static final int SLICE_MAX = 160;
    /** the thrower has this long to step out and throw, ticks */
    static final int FRAG_MAX = 60;
    /** a lost thrower's grenade to another of the entry: looked for as soon as a throw may be worked out this tick, for HAND_MAX at most */
    static final int HAND_MAX = 20;
    /** beside the way in they wait this long for a second one, and this long at most to get there; ticks */
    static final int WAIT_SECOND = 100, STACK_MAX = 400;
    /** in they go this long at most, ticks */
    static final int GO_MAX = 100;
    /**
     * Going in, the first ENTER_AIM ticks after the way in: its gun and eyes on the dead corner of its side (26.2's
     * AiEntry.entering), whatever it heard or was hit by from where it does not see (a foe in sight it fights). The
     * stands (slice, X1589): of 49 killed in the room by one by the side wall, 17 were looking away as it came into
     * sight (a noise, a hit, an answer had turned them), 21 had not noticed it, it fired first in 45. One of it killed
     * in there going in: those not in yet hold by the way in HOLD_AFTER ticks, their guns on where the shot came from
     * (not in one by one after it into the same gun: the stands, the second killed 6 to 14 ticks after).
     */
    static final int ENTER_AIM = 20, HOLD_AFTER = 60;
    /**
     * a foe in the room that shot one of the side down at its way in (TargetMemory.Contact.mateDown), no grenade to go in
     * first: they hold beside it, out of its line, and fight what shows; in when none goes after that foe for HOLD_STALE
     * ticks (forgotten, or seen and fought), or after HOLD_MAX
     */
    static final int HOLD_STALE = 40, HOLD_MAX = 400;
    /** the stands: entries begun, grenades thrown in before one, throwers that stepped out and did not throw */
    public static int entries, frags, noThrow, noFragFought;
    /** the stands: of frags, those into a room fought in (the entry weighed as one, no foe known alive gone after by it) */
    public static int fragsFought;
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
    /** the stands: entries held by the way in, and gone in after their HOLD_MAX */
    public static int held, heldOut;
    /** the stands: slicings begun, foes seen in the room by them */
    public static int slices, sliceSeen;
    /** the stands: entries all of whose went in, and their ticks from in to all of them in their places there */
    public static int goes;
    public static long goTicks;
    /** the stands: how each entry's grenade went, in order (the stand takes them per round); of the server's thread */
    public static final List<String> fates = new ArrayList<>();
    /** the stands: told of each entry's first thrower as its step out begins (the trench stand downs it there); null: none */
    public static java.util.function.@Nullable Consumer<AiBotBase> firstThrower;
    /** when an entry last went to its throw (FRAG), last went in (GO) */
    static long fragLast = Long.MIN_VALUE, goLast = Long.MIN_VALUE;

    static void fate(String s) {
        if (fates.size() < 256) fates.add(s);
    }

    /** the entry's next part, when its time has come (whoever of it thinks first this tick) */
    static <B extends AiBotBase, V> void advance(Staff<V> staff, Op<B, V> op, Object level, long tick) {
        if (op.plan != null && (op.phase == GO || op.phase == OVER) && tick - op.phaseAt <= GO_MAX + ENTER_AIM + HOLD_AFTER) watchIn(staff, op, op.plan, tick);
        op.members.removeIf(b -> !AiSquadsBase.alive(b));
        switch (op.phase) {
            case STACK -> {
                if (op.members.isEmpty()) {
                    // none on its way yet (or all down): the wait starts with the first
                    op.phaseAt = tick;
                    return;
                }
                boolean all = true;
                for (int i = 0; i < op.members.size(); i++) {
                    B b = op.members.get(i);
                    all &= b.mover().goalIs(op.places.get(i)[0]) && b.mover().arrived();
                }
                long waited = tick - op.phaseAt;
                if (!(all && (op.members.size() >= Math.min(2, op.slots.length) || waited >= WAIT_SECOND) || waited >= STACK_MAX)) return;
                // a foe gone after in there a moment ago: its grenade first, the slicing after it; else the slicing
                // first (a foe it shows: the grenade then)
                if (all && !live(op, tick) && sliceNow(staff, op, level, tick)) return;
                decide(staff, op, level, tick, all);
            }
            case SLICE -> {
                boolean over = tick - op.phaseAt > SLICE_MAX, going = false;
                for (int k = 0; k < op.slicers.size(); k++) {
                    B b = op.slicers.get(k);
                    if (!AiSquadsBase.alive(b)) continue;
                    // a foe in its sight or a shot at it: the slicing is over, they fight as ever
                    if (b.memory.shotTick() >= op.phaseAt || seen(b)) {
                        over = true;
                        break;
                    }
                    if (op.arcAt[k] < op.arcs.get(k).length) going = true;
                }
                if (!over && going) return;
                for (B b : op.slicers) if (AiSquadsBase.alive(b)) aimAtSeen(op, b);
                if (!op.decided) decide(staff, op, level, tick, true);
                else if (op.sliceFoe) again(staff, op, level, tick);
                else phase(op, GO, tick);
            }
            default -> advanceRest(staff, op, level, tick);
        }
    }

    /** a foe known of gone after by it a moment ago, since the room was last weighed as one fought in (not a room fought in only) */
    static boolean live(Op<?, ?> op, long tick) {
        return op.liveAt != Long.MIN_VALUE && op.liveAt >= op.fragSeen && tick - op.liveAt <= FRAG_AGAIN;
    }

    /** the slicing begun, if not done yet and there is one to do; false: none (on to what comes next) */
    static <V> boolean sliceNow(Staff<V> staff, Op<?, V> op, Object level, long tick) {
        if (op.sliced) return false;
        op.sliced = true;
        if (!staff.sliceOn() || !slice(staff, op, level)) return false;
        slices++;
        phase(op, SLICE, tick);
        return true;
    }

    /**
     * The slicing's places for those of the stack at each end of the opening (one a side): from where on the outer
     * side, SLICE_FAR blocks off at most, the room's cells are seen through it, picked so each shows SLICE_NEW or more
     * none before did, gone through from the furthest from the opening to the nearest; the gun at each on what it
     * shows first. Where none is off the opening's line (a passage along the wall it is in): none (SLICE_LINE). False
     * when there is none to do (a turn, a big room, nothing seen from round it).
     */
    static <B extends AiBotBase, V> boolean slice(Staff<V> staff, Op<B, V> op, Object level) {
        AiRooms.Plan plan = op.plan;
        AiRooms.Way w = op.way;
        if (plan == null || w == null || w.turn >= 0 || op.room < 0 || plan.size[op.room] > SLICE_CELLS || op.members.isEmpty()) return false;
        long end = op.room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(op.room), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int ex = PosLong.blockX(end), ez = PosLong.blockZ(end);
        int[] band = band(w, end, in);
        boolean[] sides = new boolean[3];
        for (int i = 0; i < op.members.size(); i++) {
            B b = op.members.get(i);
            int lat = (GameMath.floor(b.body.x()) - ex) * lx + (GameMath.floor(b.body.z()) - ez) * lz;
            int side = lat > band[1] ? 1 : lat < band[0] ? -1 : 0;
            if (side == 0 || sides[side + 1]) continue;
            sides[side + 1] = true;
            arc(staff, op, level, b, side, SLICE_POINTS);
        }
        // (none off the opening's line, as in a passage along its wall: none, not a look from the line, the lane of fire of
        // those in there; looked into so on the stands, more fell by it, none in there was seen more)
        if (op.slicers.isEmpty() && SLICE_LINE) arc(staff, op, level, op.members.get(0), 0, 1);
        op.arcAt = new int[op.slicers.size()];
        op.arcSince = new long[op.slicers.size()];
        java.util.Arrays.fill(op.arcSince, Long.MIN_VALUE);
        return !op.slicers.isEmpty();
    }

    /**
     * across the opening, the sideways reach of its cells (from end, along the left of in): one wide 0..0, two or three
     * wide all its lanes (Way.cells are its lanes one after another)
     */
    static int[] band(AiRooms.Way w, long end, int in) {
        int lx = -Dirs.DZ[in], lz = Dirs.DX[in], lo = 0, hi = 0;
        for (long c : w.cells) {
            int dx = PosLong.blockX(c) - PosLong.blockX(end), dz = PosLong.blockZ(c) - PosLong.blockZ(end);
            // (the cells level with end across the way: its lanes' ends on the room's side)
            if (dx * Dirs.DX[in] + dz * Dirs.DZ[in] != 0) continue;
            int lat = dx * lx + dz * lz;
            lo = Math.min(lo, lat);
            hi = Math.max(hi, lat);
        }
        return new int[] {lo, hi};
    }

    /** one's places round the opening on its side (0: on the opening's line), at most points of them; none, none added */
    static <B extends AiBotBase, V> void arc(Staff<V> staff, Op<B, V> op, Object level, B bot, int side, int points) {
        AiRooms.Plan plan = op.plan;
        AiRooms.Way w = op.way;
        long end = op.room == w.b ? w.cells[0] : w.cells[w.cells.length - 1];
        int in = w.in(op.room), out = Dirs.opposite(in), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int ex = PosLong.blockX(end), ey = PosLong.blockY(end), ez = PosLong.blockZ(end);
        long[] cells = plan.cells()[op.room];
        VoxelRay.Source src = staff.voxels(level);
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        // (the opening's middle, mid(end, 1.0): far's only x and z)
        double mouthX = ex + 0.5, mouthZ = ez + 0.5;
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
                long c = PosLong.block(x, ey, z);
                if (plan.room(c) == op.room || !Voxel.open(src.voxel(x, ey, z)) || !Voxel.open(src.voxel(x, ey + 1, z)) || Voxel.open(src.voxel(x, ey - 1, z)))
                    continue;
                // (the room's cells it sees, not the opening's middle: from a wide angle that is behind its jamb)
                double eyeY = ey + 1.62;
                java.util.BitSet seen = new java.util.BitSet(cells.length);
                for (int k = 0; k < cells.length; k++) {
                    long t = cells[k];
                    if (VoxelRay.clear(src, x + 0.5, eyeY, z + 0.5, PosLong.blockX(t) + 0.5, PosLong.blockY(t) + 1.0, PosLong.blockZ(t) + 0.5, Voxel.SIGHT))
                        seen.set(k);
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
        @SuppressWarnings("unchecked")
        V[] aims = (V[]) java.lang.reflect.Array.newInstance(staff.zero().getClass(), picked.size());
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
            n = side == 0 ? far(n, cells, mouthX, mouthZ) : edge(n, cells, end, in);
            // (the middles of their floors, up 1.2, summed from the lowest bit up)
            double sx = 0, sy = 0, sz = 0;
            for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1)) {
                sx += PosLong.blockX(cells[b]) + 0.5;
                sy += PosLong.blockY(cells[b]) + 1.2;
                sz += PosLong.blockZ(cells[b]) + 0.5;
            }
            int m = n.cardinality();
            aims[k] = vec.make(sx / m, sy / m, sz / m);
        }
        StringBuilder f = new StringBuilder("slicing, side " + side + ":");
        for (int k = 0; k < arc.length; k++)
            f.append(String.format(java.util.Locale.ROOT, " %d %d (aim %.1f %.1f)", PosLong.blockX(arc[k]), PosLong.blockZ(arc[k]), vec.x(aims[k]), vec.z(aims[k])));
        fate(f.toString());
        op.slicers.add(bot);
        op.arcs.add(arc);
        op.arcAims.add(aims);
    }

    /** of the cells seen, those nearest the wall the opening is in (the fewest steps in from it), alone */
    static java.util.BitSet edge(java.util.BitSet n, long[] cells, long end, int in) {
        int least = Integer.MAX_VALUE;
        for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1))
            least = Math.min(least, depthIn(cells[b], end, in));
        java.util.BitSet near = new java.util.BitSet();
        for (int b = n.nextSetBit(0); b >= 0; b = n.nextSetBit(b + 1))
            if (depthIn(cells[b], end, in) == least) near.set(b);
        return near;
    }

    static int depthIn(long c, long end, int in) {
        return (PosLong.blockX(c) - PosLong.blockX(end)) * Dirs.DX[in] + (PosLong.blockZ(c) - PosLong.blockZ(end)) * Dirs.DZ[in];
    }

    /** of the cells seen, the one furthest to the side of the opening (a corner by its wall), alone; the opening's middle at (mouthX, mouthZ) */
    static java.util.BitSet far(java.util.BitSet n, long[] cells, double mouthX, double mouthZ) {
        int best = n.nextSetBit(0);
        double most = -1;
        for (int b = best; b >= 0; b = n.nextSetBit(b + 1)) {
            double d = Math.abs(PosLong.blockX(cells[b]) + 0.5 - mouthX) + Math.abs(PosLong.blockZ(cells[b]) + 0.5 - mouthZ);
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
    static <B extends AiBotBase, V> V sliceStep(Staff<V> staff, Op<B, V> op, int k, B bot, long tick) {
        long[] arc = op.arcs.get(k);
        V[] aims = op.arcAims.get(k);
        int a = op.arcAt[k];
        if (a >= arc.length) {
            staff.halt(bot);
            return aims[aims.length - 1];
        }
        staff.creep(bot, arc[a]);
        AiMoverBase m = bot.mover();
        if (m.failed()) {
            op.arcAt[k]++;
            op.arcSince[k] = Long.MIN_VALUE;
        } else if (m.arrived()) {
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

    /** in: through the slicing first, if not done yet */
    static <V> void go(Staff<V> staff, Op<?, V> op, Object level, long tick) {
        if (!sliceNow(staff, op, level, tick)) phase(op, GO, tick);
    }

    /** a foe in its sight now */
    static boolean seen(AiBotBase b) {
        for (TargetMemory.Contact c : b.memory.contacts()) if (c.state == TargetMemory.State.VISIBLE) return true;
        return false;
    }

    /** a foe it saw in the room: a grenade goes in (thrown as ever, straight in: its burst takes the room) */
    static void aimAtSeen(Op<?, ?> op, AiBotBase b) {
        if (op.plan == null) return;
        for (TargetMemory.Contact c : b.memory.contacts()) {
            if (c.state != TargetMemory.State.VISIBLE || op.plan.room(cell(c.x, c.y + 0.2, c.z)) != op.room) continue;
            if (!op.sliceFoe) sliceSeen++;
            op.sliceFoe = true;
        }
    }

    static <B extends AiBotBase, V> void again(Staff<V> staff, Op<B, V> op, Object level, long tick) {
        boolean armed = false;
        for (B b : op.members) armed |= b.grenades > 0;
        op.thrower = armed ? thrower(staff, op, level, tick) : null;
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
    static boolean inSight(Op<?, ?> op) {
        if (op.plan == null) return false;
        for (AiBotBase b : op.members)
            for (TargetMemory.Contact c : b.memory.contacts())
                if (c.state == TargetMemory.State.VISIBLE && op.plan.room(cell(c.x, c.y + 0.2, c.z)) == op.room) return true;
        return false;
    }

    /** after the stack (and its slicing): a grenade in, or in without one (or held by the way in) */
    static <B extends AiBotBase, V> void decide(Staff<V> staff, Op<B, V> op, Object level, long tick, boolean all) {
        op.decided = true;
        // (in before all were beside it: late already, no slicing after)
        if (!all) op.sliced = true;
        entries++;
        int[] w0 = why.clone();
        boolean live = live(op, tick) || op.sliceFoe;
        boolean noFrag = op.noFrag && !live;
        op.fragPlace = op.fragSeen != Long.MIN_VALUE && !live;
        op.thrower = all && !noFrag ? thrower(staff, op, level, tick) : null;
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
        else in(staff, op, level, tick);
        java.util.function.Consumer<AiBotBase> first = firstThrower;
        if (op.thrower != null && first != null) first.accept(op.thrower);
    }

    static <B extends AiBotBase, V> void advanceRest(Staff<V> staff, Op<B, V> op, Object level, long tick) {
        switch (op.phase) {
            case FRAG -> {
                if (op.handing != Long.MIN_VALUE) {
                    hand(staff, op, level, tick);
                    return;
                }
                B t = op.thrower;
                boolean down = t == null || !AiSquadsBase.alive(t), stuck = !down && t.mover().goal() == op.front && t.mover().failed(), late = tick - op.phaseAt > FRAG_MAX;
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
                    hand(staff, op, level, tick);
                }
            }
            case WAIT -> {
                // (the stands: one of it in the room before its own grenade has burst)
                if (op.plan != null)
                    for (B b : op.members)
                        if (!op.inEarly.contains(b) && op.plan.room(cell(b.body.x(), b.body.y(), b.body.z())) == op.room) {
                            op.inEarly.add(b);
                            inBeforeBlast++;
                        }
                if (tick - op.phaseAt > WAIT_GRACE)
                    for (int i = 0; i < op.members.size() && i < op.places.size(); i++) {
                        B b = op.members.get(i);
                        long c = op.places.get(i)[1];
                        // (26.2: getX() - BlockPos.getX(c) - 0.5, in that order)
                        double dx = b.body.x() - PosLong.blockX(c) - 0.5, dz = b.body.z() - PosLong.blockZ(c) - 0.5;
                        if (!op.offEarly.contains(b) && dx * dx + dz * dz > OFF_PLACE * OFF_PLACE) {
                            op.offEarly.add(b);
                            offBeforeBlast++;
                        }
                    }
                // (26.2: level.getEntity(id), null or isRemoved; byId is that lookup, removed() its isRemoved)
                Body g = staff.entities(level).byId(op.fragId);
                if (g == null || g.removed() || tick - op.phaseAt > AiGrenadesBase.FUSE + 10) go(staff, op, level, tick);
            }
            case HOLD -> {
                // (a foe of the room in sight of one of them: still held)
                if (inSight(op)) op.funnelAt = tick;
                boolean stale = tick - op.funnelAt > HOLD_STALE, late = tick - op.phaseAt > HOLD_MAX;
                if (late) heldOut++;
                if (stale || late) {
                    fate("held by the way in " + (tick - op.phaseAt) + " ticks, in: " + (late ? "out of time" : "the foe no more gone after"));
                    go(staff, op, level, tick);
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

    static void phase(Op<?, ?> op, int phase, long tick) {
        op.phase = phase;
        op.phaseAt = tick;
        if (phase == FRAG) fragLast = tick;
        if (phase == GO) goLast = tick;
    }

    /** a lost thrower's grenade to another of the entry (HAND_MAX) */
    static <B extends AiBotBase, V> void hand(Staff<V> staff, Op<B, V> op, Object level, long tick) {
        int armed = 0;
        for (B b : op.members) if (b.grenades > 0 && !op.tried.contains(b)) armed++;
        if (armed > 0 && !AiGrenadesBase.planFree(level, tick) && tick - op.handing < HAND_MAX) return;
        op.thrower = armed > 0 ? thrower(staff, op, level, tick) : null;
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
        in(staff, op, level, tick);
    }

    /** in with no grenade: at once, or held beside the way in while a foe that shot one of them down there is gone after */
    static <V> void in(Staff<V> staff, Op<?, V> op, Object level, long tick) {
        if (op.funnelAt != Long.MIN_VALUE && tick - op.funnelAt <= HOLD_STALE) {
            held++;
            fate("held by the way in: a foe in there shot one of them down, no grenade");
            phase(op, HOLD, tick);
        } else go(staff, op, level, tick);
    }

    /** of the entry, those with a grenade, as words (the stands) */
    static String armed(Op<?, ?> op) {
        int n = 0;
        for (AiBotBase b : op.members) if (b.grenades > 0) n++;
        return n + " of " + op.members.size();
    }

    static final int FRAG_EVERY = 5, FRAG_TRIES = 4;

    /** one of the entry's step: where it looks (the way in, a corner, a slice's aim), null: as before (26.2's step) */
    static <B extends AiBotBase, V> @Nullable V step(Staff<V> staff, Op<B, V> op, AiRooms.Plan plan, Object s, B bot, Object level, long tick) {
        if (op.phase == OVER || op.done.contains(bot)) return null;
        int i = op.members.indexOf(bot);
        if (i < 0) {
            // in the room already, or the others are past waiting: as before
            if (op.phase >= GO || plan.room(cell(bot.body.x(), bot.body.y(), bot.body.z())) == op.room) return null;
            if (op.phase != STACK || op.members.size() >= op.places.size()) {
                // no place beside the way in left: it stays where it is, its gun on the way in, till they go in
                // (it does not walk in before them, nor into the grenade)
                staff.halt(bot);
                return op.door;
            }
            i = op.members.size();
            op.members.add(bot);
        }
        int k = op.phase == SLICE ? op.slicers.indexOf(bot) : -1;
        if (k >= 0) return sliceStep(staff, op, k, bot, tick);
        if (op.phase == GO) {
            long to = op.inner.length > 0 ? op.inner[i % op.inner.length] : plan.mid[op.room];
            staff.go(bot, to, 0.5, PathSearch.Cost.NONE);
            if (bot.mover().arrived() || bot.mover().failed()) op.done.add(bot);
            // the dead corners by the wall with the opening, not seen from round it: the first two each to its own
            // (after its own grenade too: one it left alive may be there)
            V at = corner(staff, op, op.plan, i);
            if (at != null) return at;
        } else if (op.phase == FRAG && bot == op.thrower) frag(staff, op, s, bot, level, tick);
        else {
            long at = place(op, i);
            staff.go(bot, at, 0.35, op.exposed);
            // at its place beside the way in: the gun held up close till they go (AiPose.STACK)
            if (bot.mover().goalIs(at) && bot.mover().arrived()) staff.stack(bot, tick + 5);
        }
        return op.door;
    }

    /** where one of the entry waits: beside the way in; a grenade going in, a cell further from it along the wall */
    static long place(Op<?, ?> op, int i) {
        return op.places.get(i)[op.phase == FRAG || op.phase == WAIT ? 1 : 0];
    }

    /** why one going in looks where entering says (lookWhy): at its dead corner, held by the way in at a killer, in at a killer */
    static final byte CORNER = 1, HELD = 2, KILLER = 3;
    /** entering's why, beside its answer (read only when that is not null; of the server's thread) */
    static byte lookWhy;
    /** the stands: the corner looked at going in, holds by the way in after one killed in there */
    public static int cornerAims, heldAfter;
    /** a killer's eye (fell; of the server's thread) */
    private static final double[] EYE = new double[3];

    /** one of an entry going in, this tick, no foe in its sight: where it looks (its corner, or its killed one's killer; why in lookWhy), or null */
    static <B extends AiBotBase, V> @Nullable V entering(Staff<V> staff, B bot, Object level, long tick) {
        if (goLast == Long.MIN_VALUE || tick < goLast || tick - goLast > GO_MAX + ENTER_AIM + HOLD_AFTER) return null;
        Map<Long, Op<B, V>> ops = ops(level);
        if (ops == null) return null;
        for (Op<B, V> op : ops.values()) {
            if (op.phase != GO && op.phase != OVER || op.plan == null || tick - op.phaseAt > GO_MAX + ENTER_AIM + HOLD_AFTER) continue;
            int i = op.members.indexOf(bot);
            if (i < 0) continue;
            try {
                // (it may be of an older entry too, over: the next one's turn)
                V look = entering(staff, op, op.plan, bot, i, tick);
                if (look != null) return look;
            } catch (RuntimeException e) {
                AiRooms.fault("going in", op.lost, e);
                phase(op, OVER, tick);
            }
        }
        return null;
    }

    static <B extends AiBotBase, V> @Nullable V entering(Staff<V> staff, Op<B, V> op, AiRooms.Plan plan, B bot, int i, long tick) {
        // who of it came through the way in, and one killed in there (looked at once a tick)
        if (op.deadSeen != tick) watchIn(staff, op, plan, tick);
        Long in = op.inAt.get(bot);
        if (in == null) {
            // not in yet, one of it killed in there a moment ago: held by the way in, the gun on its killer
            if (op.phase != GO || op.downIn == Long.MIN_VALUE || tick - op.downIn > HOLD_AFTER || op.killer == null) return null;
            long at = place(op, i);
            staff.go(bot, at, 0.35, op.exposed);
            if (bot.mover().goalIs(at) && bot.mover().arrived()) staff.stack(bot, tick + 5);
            lookWhy = HELD;
            return op.killer;
        }
        // in: one of it killed in there, the gun on where the shot came from (the stands: one in the other corner,
        // looking at its own, shot 6-16 ticks after the first)
        if (op.downIn != Long.MIN_VALUE && tick - op.downIn <= HOLD_AFTER && op.killer != null) {
            lookWhy = KILLER;
            return op.killer;
        }
        if (tick - in > ENTER_AIM) return null;
        V at = corner(staff, op, plan, i);
        if (at == null) return null;
        // on to its place inside as the entry has it (whatever turned its mind)
        if (op.phase == GO && !op.done.contains(bot)) {
            long to = op.inner.length > 0 ? op.inner[i % op.inner.length] : plan.mid[op.room];
            staff.go(bot, to, 0.5, PathSearch.Cost.NONE);
        }
        if (tick == in) cornerAims++;
        lookWhy = CORNER;
        return at;
    }

    /** who of the entry came through the way in, and the first of it killed in there (once a tick, and before the dead leave it) */
    static <B extends AiBotBase, V> void watchIn(Staff<V> staff, Op<B, V> op, AiRooms.Plan plan, long tick) {
        op.deadSeen = tick;
        for (B m : op.members) {
            if (!AiSquadsBase.alive(m)) fell(staff, op, plan, m, tick);
            else if (!op.inAt.containsKey(m) && through(op, plan, m)) op.inAt.put(m, tick);
        }
    }

    static <B extends AiBotBase, V> void fell(Staff<V> staff, Op<B, V> op, AiRooms.Plan plan, B m, long tick) {
        if (op.downIn != Long.MIN_VALUE || !op.inAt.containsKey(m)) return;
        op.downIn = tick;
        Body by = m.body.lastHurtBy();
        AiGrenadesBase.Vectors<V> vec = staff.vectors();
        // (its killer not known, or down too: its side's corner, else where it fell)
        if (by != null && by.alive()) {
            by.eye(EYE);
            op.killer = vec.make(EYE[0], EYE[1], EYE[2]);
        } else op.killer = corner(staff, op, plan, op.members.indexOf(m));
        // (+ 0.0 as the former position().add(0, 1.1, 0): -0.0 comes out 0.0)
        if (op.killer == null) op.killer = vec.make(m.body.x() + 0.0, m.body.y() + 1.1, m.body.z() + 0.0);
        if (op.phase == GO && op.inAt.size() < op.members.size()) heldAfter++;
    }

    /** whether it is through the way in: in the room, or on the way's own cells */
    static boolean through(Op<?, ?> op, AiRooms.Plan plan, AiBotBase b) {
        long c = cell(b.body.x(), b.body.y(), b.body.z());
        if (plan.room(c) == op.room) return true;
        AiRooms.Way w = op.way;
        if (w != null) for (long x : w.cells)
            if (PosLong.blockX(x) == PosLong.blockX(c) && PosLong.blockZ(x) == PosLong.blockZ(c) && Math.abs(PosLong.blockY(x) - PosLong.blockY(c)) <= 1) return true;
        return false;
    }

    /**
     * going in, the first two each to its side: the gun on the dead corner of its side, the middle of the room's part
     * not seen from before the opening (between the wall the opening is in, the side wall and the line at 45 degrees
     * from the opening: two thirds of the way along the wall, a third as far in), not the corner's cell (one there stands
     * off the wall: the stands, 30 degrees off its gun); else null
     */
    static <V> @Nullable V corner(Staff<V> staff, Op<?, V> op, AiRooms.Plan plan, int i) {
        AiRooms.Way w = op.way;
        if (w == null || i >= 2 || op.inner.length == 0) return null;
        long start = op.inner[i % op.inner.length], mouth = op.room == w.b ? w.cells[w.cells.length - 1] : w.cells[0];
        int in = w.in(op.room), lx = -Dirs.DZ[in], lz = Dirs.DX[in];
        int side = Integer.signum((PosLong.blockX(start) - PosLong.blockX(mouth)) * lx + (PosLong.blockZ(start) - PosLong.blockZ(mouth)) * lz);
        if (side == 0) return null;
        long c = start;
        for (int k = 0; k < 16; k++) {
            long n = PosLong.block(PosLong.blockX(c) + lx * side, PosLong.blockY(c), PosLong.blockZ(c) + lz * side);
            if (plan.room(n) != op.room) break;
            c = n;
        }
        if (c == start) return null;
        double l = Math.abs(PosLong.blockX(c) - PosLong.blockX(start)) + Math.abs(PosLong.blockZ(c) - PosLong.blockZ(start));
        double along = l * 2 / 3, deep = l / 3;
        double x = PosLong.blockX(start) + 0.5 + lx * side * along, z = PosLong.blockZ(start) + 0.5 + lz * side * along;
        if (plan.room(cell(x + Dirs.DX[in] * deep, PosLong.blockY(start), z + Dirs.DZ[in] * deep)) == op.room) {
            x += Dirs.DX[in] * deep;
            z += Dirs.DZ[in] * deep;
        }
        return staff.vectors().make(x, PosLong.blockY(start) + 1.1, z);
    }

    /** the thrower: out before the way in, its door opened, the grenade in; then back beside it as its arm goes over */
    static <B extends AiBotBase, V> void frag(Staff<V> staff, Op<B, V> op, Object s, B bot, Object level, long tick) {
        AiRooms.Way way = op.way;
        if (way == null) return;
        staff.goOut(bot, op.front, op.offX, op.offZ);
        if (!bot.mover().arrived()) return;
        for (long at : way.cells) staff.open(level, bot, at);
        if ((tick - op.phaseAt) % FRAG_EVERY != 0 || !AiGrenadesBase.mayPlan(level, tick)) return;
        VoxelRay.Source src = staff.voxels(level);
        Body m = bot.body;
        AiGrenadesBase.Throw<V> t = staff.planStick(level, m.x(), m.y() + m.eyeHeight(), m.z(), op.aim, at -> safe(staff, op, level, src, bot.body, at));
        if (t == null) {
            if (++op.tries >= FRAG_TRIES) {
                noThrow++;
                fate("stepped out and threw none");
                in(staff, op, level, tick);
            }
            return;
        }
        op.fragId = staff.threwInto(s, bot, level, t, staff.powder(), tick).id();
        frags++;
        if (op.fragPlace) fragsFought++;
        fate(op.fragPlace ? "thrown (a room fought in)" : "thrown");
        phase(op, WAIT, tick);
        staff.go(bot, op.places.get(op.members.indexOf(bot))[1], 0.35, PathSearch.Cost.NONE);
    }

    /**
     * Whether the target was lost in a room an entry is, or would be, made into, the entry not over, with a grenade to
     * throw in first: its squad's flanker does not go round to where it sees the place (in a room that is through the
     * way in, ahead of the entry and in the grenade's reach).
     */
    static <B extends AiBotBase, V> @Nullable V throwing(Staff<V> staff, Object s, B bot, Object level, long tick) {
        if (fragLast == Long.MIN_VALUE || tick < fragLast || tick - fragLast > FRAG_MAX + HAND_MAX + 20) return null;
        Map<Long, Op<B, V>> ops = ops(level);
        if (ops == null) return null;
        for (Op<B, V> op : ops.values()) {
            if (op.phase != FRAG || !op.members.contains(bot) || tick - op.made > ENTRY_MAX) continue;
            try {
                advance(staff, op, level, tick);
                // (shot at since its throw began: not out into that fire; it takes cover as ever, and at FRAG_MAX the
                // grenade goes to another of it)
                if (op.phase != FRAG || op.thrower != bot || bot.memory.shotTick() >= op.phaseAt) return null;
                frag(staff, op, s, bot, level, tick);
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
    static <B extends AiBotBase, V> @Nullable Long sheltered(Staff<V> staff, B bot, Object level) {
        Map<Long, Op<B, V>> ops = ops(level);
        if (ops == null) return null;
        for (Op<B, V> op : ops.values()) {
            if (op.phase != WAIT) continue;
            int i = op.members.indexOf(bot);
            // (the wait goes on by those sheltering too: with all of the squad in the entry, none else thinks for it)
            if (i >= 0) {
                advance(staff, op, level, Worlds.of(level).gameTime());
                if (op.phase != WAIT) return null;
                i = op.members.indexOf(bot);
            }
            if (i >= 0 && i < op.places.size()) return op.places.get(i)[1];
        }
        return null;
    }
}
