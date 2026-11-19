package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.effect.EntityFireLingering;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.network.syncher.EntityDataAccessor;

// NTM's lingering fire with NTM's fire as cubes (VoxelFire): its client tick (which only makes flame particles) is not
// run; the fire's square is handed to VoxelFire, which burns its fuel on the ground there. The server's tick (damage,
// burning) is NTM's
@Mixin(value = EntityFireLingering.class, remap = false)
public abstract class MixinFireLinger {
    @Shadow
    @Final
    private static EntityDataAccessor<Float> WIDTH;
    @Shadow
    @Final
    private static EntityDataAccessor<Float> HEIGHT;

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void gunfeel$fireLinger(CallbackInfo ci) {
        EntityFireLingering self = (EntityFireLingering) (Object) this;
        if (!self.level().isClientSide() || !VoxelFire.replacing()) return;
        if (VoxelFire.drawingCubes())
            VoxelFire.puddle(self, self.getEntityData().get(WIDTH), self.getEntityData().get(HEIGHT), self.getFireType());
        ci.cancel();
    }
}
