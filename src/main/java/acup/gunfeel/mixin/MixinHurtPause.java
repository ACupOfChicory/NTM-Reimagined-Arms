package acup.gunfeel.mixin;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.HurtDoor;
import net.minecraft.world.item.ItemStack;

// Server: a gun that lets its whole magazine go in one press waits for the one like it fired before (HurtPause); held, it
// clicks as an empty one. NTM asks "can fire" before every shot
@Mixin(value = Receiver.class, remap = false)
public abstract class MixinHurtPause {
    @ModifyReturnValue(method = "getCanFire", at = @At("RETURN"), require = 1)
    private BiFunction<ItemStack, GunBaseNTItem.LambdaContext, Boolean> gunfeel$held(BiFunction<ItemStack, GunBaseNTItem.LambdaContext, Boolean> can) {
        if (can == null) return null;
        Receiver rec = (Receiver) (Object) this;
        return (stack, ctx) -> can.apply(stack, ctx)
                && !HurtDoor.pressHeld(ctx.entity(), HurtDoor.pressPause(stack, ctx.entity(), rec.getMagazine(stack).getType(stack, ctx.inventory())));
    }

    @ModifyReturnValue(method = "getOnFire", at = @At("RETURN"), require = 1)
    private BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> gunfeel$pressed(BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> fire) {
        if (fire == null) return null;
        Receiver rec = (Receiver) (Object) this;
        return (stack, ctx) -> {
            // before the shot: the magazine may be empty after it
            int pause = HurtDoor.pressPause(stack, ctx.entity(), rec.getMagazine(stack).getType(stack, ctx.inventory()));
            fire.accept(stack, ctx);
            HurtDoor.pressed(ctx.entity(), pause);
        };
    }
}
