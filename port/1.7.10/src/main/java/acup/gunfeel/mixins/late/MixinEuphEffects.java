package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ArmorEuphemium;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.EuphImmunity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;

// Euphemium's window (EuphImmunity): while the wearer is open to hits (the window, the radon gas), the set's
// Regeneration and Resistance 128 are not given, or the window would give nothing. 1.7.10's set gives them on the client
// too, which does not know the window: there they are left to the server, whose packets bring them.
@Mixin(value = ArmorEuphemium.class, remap = false)
public abstract class MixinEuphEffects {
    @WrapOperation(method = "onArmorTick", at = @At(value = "INVOKE", remap = true,
            target = "Lnet/minecraft/entity/player/EntityPlayer;addPotionEffect(Lnet/minecraft/potion/PotionEffect;)V"), require = 4)
    private void gunfeel$effect(EntityPlayer player, PotionEffect effect, Operation<Void> original) {
        int id = effect.getPotionID();
        if ((id == Potion.regeneration.id || id == Potion.resistance.id) && effect.getAmplifier() >= 100) {
            if (player.worldObj.isRemote) {
                if (EuphImmunity.on()) return;
            } else if (EuphImmunity.vulnerable(player)) {
                EuphImmunity.dropEffects(player);
                return;
            }
        }
        original.call(player, effect);
    }
}
