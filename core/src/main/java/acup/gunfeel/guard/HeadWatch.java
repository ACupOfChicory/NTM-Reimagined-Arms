package acup.gunfeel.guard;

import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;

/** How far the hits said to be on the head were from it on the server, by the kind of the one hit. */
public final class HeadWatch {
    /** blocks: a hit is counted under the first of these it is within; one past them all, and one whose head is not known, after */
    static final double[] WITHIN = { 0, 0.05, 0.1, 0.15, 0.2, 0.25, 0.35, 0.5, 1 };

    private final Map<String, long[]> kinds = new TreeMap<>();

    /** {@code off}: NaN: the server does not know its head */
    public synchronized void add(String kind, double off) {
        int i = 0;
        if (Double.isNaN(off)) i = WITHIN.length + 1;
        else while (i < WITHIN.length && off > WITHIN[i]) i++;
        kinds.computeIfAbsent(kind, k -> new long[WITHIN.length + 2])[i]++;
    }

    public String bounds() {
        return Arrays.toString(WITHIN);
    }

    public synchronized long all(String kind) {
        long[] n = kinds.get(kind);
        return n == null ? 0 : Arrays.stream(n).sum();
    }

    public synchronized void clear() {
        kinds.clear();
    }

    /** the counts by WITHIN, then past them, then not known */
    @Override
    public synchronized String toString() {
        StringBuilder s = new StringBuilder();
        kinds.forEach((k, n) -> s.append(s.isEmpty() ? "" : "; ").append(k).append(' ').append(Arrays.toString(n)));
        return s.toString();
    }
}
