package acup.gunfeel.mixins.early;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.ai.client.BotPoseCache;
import acup.gunfeel.ai.client.BotPoseModel;
import acup.gunfeel.ai.client.BotRender;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;

// Client: a lying body's crawl (ProneRender) and an AI mob's pose on top of vanilla's (BotRender), in the model's
// parts. The armour's two models run the same method with the same mob: the armour follows. A split model is put back
// at rest first: 1.7.10's parts keep the last pose they were given.
@Mixin(ModelBiped.class)
public abstract class MixinBotPose implements BotPoseModel {
    @Unique private BotPoseCache.@Nullable Model gunfeel$botParts;

    @Override
    public BotPoseCache.@Nullable Model gunfeel$botParts() {
        return gunfeel$botParts;
    }

    @Override
    public void gunfeel$setBotParts(BotPoseCache.Model parts) {
        gunfeel$botParts = parts;
    }

    @Inject(method = "setRotationAngles", at = @At("HEAD"), require = 1)
    private void gunfeel$rest(float limbSwing, float limbAmount, float age, float headYaw, float headPitch, float scale, Entity e, CallbackInfo ci) {
        BotRender.setUp((ModelBiped) (Object) this, e);
    }

    @Inject(method = "setRotationAngles", at = @At("TAIL"), require = 1)
    private void gunfeel$pose(float limbSwing, float limbAmount, float age, float headYaw, float headPitch, float scale, Entity e, CallbackInfo ci) {
        BotRender.pose((ModelBiped) (Object) this, limbSwing, headPitch, e);
    }
}
