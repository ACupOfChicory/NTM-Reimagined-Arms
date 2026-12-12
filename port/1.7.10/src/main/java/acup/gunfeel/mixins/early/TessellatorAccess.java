package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.Tessellator;

/**
 * What is in the Tessellator, to read a block's faces back and to drop them undrawn (BlockQuads), or to drop what a model
 * left on it when it threw on the arm (ArmLayers.undo).
 */
@Mixin(Tessellator.class)
public interface TessellatorAccess {
    @Accessor("rawBuffer")
    int[] gunfeel$raw();

    @Accessor("vertexCount")
    int gunfeel$vertices();

    @Accessor("rawBufferIndex")
    int gunfeel$index();

    @Accessor("drawMode")
    int gunfeel$mode();

    @Accessor("hasTexture")
    boolean gunfeel$hasTexture();

    @Accessor("hasColor")
    boolean gunfeel$hasColor();

    @Accessor("isDrawing")
    boolean gunfeel$drawing();

    @Accessor("isDrawing")
    void gunfeel$setDrawing(boolean drawing);

    @Accessor("xOffset")
    double gunfeel$x();

    @Accessor("yOffset")
    double gunfeel$y();

    @Accessor("zOffset")
    double gunfeel$z();

    @Invoker("reset")
    void gunfeel$reset();
}
