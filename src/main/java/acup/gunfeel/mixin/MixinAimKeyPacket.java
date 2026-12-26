package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.KeybindType;
import com.hbm.packet.action.ServerActions;

import acup.gunfeel.AimReturns;
import net.minecraft.server.level.ServerPlayer;

// The aim key as the server hears of it, whatever is in the hand (AimReturn)
@Mixin(value = ServerActions.class, remap = false)
public abstract class MixinAimKeyPacket {
    @Inject(method = "keybind", at = @At("HEAD"))
    private static void gunfeel$aimKey(ServerPlayer player, KeybindType key, boolean pressed, CallbackInfo ci) {
        if (key == KeybindType.GUN_TERTIARY) AimReturns.key(player, pressed);
    }
}
