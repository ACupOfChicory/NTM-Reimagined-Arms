package acup.gunfeel.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.gunfeel.AimReturns;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

// A gun taken in the hand with the aim key held aims (AimReturn), once NTM has drawn it
@Mixin(value = GunBaseNTItem.class, remap = false)
public abstract class MixinAimReturn {
    @Inject(method = "inventoryTick", at = @At("TAIL"))
    private void gunfeel$aimAgain(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot, CallbackInfo ci) {
        if (slot == EquipmentSlot.MAINHAND && entity instanceof ServerPlayer player)
            AimReturns.ticked(player, (GunBaseNTItem) (Object) this, stack);
    }
}
