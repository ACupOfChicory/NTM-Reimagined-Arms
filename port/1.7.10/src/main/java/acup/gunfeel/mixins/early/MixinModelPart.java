package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ModelPoseCapture;
import net.minecraft.client.model.ModelRenderer;

/** The parts of a mob's model as the game draws them, for the model hitboxes (ModelPoseCapture). */
@Mixin(ModelRenderer.class)
public abstract class MixinModelPart {
    @Inject(method = "render(F)V", at = @At("HEAD"))
    private void gunfeel$part(float scale, CallbackInfo ci) {
        if (ModelPoseCapture.taking) ModelPoseCapture.part((ModelRenderer) (Object) this, scale, false);
    }

    @Inject(method = "render(F)V", at = @At("RETURN"))
    private void gunfeel$partDone(float scale, CallbackInfo ci) {
        if (ModelPoseCapture.taking) ModelPoseCapture.partDone();
    }

    @Inject(method = "renderWithRotation(F)V", at = @At("HEAD"))
    private void gunfeel$rotated(float scale, CallbackInfo ci) {
        if (ModelPoseCapture.taking) ModelPoseCapture.part((ModelRenderer) (Object) this, scale, true);
    }

    @Inject(method = "renderWithRotation(F)V", at = @At("RETURN"))
    private void gunfeel$rotatedDone(float scale, CallbackInfo ci) {
        if (ModelPoseCapture.taking) ModelPoseCapture.partDone();
    }
}
