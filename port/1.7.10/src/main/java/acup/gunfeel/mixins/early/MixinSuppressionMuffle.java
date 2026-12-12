package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import acup.gunfeel.Suppression;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.audio.SoundPoolEntry;

/**
 * Under suppression the sounds go quieter (Suppression.volume): as a sound starts, and for those already playing
 * whenever the game works their volume out again (a moving sound each tick, all of them when Suppression asks). 1.7.10
 * has one method for all of it.
 */
@Mixin(SoundManager.class)
public abstract class MixinSuppressionMuffle {
    @Inject(method = "getNormalizedVolume", at = @At("RETURN"), cancellable = true)
    private void gunfeel$muffle(ISound sound, SoundPoolEntry entry, SoundCategory category, CallbackInfoReturnable<Float> cir) {
        float k = Suppression.volume(sound, category);
        if (k < 1F) cir.setReturnValue(cir.getReturnValueF() * k);
    }
}
