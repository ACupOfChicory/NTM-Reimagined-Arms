package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ArmorDNT;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.BalanceArmor;
import net.minecraft.entity.player.EntityPlayer;

// DNS without its invulnerability (balance.immune.dns.mode): NTM calls off every hit but a blast on a full DNS set
// (handleAttack) and takes blasts down to 0.001 (handleHurt); the balance's DNS takes its hits by its rating like the
// rest of the ladder. Only the checks of these two methods: the set's sprint, jetpack and the rest stay.
@Mixin(value = ArmorDNT.class, remap = false)
public abstract class MixinBalanceDns {
    @WrapOperation(method = {"handleAttack", "handleHurt"}, at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/armor/ArmorFSB;hasFSBArmor(Lnet/minecraft/entity/player/EntityPlayer;)Z"), require = 2)
    private boolean gunfeel$dns(EntityPlayer player, Operation<Boolean> original) {
        return !BalanceArmor.dnsFormula() && original.call(player);
    }
}
