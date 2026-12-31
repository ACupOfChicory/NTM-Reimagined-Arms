package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.mob.UFOEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.entity.LivingEntity;

// Server: a UFO shot down ends in a small nuclear blast that names nobody; it is the UFO's (HurtDoor)
@Mixin(UFOEntity.class)
public abstract class MixinNamedUfo {
    @WrapMethod(method = "tickDeath", require = 1)
    private void ntmarms$named(Operation<Void> original) {
        HurtDoor.ofMob((LivingEntity) (Object) this, original::call);
    }
}
