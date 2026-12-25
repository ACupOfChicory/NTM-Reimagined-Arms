package acup.gunfeel.mixin;

import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.gunfeel.KeyShots;
import acup.gunfeel.SprintFire;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

// Server: the sprint time of the player holding the gun, which key NTM is pressing, and a held-back click fired once
// the time is out (sprintFireDelay, see SprintFire)
@Mixin(value = GunBaseNTItem.class, remap = false)
public abstract class MixinSprintFireGun {
    @Inject(method = "handleKeybind(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/Container;Lnet/minecraft/world/item/ItemStack;Lcom/hbm/handler/KeybindType;Z)V",
            at = @At("HEAD"))
    private void gunfeel$pressing(LivingEntity entity, Container inv, ItemStack stack, KeybindType key, boolean down, CallbackInfo ci) {
        SprintFire.pressing(down ? key : null);
    }

    @Inject(method = "handleKeybind(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/Container;Lnet/minecraft/world/item/ItemStack;Lcom/hbm/handler/KeybindType;Z)V",
            at = @At("TAIL"))
    private void gunfeel$pressed(LivingEntity entity, Container inv, ItemStack stack, KeybindType key, boolean down, CallbackInfo ci) {
        SprintFire.pressing(null);
    }

    // the same question as the crawl's (MixinProneFireKeys), asked here too: either system may be off without the other
    @WrapOperation(method = "handleKeybind(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/Container;Lnet/minecraft/world/item/ItemStack;Lcom/hbm/handler/KeybindType;Z)V",
            at = @At(value = "INVOKE", target = "Ljava/util/function/BiConsumer;accept(Ljava/lang/Object;Ljava/lang/Object;)V"))
    private void gunfeel$ownShot(BiConsumer<Object, Object> action, Object stack, Object ctx, Operation<Void> original) {
        if (stack instanceof ItemStack s && ctx instanceof GunBaseNTItem.LambdaContext c && !KeyShots.allows(action, s, c)) return;
        original.call(action, stack, ctx);
    }

    @Inject(method = "inventoryTick", at = @At("HEAD"))
    private void gunfeel$sprintTime(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot, CallbackInfo ci) {
        if (slot == EquipmentSlot.MAINHAND && entity instanceof LivingEntity living) SprintFire.tick(stack, living);
    }

    @Inject(method = "inventoryTick", at = @At("TAIL"))
    private void gunfeel$heldClick(ItemStack stack, ServerLevel level, Entity entity, @Nullable EquipmentSlot slot, CallbackInfo ci) {
        if (slot == EquipmentSlot.MAINHAND && entity instanceof LivingEntity living) SprintFire.retry(stack, living);
    }
}
