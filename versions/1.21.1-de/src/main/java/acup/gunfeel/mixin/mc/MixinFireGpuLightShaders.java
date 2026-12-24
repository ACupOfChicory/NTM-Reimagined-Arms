package acup.gunfeel.mixin.mc;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.shaders.Program;

import acup.gunfeel.fire.FireGpuLight;
import net.minecraft.resources.ResourceLocation;

/**
 * 1.21.1's copy (26.2: ShaderManager's getShaderSource): a shader's text as Program hands it to the GL, its imports
 * already in it, with the fires' light put in (FireGpuLight). The game's shaders, NTM's and ours all come through here.
 */
@Mixin(Program.class)
public abstract class MixinFireGpuLightShaders {
    @WrapOperation(method = "compileShaderInternal", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;glShaderSource(ILjava/util/List;)V"))
    private static void gunfeel$fireLight(int shader, List<String> text, Operation<Void> source, @Local(argsOnly = true) Program.Type type,
            @Local(argsOnly = true, ordinal = 0) String name) {
        ResourceLocation id = ResourceLocation.tryParse(name);
        if (id != null) {
            String src = String.join("", text), out = FireGpuLight.patch(id, type, src);
            if (out != src) text = List.of(out);
        }
        source.call(shader, text);
    }
}
