package acup.gunfeel.water;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Vecs;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

// A bullet's path through liquid in one tick, on 1.7.10: core's LiquidPath (the walk, the drag, the stop, the skip,
// the events) traced from the game's points. The result is core's LiquidPath.Result as it is: its readers make a Vec3
// where they need one.
public final class WaterPath extends LiquidPath {
    private WaterPath() {
    }

    public static Fluids of(World level) {
        return LevelFluids.of(level);
    }

    // ex = how the bullet expands (null: it does not), opened = its path in water so far × the density (Result.opened
    // of its last tick); skips = how many times the bullet skipped already; seed = for the skip's turn (the same on
    // both sides: the bullet's id and its skips)
    public static Result trace(World level, Vec3 from, Vec3 to, double f, WaterClass cls, WaterClass.@Nullable Expansion ex, double opened, int skips,
            long seed, Settings s, @Nullable Object bullet) {
        return trace(of(level), Vecs.of(from), Vecs.of(to), f, cls, ex, opened, skips, seed, s, bullet);
    }

    // the water along from -> to, in order: {start, end, rho} per cell of water, in blocks from `from` (a beam in
    // water, BeamWater). Lava and other liquids are not water here
    public static List<double[]> water(Fluids w, Vec3 from, Vec3 to) {
        return LiquidPath.water(w, Vecs.of(from), Vecs.of(to));
    }
}
