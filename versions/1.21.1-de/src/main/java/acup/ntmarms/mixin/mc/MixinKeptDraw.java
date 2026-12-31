package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;

import acup.ntmarms.KeptParts;

@Mixin(BufferUploader.class)
public abstract class MixinKeptDraw {
    @Inject(method = "_drawWithShader", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$before(MeshData mesh, CallbackInfo ci) {
        if (KeptParts.before(mesh)) ci.cancel();
    }

    @Inject(method = "_drawWithShader", at = @At("TAIL"))
    private static void ntmarms$after(MeshData mesh, CallbackInfo ci) {
        KeptParts.after(mesh);
    }
}
