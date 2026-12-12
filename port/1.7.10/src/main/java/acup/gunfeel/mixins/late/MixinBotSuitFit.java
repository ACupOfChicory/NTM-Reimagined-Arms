package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.render.model.ModelArmorBase;

import acup.gunfeel.ai.client.SuitBend;
import net.minecraft.entity.Entity;

// Client: an NTM suit set up on a bot notes its limbs, to bend at the bot's knees and elbows (SuitBend; 26.2:
// MixinBotSuitFit). setRotationAngles is vanilla's ModelBiped method, overridden: its name is remapped
@Mixin(value = ModelArmorBase.class, remap = false)
public abstract class MixinBotSuitFit {
    @Inject(method = "setRotationAngles", at = @At("TAIL"), remap = true, require = 1)
    private void gunfeel$note(float limbSwing, float limbAmount, float age, float headYaw, float headPitch, float scale, Entity e, CallbackInfo ci) {
        SuitBend.note((ModelArmorBase) (Object) this, e);
    }
}
