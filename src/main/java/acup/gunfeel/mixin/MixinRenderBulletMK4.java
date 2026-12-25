package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.client.render.BulletMK4Renderer;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.Tracers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;

// NTM's wide ribbon is not drawn for bullets whose thin tracer Tracers draws.
@Mixin(value = BulletMK4Renderer.class, remap = false)
public abstract class MixinRenderBulletMK4 {
    //? if >=26 {
    private static final String SUBMIT = "submit(Lcom/hbm/client/render/BulletMK4Renderer$State;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";
    //?} else {
    /*// DE's: its backported collector and camera state
    private static final String SUBMIT = "submit(Lcom/hbm/client/render/BulletMK4Renderer$State;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/hbm/backport/client/core/SubmitNodeCollector;Lcom/hbm/backport/client/core/CameraRenderState;)V";
    *///?}

    @Inject(method = SUBMIT, at = @At("HEAD"), cancellable = true)
    private void gunfeel$hide(BulletMK4Renderer.State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        if (Tracers.replaces(state.config)) ci.cancel();
    }
}
