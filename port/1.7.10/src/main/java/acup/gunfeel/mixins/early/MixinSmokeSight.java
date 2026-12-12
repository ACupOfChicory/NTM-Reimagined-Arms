package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.smoke.SmokeSight;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;

// a mob's line of sight ends in thick smoke (acup.gunfeel.smoke.SmokeSight, behind a server key); the AI's own ray:
// EntityBodyControl.sees
@Mixin(EntityLivingBase.class)
public abstract class MixinSmokeSight {
    @ModifyReturnValue(method = "canEntityBeSeen", at = @At("RETURN"), require = 1)
    private boolean gunfeel$smoke(boolean seen, Entity target) {
        return seen && !SmokeSight.hides((EntityLivingBase) (Object) this, target, target.posY + target.getEyeHeight());
    }
}
