package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.ai.client.BotModel;
import acup.gunfeel.ai.client.BotRender;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.entity.RenderBiped;
import net.minecraft.entity.EntityLiving;

// Client: NTM's FBI agent and test dummy (RenderFBI, RenderDummy, both RenderBiped) get the biped with arms and legs of
// two boxes (BotModel), the body's model and the armour's two; and a bot's held item goes to the end of its forearm
// (26.2: MixinBotModel, BotAnimation.hand)
@Mixin(RenderBiped.class)
public abstract class MixinBotModel {
    @Shadow public ModelBiped modelBipedMain;
    @Shadow protected ModelBiped field_82423_g;
    @Shadow protected ModelBiped field_82425_h;

    @Inject(method = "<init>(Lnet/minecraft/client/model/ModelBiped;FF)V", at = @At("RETURN"), require = 1)
    private void gunfeel$split(ModelBiped model, float shadow, float scale, CallbackInfo ci) {
        if (!BotRender.botRenderer(this)) return;
        BotModel.split(modelBipedMain, 0F);
        BotModel.split(field_82423_g, 1F);
        BotModel.split(field_82425_h, 0.5F);
    }

    @WrapOperation(method = "renderEquippedItems(Lnet/minecraft/entity/EntityLiving;F)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/ModelRenderer;postRender(F)V"), require = 2)
    private void gunfeel$hand(ModelRenderer part, float scale, Operation<Void> original, @Local(argsOnly = true) EntityLiving e) {
        original.call(part, scale);
        if (part == modelBipedMain.bipedRightArm) BotRender.hand(modelBipedMain, e);
    }
}
