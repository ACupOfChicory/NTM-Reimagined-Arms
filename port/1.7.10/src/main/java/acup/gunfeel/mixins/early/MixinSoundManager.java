package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.llamalad7.mixinextras.sugar.Local;

import acup.gunfeel.GunSound;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundManager;

// the distance and the category of the mod's sounds, which 1.7.10's sounds.json and ISound have no place for (GunSounds)
@Mixin(SoundManager.class)
public abstract class MixinSoundManager {
    // paulscode's own methods: no names of the game's to map
    @ModifyArg(method = "playSound", index = 9, at = @At(value = "INVOKE", remap = false,
            target = "newSource(ZLjava/lang/String;Ljava/net/URL;Ljava/lang/String;ZFFFIF)V"))
    private float gunfeel$distance(float game, @Local(argsOnly = true) ISound sound) {
        return GunSound.fadesOver(sound, game);
    }

    @ModifyArg(method = "playSound", index = 9, at = @At(value = "INVOKE", remap = false,
            target = "newStreamingSource(ZLjava/lang/String;Ljava/net/URL;Ljava/lang/String;ZFFFIF)V"))
    private float gunfeel$streamDistance(float game, @Local(argsOnly = true) ISound sound) {
        return GunSound.fadesOver(sound, game);
    }

    // asked on starting, on every tick of a moving sound and when a slider moves
    @ModifyVariable(method = "getNormalizedVolume", at = @At("HEAD"), argsOnly = true)
    private SoundCategory gunfeel$category(SoundCategory file, @Local(argsOnly = true) ISound sound) {
        return GunSound.heardBy(sound, file);
    }
}
