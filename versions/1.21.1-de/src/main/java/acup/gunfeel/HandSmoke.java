package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;

import com.hbm.backport.client.core.SubmitNodeCollector;
import com.hbm.backport.client.rendertype.HbmShaders;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexSorting;

import acup.gunfeel.smoke.client.SmokeRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;

/**
 * 1.21.1's own: the smoke from the held gun's muzzle with an Iris shader pack in use. Iris draws the hands before the water,
 * by the pack's program for solid things: the smoke came out solid, and the water was drawn over it. It is kept there and
 * drawn when the pack's picture is finished (AFTER_LEVEL, as the smoke of grenades is: SmokeRender.afterLevel), with NTM's own
 * program and Iris's projection of the hands, whose depth is in the frame's: the gun still hides what is behind it.
 */
public final class HandSmoke {
    private record Piece(PoseStack.Pose pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer draw) {
    }

    private static final List<Piece> PIECES = new ArrayList<>();
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    private static boolean broken;

    private HandSmoke() {
    }

    /** MixinItemRenderWeaponBase: NTM is about to draw the smoke; true when it is kept for {@link #lay} instead. */
    public static boolean keep(PoseStack pose, RenderType type, SubmitNodeCollector.CustomGeometryRenderer draw) {
        if (broken || !Config.enabled || HbmShaders.entity() == null || !SmokeRender.irisHand()) return false;
        VIEW.set(RenderSystem.getModelViewMatrix());
        PROJECTION.set(RenderSystem.getProjectionMatrix());
        PIECES.add(new Piece(pose.last().copy(), type, draw));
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
            GunFeel.LOGGER.error("The muzzle smoke over a shader pack failed, left to the pack from now on", e);
        } finally {
            PIECES.clear();
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    private static void draw(Piece p) {
        var buffer = Tesselator.getInstance().begin(p.type.mode(), p.type.format());
        p.draw.render(p.pose, buffer);
        var mesh = buffer.build();
        if (mesh == null) return;
        p.type.setupRenderState();
        try {
            // with a pack in use NTM's type takes the game's program, which drops faint smoke: its own one, as without a pack
            ShaderInstance own = HbmShaders.entity();
            own.safeGetUniform("HbmFlags").set(1F, 1F, 0F, 0F);
            own.safeGetUniform("AlphaCutout").set(-1F);
            RenderSystem.setShader(HbmShaders::entity);
            BufferUploader.drawWithShader(mesh);
        } finally {
            p.type.clearRenderState();
        }
    }
}
