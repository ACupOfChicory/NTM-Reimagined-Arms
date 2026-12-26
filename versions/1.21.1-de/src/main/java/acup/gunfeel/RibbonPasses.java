package acup.gunfeel;

import java.util.function.Consumer;

import org.joml.Matrix4f;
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
 * edge of NTM's clouds (CoverDepths). Last, their depth alone for the smoke ({@link #beforeSmoke}).
 *
 * One pass, with depth, as the game's debugQuads: under Fabulous and a shader pack (a target of its own for each layer,
 * another frame altogether), and when the program did not load or a pass failed.
 */
public final class RibbonPasses {
    private static final int FRAMEBUFFER = GL30.GL_FRAMEBUFFER;

    private static ShaderInstance shader, depth;
    private static boolean broken;
    // this frame: the first pass is drawn
    private static boolean drawn;
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    private static ByteBufferBuilder vertices, order;
    private static VertexBuffer mesh;
    // the main frame's colour alone: its depth is read by the second pass
    private static int colour;

    private RibbonPasses() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "ribbons_over"),
                        DefaultVertexFormat.POSITION_COLOR), s -> shader = s);
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "ribbons_depth"),
                        DefaultVertexFormat.POSITION_COLOR), s -> depth = s);
            } catch (Exception x) {
                shader = depth = null;
                GunFeel.LOGGER.warn("[tracers] the ribbons' programs did not load, the tracers are drawn once: {}", x.toString());
            }
        });
    }

    static ShaderInstance shader() {
        return shader;
    }

    static ShaderInstance depthShader() {
        return depth;
    }

    /** whether this frame's ribbons are drawn in two passes; asked before the first */
    static boolean on() {
        drawn = false;
        return shader != null && depth != null && !broken && CoverDepths.on();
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

            CoverDepths.before();
            VIEW.set(RenderSystem.getModelViewMatrix());
            PROJECTION.set(RenderSystem.getProjectionMatrix());
            pass(HoleRender.ribbons(), RenderSystem::getShader);
            drawn = true;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /** after the water, the glass, the clouds and the rain, before the smoke is laid: the second pass */
    static void over() {
        if (!drawn) return;
        try {
            shader.setSampler("Before", CoverDepths.beforeTexture());
            shader.setSampler("Now", main().getDepthTextureId());
            shader.setSampler("Cloud", CoverDepths.cloudTexture(CoverDepths.beforeTexture()));
            pass(HoleRender.ribbonsOver(), () -> shader);
        } catch (RuntimeException | LinkageError e) {
            fail(e);
        }
    }

    /**
     * All that is see-through is drawn, the smoke is next: it goes by the frame's depth, and where the ribbons have none
     * in it lies over them all, the nearer ones too. A faint one before water keeps out of it (CoverOrder.leads).
     *
     * @return whether the depth before theirs is in CoverDepths ({@link CoverDepths#after}), for the holes'
     */
    static boolean beforeSmoke() {
        if (!drawn) return false;
        drawn = false;
        if (!FrameCover.on()) return false;
        try {
            CoverDepths.after();
            depth.setSampler("Before", CoverDepths.beforeTexture());
            depth.setSampler("Now", CoverDepths.afterTexture());
            depth.setSampler("Frame", main().getColorTextureId());
            pass(HoleRender.ribbonsDepth(), () -> depth);
            return true;
        } catch (RuntimeException | LinkageError e) {
            fail(e);
            return false;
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
        CoverDepths.colourOf(main().getColorTextureId());
    }

    static void bindMain() {
        main().bindWrite(false);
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
        drawn = false;
        if (mesh != null) mesh.close();
        if (vertices != null) vertices.close();
        if (order != null) order.close();
        mesh = null;
        vertices = order = null;
        if (colour != 0) GlStateManager._glDeleteFramebuffers(colour);
        colour = 0;
    }
}
