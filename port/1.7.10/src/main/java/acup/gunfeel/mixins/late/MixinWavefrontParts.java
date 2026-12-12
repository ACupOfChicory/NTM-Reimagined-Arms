package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.loader.HFRWavefrontObject;
import com.hbm.render.loader.HFRWavefrontObjectVBO;

import acup.gunfeel.Arms;
import acup.gunfeel.GunFeelClient;

// Which parts of an NTM model are drawn, and with what GL matrix, while the first-person gun is drawn (26.2: submitPart)
@Mixin(value = {HFRWavefrontObject.class, HFRWavefrontObjectVBO.class}, remap = false)
public abstract class MixinWavefrontParts {
    @Inject(method = "renderAll", at = @At("HEAD"))
    private void gunfeel$all(CallbackInfo ci) {
        if (GunFeelClient.current != null) Arms.parts(Arms.source(this), Arms.ALL);
    }

    @Inject(method = "renderOnly", at = @At("HEAD"))
    private void gunfeel$only(String[] names, CallbackInfo ci) {
        if (GunFeelClient.current != null) Arms.parts(Arms.source(this), Arms.ONLY, names);
    }

    @Inject(method = "renderPart", at = @At("HEAD"))
    private void gunfeel$part(String name, CallbackInfo ci) {
        if (GunFeelClient.current != null) Arms.parts(Arms.source(this), Arms.ONLY, name);
    }

    @Inject(method = "renderAllExcept", at = @At("HEAD"))
    private void gunfeel$except(String[] names, CallbackInfo ci) {
        if (GunFeelClient.current != null) Arms.parts(Arms.source(this), Arms.EXCEPT, names);
    }
}
