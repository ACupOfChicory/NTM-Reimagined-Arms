package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.HbmKeybinds;

import acup.gunfeel.ClickAim;

// NTM sends each of its keys that changed from here: just before it goes the turn the player sees
@Mixin(value = HbmKeybinds.class, remap = false)
public abstract class MixinClickAim {
    @Inject(method = "handleProps", at = @At(value = "INVOKE",
            target = "Lcom/hbm/main/NetworkHandler;sendToServer(Lcpw/mods/fml/common/network/simpleimpl/IMessage;)V"))
    private static void gunfeel$clickAim(boolean state, int keyCode, CallbackInfo ci) {
        ClickAim.gunKey();
    }
}
