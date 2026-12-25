package acup.gunfeel.mixin;

import java.util.Optional;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityThrowableNT;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// Server: point-blank hits. NTM's bullet starts a little in front of the shooter's eyes, and a hitbox that
// already contains the start of the bullet's path is never hit (AABB.clip misses a segment starting inside).
// On the bullet's first tick its path starts at the shooter's eyes (blocks and mobs in between count), and a
// path starting inside a mob's hitbox hits it.
@Mixin(value = EntityThrowableNT.class, remap = false)
public abstract class MixinThrowableHit {
    @org.spongepowered.asm.mixin.Shadow protected abstract double motionMult();
    // a trace (-Dntmgunfeel.trace): NTM's spread draws from the new bullet's own random, a fresh one each time; seeded
    // from the trace's seed by the order of the shots, so every run fires the same bullets
    @org.spongepowered.asm.mixin.injection.Inject(method = "setThrowableHeading", at = @At("HEAD"))
    private void gunfeel$traceSpread(double x, double y, double z, float velocity, float inaccuracy,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        // Minecraft's own methods, called as Entity's: not part of NTM's API the mod leans on (ntmgunfeel-ntm-api.txt)
        var self = (net.minecraft.world.entity.Entity) (Object) this;
        if (acup.gunfeel.Trace.ON && !self.level().isClientSide()) self.getRandom().setSeed(acup.gunfeel.Rng.spread());
    }
    // a hand flamethrower's stream (the plain one's, Topaz's): its bullets fly on the aim, no spread, the stream drawn on
    // it (FlamerHits)
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "setThrowableHeading", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float gunfeel$streamSpread(float inaccuracy) {
        return acup.gunfeel.fire.FlamerHits.stream(this) ? 0F : inaccuracy;
    }

    // the bullet has left its shooter's box (NTM's, 0.3 wider) since it was fired. A bullet water stopped before that
    // (a shot down while standing in water) is still there when NTM's guard (selfDamageDelay) is over; while it
    // sinks in its shooter, the shooter is no target: NTM's own test never hits a box from inside, and the
    // point-blank rule below is for the mobs in front. It goes off on the bottom, or NTM's life of it ends.
    @Unique private boolean gunfeel$outOfShooter;

    @Unique
    private @org.jspecify.annotations.Nullable LivingEntity gunfeel$inShooter() {
        if (gunfeel$outOfShooter || !((Object) this instanceof EntityBulletBaseMK4 b) || !acup.gunfeel.water.WaterBullet.stopped(b)) return null;
        return ((EntityThrowableNT) (Object) this).getThrower();
    }

    @Unique
    private static boolean gunfeel$ofShooter(net.minecraft.world.entity.Entity e, LivingEntity shooter) {
        return e == shooter || acup.gunfeel.ModelPartEntities.parent(e) == shooter;
    }

    @WrapMethod(method="tick")
    private void gunfeel$view(Operation<Void> original) {
        var self=(EntityThrowableNT)(Object)this;
        if(!gunfeel$outOfShooter){
            LivingEntity shooter=self.getThrower();
            if(shooter==null || !shooter.getBoundingBox().inflate(0.3).contains(self.position())) gunfeel$outOfShooter=true;
        }
        var previous=acup.gunfeel.ModelHits.beginProjectile(self.getThrower(),self.getDeltaMovement().length()*motionMult());
        Vec3 before=self.position();
        try{
            original.call();
            // water: the bullet's new f, a stop or a skip, the tick's events (WaterTick); an explosive touching another
            // bullet (WaterImpact)
            if(self instanceof EntityBulletBaseMK4 bullet){
                acup.gunfeel.water.WaterTick.end(bullet);
                acup.gunfeel.water.WaterImpact.touch(bullet,before);
            }
        }finally{acup.gunfeel.ModelHits.endShot(previous);}
    }

