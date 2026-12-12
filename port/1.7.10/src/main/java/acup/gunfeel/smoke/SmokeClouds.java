package acup.gunfeel.smoke;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.Wiring;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * The clouds of one level, the same class on the server and the client (26.2: SmokeClouds). Each cloud is a
 * {@link SmokeGrid} placed in the world. The server steps its clouds once a level tick; a client steps its own copies
 * from the events the server sends ({@link SmokeNet}) and catches up a cloud it got late.
 *
 * <p>What any version runs is core's: one cloud ({@link SmokeCloud}), the clouds of a level and their steps
 * ({@link SmokeCloudSet}). Here are the level's side of them: the clouds by level, the burst, the wind and the network.
 * A cloud's block is its {@code originX, originY, originZ}: 1.7.10 has no BlockPos.
 */
public final class SmokeClouds extends SmokeCloudSet<SmokeClouds.Cloud> {
    private static final Map<World, SmokeClouds> LEVELS = new ConcurrentHashMap<>();

    /** One cloud: its grid and where its cell (0, 0, 0) is in the world ({@link SmokeCloud}). */
    public static final class Cloud extends SmokeCloud {
        Cloud(int id, SmokeGrid grid, int x, int y, int z, long born, float dirX, float dirZ, float scale) {
            super(id, grid, x, y, z, born, dirX, dirZ, scale);
        }
    }

    /**
     * A cloud stirred at an age of it, world coordinates. A bullet's path ({@code blast} false): from {@code x0, y0, z0}
     * to {@code x1, y1, z1}, the cells crossed keep {@code a}, the ones next to them {@code b}. A blast: at {@code x0,
     * y0, z0}, reach {@code x1}, {@code a} the most it takes in the middle; {@code b} 0, what it takes is gone (a gas), 1,
     * it comes back (smoke: {@link SmokeGrid#stirBlast}).
     */
    public record Stir(int age, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b)
            implements SmokeCloud.StirEvent {
        public Stir at(int age) {
            return new Stir(age, blast, x0, y0, z0, x1, y1, z1, a, b);
        }
    }

    /**
     * A grenade of the cloud's kind burst in it at an age of it ({@link SmokeGrid#feed}): at world block x, y, z, flying
     * along dirX, dirZ, {@code scale} of a grenade's smoke.
     */
    public record Feed(int age, int x, int y, int z, float dirX, float dirZ, float scale) implements SmokeCloud.FeedEvent {
    }

