package acup.gunfeel.mixins.early;

// The vertices the Tessellator holds, read instead of drawn (DrawCapture, BlockModels).

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.renderer.Tessellator;

@Mixin(Tessellator.class)
public interface TessellatorAccess {
    @Accessor("rawBuffer")
    int[] gunfeel$rawBuffer();

    @Accessor("rawBufferIndex")
    int gunfeel$rawBufferIndex();

    @Accessor("vertexCount")
    int gunfeel$vertexCount();

    @Accessor("drawMode")
    int gunfeel$drawMode();

    @Accessor("hasTexture")
    boolean gunfeel$hasTexture();

    @Accessor("hasColor")
    boolean gunfeel$hasColor();

    @Accessor("isDrawing")
    boolean gunfeel$isDrawing();

    @Accessor("isDrawing")
    void gunfeel$setDrawing(boolean drawing);

    @Invoker("reset")
    void gunfeel$reset();
}
