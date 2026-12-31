package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

// The one door (HurtDoor): NTM refuses none of its hurts by a set, a hat or a threshold (euphemium does, as in NTM), and
// takes nothing off a marked one but its shield's share: the rule has counted the rest.
//? if >=26 {
@Mixin(value = com.hbm.items.armor.ArmorDamageHandler.class, remap = false)
//?} else {
/*@Mixin(value = com.hbm.util.EntityDamageUtil.class, remap = false)
*///?}
public abstract class MixinHurtDoor {
    @Inject(method = "allowsAttack", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$allows(LivingEntity entity, DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (HurtDoor.takes(entity, source) && !HurtDoor.refuses(entity)) cir.setReturnValue(true);
    }

    @Inject(method = "modifyAcceptedDamage", at = @At("HEAD"), cancellable = true, require = 1)
    private static void ntmarms$accepted(LivingEntity entity, DamageSource source, float amount, CallbackInfoReturnable<Float> cir) {
        if (!HurtDoor.marked(entity)) return;
        if (!(entity instanceof Player player)) {
            // a soldier has no shield of NTM's; its euphemium is its pool's
            var kit = acup.ntmarms.EuphImmunity.kitOf(entity);
            cir.setReturnValue(amount > 0F && kit != null && acup.ntmarms.EuphImmunity.accepted(kit, entity, source, amount) ? 0F : amount);
            return;
        }
        //? if <26 {
        /*if (amount > 0F && acup.ntmarms.EuphImmunity.refused(entity, source, amount)) {
            cir.setReturnValue(0F);
            return;
        }
        *///?}
        float left = com.hbm.handler.PlayerShield.absorb(player, amount);
        HurtDoor.shielded(entity, amount, left);
        cir.setReturnValue(left);
    }
}
