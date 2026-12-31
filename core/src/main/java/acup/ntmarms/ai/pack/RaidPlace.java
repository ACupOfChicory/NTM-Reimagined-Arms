package acup.ntmarms.ai.pack;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.GameMath;
import acup.ntmarms.GameRandom;

/**
 * Where a raid comes in: a floor so far from its player, where the chunks tick, out of every player's sight. Best with
 * something between; in the open, where nobody looks. On the ground outside, or on the player's own level where that is
 * far below or above it (a mine, the Nether).
 */
public final class RaidPlace {
    private static final int TRIES = 40;
    /** the ground this far above or below the player is another storey: a floor nearer the player's height is looked for */
    private static final int STOREY = 24, FLOORS = 16;
    /** how far a player is taken to make out a mob, blocks; how far round the place none of it may be in sight */
    private static final double SEEN = 160, ROUND = 7;
    /** a player's view with a little to spare: a mob this many degrees off the look is not on the screen */
    private static final double VIEW = 75;

    /** the player's level as the search needs it */
    public interface Ground<P> {
        /** whether the chunk is loaded and ticks its mobs */
        boolean ticks(int cx, int cz);

        /** within the world's border */
        boolean within(int x, int z);

        /** the first free block over the column's highest that stops a mover, leaves passed over */
        int top(int x, int z);

        /** the level's highest block */
        int highest();

        /** nothing in the block stops a mover */
        boolean open(int x, int y, int z);

        /** water, lava in the block */
        boolean wet(int x, int y, int z);

        /** the level's players but for spectators */
        Iterable<P> players();

        /** the player's feet: x, y, z */
        double[] feet(P p);

        /** the player's eyes and the way they look (one block long): x, y, z, x, y, z */
        double[] eyes(P p);

        /** no block one cannot see through is on the straight line between the player's eyes and the place */
        boolean clear(P p, double x, double y, double z);
    }

    private RaidPlace() {
    }

    /** x, y, z; round: how far from the place any of its mobs is put, blocks; null: none was found */
    public static <P> double @Nullable [] find(Ground<P> g, P p, BotRaid.Spawn spawn, double round, GameRandom rng) {
        double[] behind = null, from = g.feet(p);
        for (int i = 0; i < TRIES; i++) {
            double a = rng.nextDouble() * Math.PI * 2, d = spawn.min() + rng.nextDouble() * (spawn.max() - spawn.min());
            double[] at = floor(g, GameMath.floor(from[1]), (int) Math.floor(from[0] + Math.cos(a) * d), (int) Math.floor(from[2] + Math.sin(a) * d), round);
            // (another player may stand right there)
            if (at == null || near(g, at, Math.min(spawn.min(), STOREY))) continue;
            if (!spawn.hidden() || hidden(g, at, false)) return at;
            if (behind == null && hidden(g, at, true)) behind = at;
        }
        return behind;
    }

    private static double apart(double[] a, double[] b) {
        double x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
        return x * x + y * y + z * z;
    }

    private static <P> boolean near(Ground<P> g, double[] at, double r) {
        for (P q : g.players()) if (apart(g.feet(q), at) < r * r) return true;
        return false;
    }

    /**
     * Whether every chunk within round blocks of the place ticks its mobs: a chunk may be loaded and tick none (past the
     * simulation distance), and one put there would stand where it is, thinking nothing, till a player came nearer.
     */
    public static boolean ticks(Ground<?> g, double x, double z, double round) {
        for (int cx = GameMath.floor(x - round) >> 4; cx <= GameMath.floor(x + round) >> 4; cx++)
            for (int cz = GameMath.floor(z - round) >> 4; cz <= GameMath.floor(z + round) >> 4; cz++)
                if (!g.ticks(cx, cz)) return false;
        return true;
    }

    private static double @Nullable [] floor(Ground<?> g, int y, int x, int z, double round) {
        if (!ticks(g, x + 0.5, z + 0.5, round) || !g.within(x, z)) return null;
        int top = g.top(x, z);
        if (Math.abs(top - y) <= STOREY && top <= g.highest() - 2 && stands(g, x, top, z)) return new double[] {x + 0.5, top, z + 0.5};
        for (int d = 0; d <= FLOORS; d++) {
            if (stands(g, x, y - d, z)) return new double[] {x + 0.5, y - d, z + 0.5};
            if (stands(g, x, y + d, z)) return new double[] {x + 0.5, y + d, z + 0.5};
        }
        return null;
    }

    private static boolean stands(Ground<?> g, int x, int y, int z) {
        return !g.open(x, y - 1, z) && g.open(x, y, z) && g.open(x, y + 1, z) && !g.wet(x, y, z) && !g.wet(x, y - 1, z);
    }

    /** nobody sees anything of a group standing there; looks: one who looks away does not */
    private static <P> boolean hidden(Ground<P> g, double[] at, boolean looks) {
        for (P q : g.players()) {
            if (apart(g.feet(q), at) > SEEN * SEEN) continue;
            for (int i = 0; i < 5; i++)
                if (sees(g, q, at[0] + (i == 1 ? ROUND : i == 2 ? -ROUND : 0), at[1] + 1.8, at[2] + (i == 3 ? ROUND : i == 4 ? -ROUND : 0), looks)) return false;
        }
        return true;
    }

    /** whether nothing is between the player's eyes and this place; looks: and it is within the player's view */
    public static <P> boolean sees(Ground<P> g, P q, double x, double y, double z, boolean looks) {
        if (looks) {
            double[] e = g.eyes(q);
            double dx = x - e[0], dy = y - e[1], dz = z - e[2], far = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double along = far < 1.0E-5F ? 0 : dx / far * e[3] + dy / far * e[4] + dz / far * e[5];
            if (along < Math.cos(Math.toRadians(VIEW))) return false;
        }
        return g.clear(q, x, y, z);
    }
}
