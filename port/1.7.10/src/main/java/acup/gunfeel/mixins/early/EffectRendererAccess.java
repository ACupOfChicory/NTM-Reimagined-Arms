package acup.gunfeel.mixins.early;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.particle.EffectRenderer;

/** The game's particles, by their layer (EntityFX.getFXLayer). */
@Mixin(EffectRenderer.class)
public interface EffectRendererAccess {
    @Accessor("fxLayers")
    List<?>[] gunfeel$layers();
}
