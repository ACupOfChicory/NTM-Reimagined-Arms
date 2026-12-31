package acup.ntmarms.mixin.mc;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.OldNameWorld;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileStorage;

// chunks and their mobs, as they are read of the world's files (OldNameWorld)
@Mixin(RegionFileStorage.class)
public abstract class MixinOldNameRegion {
    @Inject(method = "read", at = @At("RETURN"))
    private void ntmarms$renew(ChunkPos pos, CallbackInfoReturnable<@Nullable CompoundTag> ci) {
        CompoundTag tag = ci.getReturnValue();
        if (tag != null) OldNameWorld.renew(tag);
    }
}
