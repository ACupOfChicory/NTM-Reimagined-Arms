package acup.gunfeel.fire;

import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The game's blocks for core's cubes and lumps, on the client and on a dedicated server: the server's falling drops
 * ({@link FireLumps}) ask it every tick. So nothing of the client's and no LWJGL here: in {@link CpuCubes}, whose
 * buffers need both, it stopped a dedicated server at its first drop.
 */
final class FireWalls {
    private FireWalls() {
    }

    /** The game's blocks met going from one point to the other (the client's level, the server's, a test's). */
    @FunctionalInterface
    interface Clip {
        BlockHitResult clip(Vec3 from, Vec3 to);
    }

    /** The game's blocks for the cubes ({@link FireCubes.Walls}): what {@code clip} meets, its face and point. */
    static FireCubes.Walls walls(Clip clip) {
        return (fx, fy, fz, tx, ty, tz, hit) -> hit(clip.clip(new Vec3(fx, fy, fz), new Vec3(tx, ty, tz)), hit);
    }

    /** {@link #walls}, keeping its last clip's own result (the block it met, for the server's lumps). */
    static final class Recorded implements FireCubes.Walls {
        private final Clip clip;
        BlockHitResult last;

        Recorded(Clip clip) {
            this.clip = clip;
        }

        @Override
        public boolean clip(double fx, double fy, double fz, double tx, double ty, double tz, FireCubes.Hit hit) {
            last = clip.clip(new Vec3(fx, fy, fz), new Vec3(tx, ty, tz));
            return hit(last, hit);
        }
    }

    // a clip's result into core's hit: true when it met a block
    private static boolean hit(BlockHitResult r, FireCubes.Hit hit) {
        if (r.getType() != HitResult.Type.BLOCK) return false;
        var d = r.getDirection();
        var at = r.getLocation();
        hit.x = at.x;
        hit.y = at.y;
        hit.z = at.z;
        hit.stepX = d.getStepX();
        hit.stepY = d.getStepY();
        hit.stepZ = d.getStepZ();
        hit.inside = r.isInside();
        return true;
    }
}
