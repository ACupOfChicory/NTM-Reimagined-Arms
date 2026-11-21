package acup.gunfeel.water;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import acup.gunfeel.water.LiquidPath.Fluids;
import acup.gunfeel.water.LiquidPath.Settings;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

// The tests' view of a path in the game's types: what 26.2's WaterPath.Result was (a46cd7a) before WaterTick took core's
// LiquidPath.Result as it is. The tests check the same numbers through it; its events are core's list itself.
final class GamePath {
    private GamePath() {
    }

    static Result trace(Fluids w, Vec3 from, Vec3 to, double f, WaterClass cls, int skips, long seed, Settings s,
            @Nullable Entity bullet) {
        return new Result(from, to, WaterPath.trace(w, from, to, f, cls, skips, seed, s, bullet));
    }

    static Result trace(Fluids w, Vec3 from, Vec3 to, double f, WaterClass cls, WaterClass.@Nullable Expansion ex,
            double opened, int skips, long seed, Settings s, @Nullable Entity bullet) {
        return new Result(from, to, WaterPath.trace(w, from, to, f, cls, ex, opened, skips, seed, s, bullet));
    }

    // a skip off the surface: the bullet is put at `at` and goes on in `dir` (unit) with f
    public record Skip(Vec3 at, Vec3 dir, double f) {
    }

    // LiquidPath.Result in the game's types (see there), with what WaterTick keeps on it for the tick
    public static final class Result {
        public final Vec3 from, to;
        public final double water, f, opened;
        public final @Nullable Vec3 stop;
        public final @Nullable Skip skip;
        // in the order along the path; WaterTick takes out the ones past a block and adds the bottom it hit. The list is
        // core's own (LiquidPath.Result.events), not a copy
        public final List<LiquidEvents.Hit> events;
        private final LiquidPath.Result path;

        Result(Vec3 from, Vec3 to, LiquidPath.Result path) {
            this.from = from;
            this.to = to;
            this.water = path.water;
            this.f = path.f;
            this.opened = path.opened;
            this.stop = path.stop == null ? null : Vecs.mc(path.stop);
            this.skip = path.skip == null ? null : new Skip(Vecs.mc(path.skip.at()), Vecs.mc(path.skip.dir()), path.skip.f());
            this.events = path.events;
            this.path = path;
        }

        // core's result itself
        LiquidPath.Result core() {
            return path;
        }

        // f at the start of the tick
        public double startF() {
            return path.startF();
        }

        public WaterClass cls() {
            return path.cls();
        }

        // the path starts in liquid; one starting right on its surface (the last tick ended there) comes in from outside
        public boolean startsIn() {
            return path.startsIn();
        }

        // the parts of the path in liquid, in order: {from, to} each (bubbles go along them)
        public List<Vec3[]> wet() {
            List<Vec3d[]> wet = path.wet();
            List<Vec3[]> out = new ArrayList<>(wet.size());
            for (Vec3d[] w : wet) out.add(new Vec3[] {Vecs.mc(w[0]), Vecs.mc(w[1])});
            return out;
        }

        // the point's place along the path, 0 at `from`, 1 at `to`
        public double t(Vec3 p) {
            return path.t(Vecs.of(p));
        }

        // the same for a point in core's terms (an event's): no Vec3 made
        public double t(Vec3d p) {
            return path.t(p);
        }

        // where the path ends: the stop, the skip, else `to`. Blocks and mobs past it are not hit.
        public Vec3 end() {
            return stop != null ? stop : skip != null ? skip.at() : to;
        }

        public boolean cut() {
            return stop != null || skip != null;
        }

        // the fraction at the point of the path nearest to p
        public double fAt(Vec3 p) {
            return path.fAt(Vecs.of(p));
        }

        public double fAt(double t) {
            return path.fAt(t);
        }

        // how far the bullet has opened at a point of the path (opened at its start and in the water up to there)
        public double openedAt(double t) {
            return path.openedAt(t);
        }

        public boolean inLiquid(Vec3 p) {
            return path.inLiquid(Vecs.of(p));
        }

        // the bullet hit a block at `at` (face = the block's face) while in the liquid: shallow water, BOTTOM; null if
        // the point is not in the liquid
        public LiquidEvents.@Nullable Hit bottom(Vec3 at, Direction face) {
            return path.bottom(Vecs.of(at), face.get3DDataValue());
        }
    }

}
