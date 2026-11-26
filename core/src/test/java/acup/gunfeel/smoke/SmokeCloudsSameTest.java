package acup.gunfeel.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

import acup.gunfeel.gas.GasKind;

// P10b: 26.2's SmokeClouds as it was (main 1b55105, word for word but its @Hook lines, its tick with its timings, the
// server key read as ENABLED and the level's walls as WALLS) against 26.2's SmokeClouds now on core's rules, on
// stand-ins of the game's types with the same names and members: long runs of bursts, feeds, stirs and ticks over two
// levels alike. Each call: what it gave back, the SmokeNet calls in order, the next nextLong of the level's random, the
// clouds (id, age, content hash) after it
class SmokeCloudsSameTest {
    static boolean ENABLED = true;
    // a floor at y 64, a solid block from x 200 to 215 (a burst deep in it is shut in) and a shut room round x -80, z 0
    // (y 64 to 67) that holds its smoke
    static final java.util.function.Function<SmokeCloud, SmokeGrid.Mask> WALLS_ANY = c -> (x, y, z) -> {
        int wx = c.baseX() + x, wy = c.baseY() + y, wz = c.baseZ() + z;
        if (wy < 64 || wx >= 200 && wx < 216) return true;
        boolean zone = wx >= -100 && wx < -60 && wz >= -20 && wz < 20;
        return zone && !(wx >= -88 && wx < -72 && wy < 68 && wz >= -8 && wz < 8);
    };

    static class Level {
        final RandomSource random;
        final DimensionType type;
        long time, seed;
        float rain, thunder;
        final List<String> log = new ArrayList<>();

        Level(long seed, boolean sky, boolean ceiling) {
            random = new RandomSource(seed);
            type = new DimensionType(sky, ceiling);
            this.seed = seed * 31;
        }

        RandomSource getRandom() {
            return random;
        }

        long getGameTime() {
            return time;
        }

        DimensionType dimensionType() {
            log.add("dimensionType");
            return type;
        }

        float getRainLevel(float partial) {
            log.add("rain " + partial);
            return rain;
        }

        float getThunderLevel(float partial) {
            log.add("thunder " + partial);
            return thunder;
        }

        long getSeed() {
            return seed;
        }

        void log(String s) {
            log.add(s);
        }
    }

    static final class ServerLevel extends Level {
        ServerLevel(long seed, boolean sky, boolean ceiling) {
            super(seed, sky, ceiling);
        }
    }

    static final class RandomSource {
        final java.util.Random r;

        RandomSource(long seed) {
            r = new java.util.Random(seed);
        }

        long nextLong() {
            return r.nextLong();
        }
    }

    record DimensionType(boolean sky, boolean ceiling) {
        boolean hasSkyLight() {
            return sky;
        }

        boolean hasCeiling() {
            return ceiling;
        }
    }

    record Vec3(double x, double y, double z) {
        double length() {
            return Math.sqrt(x * x + y * y + z * z);
        }
    }

