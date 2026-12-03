package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.shaders.ShaderType;

import acup.gunfeel.fire.FireGpuLight;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;

/** The shaders' text as the game hands it to be compiled (its own and Sodium's): the fires' light put in (FireGpuLight). */
@Mixin(ShaderManager.class)
public abstract class MixinFireGpuLightShaders {
    @Inject(method = "getShader", at = @At("RETURN"), cancellable = true)
    private void gunfeel$fireLight(Identifier id, ShaderType type, CallbackInfoReturnable<String> cir) {
        String src = cir.getReturnValue(), out = FireGpuLight.patch(id, type, src);
        if (out != src) cir.setReturnValue(out);
    }
}
