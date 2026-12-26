package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.lib.ModifiedDamageSource;

import acup.gunfeel.BalanceFinal;
import acup.gunfeel.BalanceGuns;
import acup.gunfeel.GunHit;
import net.minecraft.world.damagesource.DamageSource;

// The balance's gun damage (BalanceGuns): a balanced shot's hit gets its pair's additions to the ammo's armour threshold
// negation and piercing. NTM's hits hand the ammo's own to ModifiedDamageSource.of (the projectile is the source's direct
// entity), and the hurt reads them from the source it returns. bypassingCooldown keeps a made source's numbers without
// of, so an addition is made once; whoever calls of must hand it NTM's numbers, never a made source's.
@Mixin(value = ModifiedDamageSource.class, remap = false)
public abstract class MixinBalanceGunHit {
    @ModifyVariable(method = "of", at = @At("HEAD"), ordinal = 0, argsOnly = true)
    private static float gunfeel$neg(float neg, DamageSource source) {
        return BalanceGuns.pierceDT(source.getDirectEntity(), neg);
    }

    @ModifyVariable(method = "of", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private static float gunfeel$pen(float pen, DamageSource source) {
        return BalanceGuns.pierceDR(source.getDirectEntity(), pen);
    }

    // a turret's hit is known by its source (MixinBalanceTurretSource), and the hurt is by the one made of it
    @Inject(method = "of", at = @At("RETURN"))
    private static void gunfeel$made(DamageSource source, boolean bypass, double knockback, float neg, float pen, CallbackInfoReturnable<ModifiedDamageSource> cir) {
        BalanceFinal.sourceMade(source, cir.getReturnValue());
        GunHit.sourceMade(source, cir.getReturnValue());
    }

    @Inject(method = "bypassingCooldown", at = @At("RETURN"))
    private static void gunfeel$past(DamageSource source, CallbackInfoReturnable<ModifiedDamageSource> cir) {
        BalanceFinal.sourceMade(source, cir.getReturnValue());
        GunHit.sourceMade(source, cir.getReturnValue());
    }
}
