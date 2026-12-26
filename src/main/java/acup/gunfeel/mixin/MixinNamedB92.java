package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.weapon.GunB92Item;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.HurtDoor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

// Server: a B92 cocked past its last charge goes off on its holder: the wave is theirs (HurtDoor)
@Mixin(value = GunB92Item.class, remap = false)
public abstract class MixinNamedB92 {
    @WrapOperation(method = "inventoryTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean gunfeel$overload(ServerLevel level, Entity wave, Operation<Boolean> original, @Local(argsOnly = true) Entity holder) {
        boolean[] added = {false};
        HurtDoor.goesOff("b92_overload", holder, () -> added[0] = original.call(level, wave));
        return added[0];
    }
}
