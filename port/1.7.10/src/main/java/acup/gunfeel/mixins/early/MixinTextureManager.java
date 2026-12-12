package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ModelTextureMask;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.util.ResourceLocation;

/** The texture a model is drawn with: 1.7.10's draws name none (ModelTextureMask). */
@Mixin(TextureManager.class)
public abstract class MixinTextureManager {
    @Inject(method = "bindTexture(Lnet/minecraft/util/ResourceLocation;)V", at = @At("HEAD"))
    private void gunfeel$bound(ResourceLocation texture, CallbackInfo ci) {
        ModelTextureMask.bound = texture;
    }
}
