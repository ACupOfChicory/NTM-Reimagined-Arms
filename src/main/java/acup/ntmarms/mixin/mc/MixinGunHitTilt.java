package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.GunHitClient;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.CameraRenderState;

// Client: the view's tilt for a hit the server said was an NTM gun's (GunHitClient)
@Mixin(Camera.class)
public abstract class MixinGunHitTilt {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void ntmarms$tilt(CameraRenderState state, float partial, CallbackInfo ci) {
        GunHitClient.camera(((Camera) (Object) this).entity(), state);
    }
}
