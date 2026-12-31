package acup.ntmarms.mixin;

import java.util.function.BooleanSupplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunStateDecider;

import acup.ntmarms.NtmApi;
import acup.ntmarms.SprintFire;
import net.minecraft.world.item.ItemStack;

// Server: a held burst right after a sprint waits in NTM's cooldown (its timer is out, so NTM asks again next tick)
// instead of firing, dry-firing or going idle (sprintFireDelay, see SprintFire)
@Mixin(value = GunStateDecider.class, remap = false)
public abstract class MixinSprintFireDecider {
    @Inject(method = "deciderAutoRefire", at = @At("HEAD"), cancellable = true)
    private static void ntmarms$sprint(ItemStack stack, GunBaseNTItem.LambdaContext ctx, GunBaseNTItem.GunState lastState, int recIndex,
            int gunIndex, BooleanSupplier refireCondition, CallbackInfo ci) {
        if (lastState != GunBaseNTItem.GunState.COOLDOWN || ctx == null || ctx.entity() == null) return;
        Receiver rec = NtmApi.receivers(ctx.config(), stack)[recIndex];
        if (!rec.getRefireOnHold(stack) || !refireCondition.getAsBoolean()) return;
        if (!SprintFire.allowRefire(stack, ctx)) ci.cancel();
    }
}
