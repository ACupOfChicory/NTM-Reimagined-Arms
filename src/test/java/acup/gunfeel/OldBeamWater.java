package acup.gunfeel;

import java.util.List;

/** Pure spans code copied from git show ba5743f:src/main/java/acup/gunfeel/BeamWater.java. */
public final class OldBeamWater {
    public static final String KEY = "beamWater";

    // on = beamWater, length = beamWaterLength (blocks), fade = beamWaterFade (the share at which the beam is gone)
    public record Settings(boolean on, double length, double fade) {
        public static final Settings DEFAULT = new Settings(true, 2.0, 0.1);

        public static Settings current() {
            return new Settings(ReaimTimes.flag(KEY, true), Math.max(0.05F, ReaimTimes.number("beamWaterLength", 2F)),
                    Math.clamp(ReaimTimes.number("beamWaterFade", 0.1F), 0.001F, 0.99F));
        }
    }

    // no water on the way (or beamWater off): the whole damage everywhere, never gone
    public static final OldBeamWater NONE = new OldBeamWater(new double[0], 1.0, Double.POSITIVE_INFINITY);

    // start, end, rho per span, in blocks from the beam's start, in order
    private final double[] spans;
    private final double length;
    private final double gone;

    private OldBeamWater(double[] spans, double length, double gone) {
        this.spans = spans;
        this.length = length;
        this.gone = gone;
    }

    // the water on the way from `from` to `to` in the level (the server's settings). Only loaded chunks are looked at:
    // a gun's beam is 250 blocks long, and this look must not load the chunks behind a wall it stops at


    // the same on spans {start, end, rho} in order (WaterPath.water; the tests give their own)
    public static OldBeamWater of(List<double[]> spans, Settings s) {
        if (!s.on() || spans.isEmpty()) return NONE;
        double[] flat = new double[spans.size() * 3];
        // the depth (sum of rho·s / L) at which it is gone, and where along the way it gets there
        double depth = Math.log(1 / s.fade()) * s.length(), sum = 0, gone = Double.POSITIVE_INFINITY;
        for (int i = 0; i < spans.size(); i++) {
            double[] sp = spans.get(i);
            flat[i * 3] = sp[0];
            flat[i * 3 + 1] = sp[1];
            flat[i * 3 + 2] = sp[2];
            if (gone < Double.POSITIVE_INFINITY || sp[2] <= 0) continue;
            double add = sp[2] * (sp[1] - sp[0]);
            if (sum + add >= depth) gone = sp[0] + (depth - sum) / sp[2];
            sum += add;
        }
        return new OldBeamWater(flat, s.length(), gone);
    }

    // the share of the beam's damage left `t` blocks along its way
    public double k(double t) {
        double sum = 0;
        for (int i = 0; i < spans.length; i += 3) {
            if (spans[i] >= t) break;
            sum += spans[i + 2] * (Math.min(spans[i + 1], t) - spans[i]);
        }
        return sum <= 0 ? 1.0 : Math.exp(-sum / length);
    }

    // how far along its way the beam is gone in the water, else infinity
    public double gone() {
        return gone;
    }
}
