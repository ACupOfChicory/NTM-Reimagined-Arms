package acup.gunfeel.gas;

import static acup.gunfeel.smoke.SmokeGrid.OX;
import static acup.gunfeel.smoke.SmokeGrid.OY;
import static acup.gunfeel.smoke.SmokeGrid.OZ;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

import org.junit.jupiter.api.Test;

import acup.gunfeel.LeastBytes;
import acup.gunfeel.host.GasGround;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeGrid;
import acup.gunfeel.smoke.SmokeKind;

// GasPoisonBase against the tick 26.2's GasPoison had before it (6fffc73), copied as it was: the same port calls in the
// same order with the same arguments and the same sums, until a cell turns, over clouds of core's own on a field (open
// air above the cloud's own y = OY), the clouds' cell (0, 0, 0) at the world's block (BX, BY, BZ): a floor off y 0, z below 0
class GasPoisonBaseTest {
    private static final SmokeGrid.Mask FIELD = (x, y, z) -> y < OY;
    static final int BX = 1000, BY = 64, BZ = -2000;
    // the world's blocks around the clouds' middle
    static final int MX = BX + OX, MZ = BZ + OZ;

    static final class Cloud extends SmokeCloud {
        Cloud(int id, SmokeKind kind, long seed, float scale, int up) {
            super(id, new SmokeGrid(kind, seed, 1F, 0.2F, scale, 0F, 0F), BX + OX, BY + OY + up, BZ + OZ, 0, 1F, 0.2F, scale);
        }
    }

    static final class Set extends SmokeCloudSet<Cloud> {
        Set() {
            super(c -> FIELD);
        }

        Cloud born(int id, SmokeKind kind, int steps) {
            return born(id, kind, steps, 1F);
        }

        Cloud born(int id, SmokeKind kind, int steps, float scale) {
            return born(id, kind, steps, scale, 7L * id, 0);
        }

        /** {@code up}: its floor that many blocks over the others'. */
        Cloud born(int id, SmokeKind kind, int steps, float scale, long seed, int up) {
            Cloud c = new Cloud(id, kind, seed, scale, up);
            c.grid.scan(masks.apply(c));
            c.grid.place();
            for (int i = 0; i < steps; i++) c.grid.step();
            insert(c, null);
            return c;
        }
    }

    // the ground: the clouds, water where wet says, paint answers from a list (true when it runs out); its world
    // answers the time (WorldView.gameTime) into the same log, and nothing else
    static final class Ground implements GasGround {
        long time;
        SmokeCloudSet<?> clouds;
        IntPredicate wetX = x -> false;
        final List<Boolean> paints = new ArrayList<>();
        final List<String> log;

        final WorldView world;

