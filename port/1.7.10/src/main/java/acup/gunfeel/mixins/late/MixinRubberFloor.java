package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.util.EntityDamageUtil;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.ammo.RubberServer;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// Server: a rubber slug takes no one below RubberRule.FLOOR (RubberServer.floor). NTM hurts with its guns by a routine of
// its own: here its damage after armour, potions and absorption, as it is about to come off the health (26.2: the
// damage event's last listener)
@Mixin(value = EntityDamageUtil.class, remap = false)
public abstract class MixinRubberFloor {
    @ModifyExpressionValue(method = "damageEntityNT", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"), require = 1)
    private static float gunfeel$floor(float damage, EntityLivingBase living, DamageSource source, float amount) {
        return RubberServer.floor(living, damage);
    }
}
