package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.effect.FireLingeringEntity;

import acup.gunfeel.fire.VoxelFire;

// NTM's lingering fire with NTM's fire as cubes (VoxelFire): its client tick (which only makes flame particles) is not
// run; the fire's square is handed to VoxelFire, which burns its fuel on the ground there. The server's tick (damage,
// burning) is NTM's
@Mixin(value = FireLingeringEntity.class, remap = false)
public abstract class MixinFireLinger {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void gunfeel$fireLinger(CallbackInfo ci) {
        FireLingeringEntity self = (FireLingeringEntity) (Object) this;
        if (!self.level().isClientSide() || !VoxelFire.replacing()) return;
        if (VoxelFire.drawingCubes()) VoxelFire.linger(self);
        ci.cancel();
    }
}
