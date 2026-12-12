package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.ai.AiTerrain;
import acup.gunfeel.ai.TacticalMap;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;

// A block of a server's level about to change: the mob AI's map and terrain layers told (26.2: MixinAiBlockChange, one
// hook there). 1.7.10's chunk changes a block in one method and its meta alone in another, where doors and gates open.
// What writes past both (straight into a section) is not seen: a map stale there heals when the chunk loads again.
@Mixin(Chunk.class)
public abstract class MixinAiBlockChange {
    @Shadow public World worldObj;
    @Shadow @Final public int xPosition;
    @Shadow @Final public int zPosition;

    @Shadow
    public abstract Block getBlock(int x, int y, int z);

    @Inject(method = "func_150807_a", at = @At("HEAD"))
    private void gunfeel$aiBlockChange(int x, int y, int z, Block block, int meta, CallbackInfoReturnable<Boolean> ci) {
        if (TacticalMap.active || AiTerrain.active) gunfeel$changing(x, y, z, block, meta);
    }

    @Inject(method = "setBlockMetadata", at = @At("HEAD"))
    private void gunfeel$aiMetaChange(int x, int y, int z, int meta, CallbackInfoReturnable<Boolean> ci) {
        if (TacticalMap.active || AiTerrain.active) gunfeel$changing(x, y, z, getBlock(x, y, z), meta);
    }

    private void gunfeel$changing(int x, int y, int z, Block block, int meta) {
        if (!(worldObj instanceof WorldServer server)) return;
        long t0 = TacticalMap.costOn ? System.nanoTime() : 0L;
        int wx = xPosition * 16 + x, wz = zPosition * 16 + z;
        if (TacticalMap.active) TacticalMap.blockChanging(server, wx, y, wz, block, meta);
        if (AiTerrain.active) AiTerrain.blockChanging(server, wx, y, wz);
        if (TacticalMap.costOn) {
            TacticalMap.hookNanos += System.nanoTime() - t0;
            TacticalMap.hookCalls++;
        }
    }
}
