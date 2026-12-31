package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.grenade.GrenadeBouncyGenericEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.core.registries.BuiltInRegistries;

// Server: a thrown stick's blast is the stick's (HurtDoor)
@Mixin(value = GrenadeBouncyGenericEntity.class, remap = false)
public abstract class MixinNamedDynamite {
    @WrapMethod(method = "explode", require = 1)
    private void ntmarms$named(Operation<Void> original) {
        HurtDoor.goesOff(BuiltInRegistries.ITEM.getKey(((GrenadeBouncyGenericEntity) (Object) this).getGrenade()).getPath(), original::call);
    }
}
