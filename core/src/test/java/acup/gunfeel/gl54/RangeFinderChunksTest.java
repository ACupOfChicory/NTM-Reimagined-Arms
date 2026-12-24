package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.List;

import org.junit.jupiter.api.Test;

import acup.gunfeel.BlockWalk;
import acup.gunfeel.host.Gl54World;
import acup.gunfeel.host.RayHit;
import acup.gunfeel.host.WorldView;

// The rangefinder reads no block of a chunk that is not loaded: the server would stand till it is loaded or made.
class RangeFinderChunksTest {
    interface Answer {
        Object of(String name, Object[] args);
    }

    @SuppressWarnings("unchecked")
    static <T> T proxy(Class<T> type, Answer answer) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (o, m, a) -> answer.of(m.getName(), a));
    }

    interface Chunks {
        boolean ready(int cx, int cz);
    }

    interface Solid {
        boolean at(int x, int y, int z);
    }

    // every block the ray reads, asked as the game's walk goes through them; one of a chunk not ready fails
    static WorldView world(Chunks chunks, Solid solid) {
        return proxy(WorldView.class, (name, a) -> switch (name) {
            case "chunkReady" -> chunks.ready((int) a[0], (int) a[1]);
            case "state" -> {
                assertTrue(chunks.ready((int) a[0] >> 4, (int) a[2] >> 4), "a block of a chunk not loaded read");
                yield 1;
            }
            case "clip" -> {
                RayHit out = (RayHit) a[9];
                double fx = (double) a[0], fy = (double) a[1], fz = (double) a[2], dx = (double) a[3] - fx, dy = (double) a[4] - fy, dz = (double) a[5] - fz;
                out.block = false;
                yield BlockWalk.walk(fx, fy, fz, fx + dx, fy + dy, fz + dz, out, (o, x, y, z) -> {
                    assertTrue(chunks.ready(x >> 4, z >> 4), "the ray went into chunk " + (x >> 4) + " " + (z >> 4));
                    if (!solid.at(x, y, z)) return null;
                    o.block = true;
                    o.bx = x;
                    o.by = y;
                    o.bz = z;
                    // near enough for the test: the block's own x
                    double t = dx == 0 ? 0 : Math.max(0, ((dx > 0 ? x : x + 1) - fx) / dx);
                    o.x = fx + dx * t;
                    o.y = fy + dy * t;
                    o.z = fz + dz * t;
                    return true;
                }, o -> false);
            }
            default -> throw new AssertionError(name);
        });
    }

    static double[] box;

    static Gl54World shooter(double[] eye, double[] look, List<?> mobs, double[] mobAt) {
        return proxy(Gl54World.class, (name, a) -> switch (name) {
            case "eye" -> {
                System.arraycopy(eye, 0, (double[]) a[1], 0, 3);
                yield null;
            }
            case "look" -> {
                System.arraycopy(look, 0, (double[]) a[1], 0, 3);
                yield null;
            }
            case "body" -> null;
            case "through" -> false;
            case "pickable" -> {
                box = new double[] {(double) a[2], (double) a[3], (double) a[4], (double) a[5], (double) a[6], (double) a[7]};
                yield mobs;
            }
            case "pick" -> {
                System.arraycopy(mobAt, 0, (double[]) a[7], 0, 3);
                yield true;
            }
            default -> throw new AssertionError(name);
        });
    }

    static double[] towards(double degrees, double down) {
        double a = Math.toRadians(degrees), l = Math.sqrt(1 + down * down);
        return new double[] {Math.cos(a) / l, -down / l, Math.sin(a) / l};
    }

    @Test
    void theRayEndsAtTheFirstChunkNotLoaded() {
        // the player's own chunk and 3 round it, and one farther that is loaded again
        Chunks near = (x, z) -> Math.abs(x) <= 3 && Math.abs(z) <= 3 || x >= 6;
        for (double degrees = 0; degrees < 360; degrees += 7.5) for (double down : new double[] {0, 0.01, -0.02}) {
            Gl54World p = shooter(new double[] {8.5, 80, 8.5}, towards(degrees, down), List.of(), null);
            assertNull(RangeFinder.measure("level", "shooter", p, l -> world(near, (x, y, z) -> x > 70)), "at " + degrees);
            // nor are creatures looked for past it
            assertTrue(box[0] > -4 * 16 && box[3] < 5 * 16 && box[2] > -4 * 16 && box[5] < 5 * 16, "at " + degrees);
        }
    }

    @Test
    void whatStandsBeforeItIsFound() {
        Chunks near = (x, z) -> x <= 3;
        Gl54World p = shooter(new double[] {8.5, 80, 8.5}, new double[] {1, 0, 0}, List.of(), null);
        RangeFinder.Found wall = RangeFinder.measure("level", "shooter", p, l -> world(near, (x, y, z) -> x == 60));
        assertEquals(new RangeFinder.Found(60, 80, 8.5, false), wall);
        p = shooter(new double[] {8.5, 80, 8.5}, new double[] {1, 0, 0}, List.of("mob"), new double[] {40, 80, 8.5});
        assertEquals(new RangeFinder.Found(40, 80, 8.5, true), RangeFinder.measure("level", "shooter", p, l -> world(near, (x, y, z) -> false)));
    }

    @Test
    void withEverythingLoadedItReaches200Blocks() {
        Gl54World p = shooter(new double[] {-0.5, 80, 8.5}, new double[] {-1, 0, 0}, List.of(), null);
        RangeFinder.Found wall = RangeFinder.measure("level", "shooter", p, l -> world((x, z) -> true, (x, y, z) -> x == -200));
        assertNotNull(wall);
        assertEquals(-199, wall.x(), 1e-9);
        assertNull(RangeFinder.measure("level", "shooter", p, l -> world((x, z) -> true, (x, y, z) -> x == -203)));
    }

    // the shooter's own chunk not there: nothing found, nothing read
    @Test
    void inAChunkNotLoadedNothingIsRead() {
        Gl54World p = shooter(new double[] {8.5, 80, 8.5}, new double[] {1, 0, 0}, List.of(), null);
        assertNull(RangeFinder.measure("level", "shooter", p, l -> world((x, z) -> false, (x, y, z) -> true)));
    }
}
