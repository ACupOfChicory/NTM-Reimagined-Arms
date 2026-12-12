package acup.gunfeel.ai.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The /armsai debug drawings' shapes, drawn this client tick: here the game's per-tick gizmos. 1.21.1 has no gizmos
 * and keeps its own copy of this class, which collects the shapes a tick and draws them each frame.
 */
public final class DebugDraw {
    private DebugDraw() {
    }

    /** a client tick's drawing begins: the last tick's shapes go */
    public static void tick() {
    }

    public static void line(Vec3 a, Vec3 b, int argb, float width) {
        Gizmos.line(a, b, argb, width);
    }

    public static void fill(AABB box, int argb) {
        Gizmos.cuboid(box, GizmoStyle.fill(argb));
    }

    public static void stroke(AABB box, int argb, float width) {
        Gizmos.cuboid(box, GizmoStyle.stroke(argb, width));
    }

    /** a flat rectangle facing up, from one corner to the other */
    public static void floor(Vec3 a, Vec3 b, int argb) {
        Gizmos.rect(a, b, Direction.UP, GizmoStyle.fill(argb));
    }

    public static void textOverBlock(String text, BlockPos at, int line, int argb, float scale) {
        Gizmos.billboardTextOverBlock(text, at, line, argb, scale);
    }

    public static void textOverMob(Entity e, int line, String text, int argb, float scale) {
        Gizmos.billboardTextOverMob(e, line, text, argb, scale);
    }
}
