package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.main.ClientProxy;

import acup.gunfeel.AimButton;

// aimOnRightButton (AimButton): NTM's second and third gun keys as the right and middle buttons stand for them
// (26.2: Keybinds.gunChanged; 1.7.10's NTM reads every key here and sends the ones that changed, HbmKeybinds.handleProps)
@Mixin(value = ClientProxy.class, remap = false)
public abstract class MixinAimButton {
    @Inject(method = "getIsKeyPressed", at = @At("HEAD"), cancellable = true, require = 1)
    private void gunfeel$aimButton(EnumKeybind key, CallbackInfoReturnable<Boolean> cir) {
        if (key == EnumKeybind.GUN_SECONDARY) cir.setReturnValue(AimButton.key(0));
        else if (key == EnumKeybind.GUN_TERTIARY) cir.setReturnValue(AimButton.key(1));
    }
}
