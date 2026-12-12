package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.fire.FireBlockLight;

// MixinFireLight for Angelica: its chunk builder reads blocks and light off a cache of its own
@Pseudo
@Mixin(targets = "com.gtnewhorizons.angelica.rendering.celeritas.world.WorldSlice", remap = false)
public abstract class MixinFireLightSlice {
    // (the second name in a dev run)
    @ModifyReturnValue(method = {"func_72802_i", "getLightBrightnessForSkyBlocks"}, at = @At("RETURN"), require = 0)
    private int gunfeel$fireLight(int packed, int x, int y, int z, int least) {
        return FireBlockLight.lit(packed, x, y, z);
    }
}
