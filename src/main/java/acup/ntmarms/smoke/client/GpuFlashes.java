package acup.ntmarms.smoke.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import com.hbm.render.item.weapon.sedna.MuzzleFlash;
import com.hbm.render.item.weapon.sedna.WeaponItemRenderer;
import com.hbm.render.loader.UnitQuad;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import acup.ntmarms.water.WaterFx;
import acup.ntmarms.water.WaterSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

/**
 * The muzzle flashes of others' guns that Flywheel draws (NTM's GunItemVisual): they never come to the game's queue,
 * where SmokeLights finds the other lights, so NTM's own quads are noted as it places them and written among those lights.
 *
 * Flywheel updates its things on many threads, and one far away not each frame: a flash stays as last placed until it is
 * placed anew, hidden or gone, as its instances do.
 */
public final class GpuFlashes {
    /** An item Flywheel draws (MixinItemVisualFlash): what its poses are counted from, null when that is a thing that moves. */
    public interface Placed {
        Vec3i ntmarms$origin();
    }

    public record Quad(UnitQuad quad, Matrix4fc at) {
    }

    record Flash(Object visual, Vec3i origin, MuzzleFlash kind, PoseStack.Pose pose, int argb, List<Quad> quads, long at) {
    }

    // no flash lasts so long: one whose visual went without a word is not left hanging in the smoke
    static final long LONGEST = 1_000_000_000L;
    private static final Map<Object, Flash> LIVE = new ConcurrentHashMap<>();

    private GpuFlashes() {
    }

    /** One with a depth of its own (MuzzleFlash.depth) is not dimmed by the smoke behind it, and SmokeLights has no such light. */
    public static boolean wanted(MuzzleFlash kind) {
        return !kind.depth();
    }

    /** The muzzle is in water, where a shot makes a bubble in place of its flash (WaterFx). Asked from Flywheel's threads. */
    public static boolean underWater(Object visual, PoseStack.Pose muzzle) {
        var level = Minecraft.getInstance().level;
        Vec3i origin = visual instanceof Placed p ? p.ntmarms$origin() : null;
        return level != null && origin != null && WaterFx.on() && wet(level, origin, muzzle);
    }

    static boolean wet(BlockGetter level, Vec3i origin, PoseStack.Pose muzzle) {
        Matrix4f m = muzzle.pose();
        return WaterSurface.wetAt(level, (double) origin.getX() + m.m30(), (double) origin.getY() + m.m31(), (double) origin.getZ() + m.m32());
    }

    /** The flash as placed just now; no quads: over. The pose is NTM's own and is copied. */
    public static void placed(Object flash, Object visual, MuzzleFlash kind, PoseStack.Pose pose, int argb, List<Quad> quads) {
        Vec3i origin = visual instanceof Placed p ? p.ntmarms$origin() : null;
        if (quads.isEmpty() || origin == null) {
            LIVE.remove(flash);
            return;
        }
        PoseStack.Pose own = new PoseStack.Pose();
        own.set(pose);
        LIVE.put(flash, new Flash(visual, origin, kind, own, argb, List.copyOf(quads), System.nanoTime()));
    }

    /** The visual is hidden or gone, and its flashes with it. */
    public static void gone(Object visual) {
        if (!LIVE.isEmpty()) LIVE.values().removeIf(f -> f.visual == visual);
    }

    static boolean any() {
        return !LIVE.isEmpty();
    }

    /** All that burn now, as seen from the camera, each to the vertices of its render type. */
    static void write(Vec3 camera, Function<RenderType, VertexConsumer> to) {
        long now = System.nanoTime();
        LIVE.values().removeIf(f -> now - f.at > LONGEST);
        PoseStack.Pose pose = new PoseStack.Pose(), scratch = new PoseStack.Pose();
        for (Flash f : LIVE.values()) {
            VertexConsumer out = to.apply(f.kind.renderType());
            seen(f, camera, pose);
            for (Quad q : f.quads) q.quad.emit(pose, scratch, out, q.at, WeaponItemRenderer.FLASH_LIGHT, f.argb);
        }
    }

    // from what Flywheel counts from to the camera; doubles first, far from the world's middle a float has no such steps
    static void seen(Flash f, Vec3 camera, PoseStack.Pose out) {
        out.set(f.pose);
        Matrix4f m = out.pose();
        m.translateLocal((float) (f.origin.getX() - camera.x), (float) (f.origin.getY() - camera.y), (float) (f.origin.getZ() - camera.z));
    }

    static Flash of(Object flash) {
        return LIVE.get(flash);
    }
}
