package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.ShrapnelEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.HurtDoor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;

// Server: a shard names nobody; it is the mine's that has thrown it (HurtDoor). A volcano's stays nobody's
@Mixin(ShrapnelEntity.class)
public abstract class MixinNamedShrapnel {
    @WrapMethod(method = "onHitEntity", require = 1)
    private void gunfeel$named(EntityHitResult hit, Operation<Void> original) {
        HurtDoor.ofLetOut((Entity) (Object) this, () -> original.call(hit));
    }
}
