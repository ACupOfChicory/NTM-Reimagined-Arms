package acup.ntmarms.guard;

import java.util.HashMap;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import acup.ntmarms.Vec3d;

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
        long at = clock(now), back = back(t, ping, most);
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

    // how long ago its shooter may have seen it, ms
    private static long back(Trail t, int ping, int most) {
        return Math.min(most, ping + SLACK + t.times[t.last] - t.times[t.at(Math.min(DRAWN, t.count - 1))]);
    }

    /**
     * Where {@code id}, now {@code body}, stood nearest to {@code feet} when its shooter may have seen it. A client late
     * by turns draws a mob straight from one place to another, off the way it went, so its word alone is no lie.
     */
    public Vec3d stood(int id, Object world, Body body, Vec3d feet, long now, int ping, int most) {
        Vec3d after = body.feet(), best = after;
        Trail t = trails.get(id);
        if (t == null || t.world != world) return best;
        long at = clock(now), back = back(t, ping, most);
        for (int i = 0; i < t.count; i++) {
            int k = t.at(i);
            if (at - t.times[k] > back) break;
            Vec3d b = t.bodies[k].feet(), way = after.subtract(b);
            double long2 = way.lengthSqr();
            Vec3d p = long2 == 0 || long2 > TELEPORT * TELEPORT ? b
                    : b.add(way.scale(Math.clamp(feet.subtract(b).dot(way) / long2, 0, 1)));
            if (p.subtract(feet).lengthSqr() < best.subtract(feet).lengthSqr()) best = p;
            after = b;
        }
        return best;
    }

    /** a step between two places is looked at every so far, blocks */
    private static final double APART = 0.05;

    /**
     * The least of {@code f} over the places {@code id}, now {@code body}, may have been seen at. {@code f} is given the
     * way from the place then to the place now: a point on it then, moved by it, lies on it now. Stops at 0.
     */
    public double least(int id, Object world, Body body, long now, int ping, int most, ToDoubleFunction<Vec3d> f) {
        double least = f.applyAsDouble(new Vec3d(0, 0, 0));
        Trail t = trails.get(id);
        if (t == null || t.world != world) return least;
        long at = clock(now), back = back(t, ping, most);
        Vec3d here = body.feet(), after = here;
        for (int i = 0; i < t.count && least > 0; i++) {
            int k = t.at(i);
            if (at - t.times[k] > back) break;
            Vec3d b = t.bodies[k].feet(), way = after.subtract(b);
            double step = Math.sqrt(way.lengthSqr());
            int parts = step > TELEPORT ? 1 : (int) Math.ceil(step / APART);
            for (int j = 1; j <= parts && least > 0; j++)
                least = Math.min(least, f.applyAsDouble(here.subtract(after.subtract(way.scale((double) j / parts)))));
            after = b;
        }
        return least;
    }

    /** the longest step in a tick kept of it, blocks; a teleport is none */
    public double fastest(int id) {
        Trail t = trails.get(id);
        double most = 0;
        if (t != null) for (int i = 1; i < t.count; i++) {
            double step = t.bodies[t.at(i)].jump(t.bodies[t.at(i - 1)]);
            if (step <= TELEPORT) most = Math.max(most, step);
        }
        return most;
    }
}
