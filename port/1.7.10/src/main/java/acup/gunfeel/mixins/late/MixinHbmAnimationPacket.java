package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.packet.toclient.HbmAnimationPacket;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

import acup.gunfeel.InstantSwitch;
import acup.gunfeel.NtmAnims;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

@Mixin(value = HbmAnimationPacket.Handler.class, remap = false)
public abstract class MixinHbmAnimationPacket {
    private static final String ON_MESSAGE = "onMessage(Lcom/hbm/packet/toclient/HbmAnimationPacket;"
            + "Lcpw/mods/fml/common/network/simpleimpl/MessageContext;)Lcpw/mods/fml/common/network/simpleimpl/IMessage;";

    // instantSwitch: the server's draw for a gun whose draw the client already started is not started again
    @Inject(method = "handleSedna", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$predicted(EntityPlayer player, ItemStack stack, int slot, GunAnimation type, int receiver, int gun, CallbackInfo ci) {
        if (InstantSwitch.serverPacket == Thread.currentThread() && !InstantSwitch.accept(slot, stack.getItem(), type, gun)) ci.cancel();
    }

    // NTM's animation does not keep its type (NtmAnims); a draw skipped above never gets here
    @Inject(method = "handleSedna", at = @At("RETURN"))
    private static void gunfeel$type(EntityPlayer player, ItemStack stack, int slot, GunAnimation type, int receiver, int gun, CallbackInfo ci) {
        NtmAnims.started(slot, gun, type);
    }

    @Inject(method = ON_MESSAGE, at = @At("HEAD"))
    private void gunfeel$fromServer(HbmAnimationPacket m, MessageContext ctx, CallbackInfoReturnable<IMessage> cir) {
        InstantSwitch.serverPacket = Thread.currentThread();
    }

    @Inject(method = ON_MESSAGE, at = @At("RETURN"))
    private void gunfeel$fromServerEnd(HbmAnimationPacket m, MessageContext ctx, CallbackInfoReturnable<IMessage> cir) {
        InstantSwitch.serverPacket = null;
    }
}
