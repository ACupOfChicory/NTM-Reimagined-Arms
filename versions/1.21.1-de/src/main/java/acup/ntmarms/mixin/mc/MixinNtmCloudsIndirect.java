package acup.ntmarms.mixin.mc;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.ntmarms.NtmClouds;
import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.backend.compile.PipelineCompiler.OitMode;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import dev.engine_room.flywheel.backend.engine.TextureBinder;
import dev.engine_room.flywheel.backend.engine.indirect.IndirectCullingGroup;
import dev.engine_room.flywheel.backend.engine.indirect.LightBuffers;
import dev.engine_room.flywheel.backend.engine.indirect.MatrixBuffer;
import dev.engine_room.flywheel.backend.engine.indirect.OitFramebuffer;
import dev.engine_room.flywheel.backend.engine.uniform.Uniforms;
import dev.engine_room.flywheel.backend.gl.GlStateTracker;
import dev.engine_room.flywheel.backend.gl.array.GlVertexArray;

/**
 * Flywheel's indirect backend: its order-independent part (NTM's clouds) left out of render and drawn after the fire
 * (NtmClouds). The late part is render's own, call for call, with the bindings render makes before its draws.
 */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.engine.indirect.IndirectDrawManager", remap = false)
public abstract class MixinNtmCloudsIndirect implements NtmClouds.Layer {
    @Shadow @Final private GlVertexArray vertexArray;
    @Shadow @Final private Map<InstanceType<?>, IndirectCullingGroup<?>> cullingGroups;
    @Shadow @Final private LightBuffers lightBuffers;
    @Shadow @Final private MatrixBuffer matrixBuffer;
    @Shadow @Final private OitFramebuffer oitFramebuffer;

    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE",
            target = "Ldev/engine_room/flywheel/backend/engine/indirect/IndirectCullingGroup;hasOitDraws()Z"))
    private boolean ntmarms$wait(boolean clouds) {
        return clouds && !NtmClouds.waits(this);
    }

    @Override
    public void ntmarms$drawClouds() {
        try (var state = GlStateTracker.getRestoreState()) {
            TextureBinder.bindLightAndOverlay();
            vertexArray.bindForDraw();
            lightBuffers.bind();
            matrixBuffer.bind();
            Uniforms.bindAll();

            oitFramebuffer.prepare();
            oitFramebuffer.depthRange();
            for (IndirectCullingGroup<?> group : cullingGroups.values()) group.submitOrderIndependent(OitMode.DEPTH_RANGE);
            oitFramebuffer.renderTransmittance();
            for (IndirectCullingGroup<?> group : cullingGroups.values()) group.submitOrderIndependent(OitMode.GENERATE_COEFFICIENTS);
            oitFramebuffer.renderDepthFromTransmittance();
            vertexArray.bindForDraw();
            oitFramebuffer.accumulate();
            for (IndirectCullingGroup<?> group : cullingGroups.values()) group.submitOrderIndependent(OitMode.EVALUATE);
            oitFramebuffer.composite();
            MaterialRenderState.reset();
            TextureBinder.resetLightAndOverlay();
        }
    }
}
