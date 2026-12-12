package acup.gunfeel.mixins.early;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceKit;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.DamageSource;
import net.minecraftforge.common.ISpecialArmor.ArmorProperties;

// The armour a player meets the game's hurt with is Forge's (balance.vanilla0, BalanceKit): each piece's share is added
// up first and then wears the piece down. A combat set's is left out of the sum alone on a hit of the formula.
@Mixin(value = ArmorProperties.class, remap = false)
public abstract class MixinPlayerArmor {
    @WrapOperation(method = "ApplyArmor", at = @At(value = "FIELD", target = "Lnet/minecraftforge/common/ISpecialArmor$ArmorProperties;AbsorbRatio:D",
            opcode = Opcodes.GETFIELD, ordinal = 0), require = 1)
    private static double gunfeel$share(ArmorProperties piece, Operation<Double> original, EntityLivingBase entity, ItemStack[] inventory, DamageSource source, double damage) {
        return BalanceKit.skips(entity, source, inventory[piece.Slot], piece.Slot) ? 0D : original.call(piece);
    }
}
