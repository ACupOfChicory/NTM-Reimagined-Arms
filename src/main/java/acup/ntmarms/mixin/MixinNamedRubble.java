package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.RubbleEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;

// Server: a stone names nobody; one thrown by a Digger, or torn out by a blast that has a name, hurts by that name (HurtDoor)
@Mixin(RubbleEntity.class)
public abstract class MixinNamedRubble {
    @WrapMethod(method = "onHitEntity", require = 1)
    private void ntmarms$named(EntityHitResult hit, Operation<Void> original) {
        HurtDoor.ofLetOut((Entity) (Object) this, () -> original.call(hit));
    }
}
