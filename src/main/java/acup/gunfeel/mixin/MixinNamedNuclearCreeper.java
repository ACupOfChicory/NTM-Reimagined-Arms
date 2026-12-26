package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.mob.CreeperNuclearEntity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.HurtDoor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

// Server: a Nuclear Creeper's blast, its shards and its wave name nobody; what they hurt is hurt by the creeper (HurtDoor)
@Mixin(value = CreeperNuclearEntity.class, remap = false)
public abstract class MixinNamedNuclearCreeper {
    @WrapMethod(method = "detonate", require = 1)
    private void gunfeel$named(ServerLevel level, Operation<Void> original) {
        HurtDoor.ofMob((LivingEntity) (Object) this, () -> original.call(level));
    }
}
