package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.tileentity.turret.TileEntityTurretBaseNT;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BeamServer;
import acup.gunfeel.BeamTurrets;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** A beam turret (Tauon, Maxwell) sees its target where its beam gets to it by the bullet rules (26.2: MixinBeamTurretSight). */
@Mixin(value = TileEntityTurretBaseNT.class, remap = false)
public abstract class MixinBeamTurretSight {
    // NTM looks from the target's middle to the pivot
    @WrapOperation(method = "entityInLOS", at = @At(value = "INVOKE",
            target = "Lcom/hbm/lib/Library;isObstructedOpaque(Lnet/minecraft/world/World;DDDDDD)Z"))
    private boolean gunfeel$sight(World level, double x, double y, double z, double px, double py, double pz, Operation<Boolean> original) {
        TileEntityTurretBaseNT self = (TileEntityTurretBaseNT) (Object) this;
        if (!BeamTurrets.beam(self) || level.isRemote || !BeamServer.on()) return original.call(level, x, y, z, px, py, pz);
        float damage = self instanceof TurretMaxwellAccess m ? BeamTurrets.damage(self, m.gunfeel$red(), m.gunfeel$black())
                : BeamTurrets.damage(self, 0, 0);
        return BeamTurrets.blocked(self, Vec3.createVectorHelper(x, y, z), Vec3.createVectorHelper(px, py, pz), damage);
    }
}
