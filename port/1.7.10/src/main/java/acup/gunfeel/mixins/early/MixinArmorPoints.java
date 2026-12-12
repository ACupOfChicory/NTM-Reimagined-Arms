package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.BalanceKit;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// The armour points a mob meets the game's hurt with (balance.vanilla0, BalanceKit; 26.2: MixinVanillaBack). A player's
// hurt goes by MixinPlayerArmor, NTM's own by MixinBalancePoints.
@Mixin(EntityLivingBase.class)
public abstract class MixinArmorPoints {
    @ModifyExpressionValue(method = "applyArmorCalculations", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/EntityLivingBase;getTotalArmorValue()I"),
            require = 1)
    private int gunfeel$points(int all, DamageSource source, float amount) {
        return BalanceKit.points((EntityLivingBase) (Object) this, source, all);
    }
}
