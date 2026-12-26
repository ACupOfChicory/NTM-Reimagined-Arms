package acup.gunfeel.guard;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Work the players' clients ask of the server, so much of it a tick: a player's own is done at once while there is some
 * left of their share of the tick, the rest waits, and the players' waiting work is done in turn. On the server's thread.
 */
public final class Turns<K, T> {
    private record Job<T>(T what, long cost, long size) {
    }

    private static final class Line<T> {
        final ArrayDeque<Job<T>> jobs = new ArrayDeque<>();
        long size, spent;
    }

    private final Map<K, Line<T>> lines = new LinkedHashMap<>();
    private final long share, tick, most;
    private final Consumer<T> work;
    private long spent;

    /**
     * @param share the cost one player's work may come to in a tick
     * @param tick  and everybody's
     * @param most  the size of a player's work kept waiting at most
     */
    public Turns(long share, long tick, long most, Consumer<T> work) {
        this.share = share;
        this.tick = tick;
        this.most = most;
        this.work = work;
    }

    /** false: too much of this player's waits already, and this is not done at all */
    public boolean add(K player, T what, long cost, long size) {
        Line<T> line = lines.computeIfAbsent(player, k -> new Line<>());
        if (line.jobs.isEmpty() && fits(line, cost)) {
            run(line, what, cost);
            return true;
        }
        if (line.size + size > most) return false;
        line.jobs.add(new Job<>(what, cost, size));
        line.size += size;
        return true;
    }

    // one heavier than a whole share is done alone
    private boolean fits(Line<T> line, long cost) {
        return (line.spent == 0 || line.spent + cost <= share) && (spent == 0 || spent + cost <= tick);
    }

    private void run(Line<T> line, T what, long cost) {
        line.spent += cost;
        spent += cost;
        work.accept(what);
    }

    /** a new tick: the work that waits, a piece of each player's in turn */
    public void tick() {
        spent = 0;
        for (Iterator<Line<T>> it = lines.values().iterator(); it.hasNext();) {
            Line<T> line = it.next();
            line.spent = 0;
            if (line.jobs.isEmpty()) it.remove();
        }
        K first = null;
        for (boolean more = true; more;) {
            more = false;
            for (var e : lines.entrySet()) {
                Line<T> line = e.getValue();
                Job<T> job = line.jobs.peek();
                if (job == null) continue;
                if (!fits(line, job.cost)) {
                    if (first == null) first = e.getKey();
                    continue;
                }
                line.jobs.poll();
                line.size -= job.size;
                run(line, job.what, job.cost);
                more = true;
            }
        }
        // whoever was left without goes before the others next tick
        if (first != null) {
            var before = new LinkedHashMap<K, Line<T>>();
            for (var e : lines.entrySet()) {
                if (e.getKey().equals(first)) break;
                before.put(e.getKey(), e.getValue());
            }
            before.forEach((k, line) -> {
                lines.remove(k);
                lines.put(k, line);
            });
        }
    }

    public void clear() {
        lines.clear();
        spent = 0;
    }

    int waiting() {
        return lines.values().stream().mapToInt(l -> l.jobs.size()).sum();
    }
}
