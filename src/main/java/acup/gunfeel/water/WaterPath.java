package acup.gunfeel.water;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import acup.gunfeel.Wiring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

// A bullet's path through liquid in one tick, on 26.2: core's LiquidPath (the walk, the drag, the stop, the skip, the
// events) traced from the game's points. The result is core's LiquidPath.Result as it is (points as Vec3d, events as
// LiquidEvents.Hit): its readers make a Vec3 where they need one. WaterEvents.fire turns the events into
// WaterEvents.Event for the client's listeners only.
// The world is read through LiquidPath.Fluids (of(level): Wiring.liquids).
public final class WaterPath extends LiquidPath {
    private WaterPath() {
    }

    public static Fluids of(BlockGetter level) {
        return Wiring.liquids(level);
    }

    // core's event in the game's types (for the client's listeners: WaterEvents.fire, WaterFx.tracerEvent)
    static WaterEvents.Event event(LiquidEvents.Hit h) {
        return new WaterEvents.Event(h.type(), Vecs.mc(h.at()), Direction.from3DDataValue(h.face()), Vecs.mc(h.normal()), h.f(), h.cls(), h.kind(),
                h.liquid(), Vecs.mc(h.flow()), h.depth(), h.under(), Vecs.mc(h.dir()), new BlockPos(h.x(), h.y(), h.z()), (Entity) h.bullet());
    }

    public static LiquidPath.Result trace(BlockGetter level, Vec3 from, Vec3 to, double f, WaterClass cls, WaterClass.@Nullable Expansion ex,
            double opened, int skips, long seed, Settings s, @Nullable Entity bullet) {
        return trace(of(level), from, to, f, cls, ex, opened, skips, seed, s, bullet);
    }

    public static LiquidPath.Result trace(Fluids w, Vec3 from, Vec3 to, double f, WaterClass cls, int skips, long seed, Settings s,
            @Nullable Entity bullet) {
        return trace(w, from, to, f, cls, null, 0, skips, seed, s, bullet);
    }

    // ex = how the bullet expands (null: it does not), opened = its path in water so far × the density (Result.opened
    // of its last tick); skips = how many times the bullet skipped already; seed = for the skip's turn (the same on
    // both sides: the bullet's id and its skips)
    public static LiquidPath.Result trace(Fluids w, Vec3 from, Vec3 to, double f, WaterClass cls, WaterClass.@Nullable Expansion ex,
            double opened, int skips, long seed, Settings s, @Nullable Entity bullet) {
        return LiquidPath.trace(w, Vecs.of(from), Vecs.of(to), f, cls, ex, opened, skips, seed, s, bullet);
    }

    // the water along from -> to, in order: {start, end, rho} per cell of water, in blocks from `from` (a beam in
    // water, BeamWater). Lava and other liquids are not water here
    public static List<double[]> water(Fluids w, Vec3 from, Vec3 to) {
        return LiquidPath.water(w, Vecs.of(from), Vecs.of(to));
    }
}
