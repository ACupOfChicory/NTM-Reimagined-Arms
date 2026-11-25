package acup.gunfeel.gas;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * Bullets and blasts stir the gas clouds: the rules are core's ({@link GasStirBase}); this keeps the calls of
 * MixinBulletServer, MixinExplosionContext and GasSetup as they were.
 */
public final class GasStir extends GasStirBase {
    private GasStir() {
    }

    /** A bullet moved from {@code from} to {@code to} this tick. */
    public static void bullet(ServerLevel level, Vec3 from, Vec3 to) {
        if (from == null || to == null) return;
        bullet(level, from.x, from.y, from.z, to.x, to.y, to.z);
    }

    /** A blast of this reach (where it hurts, in blocks) went off. */
    public static void blast(ServerLevel level, Vec3 at, float reach) {
        if (at == null) return;
        blast(level, at.x, at.y, at.z, reach);
    }
}