    record BlockPos(int x, int y, int z) {
        static BlockPos containing(Vec3 p) {
            return new BlockPos((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
        }

        int getX() {
            return x;
        }

        int getY() {
            return y;
        }

        int getZ() {
            return z;
        }

        BlockPos immutable() {
            return this;
        }
    }

    static final class Old extends SmokeCloudSet<Old.Cloud> {
        private static final Map<Level, Old> LEVELS = new ConcurrentHashMap<>();

        /** One cloud: its grid and where its cell (0, 0, 0) is in the world ({@link SmokeCloud}). */
        public static final class Cloud extends SmokeCloud {
            /** The block the cloud burst in. */
            public final BlockPos origin;

            Cloud(int id, SmokeGrid grid, BlockPos origin, long born, float dirX, float dirZ, float scale) {
                super(id, grid, origin.getX(), origin.getY(), origin.getZ(), born, dirX, dirZ, scale);
                this.origin = origin;
            }
        }

        /**
         * A cloud stirred at an age of it, world coordinates. A bullet's path ({@code blast} false): from {@code x0, y0, z0}
         * to {@code x1, y1, z1}, the cells crossed keep {@code a}, the ones next to them {@code b}. A blast: at {@code x0,
         * y0, z0}, reach {@code x1}, {@code a} the most it takes in the middle; {@code b} 0, what it takes is gone (a gas), 1,
         * it comes back (smoke: {@link SmokeGrid#stirBlast}).
         */
        public record Stir(int age, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) implements Event, SmokeCloud.StirEvent {
            public Stir at(int age) {
                return new Stir(age, blast, x0, y0, z0, x1, y1, z1, a, b);
            }
        }

        /** What happens to a cloud at an age of it, the same on every side: a {@link Stir} or a {@link Feed}. */
        public sealed interface Event extends SmokeCloud.Event permits Stir, Feed {
        }

        /**
         * A grenade of the cloud's kind burst in it at an age of it ({@link SmokeGrid#feed}): at world block x, y, z, flying
         * along dirX, dirZ, {@code scale} of a grenade's smoke.
         */
        public record Feed(int age, int x, int y, int z, float dirX, float dirZ, float scale) implements Event, SmokeCloud.FeedEvent {
        }

        /** {@link #thickHaze(int, int, int)} at a block. */
        public Cloud thickHaze(BlockPos at) {
            return thickHaze(at.getX(), at.getY(), at.getZ());
        }

        /** {@link #host(int, int, int, SmokeKind)} at a block. */
        public Cloud host(BlockPos at, SmokeKind kind) {
            return host(at.getX(), at.getY(), at.getZ(), kind);
        }

        /**
         * The server: stirs the clouds the path or the blast comes near that {@code which} takes, now, and tells the players
         * who have them. Returns how many.
         */
        public static int stir(ServerLevel level, Stir st, java.util.function.Predicate<SmokeKind> which) {
            Old all = get(level);
            if (all == null || all.isEmpty()) return 0;
            int n = 0;
            for (Cloud c : all.clouds()) {
                if (!which.test(c.kind())) continue;
                boolean near = st.blast() ? c.near(st.x0(), st.y0(), st.z0(), st.x0(), st.y0(), st.z0(), st.x1())
                        : c.near(st.x0(), st.y0(), st.z0(), st.x1(), st.y1(), st.z1(), 1.0);
                if (!near) continue;
                Stir now = st.at(c.grid.age() + STIR_AHEAD);
                c.stir(now);
                SmokeNet.stirred(level, c, now);
                n++;
            }
            return n;
        }

        private Old(Level level) {
            super(walls());
        }

        // tests: clouds over a mask of their own, with no level
        Old(java.util.function.Function<Cloud, SmokeGrid.Mask> masks) {
            super(masks);
        }

        public static Old of(Level level) {
            return LEVELS.computeIfAbsent(level, Old::new);
        }

        /** The level's clouds, or null when it never had one. */
        public static Old get(Level level) {
            return level == null ? null : LEVELS.get(level);
        }

        public static void forget(Level level) {
            LEVELS.remove(level);
        }

        // ---- the server

        /**
         * Lets a cloud out at a point (the cell it is in, or the nearest open one), its bomblets fanned along the
         * direction the grenade flew. What the GL-54 smoke grenade calls on impact. Returns the cloud's id (the one it fed,
         * or for a haze where hazes lie as thick as they stack the densest of them: {@link #thickHaze}), or -1 when nothing
         * came out (smoke off on this server, or the point is shut in).
         *
         * @param scale share of the kind's volume (1 = one grenade)
         */
        public static int spawn(ServerLevel level, Vec3 pos, Vec3 direction, SmokeKind kind, float scale) {
            if (!enabled()) return -1;
            Old all = of(level);
            BlockPos origin = BlockPos.containing(pos);
            float len = (float) Math.hypot(direction.x, direction.z);
            float dx = len > 1e-4F ? (float) direction.x / len : 0F, dz = len > 1e-4F ? (float) direction.z / len : 0F;
            // the bomblets ring round a shot straight down or up
            if (len < 0.2F * (float) direction.length()) dx = dz = 0F;
            // where hazes lie as thick as they stack: nothing more (the burst's haze is there)
            if (haze(kind)) {
                Cloud thick = all.thickHaze(origin);
                if (thick != null) return thick.id;
            }
            // in a cloud of its kind: it feeds that one
            Cloud host = all.host(origin, kind);
            if (host != null) {
                Feed f = new Feed(host.grid.age() + STIR_AHEAD, origin.getX(), origin.getY(), origin.getZ(), dx, dz, scale);
                // a host whose queue is full takes it nowhere: the grenade makes a cloud of its own after all
                if (host.stir(f)) {
                    SmokeNet.fed(level, host, f);
                    return host.id;
                }
            }
            int id = all.nextId();
            long seed = level.getRandom().nextLong();
            float[] wind = wind(level);
            Cloud c = all.create(id, origin, kind, seed, dx, dz, scale, wind[0], wind[1], level.getGameTime());
            // shut in: nothing comes out, and no older cloud is pushed out for it
            if (c.grid.emitters() == 0) return -1;
            // a cloud past the limit pushes the oldest out; the players who had it are told it is gone
            all.insert(c, gone -> SmokeNet.ended(level, gone));
            SmokeNet.spawned(level, c);
            return id;
        }

        /**
         * Feeds a cloud by its id with {@code scale} of its kind's volume let out at a point, whatever its kind (a gas
         * stream builds its cloud out: {@code acup.gunfeel.gas.ChemClouds}). False (nothing done) when the cloud is gone,
         * the point is beyond {@link #FEED_REACH} across of its burst cell or out of its grid's height, the cloud is about to
         * end or has its feeds.
         */
        public static boolean feed(ServerLevel level, int id, Vec3 pos, Vec3 direction, float scale) {
            Old all = get(level);
            if (all == null || !enabled() || !(scale > 0F)) return false;
            Cloud host = null;
            for (Cloud c : all.clouds()) if (c.id == id) host = c;
            if (host == null || host.grid.age() + STIR_AHEAD > host.grid.maxAge() || host.feedsAll() >= SmokeGrid.FEEDS_MAX) return false;
            BlockPos at = BlockPos.containing(pos);
            int x = at.getX() - host.baseX(), y = at.getY() - host.baseY(), z = at.getZ() - host.baseZ();
            if (Math.abs(x - SmokeGrid.OX) > FEED_REACH || Math.abs(z - SmokeGrid.OZ) > FEED_REACH || y < 0 || y >= SmokeGrid.SY) return false;
            float len = (float) Math.hypot(direction.x, direction.z);
            float dx = len > 1e-4F ? (float) direction.x / len : 0F, dz = len > 1e-4F ? (float) direction.z / len : 0F;
            Feed f = new Feed(host.grid.age() + STIR_AHEAD, at.getX(), at.getY(), at.getZ(), dx, dz, Math.min(4F, scale));
            if (!host.stir(f)) return false;
            SmokeNet.fed(level, host, f);
            return true;
        }

        /** The wind over the level now, {x, z} in blocks a tick ({@link SmokeWind}): none without a sky or under a ceiling. */
        static float[] wind(ServerLevel level) {
            if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling()) return new float[2];
            float rain = level.getRainLevel(1F), thunder = level.getThunderLevel(1F);
            return SmokeWind.at(level.getSeed(), level.getGameTime(), rain, thunder);
        }

        /** Whether this server lets smoke out at all (the {@code smoke} key). */
        public static boolean enabled() {
            return ENABLED;
        }

        /** A new cloud with no wind. */
        public Cloud create(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, long born) {
            return create(id, origin, kind, seed, dirX, dirZ, scale, 0F, 0F, born);
        }

        /** A new cloud, its cells read from the world now, not kept yet ({@link #insert}); the wind in blocks a tick. */
        public Cloud create(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, float windX, float windZ, long born) {
            SmokeGrid grid = new SmokeGrid(kind, seed, dirX, dirZ, scale, windX, windZ);
            Cloud cloud = new Cloud(id, grid, origin.immutable(), born, dirX, dirZ, scale);
            grid.scan(masks.apply(cloud));
            grid.place();
            return cloud;
        }

        /** {@link #create} and {@link #insert}: the client's cloud from a {@code Spawn}. */
        public Cloud add(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, long born,
                java.util.function.Consumer<Cloud> gone) {
            return add(id, origin, kind, seed, dirX, dirZ, scale, 0F, 0F, born, gone);
        }

        public Cloud add(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, float windX, float windZ, long born,
                java.util.function.Consumer<Cloud> gone) {
            Cloud cloud = create(id, origin, kind, seed, dirX, dirZ, scale, windX, windZ, born);
            insert(cloud, gone);
            return cloud;
        }

        /** {@link #opticalDepth(double, double, double, double, double, double)} from one point to another. */
        public float opticalDepth(Vec3 from, Vec3 to) {
            return opticalDepth(from.x, from.y, from.z, to.x, to.y, to.z);
        }

        // density times length through one cloud's cells (3D DDA)
        static float walk(Cloud c, Vec3 from, Vec3 to) {
            return walk(c, from.x, from.y, from.z, to.x, to.y, to.z);
        }

        // the stand-in of the game's SmokeNet for this side
        static final class SmokeNet {
            static void spawned(ServerLevel level, Cloud c) {
                level.log("spawned " + c.id + " " + c.kind().name() + " " + c.origin + " " + c.grid.contentHash());
            }

            static void stirred(ServerLevel level, Cloud c, Stir st) {
                level.log("stirred " + c.id + " " + st);
            }

            static void fed(ServerLevel level, Cloud c, Feed f) {
                level.log("fed " + c.id + " " + f);
            }

            static void ended(ServerLevel level, Cloud c) {
                level.log("ended " + c.id);
            }
        }
    }

