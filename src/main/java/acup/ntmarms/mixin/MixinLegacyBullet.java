package acup.ntmarms.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.BulletEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.BulletServer;
import acup.ntmarms.DebugLog;
import acup.ntmarms.HeadDamage;
import acup.ntmarms.HitOnce;
import acup.ntmarms.LegacyBullets;
import acup.ntmarms.ModelHits;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// Server: NTM's old bullet (the hunter chopper's, the cyber crab's) through the mod's systems, see LegacyBullets.
// It meets the creatures by their models, and the point where one was met is kept for the damage. A block on its path
// goes by the bullet rules, and where it stops a hole is sent. The crab's (TAU) flies through blocks and creatures in
// NTM and still does. NTM's trace is asked for it in MixinThrowableHit. (1.21.1, where it traces its way itself, has its own.)
@Mixin(value = BulletEntity.class, remap = false)
public abstract class MixinLegacyBullet implements LegacyBullets.Way {
    // this tick: the block it stopped in
    @Unique private BlockHitResult ntmarms$stuck;
    // where the creature it is hitting was met, null for one without a model
    @Unique private Vec3 ntmarms$point;
    // the creatures it went through (none before the first): a model is met from inside too, and each is hit once
    @Unique private HitOnce<Entity> ntmarms$through;
    // the zones' failure is written to the log once
    @Unique private static boolean ntmarms$warned;

    @Override
    public List<EntityHitResult> ntmarms$creatures(Vec3 from, Vec3 end, Predicate<Entity> matching) {
        BulletEntity self = (BulletEntity) (Object) this;
        Predicate<Entity> may = e -> matching.test(e) && (ntmarms$through == null || !ntmarms$through.had(e));
        AABB area = self.getBoundingBox().expandTowards(end.subtract(from)).inflate(1.0);
        List<EntityHitResult> out = new ArrayList<>();
        for (Entity e : ModelHits.candidates(self.level(), self, self.level().getEntities(self, area, may), area, may)) {
            AABB box = e.getBoundingBox().inflate(ModelHits.hasPose(e) ? 0.3 : ProjectileUtil.computeMargin(self));
            box.clip(from, end).ifPresent(at -> out.add(new EntityHitResult(e, at)));
        }
        out.sort(java.util.Comparator.comparingDouble(h -> from.distanceToSqr(h.getLocation())));
        return out;
    }

    // the bullet rules: a block it breaks and flies on through is not met; the path goes on behind it
    @Override
    public @Nullable BlockHitResult ntmarms$block(Vec3 from, Vec3 to) {
        BulletEntity self = (BulletEntity) (Object) this;
        for (int i = 0;; i++) {
            BlockHitResult hit = self.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
            if (hit.getType() != HitResult.Type.BLOCK) return null;
            // a stack of broken blocks past the limit: it stops in this one
            int got = i == 8 ? 0 : BulletServer.blockHit(self, self.getOwner(), (float) self.damage, hit);
            if (got == 0) ntmarms$stuck = hit;
            if (got == 0 || got == 1) return hit; // 1: broke, and stops there: no block left for a hole
            Vec3 dir = to.subtract(hit.getLocation());
            if (dir.lengthSqr() < 1e-12) return null;
            from = hit.getLocation().add(dir.normalize().scale(1e-3));
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void ntmarms$begin(CallbackInfo ci) {
        ntmarms$stuck = null;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void ntmarms$hole(CallbackInfo ci) {
        BlockHitResult stuck = ntmarms$stuck;
        ntmarms$stuck = null;
        if (stuck != null) LegacyBullets.stuck((BulletEntity) (Object) this, stuck);
    }

    @Inject(method = "onImpact", at = @At("HEAD"))
    private void ntmarms$met(HitResult result, CallbackInfo ci) {
        ntmarms$point = null;
        if (!(result instanceof EntityHitResult hit) || hit.getEntity().level().isClientSide() || !LegacyBullets.on()) return;
        if (ntmarms$through == null) ntmarms$through = new HitOnce<>();
        ntmarms$through.first(hit.getEntity());
        if (ModelHits.hasPose(hit.getEntity())) ntmarms$point = hit.getLocation();
    }

    // NTM ends the bullet at any block on the client by itself. The server's may break the glass and fly on, so here it
    // waits where it met the block, as at a creature, until the server's flies on or is taken away
    @Inject(method = "onImpact", at = @At("HEAD"), cancellable = true)
    private void ntmarms$clientBlock(HitResult result, CallbackInfo ci) {
        if (LegacyBullets.waits(result, ((Entity) (Object) this).level().isClientSide(), LegacyBullets.on())) ci.cancel();
    }

    // the glass NTM itself breaks: its sound is the client's own, played in what is cancelled above
    @WrapOperation(method = "onImpact", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean ntmarms$glassSound(ServerLevel level, BlockPos pos, boolean moved, Operation<Boolean> original) {
        boolean broke = original.call(level, pos, moved);
        if (broke && LegacyBullets.on()) level.playSound(null, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1F, 1F);
        return broke;
    }

    // what of its damage gets past the armour is multiplied by the zone of the place it met (HeadDamage.attack)
    @WrapOperation(method = "hitEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean ntmarms$hurt(Entity target, ServerLevel level, DamageSource source, float amount, Operation<Boolean> original) {
        float multiplier = 1F;
        try {
            if (ntmarms$point != null) multiplier = LegacyBullets.multiplier(target, ntmarms$point);
        } catch (RuntimeException e) {
            // the zones failed: it hits as in NTM rather than take the server's tick down
            if (!ntmarms$warned) {
                ntmarms$warned = true;
                DebugLog.LOGGER.warn("NTM's old bullet: its head and limb zones failed, it hits as in NTM", e);
            }
        }
        if (!(target instanceof LivingEntity living)) return original.call(target, level, source, amount);
        return HeadDamage.attack(living, amount, multiplier, d -> original.call(target, level, source, d));
    }
}
