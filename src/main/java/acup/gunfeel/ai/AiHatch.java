package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.ai.AiHatchBase.Shaft;
import acup.gunfeel.ai.AiHatchBase.Op;
import acup.gunfeel.ai.AiHatchBase.PerLevel;
import acup.gunfeel.ai.AiHatchBase.Bypass;
import acup.gunfeel.host.EntityView;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.Vec3;

/**
 * Into a building under the ground down a shaft (stage 6, after T8): a foe lost well under a squad, its way there down a
 * ladder. The squad gathers at the hatch; one of it stays by the hatch as its security (its base of fire if it has one)
 * the while the others go down, for on the ladder a soldier can do nothing; a grenade goes down first only when it
 * gets to the foot of the shaft before its fuse is out (in a deep shaft it bursts in the air), and none of its own is in
 * its reach unshielded; then they go down one after another, the next once the one before is SPACING rungs down (not
 * so far apart that the first is alone at the foot long), the last one down holding the shaft's way out till the next
 * is down (then it goes on: AiClearing, room after room); the security last. The foe is kept looked for the while (TargetMemory.keep). Server thread, from AiSoldier's search.
 */
final class AiHatch {
    /** how far up or down a ladder its top or foot is looked for, blocks */
    static final int LADDER_REACH = AiHatchBase.LADDER_REACH;

    /** the shaft's geometry (AiHatchBase) on this level's world and tactical map */
    static final AiHatchBase.Ops STAFF = new AiHatchBase.Ops() {
        @Override
        public WorldView view(Object level) {
            return Worlds.of(level);
        }

        @Override
        public TacticalMapBase map(Object level) {
            return TacticalMap.of((ServerLevel) level);
        }

        @Override
        public VoxelRay.Source voxels(Object level) { return AiBots.voxels((ServerLevel) level); }

        @Override
        public EntityView entities(Object level) { return Worlds.entities(level); }

        @Override
        public boolean grenadesOn() { return AiGrenades.on; }

        @Override
        public boolean entryFrag() { return AiEntry.frag; }

        @Override
        public boolean smokeReady() { return AiSmoke.on && AiSmoke.ready() && SmokeClouds.enabled(); }
    };

    /** where one on a ladder steps off it (AiHatchBase.offLadder) */
    static long offLadder(ServerLevel level, Mob mob) {
        return AiHatchBase.offLadder(STAFF, level, EntityBody.of(mob));
    }

    /** the same, the way given (AiHatchBase.offLadder) */
    static long offLadder(ServerLevel level, Mob mob, int way, int reach) {
        return AiHatchBase.offLadder(STAFF, level, EntityBody.of(mob), way, reach);
    }

    /** a foe lost up a shaft: the shaft's way out at its top, or its foot first (AiHatchBase.wayUp) */
    static long wayUp(ServerLevel level, AiBot bot, TargetMemory.Contact k) {
        return AiHatchBase.wayUp(STAFF, level, bot.body, k);
    }

    public static final String KEY = "aiHatches";
    /** off only for the stands' "before" */
    static boolean on = true;
    /** a foe this far under it at least, blocks; a ladder of this many rungs at least on the way */
    static final int DEEP = AiHatchBase.DEEP, RUNGS = AiHatchBase.RUNGS;
    /** a side looks for a way down this often at most, ticks; again after one is given up this long after */
    static final int BEGIN_EVERY = 40, AGAIN = 400;
    /** its squad this near it goes with it, blocks; at the hatch: this near the rim; gathered this long at most, ticks */
    static final double NEAR = 40, RIM = 2.5, GATHERED = RIM;
    static final int GATHER_MAX = 400, FRAG_MAX = 200, OP_MAX = 9000;
    /** none of it thought of its way down this long (all of it fighting): given up, ticks */
    static final int STALE = AiHatchBase.STALE;
    /** a foe lost this near the shaft's foot across is one down it, blocks */
    static final double FOE_NEAR = AiHatchBase.FOE_NEAR;
    /** a grenade down: it gets to the foot so many ticks before its fuse is out at least; thrown down at this share of a throw */
    static final int FUSE_LEFT = AiHatchBase.FUSE_LEFT;
    /** the others wait this far off the shaft while it goes down, blocks */
    static final int BACK = AiHatchBase.BACK;
    static final float DROP_FORCE = AiHatchBase.DROP_FORCE;
    /** a soldier down the ladder this long at most (and so many ticks a rung more), ticks */
    static final int CLIMB_BASE = AiHatchBase.CLIMB_BASE, CLIMB_RUNG = AiHatchBase.CLIMB_RUNG;
    /** the next one starts down once the one before is this many rungs under the top, blocks */
    static final int SPACING = AiHatchBase.SPACING;

