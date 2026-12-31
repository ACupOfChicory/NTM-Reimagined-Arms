package acup.ntmarms.mixin.mc;

import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;

import acup.ntmarms.KeptParts;
import net.minecraft.client.renderer.RenderType;

// 1.21.1 only: a buffer that keeps parts of models beside its vertices (KeptParts)
@Mixin(BufferBuilder.class)
public abstract class MixinKeptBuilder implements KeptParts.Buffer {
    @Shadow @Final private ByteBufferBuilder buffer;
    @Shadow @Final private VertexFormat format;
    @Shadow @Final private int vertexSize;
    @Shadow private int vertices;
    @Unique private boolean ntmarms$takes;
    @Unique private KeptParts.@Nullable Taken ntmarms$taken;

    @Override
    public void ntmarms$drawnBy(RenderType type) {
        ntmarms$takes = KeptParts.takes(type);
    }

    @Override
    public boolean ntmarms$takes() {
        return ntmarms$takes;
    }

    @Override
    public boolean ntmarms$part(float[] src, int stride, int count, PoseStack.Pose pose, int color, int overlay, int light,
            float uScale, float vScale, float uOff, float vOff) {
        if (!ntmarms$takes) return false;
        var taken = KeptParts.take(ntmarms$taken, format, src, stride, count, pose, color, overlay, light, uScale, vScale, uOff, vOff);
        if (taken == null) return false;
        if (ntmarms$taken == null) {
            ntmarms$taken = taken;
            taken.first = vertices == 0;
        }
        return true;
    }

    // a buffer of parts alone is not an empty one: a quad of no size in it brings it to where it is drawn
    @Inject(method = "storeMesh", at = @At("HEAD"))
    private void ntmarms$notEmpty(CallbackInfoReturnable<MeshData> cir) {
        if (ntmarms$taken == null || vertices != 0) return;
        ntmarms$taken.alone = true;
        MemoryUtil.memSet(buffer.reserve(4 * vertexSize), 0, 4L * vertexSize);
        vertices = 4;
    }

    @Inject(method = "storeMesh", at = @At("RETURN"))
    private void ntmarms$give(CallbackInfoReturnable<MeshData> cir) {
        if (ntmarms$taken == null) return;
        if (cir.getReturnValue() != null) {
            ((KeptParts.Mesh) (Object) cir.getReturnValue()).ntmarms$parts(ntmarms$taken);
            KeptParts.built(ntmarms$taken);
        }
        ntmarms$taken = null;
    }
}
