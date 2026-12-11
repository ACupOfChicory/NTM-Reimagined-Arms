package acup.gunfeel.smoke.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeGrid;
import acup.gunfeel.smoke.SmokeKind;

// 26.2's SmokeClient as it was (main d700e9a: its copies' tracks, checks, catch-up and nearest, word for word but its
// @Hook lines and the packets' unpacking; the game's level, the packet to the server and SmokeNet's check ages as
// stand-ins) against core's SmokeCopies now, on two alike sets of clouds and a server's set that sends the checks: the
// counters, the asks for a grid (which cloud, at what time) and the clouds drawn, after every call. The asks are matched
// against the old code with its one fix (Old.ASK_FIXED): it never asked, as now - Long.MIN_VALUE wrapped round.
class SmokeCopiesSameTest {
    static final SmokeGrid.Mask FIELD = (x, y, z) -> y < SmokeGrid.OY;

    static final class Cloud extends SmokeCloud {
        Cloud(int id, SmokeKind kind, long seed, int x, int y, int z, long born, float dirX, float dirZ) {
            super(id, new SmokeGrid(kind, seed, dirX, dirZ, 1F, 0F, 0F), x, y, z, born, dirX, dirZ, 1F);
        }
    }

    static final class Set extends SmokeCloudSet<Cloud> {
        Set() {
            super(c -> FIELD);
        }

        Cloud add(int id, SmokeKind kind, long seed, int x, int y, int z, long born, float dirX, float dirZ, java.util.function.Consumer<Cloud> gone) {
            Cloud c = new Cloud(id, kind, seed, x, y, z, born, dirX, dirZ);
            c.grid.scan(masks.apply(c));
            c.grid.place();
            insert(c, gone);
            return c;
        }
    }

    // the stand-ins: the client's level (its time and the chunks it has) and what went to the server
    static final class Level {
        long time;
        final List<String> sent = new ArrayList<>();

        long getGameTime() {
            return time;
        }

        // the chunks west of x = -120 are not here
        boolean hasChunksAt(int x0, int z0, int x1, int z1) {
            return x0 >= -120;
        }
    }

    record Vec3(double x, double y, double z) {
    }

    // SmokeNet's check ages as they were
    static final class SmokeNet {
        static final int CHECK_EVERY = 40;

        static boolean checkDue(int id, int age) {
            return (age + id * 7) % CHECK_EVERY == 0;
        }
    }

    static final class Old {
        /** Steps all the clouds together may take in one tick while some catch up. */
        public static final int CATCH_UP = 200;
        /** Steps a cloud takes in one turn of the catch-up. */
        private static final int BURST = 25;
        // hashes kept per cloud: the last four check ages (a check is every CHECK_EVERY ticks)
        private static final int RING = 4;
        private static final Map<Integer, Track> TRACKS = new HashMap<>();
        private static Level level;
        // counters for the stand: checks that matched, went apart, grids applied
        public static int matched, apart, grids;
        // the fix, and the only change to the old code: no ask yet is not "asked a moment ago" (bugs.md, the smoke's resync)
        static boolean ASK_FIXED = true;

        private static final class Track {
            final long[] hashes = new long[RING];
            final int[] ages = new int[RING];
            int checkAge = -1;
            long checkHash;
            long lastAsk = Long.MIN_VALUE;

            Track() {
                java.util.Arrays.fill(ages, -1);
            }
        }

        // the most wind a Spawn can carry, blocks a tick: ten times a thunderstorm's
        private static final float WIND_MAX = 1F;

        static float[] wind(float windX, float windZ) {
            float wx = windX, wz = windZ;
            if (!(Math.abs(wx) <= WIND_MAX && Math.abs(wz) <= WIND_MAX)) wx = wz = 0F;
            return new float[] {wx, wz};
        }

        public static void spawn(Set all, int id, SmokeKind kind, long seed, int x, int y, int z, long born, float dirX, float dirZ) {
            all.add(id, kind, seed, x, y, z, born, dirX, dirZ, gone -> TRACKS.remove(gone.id));
            TRACKS.put(id, new Track());
        }

        public static void end(Set all, int id) {
            if (all != null) all.remove(id);
            TRACKS.remove(id);
        }

        public static void check(Set all, int id, int age, long hash) {
            Track t = TRACKS.get(id);
            Cloud c = all == null ? null : all.cloud(id);
            if (t == null || c == null) return;
            t.checkAge = age;
            t.checkHash = hash;
            compare(c, t);
        }

