package acup.gunfeel;

import java.util.function.Consumer;

import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * The ribbons of the tracers, the GL-54's laser, its fragments and the rounds in water on 1.21.1, among the fire, NTM's
 * clouds, water, glass and the sky's clouds (CoverOrder): drawn before all of them, and after them once more where they
 * are nearer. The second pass goes by three depths: the frame's before the first pass, the frame's now, and the near
 * edge of NTM's clouds, which NtmClouds keeps out of the frame and which their own pass writes here ({@link #cloudFront}).
 *
 * One pass, with depth, as the game's debugQuads: under Fabulous and a shader pack (a target of its own for each layer,
 * another frame altogether), and when the program did not load or a pass failed.
 */
public final class RibbonPasses {
    private static final int FRAMEBUFFER = GL30.GL_FRAMEBUFFER, TEXTURE = GL11.GL_TEXTURE_2D;

    private static ShaderInstance shader;
    private static boolean broken;
    // this frame: the first pass is drawn; NTM's clouds have left their near edge
    private static boolean drawn, clouds;
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    private static ByteBufferBuilder vertices, order;
    private static VertexBuffer mesh;
    private static final Depth BEFORE = new Depth(), CLOUD = new Depth();
    // the main frame's colour alone: its depth is read by the second pass
    private static int colour;

    private RibbonPasses() {
    }

    // a depth texture as large as the main target, and a framebuffer with it
    private static final class Depth {
        int texture, buffer, w, h;
        boolean stencil;

        // of the same format as the target's own (RenderTarget.createBuffers): depth is copied between equal ones only
        void ensure(RenderTarget main, boolean withStencil) {
            if (texture != 0 && w == main.width && h == main.height && stencil == withStencil) return;
            close();
            w = main.width;
            h = main.height;
            stencil = withStencil;
            texture = GlStateManager._genTexture();
            GlStateManager._bindTexture(texture);
            GlStateManager._texParameter(TEXTURE, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(TEXTURE, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GlStateManager._texParameter(TEXTURE, GL14.GL_TEXTURE_COMPARE_MODE, 0);
            if (stencil) GlStateManager._texImage2D(TEXTURE, 0, GL30.GL_DEPTH32F_STENCIL8, w, h, 0, GL30.GL_DEPTH_STENCIL,
                    GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV, null);
            else GlStateManager._texImage2D(TEXTURE, 0, GL11.GL_DEPTH_COMPONENT, w, h, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, null);
            GlStateManager._bindTexture(0);
            buffer = GlStateManager.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(FRAMEBUFFER, buffer);
            GlStateManager._glFramebufferTexture2D(FRAMEBUFFER, stencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT, TEXTURE, texture, 0);
        }

        void close() {
            if (buffer != 0) GlStateManager._glDeleteFramebuffers(buffer);
            if (texture != 0) GlStateManager._deleteTexture(texture);
            texture = buffer = w = h = 0;
        }
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "ribbons_over"),
                        DefaultVertexFormat.POSITION_COLOR), s -> shader = s);
            } catch (Exception x) {
                shader = null;
                GunFeel.LOGGER.warn("[tracers] ribbons_over did not load, the tracers are drawn once: {}", x.toString());
            }
        });
    }

    static ShaderInstance shader() {
        return shader;
    }

    /** whether this frame's ribbons are drawn in two passes; asked before the first */
    static boolean on() {
        drawn = clouds = false;
        return shader != null && !broken && !RenderPort1211.chain() && !RenderPort1211.irisPack();
    }

    /** the first pass: the ribbons as they are written, all in one mesh kept for the second */
    static void draw(Consumer<VertexConsumer> ribbons) {
        try {
            if (vertices == null) {
                vertices = new ByteBufferBuilder(1 << 16);
                order = new ByteBufferBuilder(1 << 14);
                mesh = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            }
            var builder = new BufferBuilder(vertices, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            ribbons.accept(builder);
            MeshData data = builder.build();
            if (data == null) return;
            data.sortQuads(order, RenderSystem.getVertexSorting());
            mesh.bind();
            mesh.upload(data);
            VertexBuffer.unbind();

            RenderTarget main = main();
            BEFORE.ensure(main, main.isStencilEnabled());
            GlStateManager._glBindFramebuffer(FRAMEBUFFER, BEFORE.buffer);
            GL11.glDrawBuffer(GL11.GL_NONE);
            GL11.glReadBuffer(GL11.GL_NONE);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            main.bindWrite(false);

            VIEW.set(RenderSystem.getModelViewMatrix());
            PROJECTION.set(RenderSystem.getProjectionMatrix());
            pass(HoleRender.ribbons(), RenderSystem::getShader);
            drawn = true;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /**
     * NTM's clouds are about to be laid over the frame, their near edge as the depth they write: into a texture of ours,
     * the colour into the frame as before. False when no ribbon asks for it: the depth is then to be written nowhere.
     */
    public static boolean cloudFront() {
        if (!drawn) return false;
        try {
            RenderTarget main = main();
            CLOUD.ensure(main, false);
            GlStateManager._glBindFramebuffer(FRAMEBUFFER, CLOUD.buffer);
            colourOf(main);
            RenderSystem.depthMask(true);
            RenderSystem.clearDepth(1.0);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, false);
            clouds = true;
            return true;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
        }
    }

    /** after the water, the glass, the clouds and the rain, before the smoke is laid: the second pass */
    static void over() {
        if (!drawn) return;
        drawn = false;
        try {
            // no cloud: its edge is where the frame was, which CoverOrder takes for none
            shader.setSampler("Before", BEFORE.texture);
            shader.setSampler("Now", main().getDepthTextureId());
            shader.setSampler("Cloud", clouds ? CLOUD.texture : BEFORE.texture);
            pass(HoleRender.ribbonsOver(), () -> shader);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    private static void pass(RenderType type, java.util.function.Supplier<ShaderInstance> program) {
        type.setupRenderState();
        try {
            mesh.bind();
            mesh.drawWithShader(VIEW, PROJECTION, program.get());
            VertexBuffer.unbind();
        } finally {
            type.clearRenderState();
        }
    }

    // the second pass's render type: into the main frame's colour, with no depth bound
    static void bindColour() {
        if (colour == 0) colour = GlStateManager.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(FRAMEBUFFER, colour);
        colourOf(main());
    }

    static void bindMain() {
        main().bindWrite(false);
    }

    // each time: the main target's texture is another after a resize, and may have the old one's number
    private static void colourOf(RenderTarget main) {
        GlStateManager._glFramebufferTexture2D(FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, TEXTURE, main.getColorTextureId(), 0);
        int status = GlStateManager.glCheckFramebufferStatus(FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("framebuffer incomplete: " + status);
    }

    private static RenderTarget main() {
        return Minecraft.getInstance().getMainRenderTarget();
    }

    private static void fail(Throwable e) {
        broken = true;
        drawn = false;
        GunFeel.LOGGER.error("[tracers] two passes failed, from now on the tracers are drawn once", e);
        bindMain();
    }

    /** the level is left */
    static void leave() {
        drawn = clouds = false;
        BEFORE.close();
        CLOUD.close();
        if (mesh != null) mesh.close();
        if (vertices != null) vertices.close();
        if (order != null) order.close();
        mesh = null;
        vertices = order = null;
        if (colour != 0) GlStateManager._glDeleteFramebuffers(colour);
        colour = 0;
    }
}
