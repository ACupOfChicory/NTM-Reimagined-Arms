package acup.gunfeel.mixins.early;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.GunFeelClient;
import net.minecraft.client.Minecraft;

// Client: NTM keeps the attack and pick keys off the world while a gun is held on them, but not the use key: aiming on
// the right button also opened doors and pressed buttons (26.2: InteractionKeyMappingTriggered in GunFeel)
@Mixin(Minecraft.class)
public abstract class MixinGunUseKey {
    // rightClickMouse
    @Inject(method = "func_147121_ag", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;rightClickDelayTimer:I",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER), cancellable = true)
    private void gunfeel$gunKey(CallbackInfo ci) {
        if (GunFeelClient.useKeyIsTheGuns()) ci.cancel();
    }
}
