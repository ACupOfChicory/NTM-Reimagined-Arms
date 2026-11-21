package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/**
 * Whether a mob sees a target now (SensesBase, core): 26.2's callers with a Mob, a LivingEntity and SmokeClouds; the
 * lean's eyes and points by AiLean's staff. Its counters (parts, rays, looks, nanos) are SensesBase's.
 */
public final class Senses {
    /** the parts of a target a look sees: bits of SensesBase.parts */
    public static final int HEAD = SensesBase.HEAD, CHEST = SensesBase.CHEST, LEGS = SensesBase.LEGS, WHOLE = SensesBase.WHOLE;
    static final double VEIL = SensesBase.VEIL, MAX_VEIL = SensesBase.MAX_VEIL;
    static final double GRASS = SensesBase.GRASS;
    static final double NEAR = SensesBase.NEAR;
    static final double BEHIND = SensesBase.BEHIND, CREEPING = SensesBase.CREEPING;
    static final double STILL_PACE = SensesBase.STILL_PACE;
    static final double LYING = SensesBase.LYING, CROUCHING = SensesBase.CROUCHING, RUNNING = SensesBase.RUNNING;
    static final double RUN_PACE = SensesBase.RUN_PACE;
    static final double PLAIN = SensesBase.PLAIN;
    static final double PRIMED_SHARE = SensesBase.PRIMED_SHARE;
    static final int PRIMED_MIN = SensesBase.PRIMED_MIN;

    /** the stands: core's answers against the former code's (AiCheck), else null */
    static @Nullable AiN02Alike alike;

    private Senses() {
    }

    /** in plain sight along the line (Sight.plain) */
    public static boolean plain(VoxelRay.Source voxels, double x0, double y0, double z0, double x1, double y1, double z1) {
        return SensesBase.plain(voxels, x0, y0, z0, x1, y1, z1);
    }

    /** -1: not seen; else the ticks it takes to notice the target from here; all three parts looked at */
    public static int look(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, Mob mob, LivingEntity target, AiProfile p) {
        return look(voxels, smoke, mob, target, p, true);
    }

    /** as above; with whole false it stops at the first part it sees (SensesBase.look) */
    public static int look(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, Mob mob, LivingEntity target, AiProfile p, boolean whole) {
        return look(voxels, smoke, mob, target, p, whole, false);
    }

    /** as above; primed: one looked for (SensesBase.look) */
    public static int look(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, Mob mob, LivingEntity target, AiProfile p, boolean whole, boolean primed) {
        if (alike == null) return SensesBase.look(voxels, smoke, AiLean.STAFF, EntityBody.of(mob), EntityBody.of(target), p, whole, primed);
        long rays = SensesBase.rays;
        int answer = SensesBase.look(voxels, smoke, AiLean.STAFF, EntityBody.of(mob), EntityBody.of(target), p, whole, primed);
        alike.look(voxels, smoke, mob, target, p, whole, primed, answer, SensesBase.parts, SensesBase.rays - rays);
        return answer;
    }

    /** whether a point is in plain sight from the eye (blocks, a veil past PLAIN and smoke only, no field of view) */
    public static boolean clearLine(VoxelRay.Source voxels, @Nullable SmokeClouds smoke, Vec3 eye, Vec3 point) {
        boolean answer = SensesBase.clearLine(voxels, smoke, eye.x, eye.y, eye.z, point.x, point.y, point.z);
        if (alike != null) alike.clearLine(voxels, smoke, eye, point, answer);
        return answer;
    }

    static String info() {
        return SensesBase.info();
    }
}
