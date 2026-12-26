package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.HbmKeybinds;
import com.hbm.packet.IPayloadHandlerContext;
import com.hbm.packet.toserver.KeybindPayload;

import acup.gunfeel.AimReturns;
import net.minecraft.server.level.ServerPlayer;

// The aim key as the server hears of it, whatever is in the hand (AimReturn). NTM takes this packet on the server's
// thread; the key comes as a number the client may have made up
@Mixin(value = KeybindPayload.class, remap = false)
public abstract class MixinAimKeyPacket {
    @Shadow @Final private int key;
    @Shadow @Final private boolean pressed;

    @Inject(method = "handleServer", at = @At("HEAD"))
    private static void gunfeel$aimKey(KeybindPayload payload, IPayloadHandlerContext ctx, CallbackInfo ci) {
        MixinAimKeyPacket sent = (MixinAimKeyPacket) (Object) payload;
        if (sent.key == HbmKeybinds.EnumKeybind.GUN_TERTIARY.ordinal() && ctx.player() instanceof ServerPlayer player)
            AimReturns.key(player, sent.pressed);
    }
}
