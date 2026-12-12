package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Timer;

// How far the frame is between two ticks (RenderedMesh: a renderer run beside the frame stands as the drawn one).
@Mixin(Minecraft.class)
public interface MinecraftTimerAccess {
    @Accessor("timer")
    Timer gunfeel$timer();
}
