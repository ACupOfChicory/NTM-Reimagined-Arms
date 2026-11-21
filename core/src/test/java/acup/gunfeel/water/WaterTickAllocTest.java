package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.management.ManagementFactory;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import acup.gunfeel.host.NtmBullets;
import acup.gunfeel.host.WaterShots;

// The base's path step allocates nothing of its own: on ports that allocate nothing (the points made beforehand) it
// costs what core's walk costs on the same path. The version's points (of: Vecs.of, point: one Vec3 for a cut path)
// are what the old class made in the same places (WaterTick26Test.chainsAsBefore)
class WaterTickAllocTest {
    static final int WARM = 20_000, RUNS = 20_000;
    static Object sink;

    static long allocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    static double perCall(Supplier<Object> call) {
        for (int i = 0; i < WARM; i++) sink = call.get();
        double least = Double.MAX_VALUE;
        for (int round = 0; round < 5; round++) {
            long before = allocated();
            for (int i = 0; i < RUNS; i++) sink = call.get();
            least = Math.min(least, (allocated() - before) / (double) RUNS);
        }
        return least;
    }

    record Point(Vec3d v) {
    }

    static final Object END = new Object();

    static final class Bullets implements NtmBullets {
        @Override public acup.gunfeel.host.Body shooter(Object e) { throw new AssertionError(); }
        @Override public boolean capProjectile(Object e) { throw new AssertionError(); }
        @Override public boolean pellet(Object e) { throw new AssertionError(); }
        @Override public int id(Object bullet) { return 7; }
        @Override public Object config(Object bullet) { return bullet; }
    }

    static final class Shots implements WaterShots, InvocationFree {
        final LiquidPath.Fluids fluids;

        Shots(LiquidPath.Fluids fluids) {
            this.fluids = fluids;
        }

        @Override public WaterClass.Fuze fuze(Object config) { return WaterClass.Fuze.NONE; }
        @Override public LiquidPath.Fluids liquids(Object level) { return fluids; }
        @Override public Vec3d of(Object point) { return ((Point) point).v(); }
        @Override public Object point(double x, double y, double z) { return END; }
    }

    // the rest of WaterShots throws: the path step must not ask it
    interface InvocationFree extends WaterShots {
        @Override default Object location(Object hit) { throw new AssertionError(); }
        @Override default Object goneAt(Object bullet) { throw new AssertionError(); }
        @Override default void goneAt(Object bullet, Object point) { throw new AssertionError(); }
        @Override default long shot(Object bullet) { throw new AssertionError(); }
        @Override default boolean met(Object bullet) { throw new AssertionError(); }
        @Override default boolean incendiaryConfig(Object config) { throw new AssertionError(); }
        @Override default Object position(Object bullet) { throw new AssertionError(); }
        @Override default void discard(Object bullet) { throw new AssertionError(); }
        @Override default boolean surfaceHit(Object bullet, Object hit) { throw new AssertionError(); }
        @Override default Object touchArea(Object from, Object to) { throw new AssertionError(); }
        @Override default java.util.List<?> candidates(Object level, Object bullet, Object area) { throw new AssertionError(); }
        @Override default Object touchPoint(Object other, Object from, Object to) { throw new AssertionError(); }
        @Override default void touchImpact(Object bullet, Object other, Object point) { throw new AssertionError(); }
        @Override default void weakBlast(Object bullet, Object hit) { throw new AssertionError(); }
        @Override default void logWeak(Object bullet, Object hit) { throw new AssertionError(); }
        @Override default void logDoused(Object bullet, Object hit) { throw new AssertionError(); }
        @Override default void logTouch(Object bullet, Object other, Object point, boolean mine, boolean theirs) { throw new AssertionError(); }
        @Override default boolean clientLevel(Object level) { throw new AssertionError(); }
        @Override default boolean serverLevel(Object level) { throw new AssertionError(); }
        @Override default boolean inWater(Object entity) { throw new AssertionError(); }
        @Override default WaterBlastBase.Found place(Object level, Object point) { throw new AssertionError(); }
        @Override default void watch(Object explosion) { throw new AssertionError(); }
        @Override default Object origin(Object explosion) { throw new AssertionError(); }
        @Override default boolean incendiary(Object bullet) { throw new AssertionError(); }
        @Override default void send(Object explosion, Object level, Object point, WaterBlastBase.Found place, boolean incendiary) { throw new AssertionError(); }
        @Override default boolean miss(Object hit) { throw new AssertionError(); }
        @Override default int face(Object hit) { throw new AssertionError(); }
        @Override default Object blockHit(double x, double y, double z, int face, int bx, int by, int bz) { throw new AssertionError(); }
        @Override default void effects(Object level, Object bullet, LiquidPath.Result r) { throw new AssertionError(); }
    }

    @Test
    void pathStepCostsWhatTheWalkCosts() {
        NtmBullets b = new Bullets();
        // air, a stop in water, a slant from the air into water
        Object[][] cases = {
                {WaterTickFlowTest.AIR, new Vec3d(0, 70, 0), new Vec3d(10, 70, 0)},
                {WaterTickFlowTest.SEA, new Vec3d(0, 60, 0.5), new Vec3d(40, 60, 0.5)},
                {WaterTickFlowTest.SEA, new Vec3d(0.5, 66, 0.5), new Vec3d(8.5, 62, 0.5)}};
        for (Object[] c : cases) {
            LiquidPath.Fluids fluids = (LiquidPath.Fluids) c[0];
            Vec3d from = (Vec3d) c[1], to = (Vec3d) c[2];
            Point pf = new Point(from), pt = new Point(to);
            WaterShots ws = new Shots(fluids);
            WaterTickFlowTest.Bullet bullet = new WaterTickFlowTest.Bullet();
            WaterClass cls = bullet.cls;
            LiquidPath.Settings s = LiquidPath.Settings.current();
            double walk = perCall(() -> LiquidPath.trace(fluids, from, to, 1, cls, null, 0, 0, WaterTickBase.seed(7, 0), s, bullet));
            double step = perCall(() -> {
                bullet.tick = null;
                bullet.stopped = false;
                return WaterTickBase.pathOf(bullet, "level", pf, pt, b, ws);
            });
            // Settings.current() makes its record each tick, as the old class's did; nothing else
            double settings = perCall(LiquidPath.Settings::current);
            // the 40 blocks of water: the walk's own cost moves by ~1 KB from run to run (the JIT), the step's with it
            double slack = c[0] == WaterTickFlowTest.SEA && to.x() > 20 ? walk / 16 : 0;
            assertTrue(Math.round(step - walk - settings) <= slack,
                    "path step " + step + " vs walk " + walk + " + settings " + settings + " (" + from + " → " + to + ")");
            System.out.println("WaterTickAllocTest " + from + " → " + to + ": walk " + walk + ", settings " + settings + ", step " + step);
        }
    }
}