    static final class Now extends SmokeCloudSet<Now.Cloud> {
        private static final Map<Level, Now> LEVELS = new ConcurrentHashMap<>();

        /** One cloud: its grid and where its cell (0, 0, 0) is in the world ({@link SmokeCloud}). */
        public static final class Cloud extends SmokeCloud {
            /** The block the cloud burst in. */
            public final BlockPos origin;

            Cloud(int id, SmokeGrid grid, BlockPos origin, long born, float dirX, float dirZ, float scale) {
                super(id, grid, origin.getX(), origin.getY(), origin.getZ(), born, dirX, dirZ, scale);
                this.origin = origin;
            }
        }

        /**
         * A cloud stirred at an age of it, world coordinates. A bullet's path ({@code blast} false): from {@code x0, y0, z0}
         * to {@code x1, y1, z1}, the cells crossed keep {@code a}, the ones next to them {@code b}. A blast: at {@code x0,
         * y0, z0}, reach {@code x1}, {@code a} the most it takes in the middle; {@code b} 0, what it takes is gone (a gas), 1,
         * it comes back (smoke: {@link SmokeGrid#stirBlast}).
         */
        public record Stir(int age, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) implements Event, SmokeCloud.StirEvent {
            public Stir at(int age) {
                return new Stir(age, blast, x0, y0, z0, x1, y1, z1, a, b);
            }
        }

