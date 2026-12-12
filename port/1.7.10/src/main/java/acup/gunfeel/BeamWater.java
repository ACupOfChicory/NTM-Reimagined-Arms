package acup.gunfeel;

import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** A beam in water (26.2: BeamWater). 1.7.10's water is not ported yet: none on any way, the whole damage everywhere. */
public final class BeamWater extends BeamWaterBase {
    public static final BeamWater NONE = new BeamWater(new double[0], 1.0, Double.POSITIVE_INFINITY);

    private BeamWater(double[] spans, double length, double gone) {
        super(spans, length, gone);
    }

    public static BeamWater along(World level, Vec3 from, Vec3 to) {
        return NONE;
    }
}
