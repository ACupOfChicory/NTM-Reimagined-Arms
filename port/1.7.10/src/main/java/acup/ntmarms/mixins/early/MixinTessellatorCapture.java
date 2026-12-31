package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.ntmarms.DrawCapture;
import net.minecraft.client.renderer.Tessellator;

// A block entity's renderer run for its triangles (RenderedMesh) draws nothing: what it gave the Tessellator is kept
// (and a block's drawn apart from its chunk: BlockModels)
@Mixin(Tessellator.class)
public abstract class MixinTessellatorCapture {
    @Inject(method = "draw", at = @At("HEAD"), cancellable = true)
    private void ntmarms$capture(CallbackInfoReturnable<Integer> cir) {
        if (DrawCapture.tessellating((Tessellator) (Object) this)) cir.setReturnValue(0);
    }
}
