package acup.ntmarms.mixin.mc;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.ntmarms.KeptParts;

// 26.2: a vertex builder that leaves room for parts of models the card writes (KeptParts). Before Iris (1000): see below
@Mixin(value = BufferBuilder.class, priority = 900)
public abstract class MixinKeptBuilder implements KeptParts.Buffer {
    @Shadow @Final private ByteBufferBuilder buffer;
    @Shadow @Final private VertexFormat format;
    @Shadow @Final private int vertexSize;
    @Shadow private int vertices;

    @Unique private boolean ntmarms$staged, ntmarms$after;
    @Unique private KeptParts.@Nullable Taken ntmarms$taken;

    @Shadow
    private void ensureBuilding() {
    }

    @Shadow
    private void endLastVertex() {
    }

    @Override
    public void ntmarms$staged() {
        ntmarms$staged = true;
    }

    @Override
    public KeptParts.@Nullable Taken ntmarms$taken() {
        return ntmarms$taken;
    }

    @Override
    public boolean ntmarms$part(float[] src, int stride, int count, PoseStack.Pose pose, int color, int overlay, int light,
            float uScale, float vScale, float uOff, float vOff) {
        if (!ntmarms$staged || !KeptParts.takes(format) || vertices % 4 != 0 || vertices + count > 0xFFFFFF) return false;
        ensureBuilding();
        endLastVertex();
        ntmarms$after = true;
        var taken = KeptParts.take(ntmarms$taken, vertices, src, stride, count, pose, color, overlay, light, uScale, vScale, uOff, vOff);
        if (taken == null) return false;
        ntmarms$taken = taken;
        buffer.reserve(count * vertexSize);
        vertices += count;
        return true;
    }

    // the last vertex was ended before a part, and a part begins none: Iris, which gathers the last four here for their tangent, is not to count one
    @Inject(method = "endLastVertex", at = @At("HEAD"), cancellable = true)
    private void ntmarms$noVertex(CallbackInfo ci) {
        if (!ntmarms$after) return;
        ntmarms$after = false;
        ci.cancel();
    }
}
