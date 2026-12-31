package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if >=26 {
import com.hbm.client.ClientPacketEvents;
//?} else {
/*import com.hbm.packet.toclient.HbmAnimationPayload;
*///?}
import com.hbm.render.anim.AnimationEnums.GunAnimation;

import acup.ntmarms.InstantSwitch;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

//? if >=26 {
@Mixin(value = ClientPacketEvents.class, remap = false)
//?} else {
/*@Mixin(value = HbmAnimationPayload.class, remap = false)
*///?}
public abstract class MixinHbmAnimationPayload {
    //? if >=26 {
    private static final String START = "sednaAnimation", PACKET = "gunAnimation";
    //?} else {
    /*private static final String START = "handleSedna", PACKET = "handleClient";
    *///?}

    // instantSwitch: the server's draw for a gun whose draw the client already started is not started again
    @Inject(method = START, at = @At("HEAD"), cancellable = true)
    private static void ntmarms$predicted(Player player, ItemStack stack, int slot, GunAnimation type, int receiverIndex, int gunIndex, CallbackInfo ci) {
        if (InstantSwitch.serverPacket && !InstantSwitch.accept(slot, stack.getItem(), type, gunIndex)) ci.cancel();
    }

    @Inject(method = PACKET, at = @At("HEAD"))
    private static void ntmarms$fromServer(CallbackInfo ci) {
        InstantSwitch.serverPacket = true;
    }

    @Inject(method = PACKET, at = @At("RETURN"))
    private static void ntmarms$fromServerEnd(CallbackInfo ci) {
        InstantSwitch.serverPacket = false;
    }
}
