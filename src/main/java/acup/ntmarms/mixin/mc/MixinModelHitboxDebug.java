package acup.ntmarms.mixin.mc;

import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.gizmos.GizmoProperties;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

// Точные части заменяют общую коробку и красную полосу глаз. Направление взгляда остаётся.
@Mixin(EntityHitboxDebugRenderer.class)
public abstract class MixinModelHitboxDebug {
    @Unique private Entity ntmarms$entity;
    @Unique private GizmoProperties ntmarms$modelOutline;

    // Область охватывает также HEAD/TAIL-инъекции других модов.
    @WrapMethod(method="showHitboxes")
    private void ntmarms$allDebugBoxes(Entity entity,float partial,boolean server,Operation<Void> original) {
        var previous=acup.ntmarms.ModelHitDebug.beginBoxes(entity,partial);
        try { original.call(entity,partial,server); }
        finally { acup.ntmarms.ModelHitDebug.endBoxes(previous); }
    }

    @Inject(method = "showHitboxes", at = @At("HEAD"))
    private void ntmarms$target(Entity entity, float partial, boolean server, CallbackInfo ci) {
        ntmarms$entity = entity;
        ntmarms$modelOutline = null;
    }

    @Redirect(method = "showHitboxes", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/gizmos/Gizmos;cuboid(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/gizmos/GizmoStyle;)Lnet/minecraft/gizmos/GizmoProperties;"))
    private GizmoProperties ntmarms$parts(AABB original, GizmoStyle style) {
        if(!acup.ntmarms.ModelHitDebug.defer(ntmarms$entity,original)) return Gizmos.cuboid(original,style);
        return ntmarms$modelOutline=acup.ntmarms.ModelHitDebug.DEFERRED;
    }

    @Redirect(method = "showHitboxes", at = @At(value = "INVOKE", ordinal = 2,
            target = "Lnet/minecraft/gizmos/Gizmos;cuboid(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/gizmos/GizmoStyle;)Lnet/minecraft/gizmos/GizmoProperties;"))
    private GizmoProperties ntmarms$hideEyeStrip(AABB original, GizmoStyle style) {
        return ntmarms$modelOutline != null ? ntmarms$modelOutline : Gizmos.cuboid(original, style);
    }

    @Redirect(method="showHitboxes",at=@At(value="INVOKE",ordinal=3,
            target="Lnet/minecraft/gizmos/Gizmos;cuboid(Lnet/minecraft/world/phys/AABB;Lnet/minecraft/gizmos/GizmoStyle;)Lnet/minecraft/gizmos/GizmoProperties;"))
    private GizmoProperties ntmarms$dragonParts(AABB original,GizmoStyle style) {
        return acup.ntmarms.ModelHits.hasPose(ntmarms$entity)
                ?acup.ntmarms.ModelHitDebug.DEFERRED:Gizmos.cuboid(original,style);
    }

    @Inject(method = "showHitboxes", at = @At("RETURN"))
    private void ntmarms$clear(Entity entity, float partial, boolean server, CallbackInfo ci) {
        ntmarms$entity = null;
        ntmarms$modelOutline = null;
    }
}
