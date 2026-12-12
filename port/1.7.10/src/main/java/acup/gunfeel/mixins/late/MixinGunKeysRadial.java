package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.handler.HbmKeybinds;
import com.hbm.main.ClientProxy;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.AmmoLockKey;
import acup.gunfeel.compat.Feature;

// While the radial ammo menu is open NTM's gun keys (fire, aim, tertiary/inspect, reload) count as let go: NTM sends
// the release, and a key held through the menu stays up until it is pressed again (AmmoLockKey.gunKey)
@Mixin(value = ClientProxy.class, remap = false)
public abstract class MixinGunKeysRadial {
    @ModifyReturnValue(method = "getIsKeyPressed", at = @At("RETURN"))
    private boolean gunfeel$radial(boolean down, HbmKeybinds.EnumKeybind key) {
        return Feature.AMMO_CHOICE.on() ? AmmoLockKey.gunKey(key, down) : down;
    }
}
