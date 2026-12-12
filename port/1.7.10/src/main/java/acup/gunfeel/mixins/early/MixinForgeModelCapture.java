package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.DrawCapture;
import net.minecraftforge.client.model.obj.WavefrontObject;

// Forge's OBJ models under a renderer run for its triangles (RenderedMesh): the parts it would draw are kept
@Mixin(value = WavefrontObject.class, remap = false)
public abstract class MixinForgeModelCapture {
    @Inject(method = "renderAll", at = @At("HEAD"), cancellable = true)
    private void gunfeel$all(CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.forge((WavefrontObject) (Object) this, DrawCapture.ALL)) ci.cancel();
    }

    @Inject(method = "renderOnly", at = @At("HEAD"), cancellable = true)
    private void gunfeel$only(String[] names, CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.forge((WavefrontObject) (Object) this, DrawCapture.ONLY, names)) ci.cancel();
    }

    @Inject(method = "renderPart", at = @At("HEAD"), cancellable = true)
    private void gunfeel$part(String name, CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.forge((WavefrontObject) (Object) this, DrawCapture.ONLY, name)) ci.cancel();
    }

    @Inject(method = "renderAllExcept", at = @At("HEAD"), cancellable = true)
    private void gunfeel$except(String[] names, CallbackInfo ci) {
        if (DrawCapture.on() && DrawCapture.forge((WavefrontObject) (Object) this, DrawCapture.EXCEPT, names)) ci.cancel();
    }
}
