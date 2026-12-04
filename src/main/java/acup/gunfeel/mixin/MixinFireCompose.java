package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.particle.helper.FlameCreator;

import acup.gunfeel.fire.VoxelFire;
import net.minecraft.world.level.Level;

// NTM's flame made on the client itself (the flamethrower's bullets, the lingering fires): VoxelFire tells these from
// the server's (put into burning mobs) while it is inside
@Mixin(value = FlameCreator.class, remap = false)
public abstract class MixinFireCompose {
    @Inject(method = "composeEffectClient", at = @At("HEAD"))
    private static void gunfeel$fireOwnIn(Level level, double x, double y, double z, int meta, CallbackInfo ci) {
        VoxelFire.composing++;
    }

    @Inject(method = "composeEffectClient", at = @At("RETURN"))
    private static void gunfeel$fireOwnOut(Level level, double x, double y, double z, int meta, CallbackInfo ci) {
        VoxelFire.composing--;
    }
}
