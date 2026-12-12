package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.Tessellator;

/** What a model left on the Tessellator when it threw on the arm, to drop it (ArmLayers.undo). */
@Mixin(Tessellator.class)
public interface TessellatorAccess {
    @Accessor("isDrawing")
    boolean gunfeel$drawing();

    @Accessor("isDrawing")
    void gunfeel$setDrawing(boolean drawing);

    @Invoker("reset")
    void gunfeel$reset();
}