        // grid(): what came after SmokeNet.decode and the cloud's stepped()
        public static void grid(Set all, int id) {
            Cloud c = all == null ? null : all.cloud(id);
            if (c == null) return;
            grids++;
            Track t = TRACKS.get(id);
            if (t != null) {
                java.util.Arrays.fill(t.ages, -1);
                t.checkAge = -1;
            }
        }

        private static int slot(int id, int age) {
            return (age + id * 7) / SmokeNet.CHECK_EVERY % RING;
        }

        // the copy's hash at an age the server checks
        private static void remember(Track t, int id, SmokeGrid g) {
            int age = g.age();
            if (!SmokeNet.checkDue(id, age)) return;
            int slot = slot(id, age);
            t.ages[slot] = age;
            t.hashes[slot] = g.hash();
        }

        // the server's check against the copy's hash at that age, once the copy has got there
        private static void compare(Cloud c, Track t) {
            if (t.checkAge < 0 || level == null || c.catchingUp(level.getGameTime())) return;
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
            if (touchesUnloaded(c)) return;
            long now = level.getGameTime();
            if ((!ASK_FIXED || t.lastAsk != Long.MIN_VALUE) && now - t.lastAsk < 100 && now >= t.lastAsk) return;
            t.lastAsk = now;
            level.sent.add("resync " + c.id + " at " + now);
        }

        // whether a chunk the cloud's smoke is in or next to is not loaded here
        private static boolean touchesUnloaded(Cloud c) {
            int[] b = c.grid.box();
            if (!c.grid.occupied()) b = new int[] {0, 0, 0, SmokeGrid.SX - 1, SmokeGrid.SY - 1, SmokeGrid.SZ - 1};
            return !level.hasChunksAt(c.baseX() + b[0] - 1, c.baseZ() + b[2] - 1, c.baseX() + b[3] + 1, c.baseZ() + b[5] + 1);
        }

        /** Every client tick. */
        public static void tick(Set all) {
            if (all == null || all.isEmpty()) return;
            long time = level.getGameTime();
            all.catchUp(time, CATCH_UP, BURST, (c, g) -> {
                Track t = TRACKS.get(c.id);
                if (t != null) remember(t, c.id, g);
            });
            for (Cloud c : all.clouds()) {
                Track t = TRACKS.get(c.id);
                if (t != null && t.checkAge >= 0) compare(c, t);
            }
            for (Cloud c : all.reap()) TRACKS.remove(c.id);
        }

        private record Near(Cloud cloud, double distance) {
        }

        /** How far a world point is from a cloud's occupied box (0 inside it). */
        public static double distance(Cloud c, Vec3 cam) {
            int[] b = c.grid.box();
            double x = Math.clamp(cam.x, c.baseX() + b[0], c.baseX() + b[3] + 1), y = Math.clamp(cam.y, c.baseY() + b[1], c.baseY() + b[4] + 1),
                    z = Math.clamp(cam.z, c.baseZ() + b[2], c.baseZ() + b[5] + 1);
            double dx = cam.x - x, dy = cam.y - y, dz = cam.z - z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        public static List<Cloud> nearest(Set all, Vec3 cam, long time, double far, int most) {
            List<Near> near = new ArrayList<>();
            for (Cloud c : all.clouds()) {
                if (!c.grid.occupied() || c.catchingUp(time)) continue;
                double d = distance(c, cam);
                if (d <= far) near.add(new Near(c, d));
            }
            near.sort(java.util.Comparator.comparingDouble(Near::distance));
            List<Cloud> out = new ArrayList<>(Math.min(most, near.size()));
            for (int i = 0; i < near.size() && i < most; i++) out.add(near.get(i).cloud);
            return out;
        }
    }

    static List<Integer> ids(List<Cloud> clouds) {
        List<Integer> out = new ArrayList<>();
        for (Cloud c : clouds) out.add(c.id);
        return out;
    }

    static String state(Set all) {
        StringBuilder b = new StringBuilder();
        for (Cloud c : all.clouds()) b.append(c.id).append(':').append(c.grid.age()).append(':').append(c.grid.hash()).append(' ');
        return b.toString();
    }

    @Test
    void checkDueAsBefore() {
        for (int id = 1; id < 50; id++) for (int age = 0; age < 500; age++) assertEquals(SmokeNet.checkDue(id, age), SmokeCloudSet.checkDue(id, age));
        assertEquals(SmokeNet.CHECK_EVERY, SmokeCloudSet.CHECK_EVERY);
    }

