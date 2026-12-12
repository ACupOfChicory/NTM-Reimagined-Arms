package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.entity.projectile.EntityChemical;

import acup.gunfeel.gas.ChemClouds;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.ForgeDirection;

// Server: a chemical thrower's gas blob that goes (its age up, or into a block) leaves its gas to ChemClouds, which lets
// it out as a cloud with the rest of its stream. The blob's own work while it flies is NTM's.
@Mixin(value = EntityChemical.class, remap = false)
public abstract class MixinChemthrowerCloud {
    @Inject(method = "onUpdate", remap = true, at = @At(value = "INVOKE", remap = true, target = "Lcom/hbm/entity/projectile/EntityChemical;setDead()V"))
    private void gunfeel$aged(CallbackInfo ci) {
        ChemClouds.blobEnded((EntityChemical) (Object) this, null);
    }

    @Inject(method = "onImpact", at = @At(value = "INVOKE", remap = true, target = "Lcom/hbm/entity/projectile/EntityChemical;setDead()V"))
    private void gunfeel$hit(MovingObjectPosition hit, CallbackInfo ci) {
        Vec3 at = hit.hitVec;
        // out of the face it hit, so a blob in a wall leaves its gas in the room and not in the stone
        if (at != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK) {
            ForgeDirection f = ForgeDirection.getOrientation(hit.sideHit);
            at = at.addVector(f.offsetX * 0.1, f.offsetY * 0.1, f.offsetZ * 0.1);
        }
        ChemClouds.blobEnded((EntityChemical) (Object) this, at);
    }
}
