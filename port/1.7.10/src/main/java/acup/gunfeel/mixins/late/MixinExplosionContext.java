package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.explosion.vanillant.interfaces.IEntityProcessor;

import acup.gunfeel.ExplosiveDamage;

/** A bullet's blast bound to the bullet whose impact set it off (ExplosiveDamage; 26.2: MixinExplosionContext). */
@Mixin(value = ExplosionVNT.class, remap = false)
public abstract class MixinExplosionContext {
    @Shadow private IEntityProcessor entityProcessor;

    @Inject(method = "setEntityProcessor", at = @At("HEAD"))
    private void gunfeel$bind(IEntityProcessor processor, CallbackInfoReturnable<ExplosionVNT> ci) {
        if (processor instanceof ExplosiveDamage.Processor holder) holder.gunfeel$bind((ExplosionVNT) (Object) this);
    }

    @Inject(method = "explode", at = @At("HEAD"))
    private void gunfeel$enter(CallbackInfo ci) {
        ExplosiveDamage.enter();
        // alpha's, with the gas and the smoke: the blast blows the gas around it away and punches a hole in the smoke
        // (26.2: GasStir.blast and SmokeHole.blast, at twice NTM's size, not in WastePass)
    }

    @Inject(method = "explode", at = @At("RETURN"))
    private void gunfeel$finish(CallbackInfo ci) {
        ExplosiveDamage.exit();
        if (entityProcessor instanceof ExplosiveDamage.Processor holder) ExplosiveDamage.finish(holder.gunfeel$blast());
    }
}
