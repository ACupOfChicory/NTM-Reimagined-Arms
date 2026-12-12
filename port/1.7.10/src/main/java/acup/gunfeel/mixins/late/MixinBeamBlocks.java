package acup.gunfeel.mixins.late;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BeamServer;
import acup.gunfeel.BlockHit;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * NTM's beam through blocks by the bullet rules (BeamServer; 26.2: MixinBeamBlocks): its one look at the blocks in
 * performHitscan, and the damage each hit on its way gets (less what the blocks before it took).
 */
@Mixin(value = EntityBulletBeamBase.class, remap = false)
public abstract class MixinBeamBlocks implements BeamServer.Holder {
    @Unique private BeamServer.@Nullable Path gunfeel$path;

    @Override
    public BeamServer.@Nullable Path gunfeel$path() {
        return gunfeel$path;
    }

    @Override
    public void gunfeel$path(BeamServer.@Nullable Path path) {
        gunfeel$path = path;
    }

    @Inject(method = "performHitscan", at = @At("HEAD"))
    private void gunfeel$begin(CallbackInfo ci) {
        gunfeel$path = null;
    }

    @WrapOperation(method = "performHitscan", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;func_147447_a(Lnet/minecraft/util/Vec3;Lnet/minecraft/util/Vec3;ZZZ)Lnet/minecraft/util/MovingObjectPosition;"))
    private MovingObjectPosition gunfeel$blocks(World level, Vec3 from, Vec3 to, boolean liquids, boolean noBox, boolean last,
            Operation<MovingObjectPosition> original) {
        if (level.isRemote || !BeamServer.on()) return original.call(level, from, to, liquids, noBox, last);
        // NTM takes a miss as null
        BlockHit hit = BeamServer.clip((EntityBulletBeamBase) (Object) this, level, from, to);
        return hit.miss() ? null : hit;
    }

    // the beam a coin sends on gets x1.25 of what this one has at the coin, not of its whole damage (NTM sets it where
    // the coin is: the two setPosition in performHitscan)
    @WrapOperation(method = "performHitscan", at = @At(value = "INVOKE", remap = true,
            target = "Lcom/hbm/entity/projectile/EntityBulletBeamBase;setPosition(DDD)V"))
    private void gunfeel$coin(EntityBulletBeamBase next, double x, double y, double z, Operation<Void> original) {
        original.call(next, x, y, z);
        if (gunfeel$path != null && next != (Object) this)
            BeamServer.reflected((EntityBulletBeamBase) (Object) this, next, Vec3.createVectorHelper(x, y, z));
    }

    // each hit with the damage the beam has there; its own damage back after. Where it went out in water: no hit
    @WrapOperation(method = "performHitscan", at = @At(value = "INVOKE",
            target = "Lcom/hbm/entity/projectile/EntityBulletBeamBase;onImpact(Lnet/minecraft/util/MovingObjectPosition;)V"))
    private void gunfeel$impact(EntityBulletBeamBase self, MovingObjectPosition mop, Operation<Void> original) {
        if (gunfeel$path == null) {
            original.call(self, mop);
            return;
        }
        if (gunfeel$path.gone(mop)) return;
        float own = self.damage;
        self.damage = BeamServer.damageAt(self, mop.hitVec);
        try {
            original.call(self, mop);
        } finally {
            self.damage = own;
        }
    }
}
