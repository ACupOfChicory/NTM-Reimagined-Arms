package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.shock.client.ShockClient;
import net.minecraft.client.renderer.EntityRenderer;

// a shock's small shake of the view (26.2: ViewportEvent.ComputeCameraAngles)
@Mixin(EntityRenderer.class)
public abstract class MixinShockShake {
    @Inject(method = "orientCamera(F)V", at = @At("HEAD"))
    private void gunfeel$shake(float partial, CallbackInfo ci) {
        ShockClient.shake(partial);
    }
}
