package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.util.ChunkUtil;

import acup.gunfeel.ai.BlockWatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

// NTM's nukes (MK5, Fleija, the Tom) and the fallout write blocks straight into a chunk's sections, some on threads of
// their own, and tell each block removed here afterwards, on the server thread: the block is the new one already.
@Mixin(value = ChunkUtil.class, remap = false)
public abstract class MixinCarvedBlock {
    @Inject(method = "dispatchRemovalHook", at = @At("HEAD"))
    private static void gunfeel$carved(ServerLevel level, BlockPos pos, BlockState was, BlockState now, CallbackInfo ci) {
        BlockWatch.changing(level, pos, was, now);
    }
}
