package acup.gunfeel.scope;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * What a scope's glass does to the picture behind it: bends it at the edge, darkens it, shows the reticle. Drawn over the
 * finished frame, under the HUD (MixinScopeLens), so a shader pack has no say in it and lines and shadows are smooth.
 * 1.21.1 has a file of its own.
 */
public final class ScopeLens {
    /** the glass on the screen: its middle and radii from -1 to 1 as OpenGL has them; how far it is open; its reticle;
     * {@code swell}: how much larger than at rest a shot makes all in it; {@code cold}: how much of the colour is left out */
    record Glass(float x, float y, float width, float height, float open, Identifier reticle, float sight, float swell, float cold) {}

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(id("pipeline/scope_glass"))
            .withVertexShader("core/screenquad")
            .withFragmentShader(id("core/scope_glass"))
            .withBindGroupLayout(BindGroupLayout.builder().withUniform("ScopeInfo", UniformType.UNIFORM_BUFFER).withSampler("FrameSampler").withSampler("ReticleSampler").build())
            .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();
    private static final int SIZE = 48;

    private static MappableRingBuffer info;
    private static RenderTarget copy;
    private static Glass seen;

    private ScopeLens() {
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", path);
    }

    static void init(IEventBus modBus) {
        modBus.addListener(RegisterRenderPipelinesEvent.class, e -> e.registerPipeline(PIPELINE));
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> seen = null);
    }

    static void seen(Glass glass) {
        seen = glass;
    }

    /** where the glass was last drawn in this frame, null if nowhere */
    static Glass seen() {
        return seen;
    }

    public static void beforeGui() {
        Glass g = seen;
        if (g == null || g.width <= 0F || g.height <= 0F) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        int w = main.width, h = main.height;
        int x0 = pixel(g.x - g.width, w, -2), x1 = pixel(g.x + g.width, w, 3), y0 = pixel(g.y - g.height, h, -2), y1 = pixel(g.y + g.height, h, 3);
        if (x0 >= x1 || y0 >= y1) return;
        if (copy == null) copy = new TextureTarget("Scope", w, h, false, main.getColorTexture().getFormat());
        else if (copy.width != w || copy.height != h) copy.resize(w, h);
        var device = RenderSystem.getDevice();
        // all of it: 26.2's own OpenGL copy of a part goes elsewhere (its far corner is the part's size, not its place and size)
        device.createCommandEncoder().copyTextureToTexture(main.getColorTexture(), copy.getColorTexture(), 0, 0, 0, 0, 0, w, h);
        if (info == null) info = new MappableRingBuffer(() -> "Scope info", GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE, SIZE);
        try (var view = info.currentBuffer().map(false, true)) {
            Std140Builder b = Std140Builder.intoBuffer(view.data());
            b.putVec4((g.x + 1F) / 2F, (g.y + 1F) / 2F, g.width / 2F, g.height / 2F);
            b.putVec4(w, h, g.sight / 2F, g.open);
            b.putVec4(g.swell, g.cold, 0F, 0F);
        }
        var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (RenderPass pass = device.createCommandEncoder().createRenderPass(() -> "Scope glass", main.getColorTextureView(), Optional.empty())) {
            RenderSystem.bindDefaultUniforms(pass);
            pass.setPipeline(PIPELINE);
            pass.enableScissor(x0, y0, x1 - x0, y1 - y0);
            pass.setUniform("ScopeInfo", info.currentBuffer());
            pass.bindTexture("FrameSampler", copy.getColorTextureView(), linear);
            pass.bindTexture("ReticleSampler", mc.getTextureManager().getTexture(g.reticle).getTextureView(), linear);
            pass.draw(3, 1, 0, 0);
        }
        info.rotate();
    }

    private static int pixel(float at, int size, int beyond) {
        return Mth.clamp((int) ((at + 1F) / 2F * size) + beyond, 0, size);
    }
}
