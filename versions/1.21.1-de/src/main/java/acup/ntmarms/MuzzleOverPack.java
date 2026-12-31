package acup.ntmarms;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.backport.client.rendertype.HbmShaders;
import com.hbm.backport.client.rendertype.RenderPipeline;
import com.hbm.backport.client.rendertype.RenderTypeInfo;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexSorting;

import acup.ntmarms.smoke.client.SmokeRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * 1.21.1's own: the smoke and the flash at the held gun's muzzle with an Iris shader pack in use. Iris draws the hands before
 * the water, by the pack's program for solid things: the smoke came out solid, the flash with the black of its picture, and
 * the water was drawn over both. They are kept there and drawn when the pack's picture is finished (AFTER_LEVEL, as the smoke
 * of grenades is: SmokeRender.afterLevel), with NTM's own programs and Iris's projection of the hands, whose depth is in the
 * frame's: the gun still hides what is behind it.
 */
public final class MuzzleOverPack {
    private record Piece(PoseStack.Pose pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer draw) {
    }

    // NTM's pipelines (WeaponRenderTypes)
    private static final Set<String> TAKEN = Set.of("pipeline/ntm_weapon_smoke", "pipeline/ntm_weapon_smoke_depth",
            "pipeline/ntm_weapon_flash", "pipeline/ntm_weapon_flash_lit", "pipeline/ntm_weapon_flash_lit_depth");
    private static final Map<RenderPipeline, Boolean> KNOWN = new IdentityHashMap<>();
    private static final List<Piece> PIECES = new ArrayList<>();
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    private static boolean broken;

    private MuzzleOverPack() {
    }

    /** MixinBackportGeometryHits: NTM is about to draw a thing; true when it is kept for {@link #lay} instead. */
    public static boolean keep(PoseStack.Pose pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer draw) {
        if (broken || !Config.enabled) return false;
        RenderPipeline p = RenderTypeInfo.pipeline(type);
        if (p == null || !KNOWN.computeIfAbsent(p, k -> TAKEN.contains(k.getLocation().getPath()))) return false;
        if (program(p).get() == null || !SmokeRender.irisHand()) return false;
        VIEW.set(RenderSystem.getModelViewMatrix());
        PROJECTION.set(RenderSystem.getProjectionMatrix());
        PIECES.add(new Piece(pose.copy(), type, draw));
        return true;
    }

    /** AFTER_LEVEL, after the smoke of grenades: the pack's picture is in the main target. */
    static void lay() {
        if (PIECES.isEmpty()) return;
        var stack = RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        stack.pushMatrix();
        try {
            RenderSystem.setProjectionMatrix(PROJECTION, VertexSorting.DISTANCE_TO_ORIGIN);
            stack.set(VIEW);
            RenderSystem.applyModelViewMatrix();
            Minecraft.getInstance().getMainRenderTarget().bindWrite(false);
            for (Piece p : PIECES) draw(p);
        } catch (RuntimeException e) {
            broken = true;
            NtmArms.LOGGER.error("The muzzle's smoke and flash over a shader pack failed, left to the pack from now on", e);
        } finally {
            PIECES.clear();
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    // a pack changes the blending past the game's record of it, which then leaves out a type's own as set already
    static void blendAnew() {
        GlStateManager._disableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);
    }

    private static Supplier<ShaderInstance> program(RenderPipeline p) {
        return p.getFragmentShader().getPath().equals("core/entity_fade") ? HbmShaders::entityFade : HbmShaders::entity;
    }

    private static void draw(Piece p) {
        var buffer = Tesselator.getInstance().begin(p.type.mode(), p.type.format());
        p.draw.render(p.pose, buffer);
        var mesh = buffer.build();
        if (mesh == null) return;
        blendAnew();
        p.type.setupRenderState();
        try {
            // with a pack in use NTM's type takes the game's program, which drops what is faint: its own one, as without a pack
            RenderPipeline pipeline = RenderTypeInfo.pipeline(p.type);
            var program = program(pipeline);
            ShaderInstance own = program.get();
            own.safeGetUniform("HbmFlags").set(1F, pipeline.getShaderDefines().has("EMISSIVE") ? 0F : 1F, 0F, 0F);
            own.safeGetUniform("AlphaCutout").set(-1F);
            RenderSystem.setShader(program);
            BufferUploader.drawWithShader(mesh);
        } finally {
            p.type.clearRenderState();
        }
    }
}
