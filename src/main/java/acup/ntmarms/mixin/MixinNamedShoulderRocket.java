package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ArmorNCRPARanged;
import com.hbm.items.weapon.sedna.GunBaseNTItem.LambdaContext;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.item.ItemStack;

// Server: the NCRPA suit's rocket is the suit's, whatever gun its owner holds (HurtDoor)
@Mixin(value = ArmorNCRPARanged.class, remap = false)
public abstract class MixinNamedShoulderRocket {
    @WrapMethod(method = "fireRocket", require = 1)
    private static void ntmarms$named(ItemStack stack, LambdaContext ctx, boolean steer, Operation<Void> original) {
        HurtDoor.shoulderRocket(ctx.getPlayer(), () -> original.call(stack, ctx, steer));
    }

    // the pause begins with a rocket: an empty launcher clicks as often as NTM's. NTM's own, the held gun's, stays
    @WrapOperation(method = "fireRocket", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/sedna/GunBaseNTItem;setTimer(Lnet/minecraft/world/item/ItemStack;II)V"), require = 1)
    private static void ntmarms$pause(ItemStack stack, int index, int pause, Operation<Void> original, @Local(name = "amount") int amount,
            @Local(argsOnly = true) LambdaContext ctx) {
        original.call(stack, index, pause);
        if (amount > 0) HurtDoor.shoulderFired(ctx.getPlayer());
    }
}
