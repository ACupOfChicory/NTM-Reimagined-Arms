package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Timer;

/** The game's timer: how far into the tick the frame is, in a packet's handler too (Tracers). */
@Mixin(Minecraft.class)
public interface MinecraftTimerAccess {
    @Accessor("timer")
    Timer gunfeel$timer();
}
