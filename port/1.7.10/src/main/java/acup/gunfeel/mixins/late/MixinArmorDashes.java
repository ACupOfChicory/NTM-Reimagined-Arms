package acup.gunfeel.mixins.late;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.handler.EntityEffectHandler;
import com.hbm.items.armor.ArmorFSB;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.ArmorAbilities;

// The dashes a full set gives, cut to its tier (ArmorAbilities), where NTM counts them (both sides). An armour mod's
// dashes come on top, as in NTM.
@Mixin(value = EntityEffectHandler.class, remap = false)
public abstract class MixinArmorDashes {
    @WrapOperation(method = "handleDashing", at = @At(value = "FIELD", target = "Lcom/hbm/items/armor/ArmorFSB;dashCount:I", opcode = Opcodes.GETFIELD), require = 1)
    private static int gunfeel$dashes(ArmorFSB chest, Operation<Integer> original) {
        return ArmorAbilities.dashes(chest, original.call(chest));
    }
}
