package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import acup.ntmarms.NtmClouds;
import dev.engine_room.flywheel.backend.compile.PipelineCompiler.OitMode;
import dev.engine_room.flywheel.backend.engine.MaterialRenderState;
import dev.engine_room.flywheel.backend.engine.TextureBinder;
import dev.engine_room.flywheel.backend.engine.indirect.OitFramebuffer;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedLight;
import dev.engine_room.flywheel.backend.engine.uniform.Uniforms;
import dev.engine_room.flywheel.backend.gl.GlStateTracker;
import dev.engine_room.flywheel.backend.gl.array.GlVertexArray;

/** As MixinNtmCloudsIndirect, for Flywheel's instancing backend. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.engine.instancing.InstancedDrawManager", remap = false)
public abstract class MixinNtmCloudsInstancing implements NtmClouds.Layer {
    @Shadow @Final private GlVertexArray vao;
    @Shadow @Final private InstancedLight light;
    @Shadow @Final private OitFramebuffer oitFramebuffer;

    @Shadow
    private void submitOitDraws(OitMode mode) {
        throw new AssertionError();
    }

    // of render's two lists asked for being empty the second is oitDraws
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z", ordinal = 1))
    private boolean ntmarms$wait(boolean none) {
        return none || NtmClouds.waits(this);
    }

    @Override
    public void ntmarms$drawClouds() {
        try (var state = GlStateTracker.getRestoreState()) {
            Uniforms.bindAll();
            vao.bindForDraw();
            TextureBinder.bindLightAndOverlay();
            light.bind();

            oitFramebuffer.prepare();
            oitFramebuffer.depthRange();
            submitOitDraws(OitMode.DEPTH_RANGE);
            oitFramebuffer.renderTransmittance();
            submitOitDraws(OitMode.GENERATE_COEFFICIENTS);
            oitFramebuffer.renderDepthFromTransmittance();
            vao.bindForDraw();
            oitFramebuffer.accumulate();
            submitOitDraws(OitMode.EVALUATE);
            oitFramebuffer.composite();
            MaterialRenderState.reset();
            TextureBinder.resetLightAndOverlay();
        }
    }
}
