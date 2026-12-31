package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.NtmArms;
import net.minecraft.client.Minecraft;

// Client: what turns the view for this frame runs before the game takes the camera. 26.2 takes it in GameRenderer.update,
// ahead of RenderFrameEvent.Pre: a turn made in that event shows a frame late. 1.21.1 takes it after the event.
@Mixin(Minecraft.class)
public abstract class MixinCameraFrame {
    @Inject(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;update(Lnet/minecraft/client/DeltaTracker;)V"))
    private void ntmarms$beforeCamera(CallbackInfo ci) {
        NtmArms.beforeCamera();
    }
}
