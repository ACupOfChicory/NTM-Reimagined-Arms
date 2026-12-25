package acup.gunfeel;

import org.lwjgl.opengl.GL11;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * NTM's clouds laid over the frame after water and glass (NtmClouds). Flywheel brings them together into a picture of
 * ours, its near edge beside it (CoverDepths); this lays the picture down: whole where the cloud is nearer than the glass
 * and water, behind them in the part they let through (CoverOrder.share): there it hides the world as it was without
 * them, not their own colour. Its dense parts then write their depth, for the
 * particles, the sky's clouds and the rain; its thin ones do not, or they would cut these out. So what of those stands
 * behind a thin part comes over it, and the picture is laid there once more ({@link #again}). The smoke, last of all,
 * tells what is before it from what is behind by the frame's depth: it gets the clouds' ({@link #depth}).
 */
final class CloudsOver {
    // what the program is asked for
    private static final float LAY = 0F, AGAIN = 1F, DENSE = 2F, WHOLE = 3F;

    private static ShaderInstance shader;
    // the clouds alone, times their alpha; the frame before them, its alpha the cover of water and glass. The frame before
    // those is FrameCover's
    private static final FrameCover.Copy PICTURE = new FrameCover.Copy(), GLASS = new FrameCover.Copy();
    private static int vao;

    private CloudsOver() {
    }

    static void register(IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "clouds_over"),
                        DefaultVertexFormat.POSITION), s -> shader = s);
            } catch (Exception x) {
                shader = null;
                GunFeel.LOGGER.warn("[clouds] clouds_over did not load, NTM's clouds are drawn before the water: {}", x.toString());
            }
        });
    }

    /** whether they can be laid after water and glass */
    static boolean ready() {
        return shader != null && CoverDepths.on();
    }

    /** Flywheel is about to bring the clouds together: into the picture, not the frame */
    static void bindPicture() {
        PICTURE.ensure();
        CoverDepths.cloudPicture(PICTURE.texture());
    }

    /** the picture laid over the frame */
    static void lay() {
        GLASS.take();
        pass(LAY);
        pass(DENSE);
    }

    /** the frame before the clouds were laid, its alpha the cover of what is see-through without them */
    static int glass() {
        return GLASS.texture();
    }

    /** where something farther was drawn over the clouds since CoverDepths.after */
    static void again() {
        pass(AGAIN);
    }

    /** their near edge into the frame's depth, the thin parts' too: all but where glass or water behind hides more (CoverOrder.leads) */
    static void depth() {
        pass(WHOLE);
    }

    private static void pass(float part) {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        boolean depth = part >= DENSE;
        shader.setSampler("Picture", PICTURE.texture());
        shader.setSampler("Front", CoverDepths.cloudTexture(0));
        // no program reads the depth it is drawn into
        shader.setSampler("Now", depth ? CoverDepths.beforeTexture() : main.getDepthTextureId());
        shader.setSampler("Before", part == AGAIN ? CoverDepths.afterTexture() : CoverDepths.beforeTexture());
        shader.setSampler("Glass", part == WHOLE ? main.getColorTextureId() : GLASS.texture());
        shader.setSampler("First", FrameCover.first(GLASS.texture()));
        shader.safeGetUniform("Part").set(part);
        shader.safeGetUniform("Firsts").set(FrameCover.hasFirst() ? 1F : 0F);
        if (vao == 0) vao = GlStateManager._glGenVertexArrays();
        if (part == WHOLE) CoverDepths.bindDepthAlone();
        else if (depth) main.bindWrite(false);
        else RibbonPasses.bindColour();
        try {
            shader.apply();
            RenderSystem.disableCull();
            if (depth) {
                RenderSystem.disableBlend();
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.depthMask(true);
                RenderSystem.colorMask(false, false, false, false);
            } else {
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.colorMask(true, true, true, true);
                // laid for the first time, it is the whole pixel: worked out of the two frames
                if (part == LAY) RenderSystem.disableBlend();
                else RenderSystem.enableBlend();
                RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                        GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            }
            GlStateManager._glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
            shader.clear();
        } finally {
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
            // also the game's cache of the vertex array it bound last
            VertexBuffer.unbind();
            main.bindWrite(false);
        }
    }

    /** the level is left */
    static void leave() {
        PICTURE.close();
        GLASS.close();
        if (vao != 0) GlStateManager._glDeleteVertexArrays(vao);
        vao = 0;
    }
}
