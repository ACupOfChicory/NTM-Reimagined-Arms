package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ai.client.BotAnimation;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;

// A bot's pose again after its own model's setupAnim (BotAnimation.again) where every model is posed to be drawn: the
// body, the armour, a drowned's clothes. The hitbox is taken after this call (MixinPreparedModelHit).
@Mixin(ModelFeatureRenderer.class)
public abstract class MixinBotPoseDrawn {
    @WrapOperation(method = "prepareModel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/Model;setupAnim(Ljava/lang/Object;)V"))
    private void gunfeel$again(Model<?> model, Object state, Operation<Void> original) {
        original.call(model, state);
        BotAnimation.again(model, state);
    }
}
