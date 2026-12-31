package acup.ntmarms.mixin.mc;

import acup.ntmarms.OldNameWorld;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// the saved data of the world, the mods' too: a bag's or a backpack's items may be there (OldNameWorld)
//? if >=26 {
@Mixin(net.minecraft.world.level.storage.SavedDataStorage.class)
//?} else {
/*@Mixin(net.minecraft.world.level.storage.DimensionDataStorage.class)
*///?}
public abstract class MixinOldNameData {
    @Inject(method = "readTagFromDisk", at = @At("RETURN"))
    private void ntmarms$renew(CallbackInfoReturnable<CompoundTag> ci) {
        CompoundTag tag = ci.getReturnValue();
        if (tag != null) OldNameWorld.renew(tag);
    }
}