    /** the stands: ways down begun, grenades down, soldiers down */
    public static int begun, frags, down;
    /** the stands: shafts found held at their foot (by why: one of it hurt or down on the ladder from under, a foe seen
     * or heard at the foot, the first down put down there), smoke dropped down, ways down held off (none goes down) */
    public static final int[] heldWhy = new int[3];
    public static int held, smokedDown, contained, smokeFirst;
    /** the stands: the smoker's ticks on its way to drop it, at the rim, at it with one of its own over the hatch, the hatch shut */
    public static final int[] smokerTicks = new int[4];
    /** the stands: looks for a way down that found none: the foe not under it, no cell, no way there, no shaft on it */
    public static final int[] none = new int[4];
    /** the stands: each look for a way down that found no way there, as words (trace on) */
    public static boolean trace;
    public static final List<String> noWay = new ArrayList<>();
    /** the stands: ticks the thrower waited at the rim for its own side out of the grenade's reach, ticks it was not at the rim */
    public static int unsafe, notAtRim;

    /** the shaft's middle over its top, where one looks down it */
    static Vec3 mid(Shaft sh) {
        return new Vec3(BlockPos.getX(sh.top) + 0.5, BlockPos.getY(sh.top) + 1.5, BlockPos.getZ(sh.top) + 0.5);
    }

    /** where the one holding its way out looks: on along that way */
    static Vec3 onward(Shaft sh) {
        int dx = BlockPos.getX(sh.out) - BlockPos.getX(sh.foot), dz = BlockPos.getZ(sh.out) - BlockPos.getZ(sh.foot);
        return new Vec3(BlockPos.getX(sh.out) + 0.5 + dx * 4, BlockPos.getY(sh.out) + 1.5, BlockPos.getZ(sh.out) + 0.5 + dz * 4);
    }

    private static final int GATHER = AiHatchBase.GATHER, FRAG = AiHatchBase.FRAG, DOWN = AiHatchBase.DOWN, OVER = AiHatchBase.OVER, HELD = AiHatchBase.HELD, CONTAIN = AiHatchBase.CONTAIN, BYPASS = AiHatchBase.BYPASS;
    static final int BYPASS_MEMORY = AiHatchBase.BYPASS_MEMORY;
    /** the stands: ways round found (the shaft too deep, held), none (no way, too long), given up (shot at on it), begins put off by one */
    public static int bypassDeep, bypassHeld, bypassKept, bypassEntry;
    /** round by another way this near where the foe was lost, a room it is in with a way in is gone into by AiEntry, blocks */
    static final double BYPASS_ENTRY = 14;
    /** the map about a way round not built yet: looked for again every BYPASS_AGAIN ticks, at most BYPASS_WAIT from the first look */
    static final int BYPASS_AGAIN = 20, BYPASS_WAIT = 400;
    /** one of it this near where the foe was lost, the way round is over: it searches from there, blocks */
    static final double BYPASS_NEAR = 6;

    /**
     * Held at its foot (a foe there fires up the shaft at one on the ladder): none more sent; smoke down it first if one
     * of it has any (the cloud at the foot blinds them, then down one after another close, FAST_SPACING), else, or held
     * again under the smoke, none goes down (CONTAIN): two watch the hatch from beside it, the others off it, CONTAIN_MAX
     * with nothing more from the foot and they try again. Known only by its own senses. Ticks; blocks
     */
    /** a shaft that cost one of a squad going down: none down it again for this long, ticks (five minutes) */
    static final int COSTLY_MEMORY = 6000;
    static final int SMOKE_MAX = 200, SMOKE_SETTLE = 30, CONTAIN_MAX = 1200, HELD_MEMORY = 1200, FAST_SPACING = 2;

    private AiHatch() {
    }

    static boolean on() {
        return on && ReaimTimes.flag(KEY, true);
    }

    public static void forget(ServerLevel level) {
        AiHatchBase.forget(level);
    }

    /** stand trace: walks to a way up a shaft that failed (AiSoldier), where and who stood by; at most WAY_UP_FAILS kept */
    public static final List<String> wayUpFails = new ArrayList<>();
    static final int WAY_UP_FAILS = 20;

    static void wayUpFailed(AiBot bot, ServerLevel level, long up, int misses) {
        if (wayUpFails.size() >= WAY_UP_FAILS) return;
        StringBuilder by = new StringBuilder();
        for (AiBot b : AiBots.bots(level)) {
            if (b == bot || !b.mob.isAlive() || b.mob.distanceToSqr(bot.mob) > 9) continue;
            by.append(String.format(java.util.Locale.ROOT, " #%d %.1f %.1f %.1f%s", b.mob.getId(), b.mob.getX(), b.mob.getY(), b.mob.getZ(),
                    b.brain instanceof AiSoldier o ? " " + o.mode() + "/" + o.why : ""));
        }
        wayUpFails.add(String.format(java.util.Locale.ROOT, "tick %d #%d at %.2f %.2f %.2f, to %s, miss %d [%s], by:%s", level.getGameTime(), bot.mob.getId(), bot.mob.getX(),
                bot.mob.getY(), bot.mob.getZ(), BlockPos.of(up).toShortString(), misses, bot.mover.state(), by.length() == 0 ? " none" : by));
    }

