package acup.ntmarms.mixin.mc;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.OldNameWorld;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.storage.PrimaryLevelData;

// the player of a world of one's own, kept in its level.dat (OldNameWorld)
@Mixin(PrimaryLevelData.class)
public abstract class MixinOldNameLevel {
    @Inject(method = "getLoadedPlayerTag", at = @At("RETURN"))
    private void ntmarms$renew(CallbackInfoReturnable<@Nullable CompoundTag> ci) {
        CompoundTag tag = ci.getReturnValue();
        if (tag != null) OldNameWorld.renew(tag);
    }
}
