package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.ntmarms.ModelHitDebug;
import acup.ntmarms.ModelPoseCapture;
import acup.ntmarms.render.ShaderPacks;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.entity.EntityLivingBase;
import net.minecraftforge.client.MinecraftForgeClient;

/** Where the world's mobs are drawn: their poses count only between these two (ModelPoseCapture). */
@Mixin(RenderGlobal.class)
public abstract class MixinEntitiesPass {
    private static final String RENDER_ENTITIES = "renderEntities(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/renderer/culling/ICamera;F)V";

    @Inject(method = RENDER_ENTITIES, at = @At("HEAD"))
    private void ntmarms$entities(EntityLivingBase viewer, ICamera camera, float partial, CallbackInfo ci) {
        boolean shadow = ShaderPacks.shadowPass();
        if (!shadow && MinecraftForgeClient.getRenderPass() <= 0) ModelHitDebug.terrain();
        ModelPoseCapture.entities(shadow);
    }

    @Inject(method = RENDER_ENTITIES, at = @At("RETURN"))
    private void ntmarms$entitiesDone(EntityLivingBase viewer, ICamera camera, float partial, CallbackInfo ci) {
        ModelPoseCapture.entitiesDone();
    }
}