    // NTM's 4 vanilla bubbles a tick in water, which the water effects can turn off for their own trail
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void gunfeel$ntmBubbles(Level level, net.minecraft.core.particles.ParticleOptions particle, double x, double y, double z, double vx, double vy, double vz) {
        if (!acup.gunfeel.water.WaterEvents.ntmBubbles && (Object) this instanceof EntityBulletBaseMK4) return;
        level.addParticle(particle, x, y, z, vx, vy, vz);
    }
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private java.util.List<net.minecraft.world.entity.Entity> gunfeel$modelCandidates(Level level, net.minecraft.world.entity.Entity except, AABB area) {
        // a flamethrower's stream: the mobs as far off its way as it is wide
        if (acup.gunfeel.fire.FlamerHits.stream(this)) {
            var self = (EntityThrowableNT) (Object) this;
            Vec3 at = self.position();
            area = area.inflate(acup.gunfeel.fire.FlamerHits.reach((EntityBulletBaseMK4) (Object) this, at, at.add(self.getDeltaMovement().scale(motionMult()))));
        }
        var list = level.getEntities(except, area);
        // a player's bullet: the mobs its client hit too, wherever they are here (ClientHits)
        if (acup.gunfeel.ClientHits.decides(this)) {
            EntityBulletBaseMK4 bullet = (EntityBulletBaseMK4) (Object) this;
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
        if (!((Object) this instanceof EntityBulletBaseMK4)) return box.clip(from, to);
        // a player's bullet meets a mob or player where its client saw it do so, and no other (ClientHits)
        if (box instanceof acup.gunfeel.ModelAABB model && acup.gunfeel.ClientHits.decides(this))
            return acup.gunfeel.ClientHits.clip((EntityBulletBaseMK4) (Object) this, model.entity());
        // not past where water stopped or turned the bullet
        to = acup.gunfeel.water.WaterTick.mobsTo((EntityBulletBaseMK4) (Object) this, to);
        Vec3 start = gunfeel$start(from);
        // a flamethrower's stream: where it touches the mob's own box (NTM's is 0.3 wider), not through a block
        if (acup.gunfeel.fire.FlamerHits.stream(this))
            return acup.gunfeel.fire.FlamerHits.clip((EntityBulletBaseMK4) (Object) this, box instanceof acup.gunfeel.ModelAABB model ? model.entity().getBoundingBox() : box.deflate(0.3), start, to);
        if (box.contains(start)) return Optional.of(start);
        return box.clip(start, to);
    }

    //? if >=26 {
    @ModifyArg(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/ClipContext;<init>(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/level/ClipContext$Block;Lnet/minecraft/world/level/ClipContext$Fluid;Lnet/minecraft/world/entity/Entity;)V"),
            index = 0)
    private Vec3 gunfeel$blockFrom(Vec3 from) {
        return (Object) this instanceof EntityBulletBaseMK4 ? gunfeel$start(from) : from;
    }

    // bullets fly through blocks tagged ntmgunfeel:bullet_passable (PassableClip)
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult gunfeel$blocks(Level level, ClipContext context) {
        if (!((Object) this instanceof EntityBulletBaseMK4 bullet)) return level.clip(context);
        return gunfeel$blocksOf(bullet, level, context.getFrom(), context.getTo());
    }
    //?} else {
    /*// 1.21.1: DE's tick asks doHitscan(from, to), which a bullet's (EntityBulletBaseMK4) answers by
    // HitscanUtil.hitscanBullet: a level.clip of its own ClipContext. The bullet's start and its blocks are taken
    // here instead, as 26.2's ClipContext and clip in tick are; any other throwable keeps NTM's
    @Redirect(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/EntityThrowableNT;doHitscan(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)Lnet/minecraft/world/phys/HitResult;"))
    private net.minecraft.world.phys.HitResult gunfeel$blocks(EntityThrowableNT self, Vec3 from, Vec3 to) {
        if (!((Object) this instanceof EntityBulletBaseMK4 bullet)) return self.doHitscan(from, to);
        // null for no block met, as DE's: it takes anything else for an impact
        return acup.gunfeel.BlockMet.orNull(gunfeel$blocksOf(bullet, self.level(), gunfeel$start(from), to));
    }
    *///?}

    @Unique
    private BlockHitResult gunfeel$blocksOf(EntityBulletBaseMK4 bullet, Level level, Vec3 start, Vec3 end) {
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
        EntityThrowableNT self = (EntityThrowableNT) (Object) this;
        if (self.ticksInAir != 1) return from;
        // a player's bullet that waited for its report: the eyes it was fired from
        Vec3 fired = self instanceof EntityBulletBaseMK4 bullet ? acup.gunfeel.ClientHits.eye(bullet) : null;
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
