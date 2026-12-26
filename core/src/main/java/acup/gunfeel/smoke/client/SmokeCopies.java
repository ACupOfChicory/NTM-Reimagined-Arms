package acup.gunfeel.smoke.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeGrid;

/**
 * A client's copies of the clouds the server tells about, as any version keeps them. They are stepped every client
 * tick up to their age at the level's game time. A cloud that came late is caught up on a budget of {@link #CATCH_UP}
 * steps a tick for all the clouds together ({@link SmokeCloudSet#catchUp}); until it has caught up it is not drawn,
 * does not thicken the fog and is not compared. Its hash is kept only at the ages the server sends a check for
 * ({@link SmokeCloudSet#checkDue}) and compared with the server's; a copy that went apart asks for the server's grid.
 *
 * <p>The version's SmokeClient keeps the level, the packets and the game's side ({@link Game}); one instance of this on
 * the client's main thread.
 */
public final class SmokeCopies<C extends SmokeCloud> {
    /** Steps all the clouds together may take in one tick while some catch up. */
    public static final int CATCH_UP = 200;
    /** Steps a cloud takes in one turn of the catch-up. */
    static final int BURST = 25;
    // hashes kept per cloud: the last four check ages (a check is every CHECK_EVERY ticks)
    static final int RING = 4;
    // the most wind a Spawn can carry, blocks a tick: ten times a thunderstorm's
    static final float WIND_MAX = 1F;

    /** What the copies ask of the client's game. */
    public interface Game {
        /** Whether every chunk over the blocks x0..x1, z0..z1 is loaded here. */
        boolean loaded(int x0, int z0, int x1, int z1);

        /** Asks the server for a cloud's grid. */
        void resync(int id);
    }

    private final Map<Integer, Track> tracks = new HashMap<>();
    // counters for the stands: checks that matched, went apart, grids applied
    public int matched, apart, grids;
    // made once: what a cloud pushed out by a new one leaves, and what the catch-up does after each step
    private final Consumer<C> gone = c -> tracks.remove(c.id);
    private final BiConsumer<C, SmokeGrid> remember = (c, g) -> {
        Track t = tracks.get(c.id);
        if (t != null) remember(t, c.id, g);
    };

    /** The fewest ticks between two asks for one cloud's grid. */
    static final int ASK_EVERY = 100;
    // no ask yet (time - Long.MIN_VALUE wraps round, so it is never counted from)
    private static final long NEVER = Long.MIN_VALUE;

    private static final class Track {
        final long[] hashes = new long[RING];
        final int[] ages = new int[RING];
        int checkAge = -1;
        long checkHash;
        long lastAsk = NEVER;

        Track() {
            java.util.Arrays.fill(ages, -1);
        }
    }

    /** The stands: the counters back to 0. */
    public void resetCounts() {
        matched = apart = grids = 0;
    }

    /** The level changed or was left: no copy is tracked. */
    public void clear() {
        tracks.clear();
    }

    /** Whether a Spawn's wind is one a server sends: not a number or a gale is taken as none (the copy then asks). */
    public static boolean windSane(float windX, float windZ) {
        return Math.abs(windX) <= WIND_MAX && Math.abs(windZ) <= WIND_MAX;
    }

    /** What a cloud pushed out of the set by a new one leaves behind ({@link SmokeCloudSet#insert}). */
    public Consumer<C> gone() {
        return gone;
    }

    /** A cloud was added for a Spawn (after the set took it): its track starts anew. */
    public void spawned(int id) {
        tracks.put(id, new Track());
    }

    /** A cloud ended. */
    public void ended(int id) {
        tracks.remove(id);
    }

    /** The server's check of cloud {@code c} (its id {@code id}, null: not here) at {@code age}: compared once there. */
    public void checked(int id, C c, int age, long hash, long time, Game game) {
        Track t = tracks.get(id);
        if (t == null || c == null) return;
        t.checkAge = age;
        t.checkHash = hash;
        compare(c, t, time, game);
    }

    /** The server's grid was taken by cloud {@code id}: its kept hashes and its check no longer hold. */
    public void gridTaken(int id) {
        grids++;
        Track t = tracks.get(id);
        if (t != null) {
            java.util.Arrays.fill(t.ages, -1);
            t.checkAge = -1;
        }
    }

    private static int slot(int id, int age) {
        return (age + id * 7) / SmokeCloudSet.CHECK_EVERY % RING;
    }

    // the copy's hash at an age the server checks
    private static void remember(Track t, int id, SmokeGrid g) {
        int age = g.age();
        if (!SmokeCloudSet.checkDue(id, age)) return;
        int slot = slot(id, age);
        t.ages[slot] = age;
        t.hashes[slot] = g.hash();
    }

