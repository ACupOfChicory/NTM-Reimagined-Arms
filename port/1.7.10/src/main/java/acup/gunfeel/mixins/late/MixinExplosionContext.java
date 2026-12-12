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
import acup.gunfeel.gas.GasStir;
import acup.gunfeel.nuke.WastePass;
import acup.gunfeel.smoke.SmokeHole;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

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
        // the blast blows the gas around it away and punches a hole in the smoke, at twice NTM's size (not the pass that
        // lays a nuke's waste)
        ExplosionVNT e = (ExplosionVNT) (Object) this;
        if (WastePass.is(e) || !(e.world instanceof WorldServer level)) return;
        Vec3 at = Vec3.createVectorHelper(e.posX, e.posY, e.posZ);
        GasStir.blast(level, at, e.size * 2);
        SmokeHole.blast(level, at, e.size * 2);
    }

    @Inject(method = "explode", at = @At("RETURN"))
    private void gunfeel$finish(CallbackInfo ci) {
        ExplosiveDamage.exit();
        if (entityProcessor instanceof ExplosiveDamage.Processor holder) ExplosiveDamage.finish(holder.gunfeel$blast());
    }
}