        /** What happens to a cloud at an age of it, the same on every side: a {@link Stir} or a {@link Feed}. */
        public sealed interface Event extends SmokeCloud.Event permits Stir, Feed {
        }

        /**
         * A grenade of the cloud's kind burst in it at an age of it ({@link SmokeGrid#feed}): at world block x, y, z, flying
         * along dirX, dirZ, {@code scale} of a grenade's smoke.
         */
        public record Feed(int age, int x, int y, int z, float dirX, float dirZ, float scale) implements Event, SmokeCloud.FeedEvent {
        }

        /** {@link #burstHaze(int, int, int, SmokeKind)} at a block. */
        public Cloud burstHaze(BlockPos at, SmokeKind kind) {
            return burstHaze(at.getX(), at.getY(), at.getZ(), kind);
        }

        /** {@link #host(int, int, int, SmokeKind)} at a block. */
        public Cloud host(BlockPos at, SmokeKind kind) {
            return host(at.getX(), at.getY(), at.getZ(), kind);
        }

        /**
         * The server: stirs the clouds the path or the blast comes near that {@code which} takes, now, and tells the players
         * who have them. Returns how many.
         */
        public static int stir(ServerLevel level, Stir st, java.util.function.Predicate<SmokeKind> which) {
            Now all = get(level);
            if (all == null || all.isEmpty()) return 0;
            int n = 0;
            for (Cloud c : all.clouds()) {
                if (!which.test(c.kind())) continue;
                if (!stirs(c, st.blast(), st.x0(), st.y0(), st.z0(), st.x1(), st.y1(), st.z1())) continue;
                Stir now = st.at(ahead(c));
                c.stir(now);
                SmokeNet.stirred(level, c, now);
                n++;
            }
            return n;
        }

        private Now(Level level) {
            super(walls());
        }

        // tests: clouds over a mask of their own, with no level
        Now(java.util.function.Function<Cloud, SmokeGrid.Mask> masks) {
            super(masks);
        }

        public static Now of(Level level) {
            return LEVELS.computeIfAbsent(level, Now::new);
        }

        /** The level's clouds, or null when it never had one. */
        public static Now get(Level level) {
            return level == null ? null : LEVELS.get(level);
        }

        public static void forget(Level level) {
            LEVELS.remove(level);
        }

        // ---- the server

        /**
         * Lets a cloud out at a point (the cell it is in, or the nearest open one), its bomblets fanned along the
         * direction the grenade flew. What the GL-54 smoke grenade calls on impact. Returns the cloud's id (the one it fed,
         * or for a haze where hazes lie as thick as they stack the densest of them: {@link #thickHaze}), or -1 when nothing
         * came out (smoke off on this server, or the point is shut in).
         *
         * @param scale share of the kind's volume (1 = one grenade)
         */
        public static int spawn(ServerLevel level, Vec3 pos, Vec3 direction, SmokeKind kind, float scale) {
            if (!enabled()) return -1;
            Now all = of(level);
            BlockPos origin = BlockPos.containing(pos);
            float len = across(direction.x, direction.z);
            float dx = heading(direction.x, len), dz = heading(direction.z, len);
            // the bomblets ring round a shot straight down or up
            if (ringed(len, direction.length())) dx = dz = 0F;
            // where hazes lie as thick as they stack: nothing more (the burst's haze is there)
            Cloud thick = all.burstHaze(origin, kind);
            if (thick != null) return thick.id;
            // in a cloud of its kind: it feeds that one
            Cloud host = all.host(origin, kind);
            if (host != null) {
                Feed f = new Feed(ahead(host), origin.getX(), origin.getY(), origin.getZ(), dx, dz, scale);
                // a host whose queue is full takes it nowhere: the grenade makes a cloud of its own after all
                if (host.stir(f)) {
                    SmokeNet.fed(level, host, f);
                    return host.id;
                }
            }
            int id = all.nextId();
            long seed = level.getRandom().nextLong();
            float[] wind = wind(level);
            Cloud c = all.create(id, origin, kind, seed, dx, dz, scale, wind[0], wind[1], level.getGameTime());
            // shut in: nothing comes out, and no older cloud is pushed out for it
            if (shutIn(c)) return -1;
            // a cloud past the limit pushes the oldest out; the players who had it are told it is gone
            all.insert(c, gone -> SmokeNet.ended(level, gone));
            SmokeNet.spawned(level, c);
            return id;
        }

