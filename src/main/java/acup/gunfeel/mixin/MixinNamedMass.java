package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.mob.MassEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.HurtDoor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

// Server: MASS grinds whoever it touches with a machine's damage type and names nobody; the touch is its own (HurtDoor)
@Mixin(MassEntity.class)
public abstract class MixinNamedMass {
    @WrapMethod(method = "doPush", require = 1)
    private void gunfeel$named(Entity touched, Operation<Void> original) {
        HurtDoor.ofMobsHit((LivingEntity) (Object) this, () -> original.call(touched));
    }
}
