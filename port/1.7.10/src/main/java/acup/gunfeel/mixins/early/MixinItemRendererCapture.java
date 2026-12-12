package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.DrawCapture;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.Tessellator;

// Item icons a block entity's renderer draws as thick sheets: not the block's (MixinRenderManagerCapture)
@Mixin(ItemRenderer.class)
public abstract class MixinItemRendererCapture {
    @Inject(method = "renderItemIn2D", at = @At("HEAD"), cancellable = true)
    private static void gunfeel$notTheBlocks(Tessellator tessellator, float u1, float v0, float u0, float v1, int width, int height, float thick,
            CallbackInfo ci) {
        if (DrawCapture.on()) ci.cancel();
    }
}
