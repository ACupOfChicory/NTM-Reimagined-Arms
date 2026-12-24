package acup.gunfeel.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.gunfeel.ai.AiGunClock;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

// Server: the gun in an AI mob's hand is ticked by the mod in 1.21.1 (AiGunClock); ticked by anything else too, it would
// fire and reload twice as fast.
@Mixin(value = ItemGunBaseNT.class, remap = false)
public abstract class MixinAiGunClock {
    @WrapMethod(method = "inventoryTick")
    private void gunfeel$onceATick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot, Operation<Void> original) {
        if (slot != EquipmentSlot.MAINHAND || AiGunClock.due(entity)) original.call(stack, level, entity, slot);
    }
}
