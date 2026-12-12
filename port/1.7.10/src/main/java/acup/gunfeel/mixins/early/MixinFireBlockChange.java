package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;

import acup.gunfeel.fire.FireBlockWatch;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;

// every block of a level set one by one (the server's own changes; on the client the server's packets, the player's
// own): FireBlockWatch. A whole chunk come at once is not, as on 26.2
@Mixin(Chunk.class)
public abstract class MixinFireBlockChange {
    @Shadow
    public World worldObj;
    @Shadow
    @Final
    public int xPosition, zPosition;

    @Inject(method = "func_150807_a", at = @At("HEAD"))
    private void gunfeel$fireBefore(int x, int y, int z, Block block, int meta, CallbackInfoReturnable<Boolean> cir, @Share("was") LocalRef<double[]> was) {
        was.set(FireBlockWatch.before(worldObj, (xPosition << 4) + x, y, (zPosition << 4) + z));
    }

    @Inject(method = "func_150807_a", at = @At("RETURN"))
    private void gunfeel$fireAfter(int x, int y, int z, Block block, int meta, CallbackInfoReturnable<Boolean> cir, @Share("was") LocalRef<double[]> was) {
        FireBlockWatch.after(worldObj, (xPosition << 4) + x, y, (zPosition << 4) + z, was.get());
    }
}
