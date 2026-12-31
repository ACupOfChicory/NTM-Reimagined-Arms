package acup.ntmarms.ai.pack;

/** A number's bounds as an author writes them: a number alone (that very one) or { "min": …, "max": … }, either left out. Both ends count. */
public record Range(double min, double max) {
    public static final Range ONE = new Range(1, 1);

    public boolean has(double v) {
        return v >= min && v <= max;
    }

    /** a time of day in ticks: from min to max, over midnight where min is the later */
    public boolean around(double v) {
        return min <= max ? has(v) : v >= min || v <= max;
    }

    /** a whole number of it by chance, each as likely */
    public int roll(acup.ntmarms.GameRandom rng) {
        int lo = (int) Math.ceil(min), hi = (int) Math.floor(max);
        return hi <= lo ? lo : lo + rng.nextInt(hi - lo + 1);
    }

    static String number(double v) {
        return v == Math.rint(v) && Math.abs(v) < 1e15 ? Long.toString((long) v) : String.format(java.util.Locale.ROOT, "%.2f", v);
    }

    @Override
    public String toString() {
        if (min == max) return number(min);
        if (min == Double.NEGATIVE_INFINITY) return "up to " + number(max);
        if (max == Double.POSITIVE_INFINITY) return number(min) + " or more";
        return number(min) + " to " + number(max);
    }
}
