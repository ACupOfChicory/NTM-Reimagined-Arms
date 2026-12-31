package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import acup.ntmarms.fire.VoxelFire;

// NTM's flame bullet's client tick: FireStream knows it (the stream drawn on it) and the flame it makes then is the
// stream's (MixinFireFlame does not draw it while ours is drawn)
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinFireBullet {
    @Unique
    private boolean ntmarms$flame;

    @Inject(method = "tick", at = @At("HEAD"))
    private void ntmarms$streamIn(CallbackInfo ci) {
        BulletBaseMK4Entity self = (BulletBaseMK4Entity) (Object) this;
        ntmarms$flame = self.level().isClientSide() && VoxelFire.bulletTick(self);
        if (ntmarms$flame) VoxelFire.streaming++;
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void ntmarms$streamOut(CallbackInfo ci) {
        if (ntmarms$flame) VoxelFire.streaming--;
        ntmarms$flame = false;
    }
}
