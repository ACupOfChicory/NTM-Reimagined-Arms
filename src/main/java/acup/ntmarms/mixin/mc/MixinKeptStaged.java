package acup.ntmarms.mixin.mc;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.ntmarms.KeptParts;
import net.minecraft.client.renderer.StagedVertexBuffer;

// 26.2: the buffer all of a pass' models are in. Its builders take parts, and once it is on the card they are written there
@Mixin(StagedVertexBuffer.class)
public abstract class MixinKeptStaged {
    @Shadow private StagedVertexBuffer.@Nullable Draw lastBuildingDraw;
    @Shadow private @Nullable BufferBuilder lastVertexBuilder;
    @Shadow private @Nullable GpuBuffer currentVertexBuffer;

    @Unique private final List<KeptParts.Taken> ntmarms$parts = new ArrayList<>();

    @Inject(method = "getVertexBuilder", at = @At("RETURN"))
    private void ntmarms$takes(StagedVertexBuffer.Draw draw, CallbackInfoReturnable<VertexConsumer> ci) {
        if (ci.getReturnValue() instanceof KeptParts.Buffer buffer && ((KeptParts.Draw) draw).ntmarms$plain()) buffer.ntmarms$staged();
    }

    @Inject(method = "finishLastVertexBuilder", at = @At("HEAD"))
    private void ntmarms$placed(CallbackInfo ci) {
        if (lastBuildingDraw == null || !((Object) lastVertexBuilder instanceof KeptParts.Buffer buffer)) return;
        var taken = buffer.ntmarms$taken();
        if (taken == null) return;
        KeptParts.placed(taken, (KeptParts.Draw) lastBuildingDraw);
        ntmarms$parts.add(taken);
    }

    @Inject(method = "upload", at = @At("TAIL"))
    private void ntmarms$write(CallbackInfo ci) {
        if (!ntmarms$parts.isEmpty() && currentVertexBuffer != null) KeptParts.write(ntmarms$parts, currentVertexBuffer);
    }

    @Inject(method = "endDraw", at = @At("HEAD"))
    private void ntmarms$ended(CallbackInfo ci) {
        ntmarms$parts.forEach(KeptParts::free);
        ntmarms$parts.clear();
    }
}
