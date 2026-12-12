package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.inventory.OreDictManager;

import acup.gunfeel.GunMechanisms;

// The new gun mechanisms (GunMechanisms): their shape added to five materials before NTM registers the ore names of its
// parts from the materials' shapes (26.2: Autogen.register, where NTM makes an item of each).
@Mixin(value = OreDictManager.class, remap = false)
public abstract class MixinMechanismAutogen {
    @Inject(method = "registerOres()V", at = @At("HEAD"), require = 1)
    private static void gunfeel$mechanisms(CallbackInfo ci) {
        GunMechanisms.addShapes();
    }
}
