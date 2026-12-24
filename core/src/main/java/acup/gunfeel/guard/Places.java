package acup.gunfeel.guard;

import java.util.HashMap;
import java.util.Map;

import acup.gunfeel.Vec3d;

/**
 * Where the mobs and players near players were in the last ticks. A client draws the others where they were a ping and
 * a few ticks ago, and says what its bullet hit there; the server takes a hit on one that was there then.
 */
public final class Places {
    /** the ticks kept */
    static final int TICKS = 40;
    /** the client is this many server ticks behind what it is told: it draws the others over three, told every second or third */
    static final int DRAWN = 5;
    /** and may lag this much more, ms */
    static final int SLACK = 250;
    /** a longer step in a tick is a teleport, with nothing between: from here on the game itself sends the place, not the step */
    static final double TELEPORT = 8;
    /** the longest a tick counts, ms: nothing moves while the server hangs or the game is paused */
    static final int LONGEST = 250;

    private static final class Trail {
        Object world;
        final Body[] bodies = new Body[TICKS];
        final long[] times = new long[TICKS];
        int last = -1, count;

        void add(Body b, long time) {
            last = (last + 1) % TICKS;
            bodies[last] = b;
            times[last] = time;
            if (count < TICKS) count++;
        }

        // the i-th from the last
        int at(int i) {
            return Math.floorMod(last - i, TICKS);
        }
    }

    private final Map<Integer, Trail> trails = new HashMap<>();
    private long clock, real = Long.MIN_VALUE;
    private Object world;

    /** the server's time, ms, with its hangs cut short; {@code now}: the computer's */
    public long clock(long now) {
        return real == Long.MIN_VALUE ? clock : clock + Math.clamp(now - real, 0, LONGEST);
    }

    /** a world's tick is over: its mobs and players follow ({@link #put}), then {@link #end} */
    public void begin(Object world, long now) {
        clock = clock(now);
        real = now;
        this.world = world;
    }

    public void put(int id, Body body) {
        Trail t = trails.computeIfAbsent(id, k -> new Trail());
        if (t.world != world) {
            t.world = world;
            t.last = -1;
            t.count = 0;
        }
        t.add(body, clock);
    }

    /** those of this world not put this tick are gone or far from everyone */
    public void end() {
        trails.values().removeIf(t -> t.world == world && t.times[t.last] != clock);
        world = null;
    }

    public void clear() {
        trails.clear();
        real = Long.MIN_VALUE;
        world = null;
    }

    int size() {
        return trails.size();
    }

    /**
     * Was {@code id}, now {@code body}, at the point when its shooter may have seen it there.
     *
     * @param ping the shooter's, ms
     * @param most ms back at most
     */
    public boolean was(int id, Object world, Body body, Vec3d p, long now, int ping, int most, double margin) {
        if (body.holds(p, margin)) return true;
        Trail t = trails.get(id);
        if (t == null || t.world != world) return false;
        long at = clock(now), drawn = t.times[t.last] - t.times[t.at(Math.min(DRAWN, t.count - 1))];
        long back = Math.min(most, ping + SLACK + drawn);
        Body after = body;
        for (int i = 0; i < t.count; i++) {
            int k = t.at(i);
            if (at - t.times[k] > back) return false;
            Body b = t.bodies[k];
            if (b.jump(after) <= TELEPORT ? b.holds(p, after, margin) : b.holds(p, margin)) return true;
            after = b;
        }
        return false;
    }
}
