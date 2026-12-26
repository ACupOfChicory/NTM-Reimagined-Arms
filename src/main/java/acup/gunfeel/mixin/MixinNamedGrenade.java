package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.entity.grenade.GrenadeUniversalEntity;
import com.hbm.items.weapon.grenade.GrenadeExtraItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.HurtDoor;
import acup.gunfeel.NtmApi;

// Server: a hand grenade's blast, its bomblets, its wave and its sleeve's fragments are the grenade's (HurtDoor)
@Mixin(value = GrenadeUniversalEntity.class, remap = false)
public abstract class MixinNamedGrenade {
    @WrapOperation(method = "explode", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/grenade/GrenadeFillingItem;explode(Lcom/hbm/entity/grenade/GrenadeUniversalEntity;)V"), require = 1)
    private void gunfeel$filling(GrenadeUniversalEntity grenade, Operation<Void> original) {
        String filling = NtmApi.filling(grenade);
        HurtDoor.grenade(filling, grenade.getExtra() == GrenadeExtraItem.EnumGrenadeExtra.FRAG_SLEEVE, grenade.getOwner(), () -> original.call(grenade));
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE",
            target = "Lcom/hbm/items/weapon/grenade/GrenadeExtraItem;onExplode(Lcom/hbm/entity/grenade/GrenadeUniversalEntity;)V"), require = 1)
    private void gunfeel$sleeve(GrenadeUniversalEntity grenade, Operation<Void> original) {
        if (grenade.getExtra() == GrenadeExtraItem.EnumGrenadeExtra.FRAG_SLEEVE) HurtDoor.sleeve(grenade.getOwner(), () -> original.call(grenade));
        else original.call(grenade);
    }
}
