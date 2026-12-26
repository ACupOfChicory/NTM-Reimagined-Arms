package acup.gunfeel.mixin;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory22lr;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.render.anim.BusAnimation;

import acup.gunfeel.GunClips;
import acup.gunfeel.NtmApi;
import net.minecraft.world.item.ItemStack;

// A sawn-off Maresleg spins around to cock; while aiming that whips the gun through the middle of the
// screen. Aimed, it cycles the lever like the full-length gun instead (same length, so sounds match).
@Mixin(value = GunConfig.class, remap = false)
public abstract class MixinGunConfigAnims {
    private static final BiFunction<ItemStack, GunAnimation, BusAnimation> SAWN_OFF = (stack, type) ->
            (type == GunAnimation.CYCLE || type == GunAnimation.CYCLE_DRY) && GunBaseNTItem.getIsAiming(stack)
                    ? XFactory12ga.LAMBDA_MARESLEG_ANIMS.apply(stack, type)
                    : XFactory12ga.LAMBDA_MARESLEG_SHORT_ANIMS.apply(stack, type);

    // Sexy / Heretic inspect: GunClips.bottleInspect, the gulps and the effects as much later as the bottle
    private static final int SEXY_BOTTLE_WAIT_TICKS = GunClips.SEXY_BOTTLE_WAIT_MS / 50;
    private static final BiFunction<ItemStack, GunAnimation, BusAnimation> SEXY = (stack, type) ->
            type == GunAnimation.INSPECT ? GunClips.bottleInspect() : XFactory12ga.LAMBDA_SEXY_ANIMS.apply(stack, type);

    // Target Pistol reload: the slide after the magazine, by the hand (GunClips.starFReload)
    private static final BiFunction<ItemStack, GunAnimation, BusAnimation> STAR_F = (stack, type) -> {
        BusAnimation ntm = XFactory22lr.LAMBDA_STAR_F_ANIMS.apply(stack, type);
        return type == GunAnimation.RELOAD && ntm != null ? GunClips.starFReload(ntm) : ntm;
    };

    private static final BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> SEXY_ORCHESTRA = (stack, ctx) -> {
        int i = ctx.configIndex();
        if (GunBaseNTItem.getLastAnim(stack, i) != GunAnimation.INSPECT) {
            NtmApi.sexySounds().accept(stack, ctx);
            return;
        }
        int timer = GunBaseNTItem.getAnimTimer(stack, i);
        if (timer < SEXY_BOTTLE_WAIT_TICKS) return;
        GunBaseNTItem.setAnimTimer(stack, i, timer - SEXY_BOTTLE_WAIT_TICKS);
        try {
            NtmApi.sexySounds().accept(stack, ctx);
        } finally {
            GunBaseNTItem.setAnimTimer(stack, i, timer);
        }
    };

    @Inject(method = "getOrchestra", at = @At("RETURN"), cancellable = true)
    private void gunfeel$sexyOrchestra(ItemStack stack, CallbackInfoReturnable<BiConsumer<ItemStack, GunBaseNTItem.LambdaContext>> cir) {
        if (cir.getReturnValue() == NtmApi.sexySounds()) cir.setReturnValue(SEXY_ORCHESTRA);
    }

    @Inject(method = "getAnims", at = @At("RETURN"), cancellable = true)
    private void gunfeel$sawnOffAimed(ItemStack stack, CallbackInfoReturnable<BiFunction<ItemStack, GunAnimation, BusAnimation>> cir) {
        if (cir.getReturnValue() == XFactory12ga.LAMBDA_SEXY_ANIMS) {
            cir.setReturnValue(SEXY);
            return;
        }
        // the pair has no hands to draw the slide with
        if (cir.getReturnValue() == XFactory22lr.LAMBDA_STAR_F_ANIMS) {
            if (stack != null && stack.getItem() != ModItems.GUN_STAR_F_AKIMBO.get()) cir.setReturnValue(STAR_F);
            return;
        }
        // the akimbo pair uses the same animations but cannot be aimed; leave it alone
        if (cir.getReturnValue() == XFactory12ga.LAMBDA_MARESLEG_SHORT_ANIMS && stack != null && stack.getItem() != ModItems.GUN_MARESLEG_AKIMBO.get())
            cir.setReturnValue(SAWN_OFF);
    }
}
