package acup.gunfeel.mixins.late;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.main.ModEventHandler;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.gunfeel.EuphImmunity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;

// Euphemium's invulnerability with a pool (EuphImmunity): NTM calls off every attack on a player in the full set (its
// first check); the balance lets the hit through in the window and in the tomb's radon.
@Mixin(value = ModEventHandler.class, remap = false)
public abstract class MixinEuphImmunity {
    @ModifyExpressionValue(method = "onEntityAttacked", at = @At(value = "INVOKE",
            target = "Lcom/hbm/util/ArmorUtil;checkArmor(Lnet/minecraft/entity/EntityLivingBase;[Lnet/minecraft/item/Item;)Z"), require = 1)
    private boolean gunfeel$euphemium(boolean worn, LivingAttackEvent event) {
        return worn && EuphImmunity.absorbs((EntityPlayer) event.entityLiving, event.source, event.ammount);
    }
}
