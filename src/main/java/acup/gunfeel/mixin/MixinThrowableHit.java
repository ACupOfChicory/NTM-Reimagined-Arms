package acup.gunfeel.mixin;

import java.util.Optional;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.entity.projectile.ProjectileEntity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Server: point-blank hits. NTM's bullet starts a little in front of the shooter's eyes, and a hitbox that
// already contains the start of the bullet's path is never hit (AABB.clip misses a segment starting inside).
// On the bullet's first tick its path starts at the shooter's eyes (blocks and mobs in between count), and a
// path starting inside a mob's hitbox hits it.
@Mixin(value = ProjectileEntity.class, remap = false)
public abstract class MixinThrowableHit {
    //? if <26 {
    /*@Shadow protected abstract double motionMult();
    *///?}
    // a trace (-Dntmgunfeel.trace): NTM's spread draws from the new bullet's own random, a fresh one each time; seeded
    // from the trace's seed by the order of the shots, so every run fires the same bullets
    @org.spongepowered.asm.mixin.injection.Inject(method = "setThrowableHeading", at = @At("HEAD"))
    private void gunfeel$traceSpread(double x, double y, double z, float velocity, float inaccuracy,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        // Minecraft's own methods, called as Entity's: not part of NTM's API the mod leans on (ntmgunfeel-ntm-api.txt)
        var self = (net.minecraft.world.entity.Entity) (Object) this;
        if (acup.gunfeel.Trace.ON && !self.level().isClientSide()) self.getRandom().setSeed(acup.gunfeel.Rng.spread());
    }
    // (NTM 1.0.5's bullet has a setThrowableHeading of its own, which does not come here: MixinBulletServer has both again)
    //? if <26 {
    /*// a hand flamethrower's stream (the plain one's, Topaz's): its bullets fly on the aim, no spread, the stream drawn on
    // it (FlamerHits)
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "setThrowableHeading", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float gunfeel$streamSpread(float inaccuracy) {
        return acup.gunfeel.fire.FlamerHits.stream(this) ? 0F : inaccuracy;
    }
    *///?}

    // the bullet has left its shooter's box (NTM's, 0.3 wider) since it was fired. A bullet water stopped before that
    // (a shot down while standing in water) is still there when NTM's guard (selfDamageDelay) is over; while it
    // sinks in its shooter, the shooter is no target: NTM's own test never hits a box from inside, and the
    // point-blank rule below is for the mobs in front. It goes off on the bottom, or NTM's life of it ends.
    @Unique private boolean gunfeel$outOfShooter;

    @Unique
    private @org.jspecify.annotations.Nullable LivingEntity gunfeel$inShooter() {
        if (gunfeel$outOfShooter || !((Object) this instanceof BulletBaseMK4Entity b) || !acup.gunfeel.water.WaterBullet.stopped(b)) return null;
        return ((ProjectileEntity) (Object) this).getThrower();
    }

    @Unique
    private static boolean gunfeel$ofShooter(net.minecraft.world.entity.Entity e, LivingEntity shooter) {
        return e == shooter || acup.gunfeel.ModelPartEntities.parent(e) == shooter;
    }

    @WrapMethod(method="tick")
    private void gunfeel$view(Operation<Void> original) {
        var self=(ProjectileEntity)(Object)this;
        if(!gunfeel$outOfShooter){
            LivingEntity shooter=self.getThrower();
            if(shooter==null || !shooter.getBoundingBox().inflate(0.3).contains(self.position())) gunfeel$outOfShooter=true;
        }
        //? if >=26 {
        double travel=self.getDeltaMovement().length();
        //?} else {
        /*double travel=self.getDeltaMovement().length()*motionMult();
        *///?}
        var previous=acup.gunfeel.ModelHits.beginProjectile(self.getThrower(),travel);
        Vec3 before=self.position();
        try{
            original.call();
            // water: the bullet's new f, a stop or a skip, the tick's events (WaterTick); an explosive touching another
            // bullet (WaterImpact)
            if(self instanceof BulletBaseMK4Entity bullet){
                acup.gunfeel.water.WaterTick.end(bullet);
                acup.gunfeel.water.WaterImpact.touch(bullet,before);
            }
        }finally{acup.gunfeel.ModelHits.endShot(previous);}
    }

