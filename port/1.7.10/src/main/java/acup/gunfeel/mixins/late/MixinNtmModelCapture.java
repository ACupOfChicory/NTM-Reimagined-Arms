package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.HFRWavefrontObjectVBO;

import acup.gunfeel.DrawCapture;

// NTM's OBJ models under a renderer run for its triangles (RenderedMesh): the groups it would draw are kept
@Mixin(value = {HFRWavefrontObject.class, HFRWavefrontObjectVBO.class}, remap = false)
public abstract class MixinNtmModelCapture {
    @Inject(method = "renderAll", at = @At("HEAD"), cancellable = true)
    private void gunfeel$all(CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.ntm(this, DrawCapture.ALL)) ci.cancel();
    }

    @Inject(method = "renderOnly", at = @At("HEAD"), cancellable = true)
    private void gunfeel$only(String[] names, CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.ntm(this, DrawCapture.ONLY, names)) ci.cancel();
    }

    @Inject(method = "renderPart", at = @At("HEAD"), cancellable = true)
    private void gunfeel$part(String name, CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.ntm(this, DrawCapture.ONLY, name)) ci.cancel();
    }

    @Inject(method = "renderAllExcept", at = @At("HEAD"), cancellable = true)
    private void gunfeel$except(String[] names, CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.ntm(this, DrawCapture.EXCEPT, names)) ci.cancel();
    }
}
