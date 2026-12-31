package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.ArtilleryRocketEntity;
import com.hbm.entity.projectile.ArtilleryShellEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.BalanceFinal;
import acup.ntmarms.TurretHits;
import net.minecraft.world.phys.HitResult;

// The artillery turrets' (Greg's and Henry's) shells and rockets are no bullets of NTM's guns, and their blasts' sources
// name nobody: what one hurts as it goes off is known by the impact under way (BalanceFinal.shell), and which of them it
// is by the same (TurretHits.lands).
@Mixin(value = {ArtilleryShellEntity.class, ArtilleryRocketEntity.class}, remap = false)
public abstract class MixinBalanceTurretShell {
    @WrapMethod(method = "onImpact")
    private void ntmarms$shell(HitResult hit, Operation<Void> impact) {
        BalanceFinal.shell(() -> TurretHits.lands(this, () -> impact.call(hit)));
    }
}
