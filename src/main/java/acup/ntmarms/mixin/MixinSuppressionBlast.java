package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.entity.projectile.ProjectileEntity;
import com.hbm.explosion.vanillant.ComposableExplosion;

import acup.ntmarms.NtmBlast;
import acup.ntmarms.SuppressionServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

// Server: an NTM blast (grenades, explosive rounds, rockets, machines, bombs) is told to the players near it, for the
// suppression scale (SuppressionServer); the one who threw or fired it is left out
@Mixin(value = ComposableExplosion.class, remap = false)
public abstract class MixinSuppressionBlast {
    @Inject(method = "explode", at = @At("HEAD"), require = 1)
    //? if >=26 {
    private void ntmarms$suppression(CallbackInfoReturnable<Integer> ci) {
    //?} else {
    /*private void ntmarms$suppression(CallbackInfo ci) {
    *///?}
        ComposableExplosion e = (ComposableExplosion) (Object) this;
        if (!(NtmBlast.level(e) instanceof ServerLevel level) || acup.ntmarms.nuke.WastePass.is(e)) return;
        LivingEntity by = e.getIndirectSourceEntity();
        if (by == null && NtmBlast.source(e) instanceof ProjectileEntity t) by = t.getThrower();
        SuppressionServer.blast(level, NtmBlast.at(e), NtmBlast.size(e), by);
    }
}
