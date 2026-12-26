package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.renderer.entity.DrownedRenderer;
//? if >=26 {
import acup.gunfeel.ai.client.BotRenderData;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
//?} else {
/*import acup.gunfeel.ai.AiPose;
import net.minecraft.world.entity.monster.Drowned;
*///?}

// A drowned's renderer tips a swimming one by itself, on top of the bots' lying down (MixinAiProneRender): not a bot.
@Mixin(DrownedRenderer.class)
public abstract class MixinBotDrowned {
    //? if >=26 {
    @ModifyExpressionValue(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/ZombieRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/entity/state/ZombieRenderState;swimAmount:F"))
    private float gunfeel$lie(float swim, @Local(argsOnly = true) ZombieRenderState state) {
        return ((BotRenderData) state).gunfeel$bot() != null ? 0F : swim;
    }
    //?} else {
    /*@ModifyExpressionValue(method = "setupRotations(Lnet/minecraft/world/entity/monster/Drowned;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Drowned;getSwimAmount(F)F"))
    private float gunfeel$lie(float swim, @Local(argsOnly = true) Drowned mob) {
        return AiPose.bot(mob) ? 0F : swim;
    }
    *///?}
}
