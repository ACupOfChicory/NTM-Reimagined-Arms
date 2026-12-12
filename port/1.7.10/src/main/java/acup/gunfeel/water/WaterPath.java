package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * Stub: every place is dry, as the server's bullets fly on 1.7.10 until their water is ported (BulletServer.water).
 * The server's part brings the real one, the same for both sides.
 */
public final class WaterPath extends LiquidPath {
    private static final Fluids DRY = new Fluids() {
        @Override
        public @Nullable Cell at(int x, int y, int z) {
            return null;
        }

        @Override
        public Vec3d flow(int x, int y, int z) {
            return new Vec3d(0, 0, 0);
        }
    };

    private WaterPath() {
    }

    public static Fluids of(World level) {
        return DRY;
    }

    public static Result trace(World level, Vec3 from, Vec3 to, double f, WaterClass cls, WaterClass.@Nullable Expansion ex, double opened, int skips,
            long seed, Settings s, @Nullable Object bullet) {
        return trace(of(level), Vecs.of(from), Vecs.of(to), f, cls, ex, opened, skips, seed, s, bullet);
    }
}
