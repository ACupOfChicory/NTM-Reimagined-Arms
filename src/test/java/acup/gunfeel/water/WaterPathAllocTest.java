package acup.gunfeel.water;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import acup.gunfeel.Vec3d;
import acup.gunfeel.Vecs;
import acup.gunfeel.water.LiquidPath.Settings;
import net.minecraft.world.phys.Vec3;

// What one tick of a bullet in water allocates on the server, on a grid of paths: core's walk (LiquidPath.trace) and
// 26.2's whole trace (WaterPath.trace: the walk and its turning into the game's types, a WaterEvents.Event per event).
// The difference is what the version's adapter costs; the numbers go to build/water-alloc.txt
class WaterPathAllocTest {
    static final Settings S = Settings.DEFAULT;
    static final double SURFACE = 9 + (float) (8.0 / 9.0);
    static final int WARM = 30_000, RUNS = 20_000;
    static volatile Object sink;

    // the adapter's bytes a tick at most: the Result 80 (its events are core's list), the stop's Vec3 40, the Skip with
    // 2 Vec3 112; a rise shows here. Before the events stayed core's (a46cd7a): 128, 392, 504, 392, 432 (an Event with
    // its 4 Vec3 and BlockPos 264 an event, the Result's own list 48)
    static final java.util.Map<String, Integer> ADAPTER_AT_MOST = java.util.Map.of("inside, no event", 80,
            "enter from the air", 80, "skip at 3 deg", 192, "exit upwards", 80, "stopped in water", 120);

    record Case(String name, Vec3 from, Vec3 to, WaterClass cls, double f) {
    }

    static List<Case> cases() {
        double a = Math.toRadians(3);
        Vec3 dir = new Vec3(Math.cos(a), -Math.sin(a), 0), hit = new Vec3(0.5, SURFACE, 0.5);
        return List.of(
                new Case("inside, no event", new Vec3(0.5, 5, 0.5), new Vec3(0.8, 5, 0.5), WaterClass.RIFLE, 1),
                new Case("enter from the air", new Vec3(0.5, SURFACE + 1, 0.5), new Vec3(0.5, SURFACE - 1, 0.5), WaterClass.RIFLE, 1),
                new Case("skip at 3 deg", hit.subtract(dir.scale(3)), hit.add(dir.scale(3)), WaterClass.RIFLE, 1),
                new Case("exit upwards", new Vec3(0.5, SURFACE - 1, 0.5), new Vec3(0.5, SURFACE + 3, 0.5), WaterClass.DART, 1),
                new Case("stopped in water", new Vec3(0.5, 8, 0.5), new Vec3(0.5, 2, 0.5), WaterClass.PISTOL, 0.16));
    }

    static long allocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    // bytes a call, after a warm-up; the result is kept, as WaterTick keeps it. The least of 5 rounds: the JIT's
    // escape analysis takes some allocations away in one round and not in another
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

    @Test
    void adapterCostPerTick() throws Exception {
        WaterPathTest.World w = new WaterPathTest.World().pool(-8, 8, 0, 9, -8, 8);
        List<String> lines = new ArrayList<>();
        lines.add("case\tevents\tcore B\t26.2 B\tadapter B\tpoints B");
        for (Case c : cases()) {
            Vec3d from = Vecs.of(c.from()), to = Vecs.of(c.to());
            var once = LiquidPath.trace(w, from, to, c.f(), c.cls(), 0, 1L, S, null);
            int events = once.events.size();
            String types = once.events.stream().map(h -> h.type().name()).toList().toString();
            double core = perCall(() -> LiquidPath.trace(w, from, to, c.f(), c.cls(), 0, 1L, S, null));
            double full = perCall(() -> WaterPath.trace(w, c.from(), c.to(), c.f(), c.cls(), 0, 1L, S, null));
            // the adapter alone: core's result turned into the game's types (Result, its events, stop, skip), and the
            // two points trace turns into core's
            double adapter = perCall(() -> new WaterPath.Result(c.from(), c.to(), once));
            double points = perCall(() -> new Vec3d[] {Vecs.of(c.from()), Vecs.of(c.to())}) - perCall(() -> new Vec3d[2]);
            lines.add(String.format(java.util.Locale.ROOT, "%s\t%d %s\t%.0f\t%.0f\t%.0f\t%.0f", c.name(), events, types, core, full,
                    adapter, points));
            assertTrue(adapter > 0 && Math.round(adapter) <= ADAPTER_AT_MOST.get(c.name()), c.name() + ": adapter " + adapter);
        }
        Files.createDirectories(Path.of("build"));
        Files.write(Path.of("build/water-alloc.txt"), lines);
        System.out.println(String.join("\n", lines));
    }
}
