package acup.gunfeel.gl54;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.RenderType;

// 1.21.1's only: the reflex sight's light (26.2's ReflexDraw.PIPELINE) as a render type: the vertex colour only through the
// lightning shader (no lightmap, no shading, no overlay), premultiplied blending (ONE, ONE_MINUS_SRC_ALPHA), depth tested
// (1.21.1's LEQUAL: 26.2's GREATER_THAN_OR_EQUAL is its reversed depth) and not written, no culling. Client only.
final class ReflexType {
    private ReflexType() {
    }

    static RenderType light() {
        return Shards.light();
    }

    // RenderType's state shards are protected
    private static final class Shards extends RenderType {
        private static final TransparencyStateShard PREMULTIPLIED = new TransparencyStateShard("ntmgunfeel_premultiplied", () -> {
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        }, () -> {
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        });

        private Shards() {
            super("", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 0, false, false, () -> {}, () -> {});
        }

        static RenderType light() {
            CompositeState state = CompositeState.builder()
                    .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(PREMULTIPLIED)
                    .setDepthTestState(LEQUAL_DEPTH_TEST)
                    .setWriteMaskState(COLOR_WRITE)
                    .setCullState(NO_CULL)
                    .createCompositeState(false);
            return RenderType.create("ntmgunfeel_reflex_light", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536,
                    false, false, state);
        }
    }
}
