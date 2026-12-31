package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.blockentity.MachineBlockEntity;
import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;

import acup.ntmarms.TurretWear;
import net.minecraft.core.component.DataComponentGetter;

// a turret dug up hurt is set down as hurt (TurretWear)
@Mixin(value = MachineBlockEntity.class, remap = false)
public abstract class MixinTurretPlaced {
    @Inject(method = "applyImplicitComponents", at = @At("TAIL"), require = 1)
    private void ntmarms$wear(DataComponentGetter components, CallbackInfo ci) {
        if ((Object) this instanceof TurretBaseNTBlockEntity turret) TurretWear.placed(turret, components.get(TurretWear.ITEM.get()));
    }
}
