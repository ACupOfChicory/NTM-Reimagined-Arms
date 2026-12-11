package acup.gunfeel.ai;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiThoughtsBase.Why;
import acup.gunfeel.EntityBody;
import acup.gunfeel.host.Body;
import acup.gunfeel.ai.imitation.AiChoice;
import acup.gunfeel.ai.imitation.Ask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * A rifleman's mind, stage 1: what it does with what it has seen and heard.
 * <ul>
 * <li>Someone in sight: into cover from them (a cell their eyes do not reach, picked by {@link CoverQuery}, run to by
 * a path that keeps out of their sight where it can), then out to its peek beside the cover for a burst and back in;
 * over low cover it shoots standing. It reloads in cover. Its cover seen into (they moved round it): it runs to
 * another.</li>
 * <li>Out of sight: it does not go after them. It stays in cover and watches the place they were last seen, where
 * they would come out, for a while.</li>
 * <li>Then it searches round that place, slowly, the cells it cannot see from where it is, nearest first.</li>
 * <li>Heard only (a shot, a blast, a hit): it turns to it, and into cover from it if it was loud; from high cover it
 * looks out the way it came from now and then.</li>
 * <li>Nothing known: it stays where it is.</li>
 * </ul>
 * Decides every few ticks (its look period) and acts every tick. Server thread.
 */
public final class AiSoldier extends AiSoldierBase<AiBot, Vec3> implements AiBrain {

    /** a decision of a moment, for the journal (what: a constant, so nothing is built with the journal off) */
    void event(AiBot bot, long tick, String what) {
        if (AiThoughts.on()) ((AiThoughts) thoughts).event(bot, tick, what);
    }

    /**
     * A grenade thrown into a room before it goes in (AiEntry): counted and timed as any of its throws. Its arm goes
     * over as it steps back (the mover walks on while it stands for the throw).
     */
    Entity threwInto(AiBot bot, ServerLevel level, AiGrenades.Throw t, com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling filling, long tick) {
        planned = t.burst();
        var g = AiGrenades.tossStick(level, bot.mob, t, filling);
        bot.grenades--;
        AiAdapter.keepGrenades(bot);
        lastThrow = tick;
        throwUntil = tick + THROW_TICKS;
        thrown++;
        AiVoice.say(level, bot, AiVoiceBase.Line.FRAG_OUT, tick);
        bot.gunner.fire(false);
        why = Why.THROW;
        event(bot, tick, "a grenade into the room before it goes in");
        return g;
    }

