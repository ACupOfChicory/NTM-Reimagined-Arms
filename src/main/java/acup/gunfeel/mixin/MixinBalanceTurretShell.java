package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.EntityArtilleryRocket;
import com.hbm.entity.projectile.EntityArtilleryShell;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.BalanceFinal;
import net.minecraft.world.phys.HitResult;

// The artillery turrets' (Greg's and Henry's) shells and rockets are no bullets of NTM's guns, and their blasts' sources
// name nobody: what one hurts as it goes off is known by the impact under way (BalanceFinal.shell).
@Mixin(value = {EntityArtilleryShell.class, EntityArtilleryRocket.class}, remap = false)
public abstract class MixinBalanceTurretShell {
    @WrapMethod(method = "onImpact")
    private void gunfeel$shell(HitResult hit, Operation<Void> impact) {
        BalanceFinal.shell(() -> impact.call(hit));
    }
}
