package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.ShotPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// Server: explosive bullets shatter glass; bullets fly faster (bulletSpeed in ntm-gunfeel-server.properties, TaCZ-like) and every new bullet is
// announced to the players around, who draw its tracer and hole themselves.
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinBulletServer implements acup.gunfeel.PierceSteps.Holder, acup.gunfeel.ClientHits.Holder, acup.gunfeel.BulletWay.Speed,
        acup.gunfeel.RestingBullet {
    @Unique
    private final acup.gunfeel.PierceSteps gunfeel$steps = new acup.gunfeel.PierceSteps();
    // its hits as its shooter's client saw them (ClientHits)
    @Unique
    private final acup.gunfeel.ClientHitsBase.State gunfeel$hits = new acup.gunfeel.ClientHitsBase.State();

    @Override
    public acup.gunfeel.ClientHitsBase.State gunfeel$hits() {
        return gunfeel$hits;
    }

    @Override
    public double gunfeel$perTick() {
        //? if >=26 {
        // a client's bullet has no config before its first tick, and this one is not its to keep
        BulletConfig had = config;
        if (had == null) config = ((BulletBaseMK4Entity) (Object) this).getBulletConfig();
        try {
            return flightSpeed();
        } finally {
            config = had;
        }
        //?} else {
        /*return motionMult();
        *///?}
    }

    @Override
    public Vec3 gunfeel$tickStart() {
        return gunfeel$tickStart;
    }

    @Override
    public acup.gunfeel.PierceSteps gunfeel$steps() {
        return gunfeel$steps;
    }

    @Shadow
    public BulletConfig config;

    //? if >=26 {
    // a trace (-Dntmgunfeel.trace): the bullet's spread by the order of the shots, as MixinThrowableHit's
    @Inject(method = "setThrowableHeading", at = @At("HEAD"))
    private void gunfeel$traceSpread(double x, double y, double z, float velocity, float inaccuracy, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (acup.gunfeel.Trace.ON && !self.level().isClientSide()) self.getRandom().setSeed(acup.gunfeel.Rng.spread());
    }

    // a hand flamethrower's stream (the plain one's, Topaz's): its bullets fly on the aim, no spread, the stream drawn on
    // it (FlamerHits)
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "setThrowableHeading", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float gunfeel$streamSpread(float inaccuracy) {
        return acup.gunfeel.fire.FlamerHits.stream(this) ? 0F : inaccuracy;
    }

    @Shadow
    protected abstract double flightSpeed();
    //?} else {
    /*@Shadow
    protected abstract double motionMult();
    *///?}

    @Unique
    private boolean gunfeel$announced;
    // where the stretch it flies starts: the tick's start, then each block it lives on after (BulletRest)
    @Unique private Vec3 gunfeel$tickStart;

    // ---- the rest of the tick after a block the bullet lives on after (BulletRest)
    @Unique private final acup.gunfeel.BulletRest gunfeel$rest = new acup.gunfeel.BulletRest();
    // NTM's tick, while it runs
    @Unique private Operation<Void> gunfeel$ntm;
    // the heading it left the block with; a "pass" rule let it on; what the clients are told of it: its age there, the
    // block it went through (none: it bounced)
    @Unique private Vec3 gunfeel$out;
    @Unique private boolean gunfeel$passed, gunfeel$tell;
    @Unique private double gunfeel$onAge;
    @Unique private net.minecraft.core.BlockPos gunfeel$onThrough;

    @Override
    public acup.gunfeel.BulletRest gunfeel$rest() {
        return gunfeel$rest;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lcom/hbm/entity/projectile/InterpolatedProjectileEntity;tick()V"))
    private void gunfeel$restOfTick(BulletBaseMK4Entity self, Operation<Void> original) {
        if (self.level().isClientSide()) {
            original.call(self);
            return;
        }
        gunfeel$ntm = original;
        try {
            gunfeel$rest.tick(this);
        } finally {
            gunfeel$ntm = null;
        }
    }

    @Override
    public void gunfeel$pass() {
        gunfeel$ntm.call(this);
    }

    @Override
    public boolean gunfeel$gone() {
        return ((Entity) (Object) this).isRemoved();
    }

    // the creatures it went through (none before the first)
    @Unique private acup.gunfeel.HitOnce<Entity> gunfeel$through;

    @Override
    public boolean gunfeel$meets(Entity target) {
        if (gunfeel$through == null) gunfeel$through = new acup.gunfeel.HitOnce<>();
        boolean first = gunfeel$through.first(target);
        // a player's client counts its own hits (ClientHits)
        return first || acup.gunfeel.ClientHits.decides(this);
    }

    @Override
    public void gunfeel$shared(double was, double now) {
        //? if >=26 {
        // NTM's motion is the speed: that much shorter for the rest of a tick, whole again after it
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        self.setDeltaMovement(self.getDeltaMovement().scale(now / was));
        //?}
    }

    @Override
    public void gunfeel$lived(net.minecraft.world.phys.BlockHitResult hit, Vec3 end, Vec3 motion) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        // turned back at the block: it may meet again the ones it has left (NTM's box, 0.3 wider)
        if (gunfeel$through != null && !self.getDeltaMovement().equals(motion))
            gunfeel$through.turned(e -> e.getBoundingBox().inflate(0.3).contains(self.position()));
        boolean passed = gunfeel$passed;
        gunfeel$passed = false;
        // NTM's standard ricochet and a "pass" rule put it where it hit; a round with a way of its own keeps it
        if (config == null || !passed && config.onRicochet != BulletConfig.LAMBDA_STANDARD_RICOCHET
                || self.position().distanceToSqr(hit.getLocation()) > 1e-12) return;
        Vec3 start = gunfeel$steps.from();
        double flown = start.distanceTo(hit.getLocation()), length = start.distanceTo(end);
        gunfeel$onAge = gunfeel$rest.age(self.ticksInAir, length > 1e-9 ? Math.min(1, flown / length) : 1);
        gunfeel$rest.met(flown, length);
        gunfeel$out = acup.gunfeel.BulletWay.heading(self);
        // a plain round's tracer bounces by itself (TracerSteps); that a block broke under it, or that a round with an
        // effect of its own bounced, only the server knows
        boolean bounced = !self.getDeltaMovement().equals(motion);
        gunfeel$tell = !bounced || config.onImpact != null;
        gunfeel$onThrough = bounced ? null : hit.getBlockPos().immutable();
    }

    @Override
    public void gunfeel$stretch() {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        gunfeel$steps.finish(self);
        if (self.level() instanceof ServerLevel server) {
            gunfeel$flown(server, self);
            if (gunfeel$tell && !self.isRemoved()) {
                // its client's tracer ended at the block: from here on it hits by the server's poses, and the tracers go on
                gunfeel$hits.client = false;
                gunfeel$hits.claims.clear();
                if (gunfeel$traced(self)) PacketDistributor.sendToPlayersNear(server, null, self.getX(), self.getY(), self.getZ(), 256.0,
                        new acup.gunfeel.BulletStopPayload(self.getId(), gunfeel$onAge, self.position(),
                                new acup.gunfeel.BulletStopPayload.On(gunfeel$out.scale(gunfeel$perTick()), self.damage, self.ricochets, gunfeel$onThrough)));
            }
        }
        gunfeel$tell = false;
        gunfeel$tickStart = self.position();
        gunfeel$lastImpact = null;
    }

    @Override
    public void gunfeel$again() {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        self.ticksInAir--;
        acup.gunfeel.BulletWay.heading(self, gunfeel$out);
    }

    @Override
    public boolean gunfeel$waits() {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (!acup.gunfeel.ClientHits.hold(self)) return false;
        self.ticksInAir++;
        return true;
    }

    // a fast bullet, told to the clients and drawn by them; slow projectiles (grenades, Shredder's plasma drops) stay NTM's
    @Unique
    private boolean gunfeel$traced(BulletBaseMK4Entity self) {
        return config != null && config.velocity >= 5F && !(self instanceof acup.gunfeel.CollisionProbe);
    }

    // only real bullets (NTM's default 10 blocks a tick); slow projectiles such as grenades keep their speed
    // the return value modified, not set: water's f (MixinWaterBullet) multiplies it after
    //? if >=26 {
    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "flightSpeed", at = @At("RETURN"))
    //?} else {
    /*@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "motionMult", at = @At("RETURN"))
    *///?}
    private double gunfeel$speed(double mult) {
        // a stopped explosive sinking moves its own path a tick (WaterTick.sink)
        if (acup.gunfeel.water.WaterBullet.stopped((BulletBaseMK4Entity) (Object) this)) return mult;
        // the rest of a tick is that much shorter (BulletRest)
        return (config != null && config.velocity >= 5F ? mult * ReaimTimes.number("bulletSpeed", 1.6F) : mult) * gunfeel$rest.share();
    }

    //? if >=26 {
    // NTM's fall comes before the move: none for the rest of a tick, which has had its fall, nor for one that sinks
    // (WaterTickBase.sinkOf takes it there)
    @com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "getGravityVelocity", at = @At("RETURN"))
    private double gunfeel$fall(double fall) {
        return gunfeel$rest.goesOn() || acup.gunfeel.water.WaterBullet.stopped((BulletBaseMK4Entity) (Object) this) ? 0 : fall;
    }
    //?}

    // where it last hit anything: where it stopped, if this hit takes it away (AiUnderFire). First of the injectors
    // here: the ones below may cancel the rest
    @Unique
    private Vec3 gunfeel$lastImpact;

    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$impactAt(net.minecraft.world.phys.HitResult mop, CallbackInfo ci) {
        if (mop != null && mop.getType() != net.minecraft.world.phys.HitResult.Type.MISS) gunfeel$lastImpact = mop.getLocation();
    }

    // the blast stand (BlastStand): the block a player's bullet stopped in
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$standBlock(net.minecraft.world.phys.HitResult mop, CallbackInfo ci) {
        if (acup.gunfeel.ClientHitsBase.standLog && mop instanceof net.minecraft.world.phys.BlockHitResult hit
                && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK)
            acup.gunfeel.ClientHits.standBlock((BulletBaseMK4Entity) (Object) this, hit.getBlockPos());
    }

    // a bullet that blows up where it hits (explosive buckshot) breaks the glass it hits, as a plain bullet does (NTM
    // breaks blocks that sound like glass and glowstone), and blows up there: an impact fuze goes off on the glass. Not
    // a flamethrower's stream (StickyFuel.stream): a flame, it lays its fire on the glass. Where its shooter may not
    // break blocks the glass stays
    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$shatter(net.minecraft.world.phys.HitResult mop, CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (config == null || config.onImpact == null || self.level().isClientSide()
                || !(mop instanceof net.minecraft.world.phys.BlockHitResult hit) || acup.gunfeel.fire.StickyFuel.stream(config)) return;
        net.minecraft.world.level.block.state.BlockState state = self.level().getBlockState(hit.getBlockPos());
        if (state.instrument() == net.minecraft.world.level.block.state.properties.NoteBlockInstrument.HAT
                || state.is(net.minecraft.world.level.block.Blocks.GLOWSTONE))
            acup.gunfeel.BulletServer.shatter(self, hit.getBlockPos());
    }

    // bullet rules (ntm-gunfeel-bullets.txt): a plain bullet breaks the block it hits when a "break" rule says so, then
    // stops there or, with "pass", flies on; an explosive bullet breaks it and still goes off as NTM has it. A
    // flamethrower's stream wears no block (StickyFuel.stream)
    @Inject(method = "onImpact", at = @At("HEAD"), cancellable = true)
    private void gunfeel$breakBlock(net.minecraft.world.phys.HitResult mop, CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (config == null || self.level().isClientSide() || !(mop instanceof net.minecraft.world.phys.BlockHitResult hit)
                || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || acup.gunfeel.fire.StickyFuel.stream(config)) return;
        int got = acup.gunfeel.BulletServer.blockHit(self, hit);
        if (got == 0 || config.onImpact != null) return;
        Vec3 at = hit.getLocation();
        self.setPos(at.x, at.y, at.z);
        if (got == 1) self.discard();
        else {
            gunfeel$passed = true;
            gunfeel$steps.through(hit.getBlockPos());
        }
        ci.cancel();
    }

    // bullet rules "ricochet <blocks> no" (soft ground): where NTM's standard ricochet would bounce the bullet off,
    // it stops in the block instead; so it does in a moving build's (Sable), whose faces are turned with it
    @Inject(method = "onImpact", at = @At("HEAD"), cancellable = true)
    private void gunfeel$noRicochet(net.minecraft.world.phys.HitResult mop, CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (config == null || config.onImpact != null || config.onRicochet != BulletConfig.LAMBDA_STANDARD_RICOCHET || self.level().isClientSide()
                || !(mop instanceof net.minecraft.world.phys.BlockHitResult hit) || hit.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK) return;
        net.minecraft.world.level.block.state.BlockState state = self.level().getBlockState(hit.getBlockPos());
        if (state.isAir() || acup.gunfeel.NtmApi.opensSeal(config, state)) return;
        // the decision is core's (Ricochet)
        boolean rule = acup.gunfeel.BulletRules.ricochet(acup.gunfeel.Cells.ruleState(self.level(), hit.getBlockPos(), state));
        net.minecraft.core.Direction f = hit.getDirection();
        Vec3 vel = self.getDeltaMovement();
        if (!acup.gunfeel.PassableClip.moving(hit) && !acup.gunfeel.Ricochet.stopsInstead(rule, f.getStepX(), f.getStepY(), f.getStepZ(), vel.x, vel.y, vel.z, config.ricochetAngle)) {
            if (gunfeel$offSlope(self, hit, vel)) ci.cancel();
            return;
        }
        Vec3 at = hit.getLocation();
        if (acup.gunfeel.TestLog.server) acup.gunfeel.TestLog.s(self.getId(), "ricochet", "block", state, "pos", hit.getBlockPos(), "result", "stopped");
        self.setPos(at.x, at.y, at.z);
        self.discard();
        ci.cancel();
    }

    // a sloping face whose bounce would send it on into what it hit (Ricochet.side): NTM's own ricochet, with all it does to
    // the block, by the side the bullet met. True: done here
    @Unique
    private boolean gunfeel$offSlope(BulletBaseMK4Entity self, net.minecraft.world.phys.BlockHitResult hit, Vec3 vel) {
        acup.gunfeel.Slope slope = acup.gunfeel.PassableClip.slope(hit);
        int face = hit.getDirection().ordinal(), side = acup.gunfeel.Ricochet.side(face, slope, vel.x, vel.y, vel.z, config.ricochetAngle);
        if (slope == null || side == face) return false;
        config.onRicochet.accept(self, hit.withDirection(net.minecraft.core.Direction.values()[side]));
        Vec3 now = self.getDeltaMovement();
        // bounced, and still into it: no ricochet
        if (!self.isRemoved() && !now.equals(vel) && slope.into(now.x, now.y, now.z)) self.discard();
        if (acup.gunfeel.TestLog.server) acup.gunfeel.TestLog.s(self.getId(), "ricochet", "block", self.level().getBlockState(hit.getBlockPos()),
                "pos", hit.getBlockPos(), "result", self.isRemoved() ? "stopped" : "off the slope");
        return true;
    }

    @Unique
    private boolean gunfeel$targetAlive;
    @Unique
    private float gunfeel$waterK = 1F;

    // the test log: the bullet's damage and the creature's health as the hit begins
    @Unique
    private float gunfeel$damageBefore, gunfeel$healthBefore;

    @Inject(method = "onImpact", at = @At("HEAD"))
    private void gunfeel$entityBefore(net.minecraft.world.phys.HitResult mop, CallbackInfo ci) {
        gunfeel$targetAlive = mop instanceof net.minecraft.world.phys.EntityHitResult e && e.getEntity().isAlive();
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        // the damage the bullet has where the creature is, not after the blocks behind it
        if (!self.level().isClientSide() && mop instanceof net.minecraft.world.phys.EntityHitResult && mop.getLocation() != null)
            gunfeel$steps.enter(self, mop.getLocation());
        // the client's hit this is: its part (HeadDamage); the mob is hit once by this bullet
        if (!self.level().isClientSide() && mop instanceof net.minecraft.world.phys.EntityHitResult hit) acup.gunfeel.ClientHits.impact(self, hit.getEntity());
        // water: what is left of the damage where the creature is, × f² (WaterTick); undone after the hit
        gunfeel$waterK = !self.level().isClientSide() && mop instanceof net.minecraft.world.phys.EntityHitResult
                ? acup.gunfeel.water.WaterTick.k(self, mop.getLocation()) : 1F;
        if (gunfeel$waterK != 1F) self.damage *= gunfeel$waterK;
        gunfeel$damageBefore = self.damage;
        gunfeel$healthBefore = mop instanceof net.minecraft.world.phys.EntityHitResult e && e.getEntity() instanceof LivingEntity l ? l.getHealth() : Float.NaN;
    }

    // bullet rules: "entity" and "kill" effects of the creature the bullet hit
    @Inject(method = "onImpact", at = @At("RETURN"))
    private void gunfeel$entityAfter(net.minecraft.world.phys.HitResult mop, CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (self.level().isClientSide() || !(mop instanceof net.minecraft.world.phys.EntityHitResult e)) return;
        if (gunfeel$waterK != 1F && gunfeel$waterK > 0F) self.damage /= gunfeel$waterK;
        gunfeel$waterK = 1F;
        if(self.isRemoved() && !(self instanceof acup.gunfeel.CollisionProbe) && config!=null && config.velocity>=5F
                && self.level() instanceof ServerLevel level) {
            double fraction=acup.gunfeel.ModelHits.contactTime(e.getEntity(),e.getLocation());
            if(!Double.isFinite(fraction))fraction=Math.min(1,e.getLocation().distanceTo(gunfeel$tickStart==null?self.position():gunfeel$tickStart)/Math.max(1e-9,acup.gunfeel.BulletWay.perTick(self).length()));
            PacketDistributor.sendToPlayersNear(level,null,self.getX(),self.getY(),self.getZ(),256,
                    new acup.gunfeel.BulletStopPayload(self.getId(),gunfeel$rest.age(self.ticksInAir,fraction),e.getLocation()));
        }
        acup.gunfeel.BulletServer.entityHit(self, e.getEntity(), e.getLocation(), gunfeel$targetAlive, gunfeel$damageBefore, gunfeel$healthBefore);
        acup.gunfeel.ClientHits.impactEnd(self);
    }

    // the blocks still owed after the creatures this tick were hit (PierceSteps)
    @Inject(method = "tick", at = @At("RETURN"))
    private void gunfeel$pierceOwed(CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        if (!self.level().isClientSide()) gunfeel$steps.finish(self);
        acup.gunfeel.ClientHits.tickEnd(self);
        if (self.level() instanceof ServerLevel server) gunfeel$flown(server, self);
    }

    @Unique
    private void gunfeel$flown(ServerLevel server, BulletBaseMK4Entity self) {
        if (gunfeel$tickStart == null) return;
        // the path it flew this tick stirs the gas it went through
        acup.gunfeel.gas.GasStir.bullet(server, gunfeel$tickStart, self.position());
        // and the AI mobs it passes or stops near are suppressed by it (only real bullets, as the players' tracers)
        if (gunfeel$traced(self) && !acup.gunfeel.BeamLasers.laser(config))
            acup.gunfeel.ai.AiUnderFire.bullet(server, self, gunfeel$tickStart, acup.gunfeel.BulletWay.perTick(self), gunfeel$lastImpact,
                    config.onImpact != null || acup.gunfeel.ExplosiveAmmo.heavy(config));
    }

    // announced first, then a player's bullet near mobs waits for its client's report of this tick's path (ClientHits):
    // the tick is not run, and does not count toward the bullet's life
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void gunfeel$announceOrWait(CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        gunfeel$announce(self);
        if (self.level().isClientSide()) return;
        // the rest of its last tick comes first, and waits in its own turn
        if (gunfeel$rest.pending()) ((Entity) self).tickCount--;
        else if (acup.gunfeel.ClientHits.hold(self)) {
            ((Entity) self).tickCount--;
            ci.cancel();
        }
    }

    @Unique
    private void gunfeel$announce(BulletBaseMK4Entity self) {
        gunfeel$tickStart=self.position();
        gunfeel$lastImpact = null;
        // the test log's lines during this bullet's tick (its hits, breaking, ricochets) are this bullet's
        if (acup.gunfeel.TestLog.server && !self.level().isClientSide()) acup.gunfeel.TestLog.shot(self.getId());
        if (gunfeel$announced || self instanceof acup.gunfeel.CollisionProbe || !(self.level() instanceof ServerLevel server)) return;
        gunfeel$announced = true;
        if (config == null) config = self.getBulletConfig();
        // only fast bullets get the client's tracer; slow projectiles (grenades, Shredder's plasma drops) stay NTM's
        if (config == null || config.velocity < 5F) return;
        double mult = gunfeel$perTick();
        // its first move: the clients' tracers move and then fall, whichever way NTM's bullet has it
        Vec3 v = acup.gunfeel.BulletWay.perTick(self);
        v = new Vec3(v.x, acup.gunfeel.BulletMotion.ntm().nextMove(v.y, config.gravity * mult), v.z);
        Entity owner = self.getOwner();
        // the start of the path the server tests on the first tick (MixinThrowableHit): the thrower's eyes when near
        LivingEntity thrower = self.getThrower();
        Vec3 eye = thrower == null ? null : acup.gunfeel.ai.AiLean.eye(thrower);
        if (eye != null && eye.distanceToSqr(self.position()) >= 9.0) eye = null;
        ShotPayload p = new ShotPayload(config.id, owner == null ? -1 : owner.getId(), self.getX(), self.getY(), self.getZ(),
                (float) v.x, (float) v.y, (float) v.z, (float) (config.gravity * mult), config.expires, self.damage,
                eye == null ? Double.NaN : eye.x, eye == null ? Double.NaN : eye.y, eye == null ? Double.NaN : eye.z, self.getId());
        PacketDistributor.sendToPlayersNear(server, null, self.getX(), self.getY(), self.getZ(), 256.0, p);
        acup.gunfeel.ClientHits.announced(self, eye);
        if (acup.gunfeel.TestLog.server) acup.gunfeel.TestLog.s(self.getId(), "fire", "ammo", config.id, "owner", owner == null ? -1 : owner.getId(),
                "gun", owner instanceof LivingEntity le ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(le.getMainHandItem().getItem()) : "-",
                "at", self.position(), "v", v, "damage", self.damage, "speedMult", ReaimTimes.number("bulletSpeed", 1.6F),
                "wear", acup.gunfeel.BulletServer.wearText(owner));
    }
}
