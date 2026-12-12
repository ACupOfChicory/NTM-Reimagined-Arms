package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityThrowableNT;
import com.hbm.explosion.vanillant.ExplosionVNT;

import acup.gunfeel.SuppressionServer;
import acup.gunfeel.nuke.WastePass;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

/**
 * Server: an NTM blast (grenades, explosive rounds, rockets, machines, bombs) is told to the players near it, for the
 * suppression scale (SuppressionServer); the one who threw or fired it is left out (26.2: MixinSuppressionBlast).
 */
@Mixin(value = ExplosionVNT.class, remap = false)
public abstract class MixinSuppressionBlast {
    @Inject(method = "explode", at = @At("HEAD"))
    private void gunfeel$suppression(CallbackInfo ci) {
        ExplosionVNT e = (ExplosionVNT) (Object) this;
        // (the pass that lays a nuke's waste is no blast of its own)
        if (!(e.world instanceof WorldServer level) || WastePass.is(e)) return;
        EntityLivingBase by = e.compat == null ? null : e.compat.getExplosivePlacedBy();
        if (by == null && e.exploder instanceof EntityThrowableNT t) by = t.getThrower();
        SuppressionServer.blast(level, Vec3.createVectorHelper(e.posX, e.posY, e.posZ), e.size, by);
    }
}