    private static final AiSmokeBase.Staff<AiBot, AiSoldier, Vec3> SMOKE_STAFF = new AiSmokeBase.Staff<>() {
        @Override public boolean on() { return AiSmokeBase.on; }
        @Override public boolean ready() { return AiSmoke.ready(); }
        @Override public boolean enabled() { return acup.gunfeel.smoke.SmokeClouds.enabled(); }
        @Override public boolean swims(AiBot bot) { return AiWater.swims(bot.mob); }
        @Override public boolean noSmoke(int why) { return AiSoldier.noSmoke(why); }
        @Override public long lastSmoke(AiSoldier s) { return s.lastSmoke; }
        @Override public void lastSmoke(AiSoldier s, long tick) { s.lastSmoke = tick; }
        @Override public long throwUntil(AiSoldier s) { return s.throwUntil; }
        @Override public void throwUntil(AiSoldier s, long tick) { s.throwUntil = tick; }
        @Override public int throwTicks() { return THROW_TICKS; }
        @Override public java.util.@Nullable Collection<AiBot> squad(AiBot bot) {
            AiSquads.Squad s = AiSquads.of(bot);
            return s == null ? null : s.bots;
        }
        @Override public @Nullable AiSoldier soldier(AiBot bot) { return bot.brain instanceof AiSoldier os ? os : null; }
        @Override public boolean mayPlan(Object level, long tick) { return AiGrenades.mayPlan((ServerLevel) level, tick); }
        @Override public @Nullable Object plan(Object level, AiBot bot, Vec3 at) { return AiGrenades.plan((ServerLevel) level, bot.mob, at, true, 0); }
        @Override public @Nullable Object plan(Object level, AiBot bot, Vec3 at, double force) { return AiGrenades.plan((ServerLevel) level, bot.mob, at, true, 0, force); }
        @Override public void toss(Object level, AiBot bot, Object th) { AiSmoke.toss((ServerLevel) level, bot.mob, (AiGrenades.Throw) th); }
        @Override public void toss(Object level, AiBot bot, Object th, double force) { AiSmoke.toss((ServerLevel) level, bot.mob, (AiGrenades.Throw) th, force); }
        @Override public double force(double far) { return AiSmoke.force(far); }
        @Override public void keepSmokes(AiBot bot) { AiAdapter.keepSmokes(bot); }
        @Override public void smoked(AiSoldier s) { s.smoked++; }
        @Override public boolean reloading(AiBot bot) { return bot.gunner.reloading(); }
        @Override public void ceaseFire(AiBot bot) { bot.gunner.fire(false); }
        @Override public void say(Object level, AiBot bot, long tick) { AiVoice.say((ServerLevel) level, bot, AiVoiceBase.Line.SMOKE_OUT, tick); }
        @Override public void event(AiSoldier s, AiBot bot, long tick, String text) { s.event(bot, tick, text); }
        @Override public Vec3 vector(double x, double y, double z) { return new Vec3(x, y, z); }
        @Override public double x(Vec3 v) { return v.x; }
        @Override public double z(Vec3 v) { return v.z; }
    };

    /**
     * A smoke grenade half the way to the threat (AiSmoke), as it falls back: one left, the threat not too near, none by
     * it or its squad a while, the throw bursting within AiGrenades.LAND of the place. Whether it threw.
     */
    private boolean smoke(AiBot bot, ServerLevel level, Vec3 threat, long tick) {
        return AiSmokeBase.smoke(SMOKE_STAFF, this, bot, level, threat, tick);
    }

    /**
     * A smoke grenade onto the far bank of a river its squad crosses (AiCrossing): thrown as hard as the way there needs,
     * if one is left and it may throw now. Whether it threw.
     */
    boolean smokeOver(AiBot bot, ServerLevel level, Vec3 at, long tick) {
        return AiSmokeBase.smokeOver(SMOKE_STAFF, this, bot, level, at, tick);
    }

    private static boolean noSmoke(int why) {
        AiSmokeBase.skipped[why]++;
        return false;
    }

    /** for the debug view: what it does, whom it knows of and how, what it decided and why (AiThoughts), a line each */
    public String describe(AiBot bot) {
        return AiThoughts.describe(this, bot);
    }

    private static final acup.gunfeel.host.BodyControl CONTROL = acup.gunfeel.CoreServices.load(acup.gunfeel.host.BodyControl.class, acup.gunfeel.host.BodyControl.MISSING);

    public AiSoldier() {
        super(AiGrenades.VECTORS, CONTROL, new AiThoughts());
    }

