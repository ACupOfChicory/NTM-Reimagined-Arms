package acup.ntmarms;

import org.joml.Matrix4f;

import acup.ntmarms.mixin.mc.LevelRendererAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;

/**
 * 1.21.1: the holes on the far side of glass with something see-through before them (HolePasses). Plain glass is solid
 * terrain with clear pixels here, on 26.2 translucent: water or coloured glass before it hid the late holes behind it
 * altogether. Before water and glass are drawn their depth is drawn into a copy of the frame's, and the copies under the
 * glass are drawn only behind it; the late holes are the rest, hidden by the depth water and glass have written. Each
 * point of a hole is drawn once: water before it lies over it, water behind it does not. Only in a frame with such holes in the
 * view; not under Fabulous nor a shader pack (CoverDepths.on).
 */
public final class GlassAhead {
    private static ShaderInstance shader;
    private static boolean broken, drawing;

    private GlassAhead() {
    }

    static void loaded(ShaderInstance program) {
        shader = program;
    }

    /** whether the copies under the glass are drawn apart, only behind water and glass */
    static boolean on() {
        return shader != null && !broken && CoverDepths.on();
    }

    /** whether water and glass are drawn now for their depth alone: no stage of the frame */
    public static boolean drawing() {
        return drawing;
    }

    /** the program of the copies under the glass; {@code stops}: the least part of what is behind a point that it hides */
    static ShaderInstance program(float stops) {
        shader.safeGetUniform("Stops").set(stops);
        return shader;
    }

    /** all that is not translucent is drawn: the depth of water and glass is made ready; false: it cannot be had */
    static boolean draw(Vec3 cam, Matrix4f view, Matrix4f projection) {
        try {
            drawing = true;
            int near = CoverDepths.withGlass(() -> ((LevelRendererAccess) Minecraft.getInstance().levelRenderer)
                    .ntmarms$renderSectionLayer(RenderType.translucent(), cam.x, cam.y, cam.z, view, projection));
            shader.setSampler("Near", near);
            return true;
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            NtmArms.LOGGER.error("[holes] the depth of the glass failed, from now on water before glass hides the holes behind it", e);
            return false;
        } finally {
            drawing = false;
        }
    }
}
