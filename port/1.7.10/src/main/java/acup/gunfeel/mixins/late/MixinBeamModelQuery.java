package acup.gunfeel.mixins.late;

import java.util.List;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ModelAABB;
import acup.gunfeel.ModelHits;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.world.World;

/** Server: NTM's beam meets a mob where its model is drawn (26.2: MixinBeamModelQuery; a bullet: MixinProjectileModelQuery). */
@Mixin(value = EntityBulletBeamBase.class, remap = false)
public abstract class MixinBeamModelQuery {
    @WrapMethod(method = "performHitscan")
    private void gunfeel$view(Operation<Void> original) {
        EntityBulletBeamBase self = (EntityBulletBeamBase) (Object) this;
        if (self.worldObj.isRemote) {
            original.call();
            return;
        }
        var previous = ModelHits.beginShot(self.thrower);
        try {
            original.call();
        } finally {
            ModelHits.endShot(previous);
        }
    }

    @WrapOperation(method = "performHitscan", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/world/World;getEntitiesWithinAABBExcludingEntity(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;"))
    private List<Entity> gunfeel$candidates(World level, Entity except, AxisAlignedBB area, Operation<List<Entity>> original) {
        return ModelHits.candidates(level, except, original.call(level, except, area), area, e -> true);
    }

    @WrapOperation(method = "performHitscan", at = @At(value = "FIELD", opcode = Opcodes.GETFIELD, remap = true,
            target = "Lnet/minecraft/entity/Entity;boundingBox:Lnet/minecraft/util/AxisAlignedBB;"))
    private AxisAlignedBB gunfeel$box(Entity entity, Operation<AxisAlignedBB> original) {
        AxisAlignedBB box = original.call(entity);
        return box == null ? null : new ModelAABB(entity, box);
    }
}
