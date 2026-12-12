package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.handler.HbmKeybinds;
import com.hbm.main.ClientProxy;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.AimButton;

// aimOnRightButton (AimButton): NTM asks here whether each of its keys is down and sends those that changed. Before
// MixinGunKeysRadial (an earlier priority): the ammo menu holds back the key as it is after the swap.
@Mixin(value = ClientProxy.class, remap = false, priority = 900)
public abstract class MixinAimButton {
    @ModifyReturnValue(method = "getIsKeyPressed", at = @At("RETURN"))
    private boolean gunfeel$aimButton(boolean down, HbmKeybinds.EnumKeybind key) {
        return AimButton.pressed(key, down);
    }
}
