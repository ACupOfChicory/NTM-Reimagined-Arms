package acup.gunfeel.smoke;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.Wiring;
import net.minecraft.world.World;

/**
 * The clouds of one level, the same class on the server and the client (26.2: SmokeClouds). What any version runs is
 * core's: one cloud ({@link SmokeCloud}), the clouds of a level and their steps ({@link SmokeCloudSet}). A cloud's
 * block is its {@code originX, originY, originZ}: 1.7.10 has no BlockPos.
 */
// STUB (the smoke's server part): only what both sides need of it; the server's spawn, feed, stir and serverTick come
// with that part, which takes this file's place.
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
}
