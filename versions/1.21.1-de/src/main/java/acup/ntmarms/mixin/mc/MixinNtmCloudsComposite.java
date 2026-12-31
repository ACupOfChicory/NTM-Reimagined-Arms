package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.ntmarms.NtmClouds;

/**
 * NTM's clouds brought together in their late place (NtmClouds) without their depth in the frame, or what is drawn later
 * would not be seen behind their faintest edge. After water and glass: into a picture of ours, the near edge beside it.
 * Before them: over the frame; their dense parts have written their depth (renderDepthFromTransmittance), and in a frame
 * with ribbons or fire the near edge goes to these (CoverDepths.cloudFront). Both bind where to: the frame is bound just
 * before this and again after the draw.
 */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.engine.indirect.OitFramebuffer", remap = false)
public abstract class MixinNtmCloudsComposite {
    @ModifyArg(method = "composite()V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V"))
    private boolean ntmarms$keepDepth(boolean write) {
        return write && (!NtmClouds.drawing() || NtmClouds.front());
    }

    // after water and glass the depth that hides the clouds is not the frame's, and is only read
    @ModifyExpressionValue(method = "prepare()V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;getDepthTextureId()I"))
    private int ntmarms$depth(int frame) {
        return NtmClouds.depth(frame);
    }

    @ModifyArg(method = "renderDepthFromTransmittance()V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V"))
    private boolean ntmarms$denseDepth(boolean write) {
        return write && !NtmClouds.late();
    }
}
