package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.interfaces.injected.IBufferBuilderExtension;
import com.hbm.render.loader.GroupObject;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.ntmarms.KeptParts;

@Mixin(value = GroupObject.class, remap = false)
public abstract class MixinKeptGroups {
    @WrapOperation(method = "emit(Lcom/mojang/blaze3d/vertex/PoseStack$Pose;Lcom/mojang/blaze3d/vertex/VertexConsumer;IIIFFFFZ)V", require = 1,
            at = @At(value = "INVOKE", target = "Lcom/hbm/interfaces/injected/IBufferBuilderExtension;hbm$putPart([FIILcom/mojang/blaze3d/vertex/PoseStack$Pose;IIIFFFF)Z"))
    private boolean ntmarms$kept(IBufferBuilderExtension buffer, float[] src, int stride, int count, PoseStack.Pose pose, int color, int overlay, int light,
            float uScale, float vScale, float uOff, float vOff, Operation<Boolean> original) {
        return KeptParts.keep(buffer, src, stride, count, pose, color, overlay, light, uScale, vScale, uOff, vOff)
                || original.call(buffer, src, stride, count, pose, color, overlay, light, uScale, vScale, uOff, vOff);
    }
}
