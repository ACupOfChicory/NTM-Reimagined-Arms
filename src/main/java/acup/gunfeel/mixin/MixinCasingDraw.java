package acup.gunfeel.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.CasingCull;
import acup.gunfeel.CasingInstances;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;

// NTM's spent casings: their bodies in the frame and near only, at most Config.casingMax (CasingCull), drawn by the
// GPU in one draw a part (CasingInstances); their smoke as NTM draws it. Should NTM change, nothing here applies and the casings are NTM's.
@Mixin(targets = "com.hbm.particle.CasingParticleGroup$State", remap = false)
public abstract class MixinCasingDraw {
    @Shadow
    @Final
    private List<?> instances;

    @org.spongepowered.asm.mixin.Unique
    private static Object gunfeel$current;

    @Inject(method = "submit", at = @At("HEAD"))
    private void gunfeel$begin(SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        //? if <26 {
        /*if (acup.gunfeel.NtmCasings.smokeOnly(this)) return;
        *///?}
        CasingCull.begin(instances, camera);
        CasingInstances.begin();
    }

    // the casing NTM is at in its loop, for its body's instanced draw
    @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Ljava/util/Iterator;next()Ljava/lang/Object;"))
    private Object gunfeel$casing(java.util.Iterator<?> it, Operation<Object> original) {
        Object casing = original.call(it);
        gunfeel$current = casing;
        return casing;
    }

    // the body (the casing's model); the second such call is its smoke
    //? if >=26 {
    @WrapOperation(method = "submit", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/SubmitNodeCollector$CustomGeometryRenderer;)V"))
    //?} else {
    /*@WrapOperation(method = "submit", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/hbm/backport/client/core/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderType;Lcom/hbm/backport/client/core/SubmitNodeCollector$CustomGeometryRenderer;)V"))
    *///?}
    private void gunfeel$body(SubmitNodeCollector collector, PoseStack stack, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer,
            Operation<Void> original) {
        //? if >=26 {
        if (CasingCull.body(stack) && !CasingInstances.take(stack, type, gunfeel$current)) original.call(collector, stack, type, renderer);
        //?} else {
        /*if (acup.gunfeel.NtmCasings.smokeOnly(this) || !CasingCull.body(stack) || CasingInstances.take(stack, type, gunfeel$current)) return;
        acup.gunfeel.NtmCasings.body(true);
        original.call(collector, stack, type, renderer);
        acup.gunfeel.NtmCasings.body(false);
        *///?}
    }

    //? if <26 {
    /*// 1.21.1: a particle group is drawn as it is submitted (NtmCasings: the bodies before the water), so the bodies taken
    // go to the GPU here, at the end of NTM's loop, where NTM's would have been drawn; the view is the one NTM's draw takes
    @Inject(method = "submit", at = @At("TAIL"))
    private void gunfeel$draw(SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        if (!acup.gunfeel.NtmCasings.smokeOnly(this)) CasingInstances.draw(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
    }
    *///?}
}
