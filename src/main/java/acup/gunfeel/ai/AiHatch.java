package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ReaimTimes;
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
    /** the shaft's geometry (AiHatchBase) and the operation's phases (AiHatchPhasesBase) on this version's world, its soldiers and grenades */
    static final AiHatchPhasesBase.Phases<AiBot, AiSoldier, Vec3, BlockPos> STAFF = new AiHatchPhasesBase.Phases<>() {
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
        public boolean entryFrag() { return AiEntryBase.frag; }

        @Override
        public boolean smokeReady() { return AiSmokeBase.on && AiSmoke.ready() && SmokeClouds.enabled(); }

        @Override public void moveFiring(AiSoldier s, AiBot bot, long cell, double speed, Vec3 look, long tick, String what, double near) {
            s.moveFiring(bot, cell, speed, look, tick, what, AiThoughts.Why.HATCH, near);
        }
        @Override public Object threwInto(AiSoldier s, AiBot bot, Object level, float yaw, float pitch, Vec3 burst, double share, long tick) {
            return s.threwInto(bot, (ServerLevel) level, new AiGrenades.Throw(yaw, pitch, burst, share), EnumGrenadeFilling.HE, tick);
        }
        @Override public void note(AiSoldier s, AiBot bot, long tick, String what) { s.note(bot, tick, what); }
        @Override public @Nullable AiSoldier soldier(AiBot bot) { return bot.brain instanceof AiSoldier so ? so : null; }
        @Override public double run() { return AiSoldier.RUN; }
        @Override public double walk() { return AiSoldier.WALK; }
        @Override public void open(Object level, AiBot bot, BlockPos hatch) { AiDoors.open((ServerLevel) level, bot.mob, hatch); }
        @Override public boolean open(Object level, BlockPos hatch) { return ((ServerLevel) level).getBlockState(hatch).getValue(TrapDoorBlock.OPEN); }
        @Override public BlockPos hatch(long cell) { return BlockPos.of(cell); }
        @Override public boolean wayIn(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiEntry.wayIn(bot, (ServerLevel) level, c, tick); }
        @Override public boolean noCrossing(AiBot bot) { return AiCrossing.of(bot) == null; }
        @Override public boolean base(AiBot bot) { return AiRoles.of(bot) == AiRole.BASE; }
        @Override public java.util.Collection<AiBot> bots(Object level) { return AiBots.bots((ServerLevel) level); }
        @Override public @Nullable Object entity(Object level, int id) { return ((ServerLevel) level).getEntity(id); }
        @Override public boolean removed(Object entity) { return ((Entity) entity).isRemoved(); }
        @Override public int id(Object entity) { return ((Entity) entity).getId(); }
        @Override public Object smoke(Object level, AiBot bot, float yaw, float pitch, Vec3 burst, double share, double force) {
            AiGrenades.Throw down = new AiGrenades.Throw(yaw, pitch, burst, share);
            return AiGrenades.launch((ServerLevel) level, bot.mob, down, AiSmoke.item(bot.mob.getYRot()), force);
        }
        @Override public void place(Object entity, Vec3 hatch) {
            Entity thrown = (Entity) entity;
            thrown.setPos(hatch.x, Math.max(hatch.y, thrown.getY()), hatch.z);
            thrown.setOldPosAndRot();
        }
        @Override public void smokeThrown() { AiSmokeBase.thrown++; }
        @Override public void keepSmokes(AiBot bot) { AiAdapter.keepSmokes(bot); }
        @Override public void wantMissing(TacticalMapBase map, PathSearch.Result result) { AiMover.wantMissing((TacticalMap) map, result); }
        @Override public Vec3 vector(double x, double y, double z) { return new Vec3(x, y, z); }
        @Override public double distance(AiBot bot, Vec3 vector) { return bot.mob.distanceToSqr(vector); }
        @Override public double distance(AiBot bot, AiBot other) { return bot.mob.distanceToSqr(other.mob); }
        @Override public boolean trace() { return trace; }
        @Override public void noWay(String text) { noWay.add(text); }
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
    /** a grenade down: it gets to the foot so many ticks before its fuse is out at least */
    static final int FUSE_LEFT = AiHatchBase.FUSE_LEFT;

    /** the stands: each look for a way down that found no way there, as words (trace on) */
    public static boolean trace;
    public static final List<String> noWay = new ArrayList<>();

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

    /**
     * One of its side's way down sent down the ladder, not at its foot yet: on down to it whatever it sees, firing at
     * a foe in sight (on a ladder there is no cover to take, and one that stops is shot off it); at the foot it is down
     * (it holds the shaft's way out, AiHatch.step). Whether it was.
     */
    static boolean onLadder(AiSoldier s, AiBot bot, ServerLevel level, long tick) {
        if (!on()) return false;
        return AiHatchPhasesBase.onLadder(STAFF, s, bot, level, tick);
    }

    /**
     * A soldier looking for a foe out of sight, this tick: where it looks when it is one of its side's going down a
     * shaft (it goes, waits, holds as its part is), or null (none: it searches as before).
     */
    static @Nullable Vec3 step(AiSoldier s, AiBot bot, ServerLevel level, TargetMemory.Contact c, long tick) {
        if (!on()) return null;
        return AiHatchPhasesBase.step(STAFF, s, bot, level, c, tick);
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
