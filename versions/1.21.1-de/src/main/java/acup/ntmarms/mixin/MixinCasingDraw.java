package acup.ntmarms.mixin;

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

import acup.ntmarms.CasingCull;
import acup.ntmarms.CasingInstances;
import com.hbm.backport.client.core.SubmitNodeCollector;
import net.minecraft.client.renderer.RenderType;
import com.hbm.backport.client.core.CameraRenderState;

// NTM's spent casings: their bodies in the frame and near only, at most Config.casingMax (CasingCull), drawn by the
// GPU in one draw a part (CasingInstances); their smoke as NTM draws it. Should NTM change, nothing here applies and the casings are NTM's.
@Mixin(targets = "com.hbm.particle.CasingParticleGroup$State", remap = false)
public abstract class MixinCasingDraw {
    @Shadow
    @Final
    private List<?> instances;

    @org.spongepowered.asm.mixin.Unique
    private static Object ntmarms$current;

    @Inject(method = "submit", at = @At("HEAD"))
    private void ntmarms$begin(SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        if (acup.ntmarms.NtmCasings.smokeOnly(this)) return;
        CasingCull.begin(instances, camera);
        CasingInstances.begin();
    }

    // the casing NTM is at in its loop, for its body's instanced draw
    @WrapOperation(method = "submit", at = @At(value = "INVOKE", target = "Ljava/util/Iterator;next()Ljava/lang/Object;"))
    private Object ntmarms$casing(java.util.Iterator<?> it, Operation<Object> original) {
        Object casing = original.call(it);
        ntmarms$current = casing;
        return casing;
    }

    // the body (the casing's model); the second such call is its smoke
    @WrapOperation(method = "submit", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/hbm/backport/client/core/SubmitNodeCollector;submitCustomGeometry(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/RenderType;Lcom/hbm/backport/client/core/SubmitNodeCollector$CustomGeometryRenderer;)V"))
    private void ntmarms$body(SubmitNodeCollector collector, PoseStack stack, RenderType type, SubmitNodeCollector.CustomGeometryRenderer renderer,
            Operation<Void> original) {
        if (acup.ntmarms.NtmCasings.smokeOnly(this) || !CasingCull.body(stack)) return;
        // a case with a model of its own
        if (ntmarms$current instanceof acup.ntmarms.mixin.CasingInstanceAccess casing && acup.ntmarms.gl54.Gl54CaseModel.mine(casing.ntmarms$config())) {
            int light = casing.ntmarms$light();
            acup.ntmarms.NtmCasings.body(true);
            original.call(collector, stack, acup.ntmarms.gl54.Gl54CaseModel.TYPE,
                    (SubmitNodeCollector.CustomGeometryRenderer) (pose, buffer) -> acup.ntmarms.gl54.Gl54CaseModel.draw(pose, buffer, light));
            acup.ntmarms.NtmCasings.body(false);
            return;
        }
        if (CasingInstances.take(stack, type, ntmarms$current)) return;
        acup.ntmarms.NtmCasings.body(true);
        original.call(collector, stack, type, renderer);
        acup.ntmarms.NtmCasings.body(false);
    }

    // 1.21.1: a particle group is drawn as it is submitted (NtmCasings: the bodies before the water), so the bodies taken
    // go to the GPU here, at the end of NTM's loop, where NTM's would have been drawn; the view is the one NTM's draw takes
    @Inject(method = "submit", at = @At("TAIL"))
    private void ntmarms$draw(SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        if (!acup.ntmarms.NtmCasings.smokeOnly(this)) CasingInstances.draw(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
    }
}
