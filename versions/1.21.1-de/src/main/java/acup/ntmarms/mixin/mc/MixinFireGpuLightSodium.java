package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.shaders.Program;

import acup.ntmarms.fire.FireGpuLight;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.21.1's Sodium reads its shaders itself (on 26.2 through the game's ShaderManager): the fires' light put into its
 * sections' vertex shader (FireGpuLight). Nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.gl.shader.ShaderLoader", remap = false)
public abstract class MixinFireGpuLightSodium {
    @Inject(method = "getShaderSource(Lnet/minecraft/resources/ResourceLocation;)Ljava/lang/String;", at = @At("RETURN"), cancellable = true,
            require = 0)
    private static void ntmarms$fireLight(ResourceLocation id, CallbackInfoReturnable<String> cir) {
        if (!id.getPath().endsWith(".vsh")) return;
        String src = cir.getReturnValue(), out = FireGpuLight.patch(id, Program.Type.VERTEX, src);
        if (out != src) cir.setReturnValue(out);
    }
}
