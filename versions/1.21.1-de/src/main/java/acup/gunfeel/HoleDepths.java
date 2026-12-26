package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import org.joml.Matrix4f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;

import acup.gunfeel.smoke.client.SmokeRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * 1.21.1: the holes on glass give the smoke their depth, as the ribbons do (RibbonPasses.beforeSmoke). The smoke goes by
 * the frame's depth, and neither a hole nor the see-through part of clear glass is in it: a hole on a window was taken
 * for a part of what is behind the window and was lost in the smoke there. Their depth alone is drawn, by the vertices
 * they were drawn by, once all that is see-through is drawn and right before the smoke. A frame without smoke, or
 * without such holes, costs nothing and is the same.
 */
public final class HoleDepths {
    private static ShaderInstance shader;
    private static boolean broken;
    // this frame's holes on glass: each draws its depth, then lets go what it kept
    private static final List<Held> HELD = new ArrayList<>();

    private record Held(Runnable draw, VertexBuffer own) {
    }

    private HoleDepths() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterShadersEvent.class, e -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("ntmgunfeel", "bullet_hole_depth"),
                        DefaultVertexFormat.NEW_ENTITY), s -> shader = s);
            } catch (Exception x) {
                shader = null;
                GunFeel.LOGGER.warn("[holes] the program of their depth did not load, smoke covers the holes on glass: {}", x.toString());
            }
        });
    }

    static ShaderInstance shader() {
        return shader;
    }

    /** whether a smoke will be laid over this draw by the frame's depth: a hole on glass, drawn over it */
    static boolean wants(RenderType type) {
        return shader != null && !broken && HoleRender.isLate(type) && SmokeRender.waits();
    }

    /** holes of a kept buffer: {@code draw} draws them again with the render type it is given */
    static void hold(RenderType type, java.util.function.Consumer<RenderType> draw) {
        RenderType depth = HoleRender.depth(type);
        HELD.add(new Held(() -> draw.accept(depth), null));
    }

    /** holes written for this frame: drawn as {@link RenderType#draw} does, from a buffer kept until {@link #give} */
    static void drawAndHold(RenderType type, MeshData mesh) {
        VertexBuffer own = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        own.bind();
        own.upload(mesh);
        VertexBuffer.unbind();
        Matrix4f view = new Matrix4f(RenderSystem.getModelViewMatrix()), projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        draw(type, own, view, projection);
        RenderType depth = HoleRender.depth(type);
        HELD.add(new Held(() -> draw(depth, own, view, projection), own));
    }

    private static void draw(RenderType type, VertexBuffer mesh, Matrix4f view, Matrix4f projection) {
        type.setupRenderState();
        try {
            mesh.bind();
            mesh.drawWithShader(view, projection, RenderSystem.getShader());
            VertexBuffer.unbind();
        } finally {
            type.clearRenderState();
        }
    }

    /**
     * After the ribbons' depth, the smoke is next.
     *
     * @param copied the depth before theirs is in CoverDepths already
     */
    static void give(boolean copied) {
        if (HELD.isEmpty()) return;
        try {
            if (!SmokeRender.waits()) return;
            if (!copied) CoverDepths.after();
            shader.setSampler("Opaque", SmokeRender.opaqueDepth());
            shader.setSampler("Now", CoverDepths.afterTexture());
            shader.setSampler("Frame", Minecraft.getInstance().getMainRenderTarget().getColorTextureId());
            // the opaque depth is kept only there
            SmokeRender.scissor();
            for (Held h : HELD) h.draw.run();
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            GunFeel.LOGGER.error("[holes] their depth failed, from now on smoke covers the holes on glass", e);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
        } finally {
            GlStateManager._disableScissorTest();
            clear();
        }
    }

    /** this frame's are let go; also when a frame was broken off before {@link #give} */
    static void clear() {
        for (Held h : HELD) if (h.own != null) h.own.close();
        HELD.clear();
    }
}