        /**
         * Feeds a cloud by its id with {@code scale} of its kind's volume let out at a point, whatever its kind (a gas
         * stream builds its cloud out: {@code acup.gunfeel.gas.ChemClouds}). False (nothing done) when the cloud is gone,
         * the point is beyond {@link #FEED_REACH} across of its burst cell or out of its grid's height, the cloud is about to
         * end or has its feeds.
         */
        public static boolean feed(ServerLevel level, int id, Vec3 pos, Vec3 direction, float scale) {
            Now all = get(level);
            if (all == null || !enabled() || !(scale > 0F)) return false;
            Cloud host = all.feedHost(id);
            if (host == null) return false;
            BlockPos at = BlockPos.containing(pos);
            if (!feedReaches(host, at.getX(), at.getY(), at.getZ())) return false;
            float len = across(direction.x, direction.z);
            float dx = heading(direction.x, len), dz = heading(direction.z, len);
            Feed f = new Feed(ahead(host), at.getX(), at.getY(), at.getZ(), dx, dz, feedScale(scale));
            if (!host.stir(f)) return false;
            SmokeNet.fed(level, host, f);
            return true;
        }

        /** The wind over the level now, {x, z} in blocks a tick ({@link SmokeWind}): none without a sky or under a ceiling. */
        static float[] wind(ServerLevel level) {
            if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling()) return new float[2];
            float rain = level.getRainLevel(1F), thunder = level.getThunderLevel(1F);
            return SmokeWind.at(level.getSeed(), level.getGameTime(), rain, thunder);
        }

        /** Whether this server lets smoke out at all (the {@code smoke} key). */
        public static boolean enabled() {
            return ENABLED;
        }

        /** A new cloud with no wind. */
        public Cloud create(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, long born) {
            return create(id, origin, kind, seed, dirX, dirZ, scale, 0F, 0F, born);
        }

        /** A new cloud, its cells read from the world now, not kept yet ({@link #insert}); the wind in blocks a tick. */
        public Cloud create(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, float windX, float windZ, long born) {
            SmokeGrid grid = new SmokeGrid(kind, seed, dirX, dirZ, scale, windX, windZ);
            Cloud cloud = new Cloud(id, grid, origin.immutable(), born, dirX, dirZ, scale);
            grid.scan(masks.apply(cloud));
            grid.place();
            return cloud;
        }

        /** {@link #create} and {@link #insert}: the client's cloud from a {@code Spawn}. */
        public Cloud add(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, long born,
                java.util.function.Consumer<Cloud> gone) {
            return add(id, origin, kind, seed, dirX, dirZ, scale, 0F, 0F, born, gone);
        }

        public Cloud add(int id, BlockPos origin, SmokeKind kind, long seed, float dirX, float dirZ, float scale, float windX, float windZ, long born,
                java.util.function.Consumer<Cloud> gone) {
            Cloud cloud = create(id, origin, kind, seed, dirX, dirZ, scale, windX, windZ, born);
            insert(cloud, gone);
            return cloud;
        }

        /** {@link #opticalDepth(double, double, double, double, double, double)} from one point to another. */
        public float opticalDepth(Vec3 from, Vec3 to) {
            return opticalDepth(from.x, from.y, from.z, to.x, to.y, to.z);
        }

        // density times length through one cloud's cells (3D DDA)
        static float walk(Cloud c, Vec3 from, Vec3 to) {
            return walk(c, from.x, from.y, from.z, to.x, to.y, to.z);
        }

        // the stand-in of the game's SmokeNet for this side
        static final class SmokeNet {
            static void spawned(ServerLevel level, Cloud c) {
                level.log("spawned " + c.id + " " + c.kind().name() + " " + c.origin + " " + c.grid.contentHash());
            }

            static void stirred(ServerLevel level, Cloud c, Stir st) {
                level.log("stirred " + c.id + " " + st);
            }

            static void fed(ServerLevel level, Cloud c, Feed f) {
                level.log("fed " + c.id + " " + f);
            }

            static void ended(ServerLevel level, Cloud c) {
                level.log("ended " + c.id);
            }
        }
    }

