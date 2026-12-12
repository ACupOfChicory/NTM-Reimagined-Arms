package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.smoke.client.SmokeFog;
import net.minecraft.client.renderer.EntityRenderer;

// Client: in a cloud of smoke the fog closes in, whatever set it: Forge's event comes before other mods have had their
// say and not in every branch. Not applied: the world is seen clear from inside a cloud, past its smoke.
@Mixin(EntityRenderer.class)
public abstract class MixinSmokeFog {
    @Inject(method = "setupFog(IF)V", at = @At("RETURN"))
    private void gunfeel$smoke(int pass, float partial, CallbackInfo ci) {
        SmokeFog.fog();
    }
}
