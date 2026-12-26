package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.MobHealth;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;

// The game keeps anybody's health at 1024 at most. A mob with the one balance's part in its health (MobHealth) may have
// more, on the client too: the part comes to it with the attribute. Everybody else's limit is the game's.
@Mixin(AttributeInstance.class)
public abstract class MixinHealthLimit {
    @WrapOperation(method = "calculateValue", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/attributes/Attribute;sanitizeValue(D)D"))
    private double gunfeel$most(Attribute attribute, double value, Operation<Double> original) {
        double limited = original.call(attribute, value);
        return value > limited && MobHealth.unlimited((AttributeInstance) (Object) this) ? value : limited;
    }
}
