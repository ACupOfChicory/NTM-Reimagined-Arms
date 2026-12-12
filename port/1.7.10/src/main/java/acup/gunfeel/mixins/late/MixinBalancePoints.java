package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.util.EntityDamageUtil;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.BalanceKit;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// The armour points NTM's own hurt (its guns', of players and mobs) takes off a hit (balance.vanilla0, BalanceKit); the
// game's hurt: MixinArmorPoints and MixinPlayerArmor.
@Mixin(value = EntityDamageUtil.class, remap = false)
public abstract class MixinBalancePoints {
    @ModifyExpressionValue(method = {"applyArmorCalculationsNT", "applyArmorCalculations"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/entity/EntityLivingBase;getTotalArmorValue()I", remap = true), require = 2)
    private static int gunfeel$points(int all, EntityLivingBase living, DamageSource source, float amount) {
        return BalanceKit.points(living, source, all);
    }
}