    /**
     * The server: stirs the clouds the path or the blast comes near that {@code which} takes, now, and tells the players
     * who have them. Returns how many.
     */
    public static int stir(WorldServer level, Stir st, Predicate<SmokeKind> which) {
        SmokeClouds all = get(level);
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

    private SmokeClouds(World level) {
        super(Wiring.smokeWalls(level));
    }

    // tests: clouds over a mask of their own, with no level
    SmokeClouds(java.util.function.Function<Cloud, SmokeGrid.Mask> masks) {
        super(masks);
    }

    public static SmokeClouds of(World level) {
        return LEVELS.computeIfAbsent(level, SmokeClouds::new);
    }

    /** The level's clouds, or null when it never had one. */
    public static @Nullable SmokeClouds get(@Nullable World level) {
        return level == null ? null : LEVELS.get(level);
    }

    public static void forget(World level) {
        LEVELS.remove(level);
    }

    // ---- the server

    /**
     * Lets a cloud out at a point (the cell it is in, or the nearest open one), its bomblets fanned along the direction
     * the grenade flew. Returns the cloud's id (the one it fed, or for a haze the densest of the hazes there:
     * {@link #thickHaze}), or -1 when nothing came out (smoke off on this server, or the point is shut in). The rules are
     * core's ({@link #burst}).
     *
     * @param scale share of the kind's volume (1 = one grenade)
     */
    public static int spawn(WorldServer level, Vec3 pos, Vec3 direction, SmokeKind kind, float scale) {
        return spawn(level, pos.xCoord, pos.yCoord, pos.zCoord, direction.xCoord, direction.yCoord, direction.zCoord, kind, scale);
    }

    public static int spawn(WorldServer level, double x, double y, double z, double dirX, double dirY, double dirZ, SmokeKind kind, float scale) {
        if (!enabled()) return -1;
        SmokeClouds all = of(level);
        int bx = MathHelper.floor_double(x), by = MathHelper.floor_double(y), bz = MathHelper.floor_double(z);
        return all.burst(bx, by, bz, dirX, dirY, dirZ, kind, scale, all.told(level, bx, by, bz));
    }

    /**
     * Feeds a cloud by its id with {@code scale} of its kind's volume let out at a point, whatever its kind (a gas
     * stream builds its cloud out: {@code acup.gunfeel.gas.ChemClouds}). False (nothing done) when the cloud is gone,
     * the point is beyond {@link #FEED_REACH} across of its burst cell or out of its grid's height, the cloud is about to
     * end or has its feeds ({@link #feedAt}).
     */
    public static boolean feed(WorldServer level, int id, Vec3 pos, Vec3 direction, float scale) {
        SmokeClouds all = get(level);
        if (all == null || !enabled() || !(scale > 0F)) return false;
        return all.feedAt(id, pos.xCoord, pos.yCoord, pos.zCoord, direction.xCoord, direction.zCoord, scale, all.told(level, 0, 0, 0));
    }

    // a burst's or a feed's level: its feeds, its network (SmokeNet) and a new cloud at its block with the level's seed
    // and wind; one for every call, set for the call (the server's thread only, one call at a time)
    private static final Told TOLD = new Told();

    private Told told(WorldServer level, int x, int y, int z) {
        Told t = TOLD;
        t.all = this;
        t.level = level;
        t.x = x;
        t.y = y;
        t.z = z;
        return t;
    }

    private static final class Told implements Burst<Cloud, Feed> {
        SmokeClouds all;
        WorldServer level;
        int x, y, z;

        @Override
        public Feed feed(int age, int x, int y, int z, float dirX, float dirZ, float scale) {
            return new Feed(age, x, y, z, dirX, dirZ, scale);
        }

        @Override
        public void fed(Cloud host, Feed f) {
            SmokeNet.fed(level, host, f);
        }

        @Override
        public Cloud create(int id, SmokeKind kind, float dirX, float dirZ, float scale) {
            long seed = level.rand.nextLong();
            float[] wind = wind(level);
            return all.create(id, x, y, z, kind, seed, dirX, dirZ, scale, wind[0], wind[1], level.getTotalWorldTime());
        }

        @Override
        public void ended(Cloud gone) {
            SmokeNet.ended(level, gone);
        }

        @Override
        public void spawned(Cloud c) {
            SmokeNet.spawned(level, c);
        }
    }

    /** The wind over the level now, {x, z} in blocks a tick ({@link SmokeWind}): none without a sky (the Nether, the End). */
    static float[] wind(World level) {
        if (level.provider.hasNoSky) return new float[2];
        float rain = level.getRainStrength(1F), thunder = level.getWeightedThunderStrength(1F);
        return SmokeWind.at(level.getSeed(), level.getTotalWorldTime(), rain, thunder);
    }

    /** Whether this server lets smoke out at all (the {@code smoke} key). */
    public static boolean enabled() {
        return ReaimTimes.flag(SERVER_KEY, true);
    }

    /** Once a level tick on the server. */
    public static void serverTick(WorldServer level) {
        SmokeClouds all = get(level);
        if (all == null || all.isEmpty()) return;
        long t0 = System.nanoTime();
        int n = all.clouds().size();
        for (Cloud c : all.tick(level.getTotalWorldTime(), 1)) SmokeNet.ended(level, c);
        SmokeNet.checks(level, all);
        COST.tick(System.nanoTime() - t0, n);
    }

    /** The server key that lets smoke out at all (ntm-gunfeel-server.properties). */
    public static final String SERVER_KEY = "smoke";
    private static final SmokeServerCost COST = new SmokeServerCost();

    /** The server's time on the clouds over the last 100 ticks with any. */
    public static String serverCost() {
        return COST.last();
    }

    /** A new cloud with no wind. */
    public Cloud create(int id, int x, int y, int z, SmokeKind kind, long seed, float dirX, float dirZ, float scale, long born) {
        return create(id, x, y, z, kind, seed, dirX, dirZ, scale, 0F, 0F, born);
    }

    /** A new cloud, its cells read from the world now, not kept yet ({@link #insert}); the wind in blocks a tick. */
    public Cloud create(int id, int x, int y, int z, SmokeKind kind, long seed, float dirX, float dirZ, float scale, float windX, float windZ, long born) {
        SmokeGrid grid = new SmokeGrid(kind, seed, dirX, dirZ, scale, windX, windZ);
        Cloud cloud = new Cloud(id, grid, x, y, z, born, dirX, dirZ, scale);
        grid.scan(masks.apply(cloud));
        grid.place();
        return cloud;
    }

    /** {@link #create} and {@link #insert}: the client's cloud from a {@code Spawn}. */
    public Cloud add(int id, int x, int y, int z, SmokeKind kind, long seed, float dirX, float dirZ, float scale, float windX, float windZ, long born,
            Consumer<Cloud> gone) {
        Cloud cloud = create(id, x, y, z, kind, seed, dirX, dirZ, scale, windX, windZ, born);
        insert(cloud, gone);
        return cloud;
    }

    /** {@link #opticalDepth(double, double, double, double, double, double)} from one point to another. */
    public float opticalDepth(Vec3 from, Vec3 to) {
        return opticalDepth(from.xCoord, from.yCoord, from.zCoord, to.xCoord, to.yCoord, to.zCoord);
    }
}