    @Test
    void windAsBefore() {
        float[] winds = {0F, 0.3F, -0.99F, 1F, -1F, 1.0001F, -3F, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -0F};
        for (float x : winds) for (float z : winds) {
            float[] old = Old.wind(x, z);
            float wx = x, wz = z;
            if (!SmokeCopies.windSane(wx, wz)) wx = wz = 0F;
            assertEquals(Float.floatToRawIntBits(old[0]), Float.floatToRawIntBits(wx), x + " " + z);
            assertEquals(Float.floatToRawIntBits(old[1]), Float.floatToRawIntBits(wz), x + " " + z);
        }
    }

    @Test
    void copiesAsBefore() {
        for (long seed = 1; seed <= 3; seed++) assertTrue(run(seed, true) > 0, "seed " + seed + ": a drifted copy asks");
    }

    @Test
    void theOldCodeNeverAsked() {
        // the bug the fix is for: as it was, not one ask in the same runs (only the asks differ from the code now)
        Old.ASK_FIXED = false;
        try {
            for (long seed = 1; seed <= 3; seed++) assertEquals(0, run(seed, false));
        } finally {
            Old.ASK_FIXED = true;
        }
    }

    @Test
    void aDriftedCopyAsksAtOnceThenNoMoreThanOnceInAHundredTicks() {
        Set nows = new Set();
        SmokeCopies<Cloud> copies = new SmokeCopies<>();
        List<Long> asks = new ArrayList<>();
        long[] now = {1000};
        SmokeCopies.Game game = new SmokeCopies.Game() {
            @Override
            public boolean loaded(int x0, int z0, int x1, int z1) {
                return true;
            }

            @Override
            public void resync(int id) {
                assertEquals(1, id);
                asks.add(now[0]);
            }
        };
        Cloud c = nows.add(1, SmokeKind.SMOKE, 7L, 0, 60, 0, now[0], 0.2F, -0.1F, copies.gone());
        copies.spawned(1);
        List<Long> aparts = new ArrayList<>();
        for (int step = 0; step < 2000 && nows.cloud(1) != null; step++) {
            now[0]++;
            copies.tick(nows, now[0], game);
            if (nows.cloud(1) == null) break;
            int age = c.grid.age();
            if (!SmokeCloudSet.checkDue(1, age)) continue;
            // the server's hash differs every time: this copy has drifted for good
            int before = copies.apart;
            copies.checked(1, c, age, c.grid.hash() ^ 1, now[0], game);
            if (copies.apart > before) aparts.add(now[0]);
        }
        assertTrue(aparts.size() >= 4, "checks that went apart: " + aparts);
        assertEquals(aparts.get(0), asks.get(0), "the first ask goes with the first check apart");
        for (int i = 1; i < asks.size(); i++) {
            long gap = asks.get(i) - asks.get(i - 1);
            assertTrue(gap >= SmokeCopies.ASK_EVERY, "asks " + asks);
            // and none is held back longer than one check past the threshold
            assertTrue(gap <= SmokeCopies.ASK_EVERY + SmokeCloudSet.CHECK_EVERY, "asks " + asks);
        }
        for (long t : aparts) assertTrue(asks.contains(t) || asks.stream().anyMatch(a -> a < t && t - a < SmokeCopies.ASK_EVERY),
                "a check apart at " + t + " neither asked nor was within " + SmokeCopies.ASK_EVERY + " ticks of an ask: " + asks);
        assertTrue(asks.size() >= 2, "asks " + asks);
    }