    @SuppressWarnings("unchecked")
    static <C extends SmokeCloud> java.util.function.Function<C, SmokeGrid.Mask> walls() {
        return (java.util.function.Function<C, SmokeGrid.Mask>) (java.util.function.Function<?, ?>) WALLS_ANY;
    }

    static final SmokeKind[] KINDS = {SmokeKind.SMOKE, SmokeKind.SMOKE, SmokeKind.WP, SmokeKind.WP_SHELL, GasKind.CHLORINE.smoke(),
            GasKind.values()[GasKind.values().length - 1].smoke()};
    // where the bursts land: a few spots, so that they feed, stack and stir each other; one deep in the solid block
    static final double[][] SPOTS = {{0.5, 64.2, 0.5}, {6.3, 64.9, -3.1}, {40, 65, 40}, {207.5, 70, 7.5}, {196.5, 64.1, 7.5}, {-30, 66.5, 20}};

    static double near(SplittableRandom r, double v, double by) {
        return v + (r.nextDouble() * 2 - 1) * by;
    }

    static Vec3 direction(SplittableRandom r) {
        return switch (r.nextInt(9)) {
            case 0 -> new Vec3(0, 0, 0);
            // a little across: past the heading's 1e-4, inside the ring
            case 7 -> new Vec3(r.nextDouble() * 5e-3, -1, r.nextDouble() * 5e-3);
            // on the ring's very edge, across a fifth of the length to a float or two
            case 8 -> new Vec3(0.2 / Math.sqrt(0.96) * (1 + (r.nextDouble() - 0.5) * 4e-7), -1, 0);
            case 1 -> new Vec3(0, -1, 0);
            case 2 -> new Vec3(1e-5 * r.nextDouble(), r.nextBoolean() ? -1 : 1, 0);
            // across about a fifth of the length: on the ring's edge
            case 3 -> new Vec3(0.2 * r.nextDouble() + 0.1, -1, 0.05 * r.nextDouble());
            default -> new Vec3(near(r, 0, 1), near(r, 0, 0.6), near(r, 0, 1));
        };
    }

    static String clouds(SmokeCloudSet<? extends SmokeCloud> all) {
        if (all == null) return "none";
        StringBuilder s = new StringBuilder();
        for (SmokeCloud c : all.clouds())
            s.append(c.id).append(' ').append(c.kind().name()).append(' ').append(c.grid.age()).append(' ').append(c.feedsAll()).append(' ')
                    .append(Long.toHexString(c.grid.contentHash())).append(';');
        return s.toString();
    }

