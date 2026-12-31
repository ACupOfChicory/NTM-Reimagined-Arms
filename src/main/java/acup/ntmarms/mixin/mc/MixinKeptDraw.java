package acup.ntmarms.mixin.mc;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.vertex.VertexSorting;

import acup.ntmarms.KeptParts;
import net.minecraft.client.renderer.StagedVertexBuffer;

@Mixin(StagedVertexBuffer.Draw.class)
public abstract class MixinKeptDraw implements KeptParts.Draw {
    @Shadow @Final private PrimitiveTopology primitiveTopology;
    @Shadow @Final private @Nullable VertexSorting quadSorting;
    @Shadow private int vertexBufferSize;
    @Shadow private int vertexOffset;

    @Override
    public boolean ntmarms$plain() {
        return quadSorting == null && primitiveTopology == PrimitiveTopology.QUADS;
    }

    @Override
    public int ntmarms$size() {
        return vertexBufferSize;
    }

    @Override
    public int ntmarms$offset() {
        return vertexOffset;
    }
}
