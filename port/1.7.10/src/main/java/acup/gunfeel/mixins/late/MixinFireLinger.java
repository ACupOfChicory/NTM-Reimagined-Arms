package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.effect.EntityFireLingering;

import acup.gunfeel.fire.VoxelFire;

// NTM's lingering fire with NTM's fire as cubes (VoxelFire): its client tick (which only makes flame particles) is not
// run; the fire's square is handed to VoxelFire, which burns its fuel on the ground there. The server's tick (damage,
// burning) is NTM's
@Mixin(value = EntityFireLingering.class, remap = false)
public abstract class MixinFireLinger {
    @Inject(method = "onEntityUpdate", at = @At("HEAD"), cancellable = true, remap = true)
    private void gunfeel$fireLinger(CallbackInfo ci) {
        EntityFireLingering self = (EntityFireLingering) (Object) this;
        if (!self.worldObj.isRemote || !VoxelFire.replacing()) return;
        if (VoxelFire.drawingCubes()) VoxelFire.linger(self);
        ci.cancel();
    }
}