    @Test
    void serverAsBefore() {
        SplittableRandom r = new SplittableRandom(26);
        int pushed = 0, spawned = 0, fedBurst = 0, fed = 0, hazeKept = 0, shut = 0, stirred = 0, refused = 0, ended = 0, calls = 0;
        try {
            for (int run = 0; run < 30; run++) {
                long seed = r.nextLong();
                boolean sky = r.nextInt(4) != 0, ceiling = r.nextInt(5) == 0;
                ServerLevel lo = new ServerLevel(seed, sky, ceiling), ln = new ServerLevel(seed, sky, ceiling);
                long time = 1000 + r.nextInt(100000);
                float rain = r.nextInt(3) == 0 ? (float) r.nextDouble() : 0F, thunder = r.nextInt(5) == 0 ? (float) r.nextDouble() : 0F;
                List<Integer> ids = new ArrayList<>();
                // every third run feeds a few clouds on and on as they age to their end (full queues, the last ticks)
                boolean feeder = run % 3 == 2;
                for (int step = 0; step < 400; step++) {
                    String at = "run " + run + " step " + step;
                    lo.time = ln.time = time;
                    lo.rain = ln.rain = rain;
                    lo.thunder = ln.thunder = thunder;
                    ENABLED = r.nextInt(40) != 0;
                    lo.log.clear();
                    ln.log.clear();
                    int what = r.nextInt(10);
                    if (feeder) what = step < 6 ? 0 : r.nextInt(10) < 6 ? 3 : 9;
                    double[] spot = SPOTS[r.nextInt(SPOTS.length)];
                    Vec3 pos = new Vec3(near(r, spot[0], 6), near(r, spot[1], 2), near(r, spot[2], 6));
                    Object a, b;
                    if (what < 3) {
                        SmokeKind kind = KINDS[r.nextInt(KINDS.length)];
                        Vec3 dir = direction(r);
                        float scale = r.nextInt(8) == 0 ? (float) (r.nextDouble() * 3) : 1F;
                        int before = Old.get(lo) == null ? 0 : Old.get(lo).clouds().size();
                        a = Old.spawn(lo, pos, dir, kind, scale);
                        b = Now.spawn(ln, pos, dir, kind, scale);
                        int id = (Integer) a;
                        if (id < 0) shut++;
                        else if (lo.log.stream().anyMatch(s -> s.startsWith("spawned"))) {
                            spawned++;
                            ids.add(id);
                        } else if (lo.log.stream().anyMatch(s -> s.startsWith("fed"))) fedBurst++;
                        else hazeKept++;
                        assertTrue(before >= 0);
                    } else if (what < 5) {
                        int id = ids.isEmpty() || r.nextInt(8) == 0 ? 1 + r.nextInt(40) : ids.get(r.nextInt(ids.size()));
                        if (feeder) {
                            Old all = Old.get(lo);
                            if (all != null && !all.isEmpty()) {
                                Old.Cloud c = all.clouds().get(r.nextInt(all.clouds().size()));
                                id = c.id;
                                pos = new Vec3(c.origin.getX() + 0.5 + r.nextInt(5) - 2, c.origin.getY() + 0.5 + r.nextInt(3), c.origin.getZ() + 0.5 + r.nextInt(5) - 2);
                            }
                        }
                        Vec3 dir = direction(r);
                        float scale = switch (r.nextInt(8)) {
                            case 0 -> 0F;
                            case 1 -> -1F;
                            case 2 -> Float.NaN;
                            case 3 -> 4F + (float) (r.nextDouble() * 4);
                            default -> (float) (r.nextDouble() * 2);
                        };
                        a = Old.feed(lo, id, pos, dir, scale);
                        b = Now.feed(ln, id, pos, dir, scale);
                        if ((Boolean) a) fed++;
                        else refused++;
                    } else if (what < 7) {
                        boolean blast = r.nextBoolean();
                        Vec3 to = blast ? new Vec3(1 + r.nextDouble() * 6, 0, 0) : new Vec3(near(r, pos.x(), 20), near(r, pos.y(), 4), near(r, pos.z(), 20));
                        float sa = (float) r.nextDouble(), sb = blast ? (r.nextBoolean() ? 0F : 1F) : (float) r.nextDouble();
                        int filter = r.nextInt(3);
                        java.util.function.Predicate<SmokeKind> which = filter == 0 ? k -> true : filter == 1 ? k -> !GasKind.gas(k) : GasKind::gas;
                        a = Old.stir(lo, new Old.Stir(0, blast, pos.x(), pos.y(), pos.z(), to.x(), to.y(), to.z(), sa, sb), which);
                        b = Now.stir(ln, new Now.Stir(0, blast, pos.x(), pos.y(), pos.z(), to.x(), to.y(), to.z(), sa, sb), which);
                        stirred += (Integer) a;
                    } else {
                        // a tick of the level, or a few at once (the clouds age to their end within a run): the clouds
                        // step, the ones that end are told
                        int most = r.nextInt(3) == 0 ? 10 : 1;
                        time += most;
                        lo.time = ln.time = time;
                        Old oa = Old.get(lo);
                        Now nb = Now.get(ln);
                        StringBuilder ta = new StringBuilder(), tb = new StringBuilder();
                        if (oa != null) for (Old.Cloud c : oa.tick(time, most)) ta.append(c.id).append(' ');
                        if (nb != null) for (Now.Cloud c : nb.tick(time, most)) tb.append(c.id).append(' ');
                        a = ta.toString();
                        b = tb.toString();
                        if (!ta.isEmpty()) ended++;
                    }
                    calls++;
                    pushed += (int) lo.log.stream().filter(s -> s.startsWith("ended")).count();
                    assertEquals(a, b, at + " gave");
                    assertEquals(lo.log, ln.log, at + " calls");
                    assertEquals(lo.getRandom().nextLong(), ln.getRandom().nextLong(), at + " next nextLong");
                    assertEquals(clouds(Old.get(lo)), clouds(Now.get(ln)), at + " clouds");
                }
                Old.forget(lo);
                Now.forget(ln);
            }
        } finally {
            ENABLED = true;
        }
        System.out.println("SmokeCloudsSameTest: " + calls + " calls; new clouds " + spawned + ", a burst feeding " + fedBurst + ", a haze kept " + hazeKept
                + ", shut in or off " + shut + ", feeds taken " + fed + ", refused " + refused + ", clouds stirred " + stirred + ", ticks with an end " + ended + ", ended told " + pushed);
        assertTrue(spawned > 300 && fedBurst > 100 && hazeKept > 20 && shut > 50 && fed > 150 && refused > 300 && stirred > 300 && ended > 0 && pushed > 500,
                spawned + " " + fedBurst + " " + hazeKept + " " + shut + " " + fed + " " + refused + " " + stirred + " " + ended);
    }

