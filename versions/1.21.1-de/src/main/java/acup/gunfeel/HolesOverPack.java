package acup.gunfeel;

import java.util.IdentityHashMap;
import java.util.Map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 1.21.1's own: the bullet holes under a shader pack that has no program for see-through entities on this version (Photon
 * turns its off). Iris then draws them by the pack's program for solid ones, with no blending, and they are not seen. Their
 * vertices are kept and drawn by the mod's own program when the pack's picture is finished (AFTER_LEVEL, before the smoke
 * there), by the frame's depth. A pack that blends them draws them itself, lit as its world is.
 */
final class HolesOverPack {
    private static final class Kept {
        final ByteBufferBuilder bytes = new ByteBufferBuilder(1 << 13);
        BufferBuilder written;
    }

    private static final Map<RenderType, Kept> KEPT = new IdentityHashMap<>();
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    private static boolean any, broken;

    private HolesOverPack() {
    }

    /** Where holes of this type drawn now are to be written instead of being drawn; null: they are drawn as they are. */
    static VertexConsumer instead(RenderType type) {
        if (broken || !HoleRender.isHole(type) || HoleRender.own() == null || !RenderPort1211.irisPack()) return null;
        Kept k = KEPT.computeIfAbsent(type, t -> new Kept());
        if (k.written == null) {
            if (blends(type)) return null;
            k.written = new BufferBuilder(k.bytes, type.mode(), type.format());
            VIEW.set(RenderSystem.getModelViewMatrix());
            PROJECTION.set(RenderSystem.getProjectionMatrix());
            any = true;
        }
        return k.written;
    }

    // the pack's own word on blending comes with its program
    private static boolean blends(RenderType type) {
        type.setupRenderState();
        try {
            ShaderInstance program = RenderSystem.getShader();
            if (program == null) return true;
            program.apply();
            boolean on = GL11.glIsEnabled(GL11.GL_BLEND);
            program.clear();
            return on;
        } finally {
            type.clearRenderState();
        }
    }

    /** AFTER_LEVEL, before the smoke is laid: the pack's picture is in the main target. */
    static void lay() {
        if (!any) return;
        any = false;
        try {
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
            for (var e : KEPT.entrySet()) {
                BufferBuilder written = e.getValue().written;
                e.getValue().written = null;
                MeshData mesh = written == null ? null : written.build();
                if (mesh != null) draw(e.getKey(), mesh);
            }
        } catch (RuntimeException x) {
            broken = true;
            GunFeel.LOGGER.error("The bullet holes over a shader pack failed, left to the pack from now on", x);
        }
    }

    private static void draw(RenderType type, MeshData mesh) {
        MuzzleOverPack.blendAnew();
        type.setupRenderState();
        try (VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC)) {
            buffer.bind();
            buffer.upload(mesh);
            buffer.drawWithShader(VIEW, PROJECTION, HoleRender.own());
            VertexBuffer.unbind();
        } finally {
            type.clearRenderState();
        }
    }
}
