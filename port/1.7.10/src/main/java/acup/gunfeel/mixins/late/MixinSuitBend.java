package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.loader.ModelRendererObj;

import acup.gunfeel.ai.client.SuitBend;
import net.minecraftforge.client.model.IModelCustom;

// Client: a suit limb on a bot with its joint bent is drawn in two halves (SuitBend); any other as NTM draws it
@Mixin(value = ModelRendererObj.class, remap = false)
public abstract class MixinSuitBend {
    @Shadow String[] parts;
    @Shadow IModelCustom model;

    @Inject(method = "render(F)V", at = @At("HEAD"), cancellable = true, require = 1)
    private void gunfeel$bend(float scale, CallbackInfo ci) {
        if (SuitBend.draw((ModelRendererObj) (Object) this, parts, model, scale)) ci.cancel();
    }
}