    @Override
    Object serverLevel(AiBot bot) { return bot.mob.level() instanceof ServerLevel level ? level : null; }
    @Override
    TacticalMapBase map(Object level) { return TacticalMap.of(((ServerLevel) level)); }
    @Override
    VoxelRay.Source voxels(Object level) { return AiBots.voxels(((ServerLevel) level)); }
    @Override
    boolean thoughtsOn() { return AiThoughts.on(); }
    @Override
    void thoughtsNote(AiBot bot, long tick) { ((AiThoughts) thoughts).note(this, bot, tick); }
    @Override
    boolean grenadeTrace() { return AiGrenades.trace; }
    @Override
    PathSearch.Cost bunkerAvoid(AiBot bot, Object level, long tick) { return AiBunker.avoid(bot, ((ServerLevel) level), tick); }
    @Override
    PathSearch.Cost hatchAvoid(AiBot bot, Object level, long tick) { return AiHatch.avoid(bot, ((ServerLevel) level), tick); }
    @Override
    boolean supplyStep(AiBot bot, Object level, long tick) { return AiSupply.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean medicStep(AiBot bot, Object level, long tick) { return AiMedic.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean crossingStep(AiBot bot, Object level, long tick) { return AiCrossing.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean bunkerStep(AiBot bot, Object level, long tick) { return AiBunker.step(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean hatchOnLadder(AiBot bot, Object level, long tick) { return AiHatch.onLadder(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean entryOn() { return AiEntryBase.entryOn(); }
    @Override
    Look<Vec3> entryEntering(AiBot bot, Object level, long tick) { return AiEntry.entering(this, bot, (ServerLevel) level, tick); }
    @Override
    boolean entryHolds(AiBot bot, Object level) { return AiEntry.holds(bot, ((ServerLevel) level)); }
    @Override
    boolean bunkerHolds(AiBot bot, Object level) { return AiBunker.holds(bot, ((ServerLevel) level)); }
    @Override
    Long entrySheltered(AiBot bot, Object level) { return AiEntry.sheltered(bot, ((ServerLevel) level)); }
    @Override
    Vec3 entryThrowing(AiBot bot, Object level, long tick) { return AiEntry.throwing(this, bot, ((ServerLevel) level), tick); }
    @Override
    boolean goesRound(AiBot bot, TargetMemory.Contact c, long tick) { return AiCommander.goesRound(bot, c, tick); }
    @Override
    boolean breaksContact(AiBot bot, long tick) { return AiCommander.breaksContact(bot, tick); }
    @Override
    boolean entryRoomed(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiEntry.roomed(bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean grenadierStep(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiGrenadier.step(this, bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean marksmanStep(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiMarksman.step(this, bot, ((ServerLevel) level), c, tick); }
    @Override
    boolean squadSuppresses(AiBot bot, TargetMemory.Contact c, long tick) { return AiSquads.suppresses(bot, c, tick); }
    @Override
    boolean squadMayHunt(AiBot bot, int id) { return AiSquads.mayHunt(bot, id); }
    @Override
    boolean medicWaits(AiBot bot) { return AiMedic.waits(bot); }
    @Override
    long offLadder(Object level, Body m) { return AiHatch.offLadder(((ServerLevel) level), (Mob) EntityBody.entity(m)); }
    @Override
    long bunkerAside(Object level, AiBot bot, long tick) { return AiBunker.aside(((ServerLevel) level), bot, tick); }
    @Override
    boolean ask(AiBot bot, Ask ask, boolean answer, long tick) { return AiChoice.ask(bot, ask, answer, tick); }
    @Override
    int rank(AiBot bot, List<CoverQuery.Spot> found, long tick) { return AiChoice.rank(bot, found, tick); }
    @Override
    void say(Object level, AiBot bot, AiVoiceBase.Line line, long tick) { AiVoice.say(((ServerLevel) level), bot, line, tick); }
    @Override
    boolean leanMay() { return AiLean.may(); }
    @Override
    float leanFrac(Body seen) { return AiLean.frac((net.minecraft.world.entity.LivingEntity) EntityBody.entity(seen)); }
    @Override
    Vec3 leanPoint(Body seen, double up) { return AiLean.point((net.minecraft.world.entity.LivingEntity) EntityBody.entity(seen), up); }
    @Override
    Vec3 leanEye(Body m) { return AiLean.eye(EntityBody.entity(m)); }
    @Override
    Vec3 eyeOffset(byte stance, float side, float yaw, float height) { return AiLeanBase.eyeOffset(stance, side, yaw, height, Vec3::new); }
    @Override
    long leanBoxes(Object level, Body m, boolean aiming, long put, long tick) { return AiLean.boxes(((ServerLevel) level), (Mob) EntityBody.entity(m), aiming, put, tick); }
    @Override
    long leanDrop(Object level, Body m, long put) { return AiLean.drop(((ServerLevel) level), (Mob) EntityBody.entity(m), put); }
    @Override
    Object pose(Body m) { return AiPose.of((Mob) EntityBody.entity(m)); }
    @Override
    void poseSet(Body m, Object pose) { AiPose.set((Mob) EntityBody.entity(m), (AiPose) pose); }
    @Override
    void gAim(AiGunnerBase g, Vec3 at) { ((AiGunner) g).aim(at); }
    @Override
    Vec3 gAimPoint(AiGunnerBase g) { return ((AiGunner) g).aimPoint(); }
    @Override
    void gTrack(AiGunnerBase g, int id, Vec3 at, double up, double half, long tick) { ((AiGunner) g).track(id, at, up, half, tick); }
    @Override
    void gFire(AiGunnerBase g, boolean on) { ((AiGunner) g).fire(on); }
    @Override
    void gReload(AiGunnerBase g) { ((AiGunner) g).reload(); }
    @Override
    boolean gWantsFire(AiGunnerBase g) { return ((AiGunner) g).wantsFire(); }
    @Override
    boolean underFireOn() { return AiUnderFire.on(); }
    @Override
    boolean terrainOn() { return AiTerrain.ON; }
    @Override
    Skyline.Tiles terrainPeek(Object level) { return AiTerrain.peek(((ServerLevel) level)); }
    @Override
    PathSearch.Cost fireLines(Object level, AiBot bot) { return FireLines.of(((ServerLevel) level), bot.mob); }
    @Override
    boolean friendInLine(Object level, Body m, Vec3 from, Vec3 at, double cone) { return AiBots.friendInLine(((ServerLevel) level), (Mob) EntityBody.entity(m), from, at, cone); }
    @Override
    boolean own(Body m, Body o) { return AiTeams.own((net.minecraft.world.entity.LivingEntity) EntityBody.entity(m), (net.minecraft.world.entity.LivingEntity) EntityBody.entity(o)); }
    @Override
    AiSoldierBase<?, Vec3> soldier(AiBotBase bot) { return ((AiBot) bot).brain instanceof AiSoldier s ? s : null; }

    @Override Object poseStance(Object pose, byte stance) { return ((AiPose) pose).withStance(stance); }
    @Override Object poseLean(Object pose, byte lean, long tick) { return ((AiPose) pose).withLean(lean, tick); }
    @Override Object poseArms(Object pose, byte arms) { return ((AiPose) pose).withArms(arms); }
    @Override Object poseAlert(Object pose, byte alert) { return ((AiPose) pose).withAlert(alert); }
    @Override Object poseAction(Object pose, byte action, int tick, short ticks) { return ((AiPose) pose).withAction(action, tick, ticks); }

    @Override double atan2(double y, double x) { return net.minecraft.util.Mth.atan2(y, x); }

    @Override
    boolean grenadesOn() { return AiGrenades.on; }
    @Override
    AiGrenadesBase.Throw<Vec3> grenadePlan(Object level, Body m, Vec3 at, boolean smoke, double down) { return AiGrenades.planBase((ServerLevel) level, (Mob) EntityBody.entity(m), at, smoke, down); }
    @Override
    Object grenadeToss(Object level, Body m, AiGrenadesBase.Throw<Vec3> t) { return AiGrenades.toss((ServerLevel) level, (Mob) EntityBody.entity(m), t); }
    @Override
    int grenadeId(Object g) { return ((Entity) g).getId(); }
    @Override
    void keepGrenades(AiBot bot) { AiAdapter.keepGrenades(bot); }
    @Override
    Object grenadeDanger(Object level, AiBot bot, double within) { return AiGrenades.danger((ServerLevel) level, bot, within); }
    @Override
    Vec3 dangerBurst(Object danger) { return ((AiGrenades.Danger) danger).burst(); }
    @Override
    boolean dangerOwn(Object danger) { return ((AiGrenades.Danger) danger).own(); }
    @Override
    double dangerClear(Object danger) { return ((AiGrenades.Danger) danger).clear(); }
    @Override
    boolean grenadeOthersReach(Object level, Body m, Vec3 b, long cell) { return AiGrenades.othersReach((ServerLevel) level, (Mob) EntityBody.entity(m), b, cell); }
    @Override
    long grenadeRefuge(Object level, Body m, Vec3 b, double clear, boolean own, it.unimi.dsi.fastutil.longs.LongOpenHashSet tried) { return AiGrenades.refuge((ServerLevel) level, (Mob) EntityBody.entity(m), b, clear, own, tried); }
    @Override
    Vec3 blindMuzzle(byte stance, float lean, float yaw, boolean left) { return AiPoseGeometryBase.blindMuzzle(stance, lean, yaw, left, Vec3::new); }
    @Override
    float crouchEyeHeight() { return AiPose.CROUCH_SIZE.eyeHeight(); }
    @Override
    boolean smoke(AiBot bot, Object level, Vec3 threat, long tick) { return smoke(bot, (ServerLevel) level, threat, tick); }
    @Override
    boolean squadFlanks(AiBot bot, int id) { return AiSquads.flanks(bot, id); }
    @Override
    Vec3 squadMiddle(AiBot bot) { return AiSquads.middle(bot); }
    @Override
    Vec3 bunkerSlitFor(Object level, AiBot bot, TargetMemory.Contact c, long tick) { return AiBunker.slitFor((ServerLevel) level, bot, c, tick); }
    @Override
    boolean commanderHas(AiBot bot, long tick) { return AiCommander.has(bot, tick); }
    @Override
    boolean commanderGivenSince(AiBot bot, long since) { return AiCommander.givenSince(bot.order, since); }
    @Override
    boolean commanderStep(AiBot bot, Object level, long tick) { return AiCommander.step(bot, (ServerLevel) level, tick); }
    @Override
    Vec3 entryStep(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiEntry.step(this, bot, (ServerLevel) level, c, tick); }
    @Override
    boolean clearingOn() { return AiClearing.on(); }
    @Override
    long clearingStep(AiBot bot, Object level, TargetMemory.Contact c, it.unimi.dsi.fastutil.longs.LongOpenHashSet cleared, long tick) { return AiClearing.step(bot, (ServerLevel) level, c, cleared, tick); }
    @Override
    boolean hatchOn() { return AiHatch.on(); }
    @Override
    Vec3 hatchStep(AiBot bot, Object level, TargetMemory.Contact c, long tick) { return AiHatch.step(this, bot, (ServerLevel) level, c, tick); }
    @Override
    long hatchWayUp(Object level, AiBot bot, TargetMemory.Contact c) { return AiHatch.wayUp((ServerLevel) level, bot, c); }
    @Override
    void hatchWayUpFailed(AiBot bot, Object level, long up, int misses) { AiHatch.wayUpFailed(bot, (ServerLevel) level, up, misses); }
    @Override
    boolean clipMiss(Object level, Vec3 eye, Vec3 at, AiBot bot) { return ((ServerLevel) level).clip(new net.minecraft.world.level.ClipContext(eye, at, net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, bot.mob)).getType() == net.minecraft.world.phys.HitResult.Type.MISS; }
    @Override
    boolean climbableAbove(Body m, int above) { return EntityBody.entity(m).level().getBlockState(EntityBody.entity(m).blockPosition().above(above)).is(net.minecraft.tags.BlockTags.CLIMBABLE); }
    @Override
    long offLadder(Object level, Body m, int way, int reach) { return AiHatch.offLadder((ServerLevel) level, (Mob) EntityBody.entity(m), way, reach); }
    @Override
    String poseName(Body m) { return EntityBody.entity(m).getPose().toString(); }
    @Override
    boolean proneOn() { return acup.gunfeel.Prone.enabled(); }
    boolean downFor(Entity g) { return super.downFor((Object) g); }
    static boolean fights(AiBot b, int target) { return AiSoldierBase.fights(b, target, b.brain); }
}
