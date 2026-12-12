package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.hbm.util.DamageResistanceHandler;
import com.hbm.util.EntityDamageUtil;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

// NTM 1.7.10 keeps the piercing of the hit under way in two static fields and clears them when the hit is over (26.2 keeps
// them on the creature). A hit made inside another one's events left the outer hit without its piercing: it is put back.
// The server's hits alone: in a single player's game the client's thread shares the fields.
@Mixin(value = EntityDamageUtil.class, remap = false)
public abstract class MixinNestedPierce {
    @Unique private static int gunfeel$depth;

    @WrapMethod(method = "attackEntityFromNT(Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/util/DamageSource;FZZDFF)Z", require = 1)
    private static boolean gunfeel$nested(EntityLivingBase living, DamageSource source, float amount, boolean ignoreIFrame, boolean allowSpecialCancel,
            double knockback, float pierceDT, float pierce, Operation<Boolean> original) {
        if (living.worldObj.isRemote) return original.call(living, source, amount, ignoreIFrame, allowSpecialCancel, knockback, pierceDT, pierce);
        float dt = DamageResistanceHandler.currentPDT, dr = DamageResistanceHandler.currentPDR;
        boolean inner = gunfeel$depth++ > 0;
        try {
            return original.call(living, source, amount, ignoreIFrame, allowSpecialCancel, knockback, pierceDT, pierce);
        } finally {
            gunfeel$depth--;
            // also after an exception, where NTM would leave the piercing on for every later hit
            if (inner) DamageResistanceHandler.setup(dt, dr);
            else DamageResistanceHandler.reset();
        }
    }
}
