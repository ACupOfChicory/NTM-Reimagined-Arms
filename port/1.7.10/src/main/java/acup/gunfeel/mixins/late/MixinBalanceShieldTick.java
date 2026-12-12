package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.hbm.handler.EntityEffectHandler;

import acup.gunfeel.BalanceKit;

// The balance's shield (BalanceKit): it comes back balance.shield.delay ticks after the last hit (NTM: 60), then
// balance.shield.rate·t a tick (NTM: 0.005).
@Mixin(value = EntityEffectHandler.class, remap = false)
public abstract class MixinBalanceShieldTick {
    // the wait, and the same wait taken off the ticks since
    @ModifyConstant(method = "onUpdate", constant = @Constant(intValue = 60), require = 2, allow = 2)
    private static int gunfeel$delay(int ntm) {
        return BalanceKit.shieldOn() ? BalanceKit.shield().delay() : ntm;
    }

    @ModifyConstant(method = "onUpdate", constant = @Constant(floatValue = 0.005F), require = 1, allow = 1)
    private static float gunfeel$rate(float ntm) {
        return BalanceKit.shieldOn() ? BalanceKit.shield().rate() : ntm;
    }
}
