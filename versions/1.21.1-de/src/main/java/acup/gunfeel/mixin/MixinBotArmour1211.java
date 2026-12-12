package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.ai.client.BotModel;
import acup.gunfeel.ai.client.BotStateHolder;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.LivingEntity;

// 1.21.1's only: 26.2's armour models run the bot's setupAnim on its state, so they take its pose; 1.21.1's armour copies
// the body's parts (copyPropertiesTo), which leaves out a split limb's lower half (BotModel): that is copied too.
@Mixin(HumanoidArmorLayer.class)
public abstract class MixinBotArmour1211 {
    @WrapOperation(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;copyPropertiesTo(Lnet/minecraft/client/model/HumanoidModel;)V"))
    private void gunfeel$armour(HumanoidModel<?> body, HumanoidModel<?> armour, Operation<Void> original,
            @Local(argsOnly = true) LivingEntity entity) {
        original.call(body, armour);
        if (BotStateHolder.of(entity) == null) return;
        lower(body.rightArm, armour.rightArm);
        lower(body.leftArm, armour.leftArm);
        lower(body.rightLeg, armour.rightLeg);
        lower(body.leftLeg, armour.leftLeg);
    }

    @org.spongepowered.asm.mixin.Unique
    private static void lower(ModelPart from, ModelPart to) {
        ModelPart a = BotModel.lower(from), b = BotModel.lower(to);
        if (a != null && b != null) b.copyFrom(a);
    }
}
