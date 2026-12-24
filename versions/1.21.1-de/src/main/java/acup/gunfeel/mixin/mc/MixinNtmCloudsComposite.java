package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import acup.gunfeel.NtmClouds;
import acup.gunfeel.RibbonPasses;

/**
 * NTM's clouds laid over the frame after the fire (NtmClouds) without their depth, or glass and water behind their
 * faintest edge would not be drawn. Their dense parts have written theirs before (renderDepthFromTransmittance). In a
 * frame with ribbons the depth goes to them (RibbonPasses.cloudFront, which binds where to: the frame is bound just
 * before this and again after the draw).
 */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.engine.indirect.OitFramebuffer", remap = false)
public abstract class MixinNtmCloudsComposite {
    @ModifyArg(method = "composite()V", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V"))
    private boolean gunfeel$keepDepth(boolean write) {
        return write && (!NtmClouds.drawing() || RibbonPasses.cloudFront());
    }
}
