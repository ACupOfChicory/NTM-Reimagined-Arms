package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.NtmMeshHits;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;

// Around each entity the world draws (26.2: EntityRenderDispatcher.submit, its state and camera): what its renderer draws
// between begin and end is its own, for the hitboxes (NtmMeshHits). RenderGlobal's two calls only, the second loop's and
// the lightning's: an entity drawn in a menu, or by another's renderer, is not one to hit there.
@Mixin(RenderGlobal.class)
public abstract class MixinEntityMeshHits {
    @WrapOperation(method = "renderEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/RenderManager;renderEntitySimple(Lnet/minecraft/entity/Entity;F)Z"))
    private boolean gunfeel$hits(RenderManager manager, Entity entity, float partial, Operation<Boolean> draw) {
        NtmMeshHits.begin(entity, RenderManager.renderPosX, RenderManager.renderPosY, RenderManager.renderPosZ, partial);
        try {
            return draw.call(manager, entity, partial);
        } finally {
            NtmMeshHits.end();
        }
    }
}
