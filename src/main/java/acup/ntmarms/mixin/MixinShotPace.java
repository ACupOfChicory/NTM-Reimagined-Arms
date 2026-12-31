package acup.ntmarms.mixin;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.BusAnimation;

import acup.ntmarms.NtmApi;
import acup.ntmarms.BalanceGunsBase;
import acup.ntmarms.PacedAnimation;
import acup.ntmarms.ShotPace;

import net.minecraft.world.item.ItemStack;

// ShotPace: the animation of a shot, its sounds and its case. After the mixins that put in animations of their own.
@Mixin(value = GunConfig.class, remap = false, priority = 1100)
public abstract class MixinShotPace {
    private float ntmarms$pace(ItemStack stack) {
        float row = acup.ntmarms.StackRows.pace(stack);
        if (row > 0F) return row;
        Receiver[] receivers = stack == null ? null : NtmApi.receivers(((GunConfig) (Object) this), stack);
        return receivers == null || receivers.length == 0 ? 1F : BalanceGunsBase.pace(receivers[0]);
    }

    @Inject(method = "getAnims", at = @At("RETURN"), cancellable = true)
    private void ntmarms$pacedShot(ItemStack stack, CallbackInfoReturnable<BiFunction<ItemStack, GunAnimation, BusAnimation>> cir) {
        BiFunction<ItemStack, GunAnimation, BusAnimation> ntm = cir.getReturnValue();
        float pace = ntm == null ? 1F : ntmarms$pace(stack);
        if (pace == 1F) return;
        cir.setReturnValue((held, type) -> {
            BusAnimation animation = ntm.apply(held, type);
            return type == GunAnimation.CYCLE && animation != null ? PacedAnimation.at(animation, pace) : animation;
        });
    }

    @Inject(method = "getOrchestra", at = @At("RETURN"), cancellable = true)
    private void ntmarms$pacedSounds(ItemStack stack, CallbackInfoReturnable<BiConsumer<ItemStack, GunBaseNTItem.LambdaContext>> cir) {
        BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> ntm = cir.getReturnValue();
        float pace = ntm == null ? 1F : ntmarms$pace(stack);
        if (pace == 1F) return;
        cir.setReturnValue((held, ctx) -> {
            int i = ctx.configIndex();
            if (ctx.entity().level().isClientSide() || GunBaseNTItem.getLastAnim(held, i) != GunAnimation.CYCLE) {
                ntm.accept(held, ctx);
                return;
            }
            int timer = GunBaseNTItem.getAnimTimer(held, i), end = ShotPace.first(timer + 1, pace);
            try {
                for (int t = ShotPace.first(timer, pace); t < end; t++) {
                    GunBaseNTItem.setAnimTimer(held, i, t);
                    ntm.accept(held, ctx);
                }
            } finally {
                GunBaseNTItem.setAnimTimer(held, i, timer);
            }
        });
    }
}