        Ground(List<String> log) {
            this.log = log;
            this.world = (WorldView) java.lang.reflect.Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class},
                    (proxy, m, args) -> {
                        if (!m.getName().equals("gameTime") || args != null) throw new UnsupportedOperationException(m.getName());
                        if (log != null) log.add("time " + time);
                        return time;
                    });
        }

        Ground next() {
            time += 20 * 12001;
            return this;
        }

        @Override public SmokeCloudSet<?> clouds(Object level) {
            if (log != null) log.add("clouds");
            return clouds;
        }

        @Override public boolean dry(Object level, int x, int y, int z) {
            if (log != null) log.add("dry " + x + " " + y + " " + z);
            return !wetX.test(x);
        }

        // the poisoned biome cells, "cell y", each y in biome cells: from 4 blocks under a painted floor to 12 over it
        // (26.2: GasPoison.BELOW, ABOVE). Asking for it is not logged: the old tick did not
        final java.util.Set<String> biome = new java.util.HashSet<>();

        @Override public boolean paint(Object level, long cell, int floorY) {
            boolean ok = paints.isEmpty() || paints.removeFirst();
            if (log != null) log.add("paint " + cell + " " + floorY + " " + ok);
            if (ok) for (int q = floorY - 4 >> 2; q <= floorY + 12 >> 2; q++) biome.add(cell + " " + q);
            return ok;
        }

        @Override public boolean poisoned(Object level, long cell, int floorY) {
            return !biome.isEmpty() && biome.contains(cell + " " + (floorY >> 2));
        }

        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) { throw new UnsupportedOperationException(); }
        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) { throw new UnsupportedOperationException(); }
    }

    // ---- 26.2's GasPoison.tick and sumAt at 6fffc73, copied as they were; the level's reads go to the same ground
    // (level.getGameTime: the world's gameTime; SmokeClouds.get: clouds; getFluidState(new BlockPos).isEmpty: dry; QuartPos.fromBlock
    // is >> 2, javap of 26.2's class; paint(level, Map.of(k, d)): paint of its one entry)
    static final class Old {
        static final class Dose {
            float sum;
            long at;
            int floorY;
            boolean done;
        }

        final Map<Object, Map<Long, Dose>> LEVELS = new java.util.WeakHashMap<>();

        void tick(Object level, Ground ground) {
            if (ground.world.gameTime() % GasPoisonBase.EVERY != 0 || !GasPoisonBase.enabled()) return;
            SmokeCloudSet<?> all = ground.clouds(level);
            Map<Long, Dose> doses = LEVELS.get(level);
            if (all != null && !all.isEmpty()) {
                long now = ground.world.gameTime();
                Map<Long, Dose> turned = null;
                for (SmokeCloud c : all.clouds()) {
                    GasKind g = GasKind.of(c.kind());
                    if (g == null) continue;
                    float w = GasSoil.weight(g);
                    for (int i : c.grid.floorCells(GasPoisonBase.LEAST)) {
                        int x = c.baseX() + i % SmokeGrid.SX, z = c.baseZ() + i / SmokeGrid.SX % SmokeGrid.SZ, y = c.baseY() + i / (SmokeGrid.SX * SmokeGrid.SZ);
                        if (!ground.dry(level, x, y - 1, z)) continue;
                        if (doses == null) LEVELS.put(level, doses = new HashMap<>());
                        long k = GasSoil.key(x >> 2, z >> 2);
                        Dose d = doses.computeIfAbsent(k, q -> new Dose());
                        add(d, Math.min(1F, c.grid.density(i)) * w * GasPoisonBase.EVERY / 16F, now);
                        d.floorY = y;
                        if (!d.done && d.sum >= GasPoisonBase.THRESHOLD) {
                            d.done = true;
                            if (turned == null) turned = new HashMap<>();
                            turned.put(k, d);
                        }
                    }
                }
                if (turned != null) for (Map.Entry<Long, Dose> e : turned.entrySet()) if (!paint(level, ground, Map.of(e.getKey(), e.getValue()))) e.getValue().done = false;
            }
            if (doses != null && ground.world.gameTime() % 1200 == 0) {
                long now = ground.world.gameTime();
                doses.values().removeIf(d -> !d.done && GasSoil.decayed(d.sum, now - d.at) < 1F);
                if (doses.isEmpty()) LEVELS.remove(level);
            }
        }

        private static boolean paint(Object level, Ground ground, Map<Long, Dose> turned) {
            boolean any = false;
            for (Map.Entry<Long, Dose> e : turned.entrySet()) any = ground.paint(level, e.getKey(), e.getValue().floorY);
            return any;
        }

        private static void add(Dose d, float amount, long now) {
            d.sum = GasSoil.decayed(d.sum, now - d.at) + amount;
            d.at = now;
        }

        float sumAt(Object level, Ground ground, int x, int z) {
            Map<Long, Dose> doses = LEVELS.get(level);
            Dose d = doses == null ? null : doses.get(GasSoil.key(x >> 2, z >> 2));
            return d == null ? 0F : GasSoil.decayed(d.sum, ground.world.gameTime() - d.at);
        }
    }

    // a field under a mustard and a chlorine cloud, an acid one thick enough to be over 1 on the floor (one cloud of
    // smoke that is not a gas, skipped), a strip of water
    static Set field() {
        Set all = new Set();
        all.born(1, GasKind.MUSTARD.smoke(), 40);
        all.born(2, GasKind.CHLORINE.smoke(), 60);
        all.born(3, SmokeKind.SMOKE, 20);
        Cloud thick = all.born(4, GasKind.ACID.smoke(), 10, 12F);
        boolean over = false;
        for (int i : thick.grid.floorCells(GasPoisonBase.LEAST)) over |= thick.grid.density(i) > 1F;
        assertTrue(over, "a floor cell over 1");
        return all;
    }

    // (since: a cell that turned holds no sum, the old one kept it and its mark for good)
    static void sameSums(Old old, Object la, Ground a, Object lb, Ground b, String when) {
        for (int x = MX - 40; x <= MX + 40; x++)
            for (int z = MZ - 40; z <= MZ + 40; z++) {
                Old.Dose d = old.LEVELS.containsKey(la) ? old.LEVELS.get(la).get(GasSoil.key(x >> 2, z >> 2)) : null;
                float was = d != null && d.done ? 0F : old.sumAt(la, a, x, z);
                assertEquals(Float.floatToRawIntBits(was), Float.floatToRawIntBits(GasPoisonBase.sumAt(lb, x, z, b.world)), when + ": sum at " + x + "," + z);
            }
    }

    // the calls less the reads of the clock: a level whose last sum is gone reads it once less, and the old tick kept a
    // turned cell's sum for good
    static List<String> calls(List<String> log) {
        return log.stream().filter(s -> !s.startsWith("time ")).toList();
    }

    @Test
    void theSameCallsAndSumsAsTheOldTick() {
        List<String> was = new ArrayList<>(), now = new ArrayList<>();
        Ground a = new Ground(was), b = new Ground(now);
        Set all = field();
        a.clouds = b.clouds = all;
        a.wetX = b.wetX = x -> x == MX + 1;
        // the first paint fails (the chunk not there yet), each one after it goes
        a.paints.add(false);
        b.paints.add(false);
        Old old = new Old();
        Object la = new Object(), lb = new Object();
        // every tick for twenty minutes (sums, off ticks, cleanups every 1200; the cells turn past 5000), then the gas
        // gone and the faded sums dropped an hour on
        for (long t = 0; t <= 24000; t++) {
            a.time = b.time = t;
            old.tick(la, a);
            GasPoisonBase.tick(lb, b.world, b);
        }
        assertTrue(was.stream().anyMatch(s -> s.startsWith("paint") && s.endsWith("false")), "a paint failed");
        assertTrue(was.stream().filter(s -> s.startsWith("paint")).count() > 2, "cells turned");
        assertTrue(was.stream().anyMatch(s -> s.startsWith("dry " + (MX + 1))), "the water strip was asked");
        assertEquals(calls(was), calls(now));
        sameSums(old, la, a, lb, b, "under the gas");
        // the gas gone: a cleanup every minute for thirty half lives, the faded sums dropped one by one and the turned
        // ones kept (theirs faded far under 1 too)
        a.clouds = b.clouds = null;
        int keptAtEnd = 0;
        for (long t = 25200; t <= 25200 + 30L * GasPoisonBase.HALF_LIFE; t += 1200) {
            a.time = b.time = t;
            old.tick(la, a);
            GasPoisonBase.tick(lb, b.world, b);
            if (t % 12000 == 0 || t < 60000) sameSums(old, la, a, lb, b, "t " + t);
        }
        assertEquals(calls(was), calls(now));
        for (int x = MX - 40; x <= MX + 40; x++) for (int z = MZ - 40; z <= MZ + 40; z++) if (old.sumAt(la, a, x, z) > 0F) keptAtEnd++;
        assertTrue(keptAtEnd > 0, "the old one kept the turned cells");
        GasPoisonBase.forget(lb);
        assertEquals(0F, GasPoisonBase.sumAt(lb, MX, MZ, b.world));
    }

    // ---- the ground's height

    /** Mustard lying still {@code up} blocks over the field's floor, the same at any height. */
    private static Set mustardAt(int... up) {
        Set all = new Set();
        for (int i = 0; i < 4 * up.length; i++) all.born(i + 1, GasKind.MUSTARD.smoke(), 40, 1F, 7L, up[i / 4]);
        return all;
    }

    /** Each cell painted over the next {@code sums} sums, "cell floor", and at which of them. */
    private static Map<String, Integer> painted(Object level, Ground g, int sums) {
        Map<String, Integer> out = new java.util.LinkedHashMap<>();
        for (int i = 1; i <= sums; i++) {
            int from = g.log.size();
            g.time += GasPoisonBase.EVERY;
            GasPoisonBase.tick(level, g.world, g);
            for (String s : g.log.subList(from, g.log.size())) {
                if (!s.startsWith("paint ")) continue;
                assertNull(out.put(s.split(" ")[1] + " " + s.split(" ")[2], i), "painted twice: " + s);
            }
        }
        return out;
    }

    /** The first cell of these, "cell floor". */
    private static String first(Map<String, Integer> painted) {
        assertFalse(painted.isEmpty(), "nothing turned");
        return painted.keySet().iterator().next();
    }

    private static String higher(String cell, int up) {
        String[] p = cell.split(" ");
        return p[0] + " " + (Integer.parseInt(p[1]) + up);
    }

    @Test
    void aFloorOverPoisonedGroundTurnsAsFreshGroundDoes() {
        Ground g = new Ground(new ArrayList<>());
        Object level = new Object();
        g.clouds = mustardAt(0);
        Map<String, Integer> low = painted(level, g, 600);
        g.clouds = mustardAt(24);
        Map<String, Integer> high = painted(level, g, 600);
        String cell = first(low);
        assertEquals(low.get(cell), high.get(higher(cell, 24)), "as long as the ground under it took");
        // back on the first floor: poisoned, nothing more to turn
        g.clouds = mustardAt(0);
        assertNull(painted(level, g, 600).get(cell));
        GasPoisonBase.forget(level);
    }

    @Test
    void gasOnTwoFloorsTurnsBoth() {
        Ground g = new Ground(new ArrayList<>());
        Object level = new Object();
        g.clouds = mustardAt(0, 24);
        Map<String, Integer> both = painted(level, g, 1200);
        String cell = first(both);
        assertTrue(both.containsKey(higher(cell, 24)) || both.containsKey(higher(cell, -24)), "the other floor of " + cell + ": " + both.keySet());
        GasPoisonBase.forget(level);
    }

    @Test
    void groundWhoseBiomeWasPutBackTurnsAgain() {
        Ground g = new Ground(new ArrayList<>());
        Object level = new Object();
        g.clouds = mustardAt(0);
        Map<String, Integer> once = painted(level, g, 600);
        // /fillbiome
        g.biome.clear();
        Map<String, Integer> again = painted(level, g, 600);
        String cell = first(once);
        assertEquals(once.get(cell), again.get(cell));
        GasPoisonBase.forget(level);
    }

    @Test
    void offTheSumTickItReadsTheTimeOnly() {
        List<String> log = new ArrayList<>();
        Ground g = new Ground(log);
        g.clouds = field();
        g.time = 21;
        GasPoisonBase.tick(new Object(), g.world, g);
        assertEquals(List.of("time 21"), log);
    }

    @Test
    void waterSoaksNothing() {
        Ground g = new Ground(null);
        g.clouds = field();
        g.wetX = x -> true;
        Object level = new Object();
        GasPoisonBase.tick(level, g.world, g);
        for (int x = MX - 40; x <= MX + 40; x++) for (int z = MZ - 40; z <= MZ + 40; z++) assertEquals(0F, GasPoisonBase.sumAt(level, x, z, g.world));
    }

    @Test
    void aCellThatCouldNotBePaintedIsTriedAgainOnceAndNotAfter() {
        List<String> log = new ArrayList<>();
        Ground g = new Ground(log);
        Set all = new Set();
        all.born(1, GasKind.MUSTARD.smoke(), 40);
        g.clouds = all;
        g.paints.add(false);
        Object level = new Object();
        long first = -1;
        for (long t = 0; t <= 24000; t += 20) {
            g.time = t;
            GasPoisonBase.tick(level, g.world, g);
            if (first < 0 && log.stream().anyMatch(s -> s.startsWith("paint"))) first = t;
        }
        assertTrue(first > 0, "turned");
        Map<String, List<Boolean>> byCell = new HashMap<>();
        for (String s : log) if (s.startsWith("paint")) {
            String[] p = s.split(" ");
            byCell.computeIfAbsent(p[1], k -> new ArrayList<>()).add(Boolean.parseBoolean(p[3]));
        }
        int retried = 0;
        for (List<Boolean> v : byCell.values()) {
            assertTrue(v.getLast(), "painted in the end");
            assertEquals(1, v.stream().filter(x -> x).count(), "painted once");
            if (v.size() == 2) retried++;
            else assertEquals(1, v.size());
        }
        assertEquals(1, retried, "the failed one again, the next sum");
    }

    // a level whose sums all faded is let go: after it the sum ticks read the time and the clouds only, as before
    @Test
    void aLevelWhoseSumsFadedIsForgotten() {
        List<String> was = new ArrayList<>(), now = new ArrayList<>();
        Ground a = new Ground(was), b = new Ground(now);
        Set all = new Set();
        all.born(1, GasKind.PHOSGENE.smoke(), 40);
        a.clouds = b.clouds = all;
        Old old = new Old();
        Object la = new Object(), lb = new Object();
        for (long t = 0; t <= 200; t += 20) {
            a.time = b.time = t;
            old.tick(la, a);
            GasPoisonBase.tick(lb, b.world, b);
        }
        a.clouds = b.clouds = null;
        for (long t = 1200; t <= 20L * GasPoisonBase.HALF_LIFE; t += 20) {
            a.time = b.time = t;
            old.tick(la, a);
            GasPoisonBase.tick(lb, b.world, b);
        }
        assertEquals(was, now);
        assertNull(old.LEVELS.get(la), "the old one let it go");
        assertEquals(List.of("time " + b.time, "clouds"), now.subList(now.size() - 2, now.size()));
        assertEquals(List.of("time " + (b.time - 20), "clouds"), now.subList(now.size() - 4, now.size() - 2), "the tick before it read the same");
    }

    @Test
    void theMissingPortThrowsForEachMethod() throws Exception {
        for (Method m : GasGround.class.getDeclaredMethods()) {
            if (m.isSynthetic() || java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
            Object[] args = new Object[m.getParameterCount()];
            Class<?>[] types = m.getParameterTypes();
            for (int i = 0; i < args.length; i++) args[i] = types[i] == int.class ? 0 : types[i] == long.class ? 0L : types[i] == double.class ? 0D : types[i] == float.class ? 0F
                    : types[i] == boolean.class ? false : types[i] == SmokeKind.class ? SmokeKind.SMOKE : new Object();
            var e = assertThrows(java.lang.reflect.InvocationTargetException.class, () -> m.invoke(GasGround.MISSING, args), m.getName());
            assertInstanceOf(UnsupportedOperationException.class, e.getCause(), m.getName());
        }
    }

    // ---- what one tick allocates with the JIT, for GasStirBaseTest

    static long allocated() {
        return ((com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean()).getCurrentThreadAllocatedBytes();
    }

    static double allocatedPerTick(Runnable tick) {
        long before = allocated();
        for (int i = 0; i < 2000; i++) tick.run();
        return (allocated() - before) / 2000.0;
    }

    /** the least bytes a tick, after a warm-up (no object at all) */
    static double perTick(Runnable tick) {
        for (int i = 0; i < 2000; i++) tick.run();
        double least = Double.MAX_VALUE;
        for (int round = 0; round < 5; round++) least = Math.min(least, allocatedPerTick(tick));
        return least;
    }

    // ---- allocations of a sum tick with the doses in place and nothing turning: no more than the old tick's

    // Counted in a JVM of its own, interpreted (LeastBytes): the JIT drops an object of a tick or keeps it, and stays
    // with that for the whole run, so with it the least of ten rounds still gave the same code 32 or 72 bytes a tick more
    @Test
    void aSumTickAllocatesNoMoreThanBefore() throws Exception {
        LeastBytes.noMore(Alloc.class, TICKS + " sum ticks");
    }

    // whole turns of the cleanup, which comes every 60th sum: the rounds are alike
    static final int TICKS = 600;

    static final class Alloc {
        public static void main(String[] args) throws Exception {
            Set all = new Set();
            all.born(1, GasKind.PHOSGENE.smoke(), 40);
            Ground a = new Ground(null), b = new Ground(null);
            a.clouds = b.clouds = all;
            // sums twenty half lives apart, so no cell reaches the threshold (each starts over)
            a.time = b.time = 0;
            Old old = new Old();
            Object la = new Object(), lb = new Object();
            var bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
            LeastBytes.count(() -> {
                long start = bean.getCurrentThreadAllocatedBytes();
                for (int i = 0; i < TICKS; i++) old.tick(la, a.next());
                long was = bean.getCurrentThreadAllocatedBytes() - start;
                start = bean.getCurrentThreadAllocatedBytes();
                for (int i = 0; i < TICKS; i++) GasPoisonBase.tick(lb, b.next().world, b);
                long now = bean.getCurrentThreadAllocatedBytes() - start;
                if (was == 0 || now == 0) throw new IllegalStateException("no sums: " + was + ", " + now);
                Map<Long, Old.Dose> doses = old.LEVELS.get(la);
                if (doses != null && doses.values().stream().anyMatch(d -> d.done)) throw new IllegalStateException("a cell turned");
                return new long[][] {{was}, {now}};
            });
        }
    }
}
