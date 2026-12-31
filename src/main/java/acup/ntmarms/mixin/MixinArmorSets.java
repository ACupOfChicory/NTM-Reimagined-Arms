package acup.ntmarms.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.resistance.DamageResistanceHandler;
import com.hbm.handler.resistance.DamageResistanceProfile;

import acup.ntmarms.gas.ArmorSets;
import net.minecraft.world.item.Item;

// Which armour is of a set NTM protects as a whole (ArmorSets): NTM's tables tell it to its own package only
@Mixin(value = DamageResistanceHandler.class, remap = false)
public abstract class MixinArmorSets {
    @Inject(method = "init", at = @At("HEAD"))
    private static void ntmarms$forget(CallbackInfo ci) {
        ArmorSets.clear();
    }

    @Inject(method = "registerSet", at = @At("HEAD"))
    private static void ntmarms$note(@Nullable Item head, @Nullable Item chest, @Nullable Item legs, @Nullable Item feet, DamageResistanceProfile profile, CallbackInfo ci) {
        ArmorSets.add(head, chest, legs, feet);
    }
}
