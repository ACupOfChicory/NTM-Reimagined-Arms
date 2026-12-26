package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import acup.gunfeel.HurtDoor;
import net.minecraft.world.entity.player.Player;

// The armour's wear by the damage that came, a quarter of it off every piece: not of a hurt of the one door, whose armour
// wears by the health lost (SuitWear). Called off here, before LivingEntity.doHurtEquipment, where NTM drains a suit instead
@Mixin(Player.class)
public abstract class MixinHurtDoorWear {
    @Inject(method = {"hurtArmor", "hurtHelmet"}, at = @At("HEAD"), cancellable = true)
    private void gunfeel$byHealth(CallbackInfo ci) {
        if (HurtDoor.marked((Player) (Object) this)) ci.cancel();
    }
}
