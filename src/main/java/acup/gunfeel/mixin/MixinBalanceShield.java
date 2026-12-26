package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.hbm.extprop.PlayerState;
import com.hbm.handler.ArmorModHandler;
import com.hbm.items.armor.ModShieldItem;

import acup.gunfeel.BalanceKit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

// The balance's shield (BalanceKit): the most shield a player has is the balance's count of NTM's flasks and mod,
// under the balance's cap. NTM keeps its own count of flasks; the key off gives NTM's numbers back.
@Mixin(value = PlayerState.class, remap = false)
public abstract class MixinBalanceShield {
    @Shadow
    public float maxShield;

    //? if >=26 {
    @Inject(method = "shieldCapacity", at = @At("RETURN"), cancellable = true)
    //?} else {
    /*@Inject(method = "getEffectiveMaxShield", at = @At("RETURN"), cancellable = true)
    *///?}
    private void gunfeel$max(Player player, CallbackInfoReturnable<Float> cir) {
        if (!BalanceKit.shieldOn()) return;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        float mod = !chest.isEmpty() && ArmorModHandler.modItem(chest, 6) instanceof ModShieldItem shield ? shield.shield : 0F;
        float most = BalanceKit.maxShield(maxShield, mod, BalanceKit.shield());
        //? if >=26 {
        most = acup.gunfeel.HealFight.shield(player, most);
        //?}
        cir.setReturnValue(most);
    }
}
