package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ai.client.BotPosing;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.Entity;

// 1.21.1's only: a layer with a model of its own (a drowned's and a stray's clothes) poses it from the mob again: a bot's
// as its body (BotPosing).
@Mixin(RenderLayer.class)
public abstract class MixinBotLayer1211 {
    @WrapOperation(method = "coloredCutoutModelCopyLayerRender", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"))
    private static void gunfeel$pose(EntityModel<?> model, Entity entity, float walkPos, float walkSpeed, float bob, float headYaw,
            float headPitch, Operation<Void> original) {
        BotPosing.setupAnim(model, entity, walkPos, walkSpeed, bob, headYaw, headPitch, original);
    }
}