    //? if >=26 {
    @Shadow private java.util.List<HitResult> penetrationHits;
    @Shadow private Vec3 flightEnd;

    // The server's way of a bullet through its tick, in place of NTM's: its blocks (water, the passable, the pierced) and
    // its mobs (their models, its client's hits, the stream's width). One that goes through creatures leaves NTM the whole list
    // (hitTargetOrDeflectSelf), another the first thing met. What may be hit at all is NTM's word (canHitEntity).
    @WrapMethod(method = "traceFlight")
    private HitResult gunfeel$trace(java.util.function.Predicate<Entity> matching, Operation<HitResult> original) {
        if ((Object) this instanceof acup.gunfeel.LegacyBullets.Way old && !((Entity) (Object) this).level().isClientSide()
                && acup.gunfeel.LegacyBullets.on()) return gunfeel$traceOld(old, matching);
        if (!((Object) this instanceof BulletBaseMK4Entity bullet) || bullet.level().isClientSide()) return original.call(matching);
        Level level = bullet.level();
        Vec3 from = bullet.position(), end = from.add(bullet.getDeltaMovement()), start = gunfeel$start(from);
        flightEnd = end;
        BlockHitResult block = bullet.isSpectral() ? BlockHitResult.miss(end, net.minecraft.core.Direction.UP, net.minecraft.core.BlockPos.containing(end))
                : gunfeel$blocksOf(bullet, level, start, end);
        Vec3 to = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        var hits = new java.util.ArrayList<HitResult>();
        for (Entity e : gunfeel$near(bullet, level, from, end, matching)) {
            // where the server's pose of it decides, or its client, the margin counts for nothing; a mob without one is
            // hit by NTM's own
            double margin = acup.gunfeel.ModelHits.hasPose(e) ? 0.3 : bullet.isSpectral() && bullet.doesPenetrate() ? 0
                    : net.minecraft.world.entity.projectile.ProjectileUtil.computeMargin(bullet);
            gunfeel$meet(e.getBoundingBox().inflate(margin), e.getBoundingBox(), start, to)
                    .ifPresent(at -> hits.add(new net.minecraft.world.phys.EntityHitResult(e, at)));
        }
        hits.sort(java.util.Comparator.comparingDouble(h -> start.distanceToSqr(h.getLocation())));
        if (!bullet.doesPenetrate()) return hits.isEmpty() ? block : hits.getFirst();
        if (block.getType() != HitResult.Type.MISS) hits.add(block);
        penetrationHits = hits;
        return hits.isEmpty() ? block : hits.getFirst();
    }

    // NTM's old bullet (LegacyBullets): the blocks only as far as the first creature that stops it, none behind it broken
    @Unique
    private HitResult gunfeel$traceOld(acup.gunfeel.LegacyBullets.Way old, java.util.function.Predicate<Entity> matching) {
        var self = (ProjectileEntity) (Object) this;
        Vec3 from = self.position(), end = from.add(self.getDeltaMovement());
        flightEnd = end;
        var hits = new java.util.ArrayList<HitResult>(old.gunfeel$creatures(from, end, matching));
        boolean through = self.doesPenetrate();
        Vec3 to = through || hits.isEmpty() ? end : hits.getFirst().getLocation();
        BlockHitResult block = self.isSpectral() ? null : old.gunfeel$block(from, to);
        if (block != null) {
            double wall = from.distanceToSqr(block.getLocation());
            hits.removeIf(h -> from.distanceToSqr(h.getLocation()) > wall);
            if (!through) return block;
            hits.add(block);
        }
        if (through) penetrationHits = hits;
        return hits.isEmpty() ? BlockHitResult.miss(end, net.minecraft.core.Direction.UP, net.minecraft.core.BlockPos.containing(end)) : hits.getFirst();
    }

