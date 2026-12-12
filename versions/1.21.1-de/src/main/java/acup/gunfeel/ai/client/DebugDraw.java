package acup.gunfeel.ai.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 1.21.1's copy: the game has no gizmos, so the shapes a client tick asks for are kept till the next tick and drawn
 * each frame after the translucent blocks, as the game's own debug renderer draws (lines one pixel wide: 1.21.1's
 * lines take no width).
 */
public final class DebugDraw {
    private DebugDraw() {
    }

    private sealed interface Shape {
    }

    private record Line(Vec3 a, Vec3 b, int argb) implements Shape {
    }

    private record Box(AABB box, int argb, boolean filled) implements Shape {
    }

    private record Text(String text, double x, double y, double z, int argb, float scale, boolean centred) implements Shape {
    }

    private record MobText(Entity e, int line, String text, int argb, float scale) implements Shape {
    }

    private static List<Shape> shapes = new ArrayList<>();
    private static boolean listening;

    public static void tick() {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, DebugDraw::draw);
        }
        shapes = new ArrayList<>();
    }

    public static void line(Vec3 a, Vec3 b, int argb, float width) {
        shapes.add(new Line(a, b, argb));
    }

    public static void fill(AABB box, int argb) {
        shapes.add(new Box(box, argb, true));
    }

    public static void stroke(AABB box, int argb, float width) {
        shapes.add(new Box(box, argb, false));
    }

    public static void floor(Vec3 a, Vec3 b, int argb) {
        shapes.add(new Box(new AABB(a, b), argb, true));
    }

    /** where 26.2's Gizmos.billboardTextOverBlock puts it */
    public static void textOverBlock(String text, BlockPos at, int line, int argb, float scale) {
        shapes.add(new Text(text, at.getX() + 0.5, at.getY() + 1.3 + line * 0.2, at.getZ() + 0.5, argb, scale, true));
    }

    /** where 26.2's Gizmos.billboardTextOverMob puts it, a line of it at the mob's place when drawn */
    public static void textOverMob(Entity e, int line, String text, int argb, float scale) {
        shapes.add(new MobText(e, line, text, argb, scale));
    }

    // 26.2's text gizmo at scale 1 is about as big as 1.21.1's debug text at this
    private static final float TEXT = 0.05F;

    private static void draw(RenderLevelStageEvent e) {
        List<Shape> now = shapes;
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || now.isEmpty()) return;
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 cam = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (Shape s : now) {
            switch (s) {
                case Line l -> {
                    VertexConsumer v = buffers.getBuffer(RenderType.lines());
                    Vec3 d = l.b().subtract(l.a()).normalize();
                    PoseStack.Pose p = pose.last();
                    v.addVertex(p, (float) (l.a().x - cam.x), (float) (l.a().y - cam.y), (float) (l.a().z - cam.z)).setColor(l.argb())
                            .setNormal(p, (float) d.x, (float) d.y, (float) d.z);
                    v.addVertex(p, (float) (l.b().x - cam.x), (float) (l.b().y - cam.y), (float) (l.b().z - cam.z)).setColor(l.argb())
                            .setNormal(p, (float) d.x, (float) d.y, (float) d.z);
                }
                case Box b when b.filled() -> DebugRenderer.renderFilledBox(pose, buffers, b.box(), r(b.argb()), g(b.argb()), bl(b.argb()), a(b.argb()));
                case Box b -> LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), b.box().move(cam.reverse()), r(b.argb()),
                        g(b.argb()), bl(b.argb()), a(b.argb()));
                case Text t -> DebugRenderer.renderFloatingText(pose, buffers, t.text(), t.x(), t.y(), t.z(), t.argb(), t.scale() * TEXT, t.centred(), 0F, true);
                case MobText t -> {
                    if (t.e().isRemoved()) continue;
                    Vec3 at = t.e().getPosition(partial);
                    DebugRenderer.renderFloatingText(pose, buffers, t.text(), Math.floor(at.x) + 0.5, at.y + 2.4 + t.line() * 0.25, Math.floor(at.z) + 0.5,
                            t.argb(), t.scale() * TEXT, true, 0F, true);
                }
            }
        }
        buffers.endBatch();
    }

    private static float a(int argb) {
        return (argb >>> 24) / 255F;
    }

    private static float r(int argb) {
        return (argb >> 16 & 0xFF) / 255F;
    }

    private static float g(int argb) {
        return (argb >> 8 & 0xFF) / 255F;
    }

    private static float bl(int argb) {
        return (argb & 0xFF) / 255F;
    }
}
