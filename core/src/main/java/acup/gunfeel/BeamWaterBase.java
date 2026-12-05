package acup.gunfeel;

import java.util.List;

/** Ordered water spans and the attenuation and stopping distance of a beam. */
public class BeamWaterBase {
    public static final String KEY = "beamWater";

    public interface Parameters {
        boolean on();
        double length();
        double fade();
    }

    // on = beamWater, length = beamWaterLength, fade = beamWaterFade
    public static class Settings implements Parameters {
        private final boolean on;
        private final double length, fade;
        public Settings(boolean on, double length, double fade) {
            this.on = on; this.length = length; this.fade = fade;
        }
        public boolean on() { return on; }
        public double length() { return length; }
        public double fade() { return fade; }
        public static final Settings DEFAULT = new Settings(true, 2.0, 0.1);
        public static Settings current() {
            return new Settings(onSetting(), lengthSetting(), fadeSetting());
        }
    }

    protected static boolean onSetting() { return ReaimTimes.flag(KEY, true); }
    protected static double lengthSetting() { return Math.max(0.05F, ReaimTimes.number("beamWaterLength", 2F)); }
    protected static double fadeSetting() { return Math.clamp(ReaimTimes.number("beamWaterFade", 0.1F), 0.001F, 0.99F); }

    public static final BeamWaterBase NONE = new BeamWaterBase(new double[0], 1.0, Double.POSITIVE_INFINITY);
    // start, end, rho per span, in blocks from the beam's start, in order
    private final double[] spans;
    private final double length, gone;

    public interface Factory<T extends BeamWaterBase> {
        T make(double[] spans, double length, double gone);
    }

    private static final Factory<BeamWaterBase> MAKE = new Factory<BeamWaterBase>() {
        public BeamWaterBase make(double[] spans, double length, double gone) {
            return new BeamWaterBase(spans, length, gone);
        }
    };

    protected BeamWaterBase(double[] spans, double length, double gone) {
        this.spans = spans; this.length = length; this.gone = gone;
    }

    public static <T extends BeamWaterBase> T of(List<double[]> spans, Parameters s, T none, Factory<T> factory) {
        if (!s.on() || spans.isEmpty()) return none;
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
        return factory.make(flat, s.length(), gone);
    }

    public static BeamWaterBase of(List<double[]> spans, Settings s) {
        return of(spans, s, NONE, MAKE);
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
    public double gone() { return gone; }
}
