package acup.gunfeel.fire;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** FireLumpsMotion as it was on 26.2 (Vec3, BlockHitResult): FireLumpsMotionCoreTest's reference. A drop's tick, shared by the server and the client's prediction. Velocities are blocks a tick. */
final class FireLumpsMotionOld {
    static final double TICKS = 20, GRAVITY = 8.0 / 400, SLIDE_GRAVITY = 0.15 / 400;
    static final double SLIDE_START = -0.015, BREAK_SPEED = 0.008;
    static final double SUPPORT_DOWN = 0.04, SUPPORT_REACH = 0.1, FACE_GAP = 0.03, CEILING_GAP = 0.05;
    static final float CORRECT_SECONDS = 0.2F;
    static final double CORRECT_STEP = 0.1;

    static class Body {
        double x, y, z, vx, vy, vz;
        int face = -1;
        boolean sliding;

        void set(Body b) {
            x = b.x; y = b.y; z = b.z;
            vx = b.vx; vy = b.vy; vz = b.vz;
            face = b.face;
            sliding = b.sliding;
        }
    }

    @FunctionalInterface
    interface Clip {
        BlockHitResult clip(Vec3 from, Vec3 to);
    }

    private FireLumpsMotionOld() {}

    /** Advances one tick; returns its sweep for the server's mob and water checks before landing. */
    static BlockHitResult step(Body b, Clip world) {
        if (b.sliding) {
            Direction d = Direction.from3DDataValue(b.face);
            Vec3 at = new Vec3(b.x, b.y - SUPPORT_DOWN, b.z);
            if (world.clip(at, at.add(-d.getStepX() * SUPPORT_REACH, 0, -d.getStepZ() * SUPPORT_REACH)).getType() != HitResult.Type.BLOCK) {
                b.sliding = false;
                b.face = -1;
                b.vx = d.getStepX() * BREAK_SPEED;
                b.vz = d.getStepZ() * BREAK_SPEED;
            }
        }
        b.vy -= b.sliding ? SLIDE_GRAVITY : GRAVITY;
        Vec3 from = new Vec3(b.x, b.y, b.z), to = from.add(b.vx, b.vy, b.vz);
        BlockHitResult hit = world.clip(from, to);
        Vec3 end = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : to;
        b.x = end.x; b.y = end.y; b.z = end.z;
        if (hit.getType() == HitResult.Type.BLOCK && !hit.isInside()) {
            Direction d = hit.getDirection();
            b.x += d.getStepX() * FACE_GAP;
            b.z += d.getStepZ() * FACE_GAP;
            b.vx = b.vy = b.vz = 0;
            if (d == Direction.DOWN) b.y -= CEILING_GAP;
            else {
                b.face = d.ordinal();
                b.sliding = false;
            }
        }
        return hit;
    }
}
