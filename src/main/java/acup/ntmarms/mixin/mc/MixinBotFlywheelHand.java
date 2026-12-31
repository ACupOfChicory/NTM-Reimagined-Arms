package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.ntmarms.ai.client.BotAnimation;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;

// CrankShaft draws the item in a mob's hand itself, also of a mob its renderer draws, and poses the mob's model for that
// once more: a bot's pose again after its own model's setupAnim, as MixinBotPoseBody has it for the body. Without it a
// zombie's gun lay along the zombie's own arms, held out, and swayed with them, while the arms drawn held it lowered.
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.impl.visualization.HeldItemHosts", remap = false)
public abstract class MixinBotFlywheelHand {
    @Inject(method = "pose", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Ljava/lang/Object;)V"))
    private static void ntmarms$again(LivingEntityRenderer<?, ?, ?> renderer, ArmedEntityRenderState state, boolean right, boolean left,
            CallbackInfoReturnable<?> ci) {
        BotAnimation.again(renderer.getModel(), state);
    }
}
