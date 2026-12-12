package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ProneRender;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;

// Client: a lying body's arms and legs crawl, as 26.2's HumanoidModel moves them (ProneRender.crawl)
@Mixin(ModelBiped.class)
public abstract class MixinProneModel {
    @Inject(method = "setRotationAngles", at = @At("TAIL"), require = 1)
    private void gunfeel$crawl(float limbSwing, float limbAmount, float age, float headYaw, float headPitch, float scale, Entity e, CallbackInfo ci) {
        ProneRender.crawl((ModelBiped) (Object) this, limbSwing, headPitch, e);
    }
}
