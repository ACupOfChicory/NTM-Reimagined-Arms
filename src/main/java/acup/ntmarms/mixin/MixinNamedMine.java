package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.hbm.blocks.bomb.LandmineBlock;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import acup.ntmarms.HurtDoor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;

// Server: a mine's blast names nobody; what it hurts is hurt by the mine (HurtDoor)
@Mixin(value = LandmineBlock.class, remap = false)
public abstract class MixinNamedMine {
    //? if >=26 {
    @WrapOperation(method = "trigger", at = @At(value = "INVOKE",
    //?} else {
    /*@WrapOperation(method = "explode", at = @At(value = "INVOKE",
    *///?}
            target = "Lcom/hbm/blocks/bomb/LandmineBlock;explodeVariant(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"), require = 1)
    private void ntmarms$named(LandmineBlock mine, Level level, BlockPos pos, Operation<Void> original) {
        HurtDoor.goesOff(BuiltInRegistries.BLOCK.getKey(mine).getPath(), () -> original.call(mine, level, pos));
    }
}
