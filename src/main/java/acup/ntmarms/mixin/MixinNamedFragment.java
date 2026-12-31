package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.phys.HitResult;

// Server: a grenade's fragments and bomblets are bullets nobody has shot, and NTM's hurt of such a one names not even the
// bullet; it is the grenade's that has let it out (HurtDoor). A gun's bullet is left alone
@Mixin(value = BulletBaseMK4Entity.class, remap = false)
public abstract class MixinNamedFragment {
    @WrapMethod(method = "onImpact", require = 1)
    private void ntmarms$named(HitResult hit, Operation<Void> original) {
        HurtDoor.ofLetOut((BulletBaseMK4Entity) (Object) this, () -> original.call(hit));
    }
}
