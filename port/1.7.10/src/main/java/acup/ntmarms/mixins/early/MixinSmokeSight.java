package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.ntmarms.smoke.SmokeSight;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

// a mob's line of sight ends in thick smoke (acup.ntmarms.smoke.SmokeSight, behind a server key); the AI's own ray:
// EntityBodyControl.sees
@Mixin(EntityLivingBase.class)
public abstract class MixinSmokeSight {
    @ModifyReturnValue(method = "canEntityBeSeen", at = @At("RETURN"), require = 1)
    private boolean ntmarms$smoke(boolean seen, Entity target) {
        return seen && !SmokeSight.hides((EntityLivingBase) (Object) this, target, target.posY + target.getEyeHeight());
    }
}
