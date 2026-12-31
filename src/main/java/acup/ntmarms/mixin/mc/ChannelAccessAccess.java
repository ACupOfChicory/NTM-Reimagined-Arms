package acup.ntmarms.mixin.mc;

import java.util.Set;
import java.util.concurrent.Executor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.audio.Library;

import net.minecraft.client.sounds.ChannelAccess;

// the sound thread's queue, the library and the live handles (SoundNoWait)
@Mixin(ChannelAccess.class)
public interface ChannelAccessAccess {
    @Accessor("executor")
    Executor ntmarms$executor();

    @Accessor("library")
    Library ntmarms$library();

    @Accessor("channels")
    Set<ChannelAccess.ChannelHandle> ntmarms$channels();
}
