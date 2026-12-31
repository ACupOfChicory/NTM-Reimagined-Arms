package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.ProneRender;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;

// Client: a lying body, player or mob, is laid down as 26.2 lays a crawling one (ProneRender). RenderPlayer.rotateCorpse
// calls this one except in bed, so one place serves all.
@Mixin(RendererLivingEntity.class)
public abstract class MixinAiProneRender {
    @Inject(method = "rotateCorpse", at = @At("TAIL"), require = 1)
    private void ntmarms$layDown(EntityLivingBase e, float bob, float bodyYaw, float partial, CallbackInfo ci) {
        ProneRender.layDown(e, partial);
    }

    @Inject(method = "doRender(Lnet/minecraft/entity/EntityLivingBase;DDDFF)V", at = @At("RETURN"), require = 1)
    private void ntmarms$drawn(EntityLivingBase e, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        ProneRender.drawn(e);
    }
}
