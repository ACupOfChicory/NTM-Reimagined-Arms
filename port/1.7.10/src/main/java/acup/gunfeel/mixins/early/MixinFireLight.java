package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import acup.gunfeel.fire.FireBlockLight;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.World;

// The fires' light (FireBlockLight) in the light at a block as the game draws by it (26.2: MixinFireLightCoords and
// MixinFireEntityLight): the world's for mobs, particles and tile entities, the chunk cache's for a chunk's faces
@Mixin({World.class, ChunkCache.class})
public abstract class MixinFireLight {
    @ModifyReturnValue(method = "getLightBrightnessForSkyBlocks", at = @At("RETURN"))
    private int gunfeel$fireLight(int packed, int x, int y, int z, int least) {
        if ((Object) this instanceof World world && !world.isRemote) return packed;
        return FireBlockLight.lit(packed, x, y, z);
    }
}
