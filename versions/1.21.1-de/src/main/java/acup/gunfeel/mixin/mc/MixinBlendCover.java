package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.platform.GlStateManager.DestFactor;
import com.mojang.blaze3d.platform.GlStateManager.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;

import acup.gunfeel.BlendCover;

// the default blend adds the cover up in the alpha, as 26.2's TRANSLUCENT, while something reads it (BlendCover)
@Mixin(value = RenderSystem.class, remap = false)
public abstract class MixinBlendCover {
    @Inject(method = "defaultBlendFunc", at = @At("TAIL"))
    private static void gunfeel$cover(CallbackInfo ci) {
        if (BlendCover.on()) RenderSystem.blendFuncSeparate(SourceFactor.SRC_ALPHA, DestFactor.ONE_MINUS_SRC_ALPHA, SourceFactor.ONE,
                DestFactor.ONE_MINUS_SRC_ALPHA);
    }
}
