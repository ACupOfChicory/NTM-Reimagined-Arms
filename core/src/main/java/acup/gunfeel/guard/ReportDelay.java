package acup.gunfeel.guard;

import java.util.Arrays;

/**
 * How long a player's reports take to come, from their shot sent to them to the first report of its bullet: the middle
 * of the last eight. The game's own ping is renewed every 15 seconds and smoothed. A client may hold its reports to
 * seem slower: what that gains it ends at maxRewindMs.
 */
final class ReportDelay {
    private final int[] last = new int[8];
    private int n;

    void add(long ms) {
        last[n++ % last.length] = (int) Math.clamp(ms, 0L, 60_000L);
        if (n == 2 * last.length) n = last.length;
    }

    /** ms; none measured yet: {@code ping} */
    int get(int ping) {
        int k = Math.min(n, last.length);
        if (k == 0) return ping;
        int[] s = Arrays.copyOf(last, k);
        Arrays.sort(s);
        return s[k / 2];
    }
}