    private static Vec3 mid(long cell, double up) {
        return new Vec3(BlockPos.getX(cell) + 0.5, BlockPos.getY(cell) + up, BlockPos.getZ(cell) + 0.5);
    }

    /**
     * One of its side's way down sent down the ladder, not at its foot yet: on down to it whatever it sees, firing at
     * a foe in sight (on a ladder there is no cover to take, and one that stops is shot off it); at the foot it is down
     * (it holds the shaft's way out, AiHatch.step). Whether it was.
     */
    static boolean onLadder(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (!on()) return false;
        PerLevel<AiBot, BlockPos> l = AiHatchBase.get(level);
        Op<AiBot, BlockPos> op = l == null ? null : l.ops.get(AiSquads.team(bot));
        if (op != null && op.backing.contains(bot) && bot.mob.onClimbable() && AiSquads.live(bot)) {
            // called back up: up it whatever it sees, as down (on a ladder there is no cover)
            s.moveFiring(bot, op.shaft.back, AiSoldier.RUN, mid(op.shaft), tick, "back up the ladder: the shaft's foot is held", AiThoughts.Why.HATCH, RIM);
            return true;
        }
        // (held at the foot, one under the shaft's middle goes on down: back up is the longer way)
        if (op == null || op.phase != DOWN && op.phase != HELD && op.phase != CONTAIN && op.phase != BYPASS || !AiHatchBase.climbing(op, bot, tick)) return false;
        // (the foot held looked for here too: on the ladder they are in no search, and those up by the hatch may be
        // fighting down the shaft, so none of it may call step a while)
        if (op.phase == DOWN && op.signTick != tick) {
            op.signTick = tick;
            int why = AiHatchBase.sign(op, tick);
            if (why >= 0) {
                hold(op, why, level, tick);
                if (!AiHatchBase.climbing(op, bot, tick)) return false;
            }
        }
        Shaft sh = op.shaft;
        if (AiHatchBase.at(bot, sh.out, 1.0) || bot.mob.onGround() && bot.mob.getY() < BlockPos.getY(sh.foot) + 0.5) {
            down++;
            op.downs.add(bot);
            op.holder = bot;
            return false;
        }
        if (op.hatch != null) AiDoors.open(level, bot.mob, op.hatch);
        s.moveFiring(bot, sh.out, AiSoldier.RUN, onward(sh), tick, "down the ladder of a shaft, one after another", AiThoughts.Why.HATCH, 0.6);
        return true;
    }

    /**
     * A soldier looking for a foe out of sight, this tick: where it looks when it is one of its side's going down a
     * shaft (it goes, waits, holds as its part is), or null (none: it searches as before).
     */
    static @Nullable Vec3 step(AiSoldier s, AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        if (!on()) return null;
        PerLevel<AiBot, BlockPos> l = AiHatchBase.of(level);
        String team = AiSquads.team(bot);
        Op<AiBot, BlockPos> op = l.ops.get(team);
        if (op != null) {
            // over once none of it alive still looks for its foe (seen again: they fight; told it is down: forgotten),
            // or none of it thought of it a while (all of it in a fight)
            boolean live = false;
            // (one of it on the ladder now keeps it: on the way down it may see the foe and fight from there)
            for (AiBot b : op.members) if (AiSquads.live(b) && (AiHatchBase.looksDown(b, op.shaft) || AiHatchBase.climbing(op, b, tick))) live = true;
            if (op.phase == OVER || !live || tick - op.made > OP_MAX || tick - op.lastStep > STALE && !AiHatchBase.anyClimbing(op, tick)) {
                l.ops.remove(team);
                l.next.put(team, tick + (op.phase == OVER ? BEGIN_EVERY : AGAIN));
                op = null;
            }
        }
        if (op == null) {
            if (tick < l.next.getOrDefault(team, Long.MIN_VALUE) || (tick + bot.mob.getId()) % BEGIN_EVERY != 0) return null;
            l.next.put(team, tick + BEGIN_EVERY);
            op = begin(l, bot, level, team, c, tick);
            if (op == null) return null;
        }
        // another foe than one down its side's shaft: it searches as before
        if (!AiHatchBase.down(op.shaft, c)) return null;
        // one of its side come up while its side goes down: it goes with them
        if (!op.members.contains(bot) && op.phase != OVER && AiSquads.live(bot) && bot.mob.distanceToSqr(mid(op.shaft.rim, 0)) <= NEAR * NEAR && AiCrossing.of(bot) == null
                && bot.mob.getY() > BlockPos.getY(op.shaft.foot) + 1) op.members.add(bot);
        if (!op.members.contains(bot) || op.downs.contains(bot) && op.holder != bot) return null;
        // round by another way near a room the foe is in with a way in: the entry's drill from here (beside the way in,
        // a grenade in, in together), not on to where it was lost, one after another through the way in
        if (op.phase == BYPASS && !AiHatchBase.climbing(op, bot, tick) && bot.mob.distanceToSqr(mid(op.goal, 0)) <= BYPASS_ENTRY * BYPASS_ENTRY && AiEntry.wayIn(bot, level, c, tick)) {
            l.bypass.remove(team);
            AiHatchBase.phase(op, OVER, tick);
            bypassEntry++;
            return null;
        }
        op.lastStep = tick;
        bot.memory.keep(c, tick);
        try {
            return advance(op, s, bot, level, tick);
        } catch (RuntimeException e) {
            AiRooms.fault("going down a shaft", op.shaft.top, e);
            op.phase = OVER;
            return null;
        }
    }

