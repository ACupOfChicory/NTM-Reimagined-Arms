package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;

import acup.gunfeel.HealthCap;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;

// The most a player's hearts, shield and yellow hearts add together (HealFight). Held within the count itself: a modifier
// taking the excess away would, in the tick the hearts are taken off, leave the player with less than their own health.
@Mixin(AttributeInstance.class)
public abstract class MixinHealthCap implements HealthCap {
    @Unique
    private double gunfeel$most = Double.NaN;

    @Shadow
    protected abstract void setDirty();

    @Override
    public void gunfeel$cap(double most) {
        if (Double.compare(most, gunfeel$most) == 0) return;
        gunfeel$most = most;
        setDirty();
    }

    // the first loop is the added points', the other two are shares; a loss (NTM's trigamma) is no bonus and stays whole
    @WrapOperation(method = "calculateValue", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ai/attributes/AttributeModifier;amount()D", ordinal = 0), require = 1)
    private double gunfeel$added(AttributeModifier modifier, Operation<Double> original, @Share("added") LocalDoubleRef added) {
        double amount = original.call(modifier);
        if (Double.isNaN(gunfeel$most) || !(amount > 0)) return amount;
        double before = added.get();
        added.set(before + amount);
        return HealthCap.eased(before + amount, gunfeel$most) - HealthCap.eased(before, gunfeel$most);
    }
}
