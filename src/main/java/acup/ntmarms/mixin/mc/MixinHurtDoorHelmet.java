package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.entity.LivingEntity;

// a helmet takes a quarter off what falls on the head: not off a hurt of the one door, whose rule has counted it
@Mixin(LivingEntity.class)
public abstract class MixinHurtDoorHelmet {
    //? if >=26 {
    @ModifyExpressionValue(method = "hurtServer", at = @At(value = "CONSTANT", args = "floatValue=0.75F"))
    //?} else {
    /*@ModifyExpressionValue(method = "hurt", at = @At(value = "CONSTANT", args = "floatValue=0.75F"))
    *///?}
    private float ntmarms$helmet(float share) {
        return HurtDoor.marked((LivingEntity) (Object) this) ? 1F : share;
    }
}