    // the server's check against the copy's hash at that age, once the copy has got there
    private void compare(C c, Track t, long time, Game game) {
        if (t.checkAge < 0 || c.catchingUp(time)) return;
        int slot = slot(c.id, t.checkAge);
        if (t.ages[slot] != t.checkAge) {
            // not there yet, or already so far past that the hash was overwritten: that check is dropped
            if (c.grid.age() > t.checkAge) t.checkAge = -1;
            return;
        }
        boolean same = t.hashes[slot] == t.checkHash;
        t.checkAge = -1;
        if (same) {
            matched++;
            return;
        }
        apart++;
        // At the edge of what this client has loaded the copy differs for good: the server has the chunk next to the
        // cloud and its smoke went in, here that chunk is not loaded, so its cells are closed. A grid from the server
        // would not help (the next check differs again), so no grid is asked for until the chunk is here; then the
        // next check differs once more and asks.
        if (touchesUnloaded(c, game)) return;
        // at most one ask in ASK_EVERY ticks (a time gone back, a new world, asks again); the first ask goes at once
        if (t.lastAsk != NEVER && time - t.lastAsk < ASK_EVERY && time >= t.lastAsk) return;
        t.lastAsk = time;
        game.resync(c.id);
    }

    // whether a chunk the cloud's smoke is in or next to is not loaded here
    private static boolean touchesUnloaded(SmokeCloud c, Game game) {
        int[] b = c.grid.box();
        if (!c.grid.occupied()) b = new int[] {0, 0, 0, SmokeGrid.SX - 1, SmokeGrid.SY - 1, SmokeGrid.SZ - 1};
        return !game.loaded(c.baseX() + b[0] - 1, c.baseZ() + b[2] - 1, c.baseX() + b[3] + 1, c.baseZ() + b[5] + 1);
    }

    /** Every client tick, at the level's game time: the catch-up, the checks due, the clouds that ended. */
    public void tick(SmokeCloudSet<C> all, long time, Game game) {
        if (all == null || all.isEmpty()) return;
        long t0 = System.nanoTime();
        all.catchUp(time, CATCH_UP, BURST, remember);
        for (C c : all.clouds()) {
            Track t = tracks.get(c.id);
            if (t != null && t.checkAge >= 0) compare(c, t, time, game);
        }
        for (C c : all.reap()) tracks.remove(c.id);
        SmokeStats.tick(System.nanoTime() - t0);
    }

    // ---- which clouds are drawn: all of them, the nearest as a volume and the rest as slices

    /** The clouds to draw, nearest first: those marched as a volume, and those past its reach or number, drawn as slices. */
    public record Drawn<C>(List<C> volume, List<C> slices) {
    }

    /**
     * Every cloud with some smoke in it that is caught up: the {@code most} nearest within {@code far} blocks of the
     * camera at x, y, z as a volume, the rest as slices. None is left out: a cloud not drawn shows who is behind it.
     */
    public static <C extends SmokeCloud> Drawn<C> drawn(SmokeCloudSet<C> all, double x, double y, double z, long time, double far, int most) {
        List<C> near = nearest(all, x, y, z, time, Double.MAX_VALUE, Integer.MAX_VALUE);
        int n = 0;
        while (n < near.size() && n < most && distance(near.get(n), x, y, z) <= far) n++;
        return new Drawn<>(near.subList(0, n), near.subList(n, near.size()));
    }

    private record Near<C>(C cloud, double distance) {
    }

    /** How far a world point is from a cloud's occupied box (0 inside it). */
    public static double distance(SmokeCloud c, double x, double y, double z) {
        int[] b = c.grid.box();
        double cx = Math.clamp(x, c.baseX() + b[0], c.baseX() + b[3] + 1), cy = Math.clamp(y, c.baseY() + b[1], c.baseY() + b[4] + 1),
                cz = Math.clamp(z, c.baseZ() + b[2], c.baseZ() + b[5] + 1);
        double dx = x - cx, dy = y - cy, dz = z - cz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /**
     * The clouds to draw: some smoke in them, caught up, within {@code far} blocks of the camera at x, y, z, the
     * {@code most} nearest, nearest first.
     */
    public static <C extends SmokeCloud> List<C> nearest(SmokeCloudSet<C> all, double x, double y, double z, long time, double far, int most) {
        List<Near<C>> near = new ArrayList<>();
        for (C c : all.clouds()) {
            if (!c.grid.occupied() || c.catchingUp(time)) continue;
            double d = distance(c, x, y, z);
            if (d <= far) near.add(new Near<>(c, d));
        }
        near.sort(java.util.Comparator.comparingDouble(Near::distance));
        List<C> out = new ArrayList<>(Math.min(most, near.size()));
        for (int i = 0; i < near.size() && i < most; i++) out.add(near.get(i).cloud);
        return out;
    }
}
