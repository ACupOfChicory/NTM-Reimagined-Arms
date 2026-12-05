package acup.gunfeel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.water.WaterPath;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// A beam in water (beamWater, server; with beamRules, the same beams and arcs): its damage falls with the path it goes
// through water, x exp(-rho·s / L) with L = beamWaterLength blocks and rho 1 (a falling stream 0.15, as for bullets:
// WaterPath.density), and where less than beamWaterFade of it is left the beam is gone: it ends there and hits
// nothing. With L 2 and 0.1: 1 block of water leaves 0.61 of the damage, 3 blocks 0.22, the beam is gone after
// L·ln(1/0.1) = 4.6 blocks. A bullet's damage goes as f² = exp(-2s / L) with its own L (a pistol's 1.25: 0.20 after a
// block, gone after 2.4; a rifle's 0.65: 0.05, gone after 1.2). Only water: NTM's beams go through every liquid
// (Fluid.NONE), lava and the rest stay so.
public final class BeamWater extends BeamWaterBase {
    public static final String KEY = BeamWaterBase.KEY;

    // on = beamWater, length = beamWaterLength (blocks), fade = beamWaterFade (the share at which the beam is gone)
    public record Settings(boolean on, double length, double fade) implements BeamWaterBase.Parameters {
        public static final Settings DEFAULT = new Settings(true, 2.0, 0.1);

        public static Settings current() {
            return new Settings(onSetting(), lengthSetting(), fadeSetting());
        }
    }

    // no water on the way (or beamWater off): the whole damage everywhere, never gone
    public static final BeamWater NONE = new BeamWater(new double[0], 1.0, Double.POSITIVE_INFINITY);

    private BeamWater(double[] spans, double length, double gone) {
        super(spans, length, gone);
    }

    private static final Factory<BeamWater> MAKE = new Factory<BeamWater>() {
        public BeamWater make(double[] spans, double length, double gone) {
            return new BeamWater(spans, length, gone);
        }
    };

    // the water on the way from `from` to `to` in the level (the server's settings). Only loaded chunks are looked at:
    // a gun's beam is 250 blocks long, and this look must not load the chunks behind a wall it stops at
    public static BeamWater along(Level level, Vec3 from, Vec3 to) {
        Settings s = Settings.current();
        if (!s.on()) return NONE;
        WaterPath.Fluids all = WaterPath.of(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        WaterPath.Fluids loaded = new WaterPath.Fluids() {
            @Override
            public WaterPath.@Nullable Cell at(int x, int y, int z) {
                return level.isLoaded(pos.set(x, y, z)) ? all.at(x, y, z) : null;
            }

            @Override
            public Vec3d flow(int x, int y, int z) {
                return all.flow(x, y, z);
            }
        };
        return of(WaterPath.water(loaded, from, to), s);
    }

    // the same on spans {start, end, rho} in order (WaterPath.water; the tests give their own)
    public static BeamWater of(List<double[]> spans, Settings s) {
        return BeamWaterBase.of(spans, s, NONE, MAKE);
    }
}
