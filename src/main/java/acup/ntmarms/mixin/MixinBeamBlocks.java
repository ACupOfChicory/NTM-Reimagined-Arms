package acup.ntmarms.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.BulletBeamBaseEntity;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.BeamServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// NTM's beam through blocks by the bullet rules (BeamServer): its one look at the blocks in performHitscan, and the
// damage each hit on its way gets (less what the blocks before it took)
@Mixin(value = BulletBeamBaseEntity.class, remap = false)
public abstract class MixinBeamBlocks implements BeamServer.Holder {
    @Unique private BeamServer.@Nullable Path ntmarms$path;

    @Override
    public BeamServer.@Nullable Path ntmarms$path() {
        return ntmarms$path;
    }

    @Override
    public void ntmarms$path(BeamServer.@Nullable Path path) {
        ntmarms$path = path;
    }

    @Inject(method = "performHitscan", at = @At("HEAD"))
    private void ntmarms$begin(CallbackInfo ci) {
        ntmarms$path = null;
    }

    //? if >=26 {
    // (performHitscan asks it on the server only, and not for a beam that goes through blocks)
    @WrapMethod(method = "traceBlocks")
    private BlockHitResult ntmarms$blocks(Vec3 from, Vec3 to, Operation<BlockHitResult> original) {
        if (!BeamServer.on()) return original.call(from, to);
        var self = (BulletBeamBaseEntity) (Object) this;
        return BeamServer.clip(self, self.level(), from, to);
    }

    // where it went out in water: no hit, for NTM's events neither
    @ModifyReturnValue(method = "canHitBlock", at = @At("RETURN"))
    private boolean ntmarms$gone(boolean can, BlockHitResult hit) {
        return can && (ntmarms$path == null || !ntmarms$path.gone(hit));
    }
    //?} else {
    /*// 1.21.1: DE's performHitscan meets the blocks by HitscanUtil.hitscanBullet (its own ClipContext and level.clip)
    @WrapOperation(method = "performHitscan", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/HitscanUtil;hitscanBullet(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/world/phys/BlockHitResult;"))
    private BlockHitResult ntmarms$blocks(Level level, Vec3 from, Vec3 to, net.minecraft.world.entity.Entity self, Operation<BlockHitResult> original) {
        if (level.isClientSide() || !BeamServer.on()) return original.call(level, from, to, self);
        // null for no block met, as DE's: it takes anything else for an impact
        return acup.ntmarms.BlockMet.orNull(BeamServer.clip((BulletBeamBaseEntity) (Object) this, level, from, to));
    }
    *///?}

    // the beam a coin sends on gets x1.25 of what this one has at the coin, not of its whole damage (NTM sets it where
    // the coin is: the one setPos there)
    //? if >=26 {
    @WrapOperation(method = "redirectCoin", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/BulletBeamBaseEntity;setPos(Lnet/minecraft/world/phys/Vec3;)V"))
    //?} else {
    /*@WrapOperation(method = "performHitscan", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/BulletBeamBaseEntity;setPos(Lnet/minecraft/world/phys/Vec3;)V"))
    *///?}
    private void ntmarms$coin(BulletBeamBaseEntity next, Vec3 coin, Operation<Void> original) {
        original.call(next, coin);
        if (ntmarms$path != null && next != (Object) this) BeamServer.reflected((BulletBeamBaseEntity) (Object) this, next, coin);
    }

    // each hit with the damage the beam has there; its own damage back after. Where it went out in water: no hit
    //? if >=26 {
    @WrapOperation(method = {"onHitEntity", "onHitBlock"}, require = 2, at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/BulletBeamBaseEntity;onImpact(Lnet/minecraft/world/phys/HitResult;)V"))
    //?} else {
    /*@WrapOperation(method = "performHitscan", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/BulletBeamBaseEntity;onImpact(Lnet/minecraft/world/phys/HitResult;)V"))
    *///?}
    private void ntmarms$impact(BulletBeamBaseEntity self, HitResult mop, Operation<Void> original) {
        if (ntmarms$path == null) {
            original.call(self, mop);
            return;
        }
        if (ntmarms$path.gone(mop)) return;
        float own = self.damage;
        self.damage = BeamServer.damageAt(self, mop.getLocation());
        try {
            original.call(self, mop);
        } finally {
            self.damage = own;
        }
    }
}
