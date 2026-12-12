package acup.gunfeel.mixins.early;

import java.util.Random;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.audio.SoundEventAccessorComposite;

/** The generator a sound event picks its track with: copies of one sound play the same track (BulletFx). */
@Mixin(SoundEventAccessorComposite.class)
public interface SoundEventAccess {
    @Accessor("rnd")
    Random gunfeel$random();
}
