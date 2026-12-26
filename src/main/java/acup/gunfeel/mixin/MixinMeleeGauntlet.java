package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.items.armor.ModTwoKickItem;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.MeleeHits;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

// The Ballistic Gauntlet's shell: its pellets know the punch they come from (MixinMeleePellet)
@Mixin(value = ModTwoKickItem.class, remap = false)
public abstract class MixinMeleeGauntlet {
    @WrapOperation(method = "onPunch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private static boolean gunfeel$fired(ServerLevel level, Entity bullet, Operation<Boolean> add, @Local(argsOnly = true) Player puncher) {
        MeleeHits.fired(puncher, bullet);
        return add.call(level, bullet);
    }
}
