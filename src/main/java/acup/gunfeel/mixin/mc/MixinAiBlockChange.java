package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.ai.BlockWatch;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

// Every block a loaded chunk changes, most of NTM's explosions included (BlockWatch); its nukes write past the chunk
// (MixinCarvedBlock).
@Mixin(LevelChunk.class)
public abstract class MixinAiBlockChange {
    @Shadow @Final private Level level;

    //? if >=26 {
    @Inject(method = "setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("HEAD"))
    private void gunfeel$aiBlockChange(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> ci) {
    //?} else {
    /*// 1.21.1's chunk takes whether the block is moved (a piston's), not the update flags
    @Inject(method = "setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("HEAD"))
    private void gunfeel$aiBlockChange(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> ci) {
    *///?}
        BlockWatch.changing(level, pos, BlockWatch.fire() ? ((LevelChunk) (Object) this).getBlockState(pos) : null, state);
    }
}
