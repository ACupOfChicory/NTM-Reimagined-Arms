package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ModelPoseCapture;
import acup.gunfeel.NtmMeshHits;
import net.minecraftforge.client.model.obj.WavefrontObject;

/** Forge's OBJ models a mob is drawn with, NTM's crabs and its mask man: their parts for the hitboxes (NtmMeshHits). */
@Mixin(value = WavefrontObject.class, remap = false)
public abstract class MixinForgeMeshHits {
    @Inject(method = "renderAll", at = @At("HEAD"))
    private void gunfeel$hitsAll(CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.ALL);
    }

    @Inject(method = "renderOnly", at = @At("HEAD"))
    private void gunfeel$hitsOnly(String[] names, CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.ONLY, names);
    }

    @Inject(method = "renderPart", at = @At("HEAD"))
    private void gunfeel$hitsPart(String name, CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.ONLY, name);
    }

    @Inject(method = "renderAllExcept", at = @At("HEAD"))
    private void gunfeel$hitsExcept(String[] names, CallbackInfo ci) {
        if (ModelPoseCapture.taking) NtmMeshHits.drawn(this, NtmMeshHits.EXCEPT, names);
    }
}
