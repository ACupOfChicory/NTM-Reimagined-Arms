package acup.ntmarms.mixin.mc;

import acup.ntmarms.ModelAABB;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class MixinEntityModelBox {
    @Unique private AABB ntmarms$rawBox;
    @Unique private ModelAABB ntmarms$modelBox;

    @Inject(method = "getBoundingBox", at = @At("RETURN"), cancellable = true)
    private void ntmarms$rayBox(CallbackInfoReturnable<AABB> ci) {
        if (!((Object)this instanceof LivingEntity) && !((Object)this instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragonPart)
                && acup.ntmarms.ModelPartEntities.parent((Entity)(Object)this)==null) return;
        AABB raw = ci.getReturnValue();
        if (raw instanceof ModelAABB) return;
        if (raw != ntmarms$rawBox) {
            ntmarms$rawBox = raw;
            ntmarms$modelBox = new ModelAABB((Entity)(Object)this, raw);
        }
        ci.setReturnValue(ntmarms$modelBox);
    }
}
