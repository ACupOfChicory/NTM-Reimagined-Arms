package acup.ntmarms.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.HFRWavefrontObjectVBO;

import acup.ntmarms.ModelPoseCapture;
import acup.ntmarms.NtmMeshHits;

/** NTM's OBJ models a mob and its armour are drawn with: their parts for the hitboxes (NtmMeshHits). */
@Mixin(value = {HFRWavefrontObject.class, HFRWavefrontObjectVBO.class}, remap = false)
public abstract class MixinNtmMeshHits {
    @Inject(method = "renderAll", at = @At("HEAD"))
    private void ntmarms$hitsAll(CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.ALL);
    }

    @Inject(method = "renderOnly", at = @At("HEAD"))
    private void ntmarms$hitsOnly(String[] names, CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.ONLY, names);
    }

    @Inject(method = "renderPart", at = @At("HEAD"))
    private void ntmarms$hitsPart(String name, CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.ONLY, name);
    }

    @Inject(method = "renderAllExcept", at = @At("HEAD"))
    private void ntmarms$hitsExcept(String[] names, CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.EXCEPT, names);
    }
}