    /** The asks of the code now, after the same run as the old code's (with the fix, or as it was). */
    private static int run(long seed, boolean fixed) {
        SplittableRandom r = new SplittableRandom(seed);
        Set server = new Set(), olds = new Set(), nows = new Set();
        Level lo = new Level(), ln = new Level();
        Old.TRACKS.clear();
        Old.level = lo;
        Old.matched = Old.apart = Old.grids = 0;
        SmokeCopies<Cloud> copies = new SmokeCopies<>();
        SmokeCopies.Game game = new SmokeCopies.Game() {
            @Override
            public boolean loaded(int x0, int z0, int x1, int z1) {
                return ln.hasChunksAt(x0, z0, x1, z1);
            }

            @Override
            public void resync(int id) {
                ln.sent.add("resync " + id + " at " + ln.getGameTime());
            }
        };
        // the server's checks waiting for the client: {id, age, hash}
        List<long[]> checks = new ArrayList<>();
        long time = 1000;
        int nextId = 1, calls = 0;
        SmokeKind[] kinds = {SmokeKind.SMOKE, SmokeKind.WP, SmokeKind.WP_SHELL};
        for (int step = 0; step < 500; step++) {
            time++;
            lo.time = ln.time = time;
            // the server's clouds step and send their checks at the ages due (some with a hash the copy cannot have)
            for (Cloud c : server.tick(time, 1)) {
                Old.end(olds, c.id);
                olds.remove(c.id);
                nows.remove(c.id);
                copies.ended(c.id);
            }
            for (Cloud c : server.clouds()) if (SmokeNet.checkDue(c.id, c.grid.age()))
                checks.add(new long[] {c.id, c.grid.age(), r.nextInt(3) == 0 ? c.grid.hash() ^ 1 : c.grid.hash()});
            int what = r.nextInt(16);
            if (what < 3 && server.clouds().size() < 8) {
                // a cloud let out now or a while ago (a copy that came late catches up), here or past the chunks loaded
                int id = nextId++;
                SmokeKind kind = kinds[r.nextInt(kinds.length)];
                long cs = r.nextLong();
                int x = r.nextInt(4) == 0 ? -200 - r.nextInt(30) : r.nextInt(80) - 30, y = 60, z = r.nextInt(80) - 40;
                long born = time - (r.nextBoolean() ? 0 : r.nextInt(150));
                float dx = (float) r.nextDouble() - 0.5F, dz = (float) r.nextDouble() - 0.5F;
                Cloud s = server.add(id, kind, cs, x, y, z, born, dx, dz, null);
                // the server's copy is caught up to now at once
                server.step(s, time, Integer.MAX_VALUE, null);
                Old.spawn(olds, id, kind, cs, x, y, z, born, dx, dz);
                nows.add(id, kind, cs, x, y, z, born, dx, dz, copies.gone());
                copies.spawned(id);
            } else if (what == 3 && !server.isEmpty()) {
                // a grid taken by a cloud (its id, or one long gone)
                int id = r.nextInt(nextId + 2);
                Old.grid(olds, id);
                if (nows.cloud(id) != null) copies.gridTaken(id);
            } else if (what == 4 && !server.isEmpty()) {
                // a cloud ended by the server's word before its time
                int id = server.clouds().get(r.nextInt(server.clouds().size())).id;
                server.remove(id);
                Old.end(olds, id);
                nows.remove(id);
                copies.ended(id);
            }
            // the checks reach the client, some late, some twice
            for (int i = 0; i < checks.size(); ) {
                if (r.nextInt(3) == 0) {
                    i++;
                    continue;
                }
                long[] ch = checks.remove(i);
                int id = (int) ch[0], age = (int) ch[1];
                Old.check(olds, id, age, ch[2]);
                copies.checked(id, nows.cloud(id), age, ch[2], time, game);
                if (r.nextInt(8) == 0) {
                    Old.check(olds, id, age, ch[2]);
                    copies.checked(id, nows.cloud(id), age, ch[2], time, game);
                }
                calls++;
            }
            Old.tick(olds);
            copies.tick(nows, time, game);
            String where = "seed " + seed + " step " + step;
            assertEquals(state(olds), state(nows), where);
            if (fixed) assertEquals(lo.sent, ln.sent, where);
            else assertEquals(List.of(), lo.sent, where);
            assertEquals(Old.matched, copies.matched, where);
            assertEquals(Old.apart, copies.apart, where);
            assertEquals(Old.grids, copies.grids, where);
            Vec3 cam = new Vec3(r.nextDouble() * 120 - 60, 60 + r.nextDouble() * 10, r.nextDouble() * 80 - 40);
            double far = 10 + r.nextDouble() * 60;
            int most = 1 + r.nextInt(4);
            assertEquals(ids(Old.nearest(olds, cam, time, far, most)), ids(SmokeCopies.nearest(nows, cam.x, cam.y, cam.z, time, far, most)), where);
            // (a cloud with no smoke has no box: nearest leaves it out before it asks)
            for (int i = 0; i < olds.clouds().size(); i++) if (olds.clouds().get(i).grid.occupied())
                assertEquals(Double.doubleToRawLongBits(Old.distance(olds.clouds().get(i), cam)),
                        Double.doubleToRawLongBits(SmokeCopies.distance(nows.clouds().get(i), cam.x, cam.y, cam.z)), where);
        }
        System.out.println("SmokeCopiesSameTest seed " + seed + ": checks " + calls + ", matched " + copies.matched + ", apart " + copies.apart
                + ", grids " + copies.grids + ", asks " + ln.sent.size());
        assertTrue(copies.matched > 0 && copies.apart > 0 && copies.grids > 0, "the run tries every way");
        return fixed ? ln.sent.size() : lo.sent.size();
    }
}
