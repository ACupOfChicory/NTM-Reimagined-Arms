package acup.gunfeel;

import java.util.List;

import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Stub: what this player's bullets hit on the models drawn here, told to the server, is the hits' part. Follows no bullet. */
final class HitReports {
    private HitReports() {
    }

    record Met(Entity entity, double distance, Vec3 point, byte zone) {
    }

    static boolean follow(ShotPayload p) {
        return false;
    }

    public static void untracked(ShotPayload p) {
    }

    static List<Met> meet(World level, int owner, boolean ownerToo, boolean first, Vec3 a, Vec3 b) {
        return List.of();
    }

    static void hit(int bullet, Met m, double age) {
    }

    static void tested(int bullet, double age) {
    }

    public static void clear() {
    }
}
