package acup.gunfeel.gas.client;

// STUB (the fire's part) of the gas' burning phosphorus' sparks: MixinLavaTrail asks whether one is being made. The real
// one takes this file's place when the branches are merged.
public final class WpSparks {
    private WpSparks() {
    }

    /** a spark is being made right now (its vanilla lava particle is being constructed) */
    public static boolean making() {
        return false;
    }
}
