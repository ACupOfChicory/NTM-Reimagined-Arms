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
        /** 26.2: AiEntry.fate (the stands' lines); goes with the rest of AiEntry */
        void fate(String s);
        /** 26.2: AiEntry.frag && AiGrenades.on && the setting AiEntry.FRAG_KEY (on unless set); goes with the rest of AiEntry */
        boolean fragOn();
        /** 26.2: AiEntry.powder (the setting AiEntry.FILLING_KEY); goes with the rest of AiEntry */
        boolean powder();
        /** 26.2: AiGrenades.planStickBase (timed there); goes with AiGrenades */
        AiGrenadesBase.@Nullable Throw<V> planStick(Object level, double x, double eye, double z, V at, java.util.function.Predicate<V> safe);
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

    /** the side's entry after this target (made, made anew, or shared with another of the same way in) */
    static <B extends AiBotBase, V> Op<B, V> find(Staff<V> staff, B bot, Object level, TargetMemory.Contact c, long tick) {
        Map<Long, Op<B, V>> ops = opsMade(level);
        long key = key(bot, c), lost = cell(c.lostX, c.lostY, c.lostZ);
        Op<B, V> op = ops.get(key);
        boolean moved = op != null && lost != op.lost && (op.plan == null || op.plan.room(lost) != op.room);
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
                staff.fate("a room fought in: " + (no ? "no grenade" : "a grenade may go in") + ", room cells " + (op.plan == null || op.room < 0 ? -1 : op.plan.size[op.room]));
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
            staff.fate("stack: the room too big to weigh what it sees (" + (room < 0 ? -1 : plan.size[room]) + " cells)");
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
        staff.fate(f + " before the opening dear " + dear.size());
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
}
