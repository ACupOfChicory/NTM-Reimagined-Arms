package acup.gunfeel.mixins.late;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ArmorFSB;
import com.hbm.items.ModItems;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.ArmorAbilities;
import net.minecraft.item.Item;

// Client: the dashes in a piece's tooltip are the ones the set gives (MixinArmorDashes). NTM's tooltip names the
// effects without their levels, so there is nothing to change in those.
@Mixin(value = ArmorFSB.class, remap = false)
public abstract class MixinArmorDashTip {
    @ModifyExpressionValue(method = "addInformation", at = @At(value = "FIELD", target = "Lcom/hbm/items/armor/ArmorFSB;dashCount:I", opcode = Opcodes.GETFIELD),
            require = 2, remap = true)
    private int gunfeel$dashes(int ntm) {
        Item self = (Item) (Object) this;
        // only bismuth's are cut; the set is known by its chestplate, this may be any piece of it
        return self == ModItems.bismuth_helmet || self == ModItems.bismuth_plate || self == ModItems.bismuth_legs || self == ModItems.bismuth_boots
                ? ArmorAbilities.dashes(ModItems.bismuth_plate, ntm) : ntm;
    }
}