    // a cloud's last ticks: the long runs' clouds thin out long before their maxAge (a bound from above), so a kind that
    // never thins (fade 1), shut in a room, lives to it; one feed tried at maxAge - k, k 0 to 6: taken while the feed's age (STIR_AHEAD
    // on) is not past the cloud's end, as before
    static final SmokeKind STAYS = new SmokeKind(91, "stays", 380F, 40, 5, 24F, 3.5F, 0.7F, 0.08F, 0F, 0.001F, 10, 1F, 0xB4B6B8, 3.5F, 3.5F);

    @Test
    void lastTicksAsBefore() {
        int taken = 0, late = 0;
        for (int k = 0; k <= 6; k++) {
            ServerLevel lo = new ServerLevel(77, true, false), ln = new ServerLevel(77, true, false);
            lo.time = ln.time = 2000;
            Vec3 pos = new Vec3(-79.5, 64.5, 0.5), dir = new Vec3(0, -1, 0);
            int id = Old.spawn(lo, pos, dir, STAYS, 1F);
            assertEquals(id, Now.spawn(ln, pos, dir, STAYS, 1F));
            Old oa = Old.get(lo);
            Now nb = Now.get(ln);
            int end = oa.cloud(id).grid.maxAge();
            while (oa.cloud(id).grid.age() < end - k) {
                lo.time++;
                ln.time++;
                oa.tick(lo.time, 1);
                nb.tick(ln.time, 1);
            }
            assertEquals(clouds(oa), clouds(nb));
            lo.log.clear();
            ln.log.clear();
            boolean a = Old.feed(lo, id, pos, dir, 1F), b = Now.feed(ln, id, pos, dir, 1F);
            assertEquals(a, b, "maxAge - " + k);
            assertEquals(lo.log, ln.log);
            if (a) taken++;
            else late++;
            Old.forget(lo);
            Now.forget(ln);
        }
        System.out.println("SmokeCloudsSameTest: last ticks: feeds taken " + taken + ", too late " + late);
        assertEquals(4, taken);
        assertEquals(3, late);
    }

    // bytes interpreted by call over the same run on each side (spawn, feed, stir; the stand-in SmokeNet's log alike on
    // both): new nowhere more
    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("SmokeCloudsSameTest: bytes interpreted (spawn, feed, stir): old " + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            run(0);
            run(1);
            System.out.println(run(0));
            System.out.println(run(1));
        }

        static String run(int side) {
            var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long tid = Thread.currentThread().getId();
            SplittableRandom r = new SplittableRandom(5);
            ServerLevel level = new ServerLevel(9, true, false);
            level.time = 5000;
            long[] bytes = new long[3];
            List<Integer> ids = new ArrayList<>();
            for (int step = 0; step < 600; step++) {
                level.log.clear();
                int what = r.nextInt(6);
                double[] spot = SPOTS[r.nextInt(SPOTS.length)];
                Vec3 pos = new Vec3(near(r, spot[0], 6), near(r, spot[1], 2), near(r, spot[2], 6));
                Vec3 dir = direction(r);
                SmokeKind kind = KINDS[r.nextInt(KINDS.length)];
                int id = ids.isEmpty() ? 1 : ids.get(r.nextInt(ids.size()));
                Vec3 to = new Vec3(near(r, pos.x(), 20), near(r, pos.y(), 4), near(r, pos.z(), 20));
                java.util.function.Predicate<SmokeKind> which = k -> true;
                Old.Stir so = new Old.Stir(0, false, pos.x(), pos.y(), pos.z(), to.x(), to.y(), to.z(), 0.5F, 0.5F);
                Now.Stir sn = new Now.Stir(0, false, pos.x(), pos.y(), pos.z(), to.x(), to.y(), to.z(), 0.5F, 0.5F);
                long b0 = bean.getThreadAllocatedBytes(tid);
                int stage;
                if (what < 2) {
                    stage = 0;
                    int got = side == 0 ? Old.spawn(level, pos, dir, kind, 1F) : Now.spawn(level, pos, dir, kind, 1F);
                    if (got > 0) ids.add(got);
                } else if (what < 4) {
                    stage = 1;
                    if (side == 0) Old.feed(level, id, pos, dir, 1F);
                    else Now.feed(level, id, pos, dir, 1F);
                } else {
                    stage = 2;
                    if (side == 0) Old.stir(level, so, which);
                    else Now.stir(level, sn, which);
                }
                bytes[stage] += bean.getThreadAllocatedBytes(tid) - b0;
                if (step % 5 == 4) {
                    level.time++;
                    if (side == 0) Old.get(level).tick(level.time, 1);
                    else Now.get(level).tick(level.time, 1);
                }
            }
            if (side == 0) Old.forget(level);
            else Now.forget(level);
            return bytes[0] + " " + bytes[1] + " " + bytes[2];
        }
    }
}
