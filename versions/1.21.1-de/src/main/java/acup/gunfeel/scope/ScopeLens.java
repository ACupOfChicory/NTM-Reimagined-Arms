package acup.gunfeel.scope;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * What a scope's glass does to the picture behind it: bends it at the edge, darkens it, shows the reticle. Drawn over the
 * finished frame, under the HUD, so a shader pack has no say in it and lines and shadows are smooth.
 */
public final class ScopeLens {
    /** the glass on the screen: its middle and radii from -1 to 1 as OpenGL has them; how far it is open; its reticle;
     * {@code swell}: how much larger than at rest a shot makes all in it; {@code cold}: how much of the colour is left out */
    record Glass(float x, float y, float width, float height, float open, ResourceLocation reticle, float sight, float swell, float cold) {}

    private static ShaderInstance shader;
    private static RenderTarget copy;
    private static Glass seen;

    private ScopeLens() {
    }

    static void init(IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "scope_glass"), DefaultVertexFormat.POSITION), s -> shader = s);
            } catch (java.io.IOException x) {
                throw new java.io.UncheckedIOException(x);
            }
        });
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> seen = null);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, RenderGuiEvent.Pre.class, e -> draw());
    }

    static void seen(Glass glass) {
        seen = glass;
    }

    /** where the glass was last drawn in this frame, null if nowhere */
    static Glass seen() {
        return seen;
    }

    private static void draw() {
        Glass g = seen;
        if (g == null || shader == null || g.width <= 0F || g.height <= 0F) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        if (copy == null) {
            copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        } else if (copy.width != w || copy.height != h) {
            copy.resize(w, h, Minecraft.ON_OSX);
            copy.setFilterMode(GL11.GL_LINEAR);
        }
        float left = Mth.clamp(g.x - g.width, -1F, 1F), right = Mth.clamp(g.x + g.width, -1F, 1F), low = Mth.clamp(g.y - g.height, -1F, 1F), high = Mth.clamp(g.y + g.height, -1F, 1F);
        if (left < right && low < high) {
            int x0 = Math.max(0, (int) ((left + 1F) / 2F * w) - 2), x1 = Math.min(w, (int) ((right + 1F) / 2F * w) + 3);
            int y0 = Math.max(0, (int) ((low + 1F) / 2F * h) - 2), y1 = Math.min(h, (int) ((high + 1F) / 2F * h) + 3);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
            GlStateManager._glBlitFrameBuffer(x0, y0, x1, y1, x0, y0, x1, y1, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            main.bindWrite(true);

            var reticle = mc.getTextureManager().getTexture(g.reticle);
            reticle.setFilter(true, false);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, copy.getColorTextureId());
            RenderSystem.setShaderTexture(1, reticle.getId());
            shader.safeGetUniform("ScreenSize").set((float) w, (float) h);
            shader.safeGetUniform("GlassAt").set((g.x + 1F) / 2F, (g.y + 1F) / 2F);
            shader.safeGetUniform("GlassSize").set(g.width / 2F, g.height / 2F);
            shader.safeGetUniform("Sight").set(g.sight / 2F);
            shader.safeGetUniform("Open").set(g.open);
            shader.safeGetUniform("Swell").set(g.swell);
            shader.safeGetUniform("Cold").set(g.cold);
            BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            quad.addVertex(left, low, 0F);
            quad.addVertex(right, low, 0F);
            quad.addVertex(right, high, 0F);
            quad.addVertex(left, high, 0F);
            BufferUploader.drawWithShader(quad.buildOrThrow());
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }
}
