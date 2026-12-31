package acup.ntmarms.ai.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.ntmarms.GameRandom;

// Where a raid comes in, against the search it was taken out of (26.2's AiRaidPlace, kept below): the same made-up
// grounds, players and dice, the same place or none.
class RaidPlaceTest {
    record Player(double x, double y, double z, double lx, double ly, double lz) {
    }

    /** hills with caves and water, some of it not loaded, walls that hide by the hash of the place */
    private static final class Hills implements RaidPlace.Ground<Player> {
        final long seed;
        final List<Player> players = new ArrayList<>();

        Hills(long seed) {
            this.seed = seed;
        }

        private int die(int x, int y, int z, int of) {
            return new Random(seed * 31 + x * 73856093L ^ y * 19349663L ^ z * 83492791L).nextInt(of);
        }

        @Override public boolean ticks(int cx, int cz) { return Math.abs(cx) < 9 && die(cx, 0, cz, 12) != 0; }
        @Override public boolean within(int x, int z) { return x < 90; }
        @Override public int top(int x, int z) { return seed % 3 == 0 ? 128 : 64 + (int) (Math.sin(x / 19.0) * 9 + Math.cos(z / 13.0) * 9); }
        @Override public int highest() { return 127; }
        @Override public boolean open(int x, int y, int z) { return y >= top(x, z) || die(x >> 2, y >> 2, z >> 2, 3) == 0; }
        @Override public boolean wet(int x, int y, int z) { return die(x >> 3, 1, z >> 3, 4) == 0; }
        @Override public Iterable<Player> players() { return players; }
        @Override public double[] feet(Player p) { return new double[] {p.x, p.y, p.z}; }
        @Override public double[] eyes(Player p) { return new double[] {p.x, p.y + 1.62, p.z, p.lx, p.ly, p.lz}; }
        @Override public boolean clear(Player p, double x, double y, double z) { return die((int) Math.floor(x) >> 4, 2, (int) Math.floor(z) >> 4, 5) == 0; }
    }

    @Test
    void theSamePlaceAsBefore() {
        int found = 0, none = 0;
        for (long seed = 0; seed < 600; seed++) {
            Random r = new Random(seed);
            Hills h = new Hills(seed);
            for (int i = 0; i <= seed % 3; i++) {
                double a = r.nextDouble() * 7, b = r.nextDouble() - 0.5;
                h.players.add(new Player(r.nextInt(80) - 40 + r.nextDouble(), 40 + r.nextInt(60), r.nextInt(80) - 40 + r.nextDouble(), Math.cos(a) * Math.cos(b), Math.sin(b), Math.sin(a) * Math.cos(b)));
            }
            BotRaid.Spawn spawn = PackFixture.raid("\"spawn\": { \"distance\": { \"min\": " + (12 + r.nextInt(20)) + ", \"max\": " + (40 + r.nextInt(60)) + " }, \"hidden\": " + (seed % 4 != 0) + " }").spawn();
            GameRandom one = PackFixture.random(seed), two = PackFixture.random(seed);
            double round = 2 + r.nextInt(9);
            double[] was = Old.find(h, h.players.get(0), spawn, round, one), is = RaidPlace.find(h, h.players.get(0), spawn, round, two);
            assertArrayEquals(was, is, 0, "seed " + seed);
            assertEquals(one.nextLong(), two.nextLong(), "as many dice thrown");
            if (is == null) none++;
            else found++;
        }
        assertTrue(found > 100 && none > 5, found + " found, " + none + " not");
    }

    /** 26.2's AiRaidPlace as it was, a Vec3 written as its three numbers */
    private static final class Old {
        private static final int TRIES = 40, STOREY = 24, FLOORS = 16;
        private static final double SEEN = 160, ROUND = 7, VIEW = 75;

        static double @Nullable [] find(Hills level, Player p, BotRaid.Spawn spawn, double round, GameRandom rng) {
            double[] behind = null;
            for (int i = 0; i < TRIES; i++) {
                double a = rng.nextDouble() * Math.PI * 2, d = spawn.min() + rng.nextDouble() * (spawn.max() - spawn.min());
                double[] at = floor(level, p, (int) Math.floor(p.x + Math.cos(a) * d), (int) Math.floor(p.z + Math.sin(a) * d), round);
                if (at == null || near(level, at, Math.min(spawn.min(), STOREY))) continue;
                if (!spawn.hidden() || hidden(level, at, false)) return at;
                if (behind == null && hidden(level, at, true)) behind = at;
            }
            return behind;
        }

        private static double sqr(Player q, double[] at) {
            double x = q.x - at[0], y = q.y - at[1], z = q.z - at[2];
            return x * x + y * y + z * z;
        }

        private static boolean near(Hills level, double[] at, double r) {
            for (Player q : level.players) if (sqr(q, at) < r * r) return true;
            return false;
        }

        private static boolean ticks(Hills level, double x, double z, double round) {
            for (int cx = (int) Math.floor(x - round) >> 4; cx <= (int) Math.floor(x + round) >> 4; cx++)
                for (int cz = (int) Math.floor(z - round) >> 4; cz <= (int) Math.floor(z + round) >> 4; cz++)
                    if (!level.ticks(cx, cz)) return false;
            return true;
        }

        private static double @Nullable [] floor(Hills level, Player p, int x, int z, double round) {
            if (!ticks(level, x + 0.5, z + 0.5, round) || !level.within(x, z)) return null;
            int top = level.top(x, z), y = (int) Math.floor(p.y);
            if (Math.abs(top - y) <= STOREY && top <= level.highest() - 2 && stands(level, x, top, z)) return new double[] {x + 0.5, top, z + 0.5};
            for (int d = 0; d <= FLOORS; d++) {
                if (stands(level, x, y - d, z)) return new double[] {x + 0.5, y - d, z + 0.5};
                if (stands(level, x, y + d, z)) return new double[] {x + 0.5, y + d, z + 0.5};
            }
            return null;
        }

        private static boolean stands(Hills level, int x, int y, int z) {
            return !level.open(x, y - 1, z) && level.open(x, y, z) && level.open(x, y + 1, z) && !level.wet(x, y, z) && !level.wet(x, y - 1, z);
        }

        private static boolean hidden(Hills level, double[] at, boolean looks) {
            for (Player q : level.players) {
                if (sqr(q, at) > SEEN * SEEN) continue;
                for (int i = 0; i < 5; i++) {
                    double[] to = {at[0] + (i == 1 ? ROUND : i == 2 ? -ROUND : 0), at[1] + 1.8, at[2] + (i == 3 ? ROUND : i == 4 ? -ROUND : 0)};
                    if (sees(level, q, to, looks)) return false;
                }
            }
            return true;
        }

        private static boolean sees(Hills level, Player q, double[] to, boolean looks) {
            if (looks) {
                double x = to[0] - q.x, y = to[1] - (q.y + 1.62), z = to[2] - q.z, l = Math.sqrt(x * x + y * y + z * z);
                if (x / l * q.lx + y / l * q.ly + z / l * q.lz < Math.cos(Math.toRadians(VIEW))) return false;
            }
            return level.clear(q, to[0], to[1], to[2]);
        }
    }
}
