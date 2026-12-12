package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.tileentity.turret.TileEntityTurretBaseNT;
import com.hbm.tileentity.turret.TileEntityTurretFritz;

import acup.gunfeel.ammo.FlamerArc;
import acup.gunfeel.ammo.FlamerGravity;
import net.minecraft.util.Vec3;

// Server: the Fritz turret's flame falls (FlamerGravity), so it lifts its barrel for the arc to end on the target. NTM's
// alignTurret turns it straight at the target (turnTowards); the yaw stays NTM's, the target too (no lead, as NTM's)
@Mixin(value = TileEntityTurretBaseNT.class, remap = false)
public abstract class MixinFritzArc {
    @Shadow
    public Vec3 tPos;

    @Inject(method = "alignTurret", at = @At("HEAD"), cancellable = true, require = 1)
    private void gunfeel$arc(CallbackInfo ci) {
        TileEntityTurretBaseNT self = (TileEntityTurretBaseNT) (Object) this;
        if (!(self instanceof TileEntityTurretFritz) || tPos == null || !FlamerGravity.fritz()) return;
        Vec3 from = self.getTurretPos();
        double x = tPos.xCoord - from.xCoord, y = tPos.yCoord - from.yCoord, z = tPos.zCoord - from.zCoord;
        double pitch = FlamerArc.pitch(Math.sqrt(x * x + z * z), y, FlamerArc.SPEED, FlamerArc.FALL, self.getBarrelLength());
        if (!Double.isFinite(pitch)) return;
        self.turnTowardsAngle(pitch, -Math.atan2(x, z));
        ci.cancel();
    }
}
