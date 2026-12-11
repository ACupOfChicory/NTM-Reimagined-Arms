package acup.gunfeel.smoke;

/**
 * The server's time on the clouds (the {@code smoke} command and the stands show it): summed over ticks that had any,
 * told as an average and the most each 100 of them. One per server, on its thread.
 */
public final class SmokeServerCost {
    private long nanos, max;
    private int ticks, clouds;
    private volatile String last = "not measured yet";

    /** A tick with {@code n} clouds took {@code spent} ns. */
    public void tick(long spent, int n) {
        nanos += spent;
        max = Math.max(max, spent);
        ticks++;
        clouds = Math.max(clouds, n);
        if (ticks >= 100) {
            last = String.format(java.util.Locale.ROOT, "%.3f ms a tick on average, %.3f at most, over %d ticks, up to %d clouds",
                    nanos / 1e6 / ticks, max / 1e6, ticks, clouds);
            org.slf4j.LoggerFactory.getLogger("ntm-gunfeel").debug("Smoke server cost: {}", last);
            nanos = max = 0L;
            ticks = clouds = 0;
        }
    }

    /** The time over the last 100 ticks with any clouds. */
    public String last() {
        return last;
    }
}