    private static @Nullable Op<AiBot, BlockPos> begin(PerLevel<AiBot, BlockPos> l, AiBot bot, ServerLevel level, String team, TargetMemory.Contact c, long tick) {
        Bypass by = l.bypass.get(team);
        if (by != null && tick >= by.until()) l.bypass.remove(team);
        else if (by != null) {
            // going round a shaft: none down it (nor another: the foe is reached round)
            bypassKept++;
            return null;
        }
        if (c.lostY > bot.mob.getY() - DEEP || AiWater.swims(bot.mob)) {
            none[0]++;
            return null;
        }
        TacticalMap map = TacticalMap.of(level);
        long start = PathSearch.snap(map, bot.mob.getX(), bot.mob.getY(), bot.mob.getZ()), goal = PathSearch.snap(map, c.lostX, c.lostY, c.lostZ);
        if (start == Long.MIN_VALUE || goal == Long.MIN_VALUE) {
            none[1]++;
            return null;
        }
        PathSearch.Result r = PathSearch.find(map, start, goal, 1.5, AiMover.MAX_NODES, PathSearch.Cost.NONE, true);
        if (!r.reached) {
            none[2]++;
            if (trace) {
                long end = r.cells.length == 0 ? start : r.cells[r.cells.length - 1];
                StringBuilder col = new StringBuilder();
                int gx = BlockPos.getX(goal), gz = BlockPos.getZ(goal);
                noWay.add(String.format(java.util.Locale.ROOT, "from %s to %s: got to %s (%d cells, %d expanded, exhausted %s, missing %d, nodes out %s)",
                        BlockPos.of(start).toShortString(), BlockPos.of(goal).toShortString(), BlockPos.of(end).toShortString(), r.cells.length, r.expanded, r.exhausted, r.missing.length,
                        r.expanded >= AiMover.MAX_NODES));
            }
            // the map not built yet on the way (a long shaft section after section): soon again; else not for a while
            if (r.missing.length > 0) AiMover.wantMissing(map, r);
            else l.next.put(team, tick + AGAIN);
            return null;
        }
        Shaft sh = AiHatchBase.shaft(STAFF, level, r.cells, goal);
        if (sh == null) {
            none[3]++;
            l.next.put(team, tick + AGAIN);
            return null;
        }
        // its side's near it (its squad and any other of its side here: one alone down the ladder would go down alone)
        List<AiBot> members = new ArrayList<>();
        // (those of them looking for the same foe: one fighting another is no part of it)
        for (AiBot b : AiBots.bots(level))
            if (AiSquads.live(b) && AiSquads.team(b).equals(team) && b.mob.distanceToSqr(bot.mob) <= NEAR * NEAR && AiCrossing.of(b) == null
                    && AiHatchBase.looksDown(b, sh)) members.add(b);
        if (!members.contains(bot)) members.add(bot);
        // the security at the hatch: its base of fire, else the last of it; none for one alone
        AiBot guard = null;
        if (members.size() > 1) {
            for (AiBot b : members) if (AiRoles.of(b) == AiRole.BASE) guard = b;
            if (guard == null) guard = members.get(members.size() - 1);
        }
        Op<AiBot, BlockPos> op = new Op<>(team, sh, sh.hatch == AiHatchBase.NONE ? null : BlockPos.of(sh.hatch), members, guard, tick);
        op.goal = goal;
        op.through = r.cells.length;
        // (a way round given up on this shaft once: none looked for again)
        op.bypassTried = Long.valueOf(sh.top).equals(l.switched.get(team));
        l.ops.put(team, op);
        begun++;
        // found held a while ago: none goes down, they hold its hatch (and try again in a while)
        Long was = l.held.get(sh.top);
        Long cost = l.costly.get(sh.top);
        boolean smoke = false;
        for (AiBot b : members) if (AiSquads.live(b) && b.smokes > 0) smoke = true;
        if (!smoke && (was != null && tick - was < HELD_MEMORY || cost != null && tick - cost < COSTLY_MEMORY)) {
            op.lastSign = was;
            AiHatchBase.phase(op, CONTAIN, tick);
            contained++;
        }
        if (bot.brain instanceof AiSoldier so) so.note(bot, tick, "a foe under the ground down a shaft: the squad to its hatch");
        return op;
    }

