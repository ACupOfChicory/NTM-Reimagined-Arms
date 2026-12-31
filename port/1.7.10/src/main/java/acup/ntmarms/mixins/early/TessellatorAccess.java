package acup.ntmarms.mixins.early;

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
    int[] ntmarms$raw();

    @Accessor("vertexCount")
    int ntmarms$vertices();

    @Accessor("rawBufferIndex")
    int ntmarms$index();

    @Accessor("drawMode")
    int ntmarms$mode();

    @Accessor("hasTexture")
    boolean ntmarms$hasTexture();

    @Accessor("hasColor")
    boolean ntmarms$hasColor();

    @Accessor("isDrawing")
    boolean ntmarms$drawing();

    @Accessor("isDrawing")
    void ntmarms$setDrawing(boolean drawing);

    @Accessor("xOffset")
    double ntmarms$x();

    @Accessor("yOffset")
    double ntmarms$y();

    @Accessor("zOffset")
    double ntmarms$z();

    @Invoker("reset")
    void ntmarms$reset();
}
