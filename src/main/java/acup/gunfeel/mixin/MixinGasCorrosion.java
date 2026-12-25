package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.handler.resistance.DamageResistanceHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.gas.GasModel;
import acup.gunfeel.gas.GasServer;
import net.minecraft.world.entity.LivingEntity;

// The GL-54's acid: the threshold and the percentage of the armour NTM adds up (DT and DR) go down by the corrosion K the
// acid has put on the wearer, (1 - K) of them are left. The armour itself is not touched.
@Mixin(value = DamageResistanceHandler.class, remap = false)
public abstract class MixinGasCorrosion {
    // each place NTM reads the worn set's sum: the early check, the damage, and what it shows
    @ModifyExpressionValue(method = {"refuses", "reduce", "protection"}, at = {
            @At(value = "INVOKE", target = "Lcom/hbm/handler/resistance/DamageResistanceHandler;threshold(J)F"),
            @At(value = "INVOKE", target = "Lcom/hbm/handler/resistance/DamageResistanceHandler;resistance(J)F")}, require = 6)
    private static float gunfeel$corrode(float value, @Local(argsOnly = true) LivingEntity entity) {
        float k = GasServer.corrosion(entity);
        return k <= 0F ? value : GasModel.corrode(value, k);
    }
}
