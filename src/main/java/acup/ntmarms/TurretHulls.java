package acup.ntmarms;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The housings of the turrets standing in each world, for what flies: a bullet, a beam, a fragment stops at one as at a
 * block (TurretBody). The game and NTM know nothing of them: one walks, builds and clicks through as before. The server
 * and the client keep each its own, told by the turrets as they tick (MixinTurretBody).
 */
public final class TurretHulls {
    private TurretHulls() {
    }

    /** a turret and its column */
    public record Hull(BlockEntity turret, TurretBody body) {
    }

    /** the path's stop at a turret's housing; its block is the turret's own, wherever on the column it is */
    public static final class TurretHit extends BlockHitResult {
        public final BlockEntity turret;

        TurretHit(Vec3 at, Direction face, BlockEntity turret) {
            super(at, face, turret.getBlockPos(), false);
            this.turret = turret;
        }
    }

    private static final Map<Level, List<Hull>> HULLS = java.util.Collections.synchronizedMap(new WeakHashMap<>());
    private static final Direction[] FACES = Direction.values();

    /** a turret's first tick in {@code level}; its axis at (x, z) */
    public static void stands(Level level, BlockEntity turret, double x, double z) {
        BlockPos pos = turret.getBlockPos();
        TurretBody body = TurretBody.of(TurretHits.name(turret), x, pos.getY(), z);
        if (body == null) return;
        List<Hull> hulls = HULLS.computeIfAbsent(level, l -> new CopyOnWriteArrayList<>());
        // the ones broken or gone with their chunks
        hulls.removeIf(h -> h.turret.isRemoved() || h.turret == turret);
        hulls.add(new Hull(turret, body));
    }

    /** the first housing on the path, or null */
    public static @Nullable TurretHit first(Level level, Vec3 from, Vec3 to) {
        List<Hull> hulls = HULLS.get(level);
        if (hulls == null || hulls.isEmpty() || !HurtDoorBase.on()) return null;
        Hull met = null;
        TurretBody.Entry in = null;
        for (Hull hull : hulls) {
            TurretBody.Entry e = hull.body.enters(from.x, from.y, from.z, to.x, to.y, to.z);
            if (e == null || in != null && e.at() >= in.at() || hull.turret.isRemoved() || !(TurretHits.whole(hull.turret) > 0)) continue;
            met = hull;
            in = e;
        }
        return met == null ? null : new TurretHit(from.lerp(to, in.at()), FACES[in.face()], met.turret);
    }

    /** the first stop on the path: {@code blocks}' (the world's, by the path's start and end) or a turret's housing before it */
    public static BlockHitResult clip(Level level, Vec3 from, Vec3 to, BiFunction<Vec3, Vec3, BlockHitResult> blocks) {
        TurretHit hull = first(level, from, to);
        if (hull == null) return blocks.apply(from, to);
        BlockHitResult block = blocks.apply(from, hull.getLocation());
        return block.getType() == HitResult.Type.MISS ? hull : block;
    }

    /** the column of {@code turret}, or null: it has none or has not ticked here */
    public static @Nullable TurretBody body(Level level, BlockEntity turret) {
        List<Hull> hulls = HULLS.get(level);
        if (hulls != null) for (Hull hull : hulls) if (hull.turret == turret) return hull.body;
        return null;
    }

    /** the turrets of {@code level} */
    static List<Hull> of(Level level) {
        List<Hull> hulls = HULLS.get(level);
        return hulls == null ? List.of() : hulls;
    }
}
