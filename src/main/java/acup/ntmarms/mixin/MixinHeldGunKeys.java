package acup.ntmarms.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.client.Keybinds;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.ntmarms.HeldGunKeys;

// The fire and aim keys, held as the player comes back to a gun, act without a new press (HeldGunKeys). All three of
// NTM's gun buttons: which one aims depends on the gun and on aimOnRightButton, and the second fires some guns
@Mixin(targets = "com.hbm.client.Keybinds$GameplayKey", remap = false)
public abstract class MixinHeldGunKeys {
    @ModifyExpressionValue(method = "refresh", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, target = "Lcom/hbm/client/Keybinds$GameplayKey;heldDown:Z"))
    private boolean ntmarms$heldKeyCounts(boolean before) {
        Object self = this;
        boolean firesOrAims = self == Keybinds.GUN_PRIMARY || self == Keybinds.GUN_SECONDARY || self == Keybinds.GUN_TERTIARY;
        return HeldGunKeys.wasDown(before, firesOrAims, Keybinds.isGunHeld());
    }
}
