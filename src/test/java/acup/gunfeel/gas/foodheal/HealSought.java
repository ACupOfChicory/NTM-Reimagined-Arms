package acup.gunfeel.gas.foodheal;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;

/** The mod's way before (FoodHealReplacedTest): the heal looked for inside the hunger's method. */
@Mixin(FoodData.class)
public abstract class HealSought {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"))
    private void gunfeel$fed(ServerPlayer player, float hp, Operation<Void> original) {
        original.call(player, hp);
    }
}