    private static @Nullable Vec3 advance(Op<AiBot, BlockPos> op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        Shaft sh = op.shaft;
        Vec3 hatch = mid(sh);
        switch (op.phase) {
            case GATHER -> {
                boolean all = true;
                for (AiBot b : op.members) if (AiSquads.live(b) && !AiHatchBase.at(b, sh.back, GATHERED)) all = false;
                if (all || tick - op.phaseAt > GATHER_MAX) {
                    // too deep for a frag (smoke first, else one at a time): a way round first, if there is one (the
                    // map about it not built yet: gathered a while longer, BYPASS_WAIT at most)
                    if (AiHatchBase.deep(sh) && !op.bypassTried) {
                        // (one look every BYPASS_AGAIN ticks for the op, not each of it each tick: a big search)
                        if (tick < op.bypassNext) {
                            s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, "to the hatch of a shaft down to the foe", AiThoughts.Why.HATCH, RIM);
                            return hatch;
                        }
                        op.bypassNext = tick + BYPASS_AGAIN;
                        if (op.bypassFirst == Long.MIN_VALUE) op.bypassFirst = tick;
                        long start = PathSearch.snap(TacticalMap.of(level), bot.mob.getX(), bot.mob.getY(), bot.mob.getZ());
                        int found = start == Long.MIN_VALUE || op.goal == Long.MIN_VALUE ? 0 : AiHatchBase.bypassFind(STAFF, AiHatchBase.of(level), level, op.team, sh, start, op.goal, op.through, tick);
                        if (found > 0) {
                            op.bypassTried = true;
                            bypassDeep++;
                            AiHatchBase.phase(op, BYPASS, tick);
                            if (bot.brain instanceof AiSoldier so) so.note(bot, tick, "a foe under the ground down a deep shaft: the squad round by another way");
                            return hatch;
                        }
                        if (found < 0 && tick - op.bypassFirst < BYPASS_WAIT) {
                            s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, "to the hatch of a shaft down to the foe", AiThoughts.Why.HATCH, RIM);
                            return hatch;
                        }
                        op.bypassTried = true;
                    }
                    AiHatchBase.phase(op, FRAG, tick);
                    op.thrower = AiHatchBase.thrower(STAFF, op);
                    // too deep for a frag, the foe gone down this very shaft: smoke down first if one has any (it
                    // bursts where it lands, at the foot however deep), then down close under it
                    if (op.thrower == null && AiHatchBase.deep(sh) && AiHatchBase.smokeFirst(STAFF, op)) {
                        op.first = true;
                        smokeFirst++;
                        AiHatchBase.phase(op, HELD, tick);
                    }
                }
                // gathered off the shaft, none over the hatch (lifted, it is a hole)
                s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, "to the hatch of a shaft down to the foe", AiThoughts.Why.HATCH, RIM);
                return hatch;
            }
            case FRAG -> {
                AiBot t = op.thrower;
                Entity g = op.fragId < 0 ? null : level.getEntity(op.fragId);
                if (t == null || !AiSquads.live(t) || op.fragId >= 0 && (g == null || g.isRemoved()) || tick - op.phaseAt > FRAG_MAX + AiGrenades.FUSE) {
                    if (op.fragId >= 0) op.blastAt = tick;
                    toDown(op, level, tick);
                    return hatch;
                }
                if (bot == t && op.fragId < 0) {
                    s.moveFiring(bot, sh.rim, AiSoldier.RUN, hatch, tick, "at the hatch, a grenade down the shaft", AiThoughts.Why.HATCH, 0.6);
                    boolean rimmed = AiHatchBase.at(bot, sh.rim, 0.8), safe = rimmed && AiHatchBase.safe(STAFF, op, level, bot);
                    // the hatch lifted from its rim, none of its side on it
                    if (safe && op.hatch != null && !AiHatchBase.over(op)) AiDoors.open(level, bot.mob, op.hatch);
                    if (!rimmed) notAtRim++;
                    else if (!safe) unsafe++;
                    if (safe && (op.hatch == null || level.getBlockState(op.hatch).getValue(TrapDoorBlock.OPEN))) {
                        // dropped down the middle of the shaft from over it, sticking where it lands, bursting there
                        Vec3 burst = mid(sh.foot, 0.2);
                        AiGrenades.Throw down = new AiGrenades.Throw(bot.mob.getYRot(), 90F, burst, DROP_FORCE);
                        Entity thrown = s.threwInto(bot, level, down, EnumGrenadeFilling.HE, tick);
                        thrown.setPos(hatch.x, Math.max(hatch.y, thrown.getY()), hatch.z);
                        thrown.setOldPosAndRot();
                        op.fragId = thrown.getId();
                        frags++;
                    }
                    return hatch;
                }
                if (op.fragId < 0 && tick - op.phaseAt > FRAG_MAX) {
                    toDown(op, level, tick);
                }
                s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, "off the hatch, its grenade going down", AiThoughts.Why.HATCH, RIM);
                return hatch;
            }
            case BYPASS -> {
                // the way round taken: those called back up the ladder (onLadder); the others on round it to where the
                // foe was lost (their paths kept off the shaft: avoid), the search from there once one of it is near
                Vec3 at = mid(op.goal, 1.1);
                for (AiBot b : op.members)
                    if (AiSquads.live(b) && b.mob.distanceToSqr(at) <= BYPASS_NEAR * BYPASS_NEAR) {
                        // there: the search from here, its ways free again, and a way down another shaft may begin
                        AiHatchBase.of(level).bypass.remove(op.team);
                        AiHatchBase.phase(op, OVER, tick);
                        return null;
                    }
                Bypass by = AiHatchBase.of(level).bypass.get(op.team);
                if (by == null || tick - op.phaseAt > BYPASS_MEMORY) {
                    AiHatchBase.phase(op, OVER, tick);
                    return null;
                }
                if (op.downs.contains(bot) || AiHatchBase.climbing(op, bot, tick)) return null;
                s.moveFiring(bot, op.goal, AiSoldier.WALK, at, tick, "round by another way to the foe under the ground", AiThoughts.Why.HATCH, BYPASS_NEAR / 2);
                return at;
            }
            case HELD -> {
                return held(op, s, bot, level, tick);
            }
            case CONTAIN -> {
                return contain(op, s, bot, level, tick);
            }
            case DOWN -> {
                if (op.signTick != tick) {
                    op.signTick = tick;
                    int why = AiHatchBase.sign(op, tick);
                    if (why >= 0) {
                        hold(op, why, level, tick);
                        return hatch;
                    }
                }
                List<AiBot> order = op.order();
                if (op.guard != null) order.add(op.guard);
                AiBot last = null;
                long lastAt = Long.MIN_VALUE;
                boolean all = true;
                for (AiBot b : order) {
                    Long sent = op.sent.get(b);
                    if (sent == null) {
                        if (AiSquads.live(b)) all = false;
                        continue;
                    }
                    if (sent > lastAt) {
                        lastAt = sent;
                        last = b;
                    }
                    if (op.downs.contains(b)) continue;
                    if (!AiSquads.live(b) || tick - sent > CLIMB_BASE + CLIMB_RUNG * sh.rungs) {
                        // fallen, or stuck on the way down: it goes on as it may
                        op.downs.add(b);
                        continue;
                    }
                    all = false;
                    if (AiHatchBase.at(b, sh.out, 1.0) || b.mob.onGround() && b.mob.getY() < BlockPos.getY(sh.foot) + 0.5) {
                        // at the foot: it holds the shaft's way out till the next is down, the one before goes on
                        down++;
                        op.downs.add(b);
                        op.holder = b;
                    }
                }
                // the next one down once the one before is SPACING rungs under the top (or down, or fallen)
                boolean single = op.smokeAt == Long.MIN_VALUE && AiHatchBase.deep(sh) && (op.holder == null || !op.holder.mob.isAlive());
                if (last == null || op.downs.contains(last) || !single && last.mob.getY() <= BlockPos.getY(sh.top) + 1 - op.spacing)
                    for (AiBot b : order)
                        if (!op.sent.containsKey(b) && AiSquads.live(b)) {
                            op.sent.put(b, tick);
                            break;
                        }
                if (all) {
                    AiHatchBase.phase(op, OVER, tick);
                    return null;
                }
                if (op.sent.containsKey(bot) && !op.downs.contains(bot)) {
                    if (op.hatch != null) AiDoors.open(level, bot.mob, op.hatch);
                    s.moveFiring(bot, sh.out, AiSoldier.RUN, onward(sh), tick, "down the ladder of a shaft, one after another", AiThoughts.Why.HATCH, 0.6);
                    return onward(sh);
                }
                if (bot == op.holder) {
                    if (op.downs.contains(bot) && !AiSquads.live(bot)) return null;
                    s.moveFiring(bot, sh.out, AiSoldier.WALK, onward(sh), tick, "at the foot of the shaft holding its way out till the next is down", AiThoughts.Why.HATCH, 0.6);
                    return onward(sh);
                }
                if (op.downs.contains(bot)) return null;
                // the others and the security up by the hatch, watching it
                s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, bot == op.guard ? "by the hatch, its security while the others go down" : "by the hatch, waiting to go down",
                        AiThoughts.Why.HATCH, RIM);
                return hatch;
            }
            default -> {
                return null;
            }
        }
    }

    /** on from the grenade (or none) to going down: held already at the foot (seen, heard), they hold instead */
    private static void toDown(Op<AiBot, BlockPos> op, ServerLevel level, long tick) {
        int why = AiHatchBase.sign(op, tick);
        if (why >= 0) hold(op, why, level, tick);
        else AiHatchBase.phase(op, DOWN, tick);
    }

    /** the foot found held: none more sent, those on the upper half of the ladder back up it; smoke down, else they hold */
    private static void hold(Op<AiBot, BlockPos> op, int why, ServerLevel level, long tick) {
        held++;
        heldWhy[why]++;
        op.lastSign = tick;
        // (the fallen on the ladder and a fallen holder told once: else the same sign came every tick, for good)
        for (AiBot b : op.members) if (op.sent.containsKey(b) && !op.downs.contains(b) && !b.mob.isAlive()) op.downs.add(b);
        if (op.holder != null && !op.holder.mob.isAlive()) op.holder = null;
        AiHatchBase.of(level).held.put(op.shaft.top, tick);
        if (AiHatchBase.lost(op)) AiHatchBase.of(level).costly.put(op.shaft.top, tick);
        double mid = (BlockPos.getY(op.shaft.top) + BlockPos.getY(op.shaft.foot)) / 2.0;
        for (AiBot b : op.members)
            if (op.sent.containsKey(b) && !op.downs.contains(b) && AiSquads.live(b) && b.mob.getY() > mid) op.backing.add(b);
        // a way round it first (once): none more down it
        if (!op.bypassTried) {
            op.bypassTried = true;
            AiBot from = null;
            for (AiBot b : op.members) if (AiSquads.live(b) && !op.sent.containsKey(b)) from = from == null ? b : from;
            if (from == null) for (AiBot b : op.backing) if (AiSquads.live(b)) from = b;
            TacticalMap map = TacticalMap.of(level);
            long start = from == null ? Long.MIN_VALUE : PathSearch.snap(map, from.mob.getX(), from.mob.getY(), from.mob.getZ());
            if (start != Long.MIN_VALUE && op.goal != Long.MIN_VALUE && AiHatchBase.bypass(STAFF, AiHatchBase.of(level), level, op.team, op.shaft, start, op.goal, op.through, tick)) {
                bypassHeld++;
                AiHatchBase.phase(op, BYPASS, tick);
                return;
            }
        }
        if (op.smoked) {
            AiHatchBase.phase(op, CONTAIN, tick);
            contained++;
            return;
        }
        op.smoker = null;
        for (AiBot b : op.members)
            if (AiSquads.live(b) && b.smokes > 0 && !op.sent.containsKey(b) && !AiHatchBase.overColumn(op.shaft, b)) {
                op.smoker = b;
                break;
            }
        if (op.smoker == null) {
            op.smoked = true;
            AiHatchBase.phase(op, CONTAIN, tick);
            contained++;
        } else AiHatchBase.phase(op, HELD, tick);
    }

    /** held, smoke going down: the one with it to the rim and drops it down the middle; the others off the hatch */
    private static @Nullable Vec3 held(Op<AiBot, BlockPos> op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        Shaft sh = op.shaft;
        Vec3 hatch = mid(sh);
        if (op.smokeAt != Long.MIN_VALUE ? tick - op.smokeAt >= SMOKE_SETTLE : tick - op.phaseAt > SMOKE_MAX || op.smoker == null || !AiSquads.live(op.smoker)) {
            if (op.smokeAt == Long.MIN_VALUE && op.first) {
                // no smoke got down: down without it, one at a time
                op.first = false;
                AiHatchBase.phase(op, DOWN, tick);
                return hatch;
            }
            op.smoked = true;
            if (op.smokeAt == Long.MIN_VALUE) {
                AiHatchBase.phase(op, CONTAIN, tick);
                contained++;
                return hatch;
            }
            // down under the cloud, close one after another; those called back go again
            for (AiBot b : op.backing) op.sent.remove(b);
            op.backing.clear();
            op.spacing = FAST_SPACING;
            AiHatchBase.phase(op, DOWN, tick);
            return hatch;
        }
        if (op.backing.contains(bot)) {
            s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, "back up the ladder: the shaft's foot is held", AiThoughts.Why.HATCH, RIM);
            return hatch;
        }
        if (bot == op.smoker && op.smokeAt == Long.MIN_VALUE) {
            smokerTicks[0]++;
            s.moveFiring(bot, sh.rim, AiSoldier.RUN, hatch, tick, op.first ? "at the hatch, smoke down the shaft: too deep for a grenade" : "at the hatch, smoke down the shaft: its foot is held",
                    AiThoughts.Why.HATCH, AiHatchBase.overColumn(sh, bot) ? 0.2 : 0.6);
            // (at the rim's edge by the hatch it is over the hatch itself: the others are what keeps it from the drop,
            // and it steps back to the rim's middle first)
            boolean self = AiHatchBase.overColumn(sh, bot), rimmed = AiHatchBase.at(bot, sh.rim, self ? 0.3 : 0.8) && !self, overIt = rimmed && AiHatchBase.overOthers(op, bot);
            if (rimmed) smokerTicks[1]++;
            if (overIt) smokerTicks[2]++;
            if (rimmed && !overIt && bot.smokes > 0) {
                if (op.hatch != null) AiDoors.open(level, bot.mob, op.hatch);
                if (op.hatch != null && !level.getBlockState(op.hatch).getValue(TrapDoorBlock.OPEN)) smokerTicks[3]++;
                if (op.hatch == null || level.getBlockState(op.hatch).getValue(TrapDoorBlock.OPEN)) {
                    Vec3 burst = mid(sh.foot, 0.2);
                    AiGrenades.Throw down = new AiGrenades.Throw(bot.mob.getYRot(), 90F, burst, DROP_FORCE);
                    Entity thrown = AiGrenades.launch(level, bot.mob, down, AiSmoke.item(bot.mob.getYRot()), DROP_FORCE);
                    thrown.setPos(hatch.x, Math.max(hatch.y, thrown.getY()), hatch.z);
                    thrown.setOldPosAndRot();
                    AiSmoke.thrown++;
                    bot.smokes--;
                    AiAdapter.keepSmokes(bot);
                    op.smokeAt = tick;
                    smokedDown++;
                }
            }
            return hatch;
        }
        if (op.downs.contains(bot) || op.sent.containsKey(bot)) return null;
        s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, "off the hatch, smoke going down the shaft", AiThoughts.Why.HATCH, RIM);
        return hatch;
    }

    /**
     * None goes down: two of it watch the hatch from beside it (not over it, in the fire up the shaft), the others off
     * it; CONTAIN_MAX with nothing more from the foot, and they try again (one after another, as at first)
     */
    private static @Nullable Vec3 contain(Op<AiBot, BlockPos> op, AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        Shaft sh = op.shaft;
        Vec3 hatch = mid(sh);
        if (op.signTick != tick) {
            op.signTick = tick;
            if (AiHatchBase.sign(op, tick) >= 0) {
                op.lastSign = tick;
                AiHatchBase.of(level).held.put(sh.top, tick);
                for (AiBot b : op.members) if (op.sent.containsKey(b) && !op.downs.contains(b) && !b.mob.isAlive()) op.downs.add(b);
                if (op.holder != null && !op.holder.mob.isAlive()) op.holder = null;
            }
        }
        // (the shaft cost one of it already: none more goes down it, they hold the hatch till the op is over)
        if (!AiHatchBase.lost(op) && tick - op.lastSign >= CONTAIN_MAX) {
            for (AiBot b : op.backing) op.sent.remove(b);
            op.backing.clear();
            op.spacing = SPACING;
            AiHatchBase.phase(op, DOWN, tick);
            return hatch;
        }
        if (op.downs.contains(bot) || op.sent.containsKey(bot) && !op.backing.contains(bot)) return null;
        AiBot second = null;
        for (AiBot b : op.members)
            if (b != op.guard && AiSquads.live(b) && !op.downs.contains(b) && !op.sent.containsKey(b)) {
                second = b;
                break;
            }
        boolean watch = bot == op.guard || bot == second || op.guard == null && bot == op.members.get(0);
        if (watch && !op.backing.contains(bot)) {
            s.moveFiring(bot, sh.rim, AiSoldier.WALK, hatch, tick, "beside the hatch, watching the shaft: its foot is held", AiThoughts.Why.HATCH, 0.8);
            return hatch;
        }
        s.moveFiring(bot, sh.back, AiSoldier.RUN, hatch, tick, op.backing.contains(bot) ? "back up the ladder: the shaft's foot is held" : "off the hatch, its foot held: none goes down",
                AiThoughts.Why.HATCH, RIM);
        return hatch;
    }

    static PathSearch.Cost avoid(AiBot bot, ServerLevel level, long tick) {
        return AiHatchBase.avoid(bot, level, tick);
    }

    static boolean keeps(ServerLevel level, AiBot bot, int grenade) {
        return AiHatchBase.keeps(level, bot, grenade);
    }

    static String describe(ServerLevel level, String team) {
        return AiHatchBase.describe(level, team, level.getGameTime());
    }

    static boolean going(AiBot bot) {
        if (!(bot.mob.level() instanceof ServerLevel level)) return false;
        return AiHatchBase.going(level, bot, level.getGameTime());
    }
}