    @Unique
    private java.util.List<Entity> gunfeel$near(BulletBaseMK4Entity bullet, Level level, Vec3 from, Vec3 end, java.util.function.Predicate<Entity> matching) {
        AABB area = bullet.getBoundingBox().expandTowards(end.subtract(from)).inflate(1.0);
        // a flamethrower's stream: the mobs as far off its way as it is wide
        if (acup.gunfeel.fire.FlamerHits.stream(bullet)) area = area.inflate(acup.gunfeel.fire.FlamerHits.reach(bullet, from, end));
        LivingEntity shooter = gunfeel$inShooter();
        java.util.function.Predicate<Entity> may = shooter == null ? matching : e -> matching.test(e) && !gunfeel$ofShooter(e, shooter);
        var list = level.getEntities(bullet, area, may);
        // a player's bullet: the mobs its client hit too, wherever they are here (ClientHits)
        if (acup.gunfeel.ClientHits.decides(bullet))
            list = acup.gunfeel.ClientHits.candidates(bullet, list, gunfeel$start(from), end).stream().filter(may).toList();
        return acup.gunfeel.ModelHits.candidates(level, bullet, list, area, may);
    }
    //?} else {
    /*// NTM's 4 vanilla bubbles a tick in water, which the water effects can turn off for their own trail
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void gunfeel$ntmBubbles(Level level, net.minecraft.core.particles.ParticleOptions particle, double x, double y, double z, double vx, double vy, double vz) {
        if (!acup.gunfeel.water.WaterEvents.ntmBubbles && (Object) this instanceof BulletBaseMK4Entity) return;
        level.addParticle(particle, x, y, z, vx, vy, vz);
    }
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private java.util.List<net.minecraft.world.entity.Entity> gunfeel$modelCandidates(Level level, net.minecraft.world.entity.Entity except, AABB area) {
        // a flamethrower's stream: the mobs as far off its way as it is wide
        if (acup.gunfeel.fire.FlamerHits.stream(this)) {
            var self = (ProjectileEntity) (Object) this;
            Vec3 at = self.position();
            area = area.inflate(acup.gunfeel.fire.FlamerHits.reach((BulletBaseMK4Entity) (Object) this, at, at.add(self.getDeltaMovement().scale(motionMult()))));
        }
        var list = level.getEntities(except, area);
        // a player's bullet: the mobs its client hit too, wherever they are here (ClientHits)
        if (acup.gunfeel.ClientHits.decides(this)) {
            BulletBaseMK4Entity bullet = (BulletBaseMK4Entity) (Object) this;
            Vec3 at = bullet.position();
            list = acup.gunfeel.ClientHits.candidates(bullet, list, gunfeel$start(at), at.add(bullet.getDeltaMovement().scale(motionMult())));
        }
        LivingEntity shooter = gunfeel$inShooter();
        if (shooter == null) return acup.gunfeel.ModelHits.candidates(level, except, list, area, e -> true);
        list = new java.util.ArrayList<>(list);
        list.removeIf(e -> gunfeel$ofShooter(e, shooter));
        return acup.gunfeel.ModelHits.candidates(level, except, list, area, e -> !gunfeel$ofShooter(e, shooter));
    }

    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/phys/AABB;clip(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Ljava/util/Optional;"))
    private Optional<Vec3> gunfeel$clip(AABB box, Vec3 from, Vec3 to) {
        if (!((Object) this instanceof BulletBaseMK4Entity)) return box.clip(from, to);
        return gunfeel$meet(box, box instanceof acup.gunfeel.ModelAABB model ? model.entity().getBoundingBox() : box.deflate(0.3), gunfeel$start(from), to);
    }

    // 1.21.1: DE's tick asks doHitscan(from, to), which a bullet's (BulletBaseMK4Entity) answers by
    // HitscanUtil.hitscanBullet: a level.clip of its own ClipContext. The bullet's start and its blocks are taken
    // here instead, as 26.2's ClipContext and clip in tick are; any other throwable keeps NTM's
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/ProjectileEntity;doHitscan(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/HitResult;"))
    private net.minecraft.world.phys.HitResult gunfeel$blocks(ProjectileEntity self, Vec3 from, Vec3 to) {
        if (!((Object) this instanceof BulletBaseMK4Entity bullet)) return self.doHitscan(from, to);
        // null for no block met, as DE's: it takes anything else for an impact
        return acup.gunfeel.BlockMet.orNull(gunfeel$blocksOf(bullet, self.level(), gunfeel$start(from), to));
    }
    *///?}

    // where the bullet's way meets this box (NTM's margin in it; {@code own}: the mob's without)
    @Unique
    private Optional<Vec3> gunfeel$meet(AABB box, AABB own, Vec3 start, Vec3 to) {
        BulletBaseMK4Entity bullet = (BulletBaseMK4Entity) (Object) this;
        // a player's bullet meets a mob or player where its client saw it do so, and no other (ClientHits)
        if (box instanceof acup.gunfeel.ModelAABB model && acup.gunfeel.ClientHits.decides(bullet)) return acup.gunfeel.ClientHits.clip(bullet, model.entity());
        // not past where water stopped or turned the bullet
        to = acup.gunfeel.water.WaterTick.mobsTo(bullet, to);
        // a flamethrower's stream: where it touches the mob's own box (NTM's is wider), not through a block
        if (acup.gunfeel.fire.FlamerHits.stream(bullet)) return acup.gunfeel.fire.FlamerHits.clip(bullet, own, start, to);
        if (box.contains(start)) return Optional.of(start);
        return box.clip(start, to);
    }

    @Unique
    private BlockHitResult gunfeel$blocksOf(BulletBaseMK4Entity bullet, Level level, Vec3 start, Vec3 end) {
        // water first: blocks past where it stops or skips the bullet are not met (WaterTick)
        Vec3 to = acup.gunfeel.water.WaterTick.path(bullet, level, start, end);
        BlockHitResult hit;
        // a mob's laser shot goes through glass (BeamLasers)
        if (level.isClientSide()) hit = acup.gunfeel.BeamLasers.clip(level, bullet.config, start, to);
        else {
            // blocks it pierced (bullet rules "pierce"), kept between ticks: one it stopped inside of is not paid twice
            if (gunfeel$pierced == null) gunfeel$pierced = new acup.gunfeel.PaidBlocks();
            hit = acup.gunfeel.BulletServer.clip(bullet, level, start, to, gunfeel$pierced);
            // the blast stand: the blocks a player's bullet went through
            if (acup.gunfeel.ClientHitsBase.standLog) {
                gunfeel$pierced.forEach(pos -> acup.gunfeel.ClientHits.standPierced(bullet, net.minecraft.core.BlockPos.of(pos), start));
            }
        }
        hit = acup.gunfeel.water.WaterTick.blocks(bullet, hit);
        // a player's bullet: what its client says it hit must lie on this way (ClientHits)
        if (!level.isClientSide()) acup.gunfeel.ClientHits.flew(bullet, start, to, hit);
        return hit;
    }

    @Unique
    private acup.gunfeel.PaidBlocks gunfeel$pierced;

    @Unique
    private Vec3 gunfeel$start(Vec3 from) {
        if ((Object) this instanceof acup.gunfeel.RestingBullet b && b.gunfeel$rest().goesOn()) return from; // from a block, not from the gun
        ProjectileEntity self = (ProjectileEntity) (Object) this;
        if (self.ticksInAir != 1) return from;
        // a player's bullet that waited for its report: the eyes it was fired from
        Vec3 fired = self instanceof BulletBaseMK4Entity bullet ? acup.gunfeel.ClientHits.eye(bullet) : null;
        if (fired != null) return fired;
        LivingEntity shooter = self.getThrower();
        if (shooter == null) return from;
        // only a bullet fired from the shooter's gun; one spawned elsewhere (Shredder's plasma drops at the beam's
        // end) starts where it is. An AI mob leaning round a corner: its leaned eye (from its upright one the path
        // runs into the corner it leans past, and the bullet dies in it)
        Vec3 eye = acup.gunfeel.ai.AiLean.eye(shooter);
        return eye.distanceToSqr(from) < 9.0 ? eye : from;
    }
}
