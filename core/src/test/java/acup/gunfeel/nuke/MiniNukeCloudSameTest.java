package acup.gunfeel.nuke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import acup.gunfeel.ReaimTimes;
import acup.gunfeel.ServerSettings;

// P10d: 26.2's MiniNukeCloud before (Old) and after (Now, over core's MiniNukeCloudBase marks and palettes) word for
// word, but for on, takes, spawn and passing (the same text both sides), on stand-ins of the game's level, NTM's cloud,
// its palettes and the waste's pass. Hints, muke packets and wastes at times and distances right at HINT_RANGE,
// MERGE_RANGE and MERGE_TICKS (below, at, above), over several levels; after each call the result, the log (the time
// read, the ticking check, the cloud spawned, the waste's pass) and wastePasses the same. The palettes bit for bit.
@SuppressWarnings({"unused", "all"})
class MiniNukeCloudSameTest {
    // ---- the game's stand-ins

    static final List<String> LOG = new ArrayList<>();

    static class Level {
        final int id;
        long time;

        Level(int id) {
            this.id = id;
        }
    }

    static final class ServerLevel extends Level {
        boolean ticking = true;

        ServerLevel(int id) {
            super(id);
        }

        long getGameTime() {
            LOG.add("time " + id);
            return time;
        }

        int getMinY() {
            return -64;
        }

        boolean isPositionEntityTicking(BlockPos p) {
            LOG.add("ticking " + id + " " + p);
            return ticking;
        }

        void addFreshEntity(EntityNukeTorex t) {
            LOG.add("add " + id + " " + t);
        }
    }

    record BlockPos(int x, int y, int z) {
        static BlockPos containing(double x, double y, double z) {
            return new BlockPos((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
        }
    }

    static final class ModEntities {
        static final java.util.function.Supplier<Object> NUKE_TOREX = () -> "torex";
    }

    interface Palette {
        void color(EntityNukeTorex.Cloudlet c, double col);
    }

    static final class EntityNukeTorex {
        static final List<Palette> PALETTES = new ArrayList<>();
        static boolean taken;

        static final class Cloudlet {
            double colorR, colorG, colorB;
            int cloudletLife;
        }

        static void registerPalette(byte type, Palette p) {
            if (taken) throw new IllegalStateException("type " + type);
            PALETTES.add(p);
        }

        float scale = Float.NaN;
        byte type = -1;
        double x, y, z;

        EntityNukeTorex(Object kind, ServerLevel level) {
            assertEquals("torex", kind);
        }

        void setScale(float s) {
            scale = s;
        }

        void setTorexType(byte t) {
            type = t;
        }

        byte getTorexType() {
            return type;
        }

        void setPos(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public String toString() {
            return Float.floatToRawIntBits(scale) + " " + type + " " + Double.doubleToRawLongBits(x) + " " + Double.doubleToRawLongBits(y) + " " + Double.doubleToRawLongBits(z);
        }
    }

    static final class ExplosionVNT {
        final String at;

        ExplosionVNT(ServerLevel level, double x, double y, double z, float radius) {
            at = level.id + " " + Double.doubleToRawLongBits(x) + " " + Double.doubleToRawLongBits(y) + " " + Double.doubleToRawLongBits(z) + " " + Float.floatToRawIntBits(radius);
        }

        void explode() {
            LOG.add("explode " + at);
        }
    }

    static final class MiniWasteMutator {
        static boolean hintsToo;

        static ExplosionVNT apply(ExplosionVNT v, double inner, double outer) {
            LOG.add("waste " + v.at + " " + Double.doubleToRawLongBits(inner) + " " + Double.doubleToRawLongBits(outer));
            return v;
        }
    }

    static final class DebugLog {
        static final Logger LOGGER = new Logger();

        static final class Logger {
            void warn(String s, Object... a) {
                LOG.add("warn " + java.util.Arrays.toString(a));
            }
        }
    }

    // ---- the server's settings: as a server's sent ones (ReaimTimes reads them)

    static void waste(boolean on) {
        Map<String, String> v = new TreeMap<>();
        v.put("miniNukeWaste", String.valueOf(on));
        ServerSettings.useRemote(new ServerSettings.Snapshot("", v, Map.of(), ""));
    }

    @AfterEach
    void plain() {
        ServerSettings.useRemote(null);
        EntityNukeTorex.taken = false;
        EntityNukeTorex.PALETTES.clear();
    }

    // ---- the classes

    static final class Old extends MiniNukeCloudBase {
        // the level held weakly: a world left to the menu is not kept by its last blast
        private record Mark(java.lang.ref.WeakReference<Object> ref, double x, double y, double z, float size, long time) {
            Mark(Object level, double x, double y, double z, float size, long time) {
                this(new java.lang.ref.WeakReference<>(level), x, y, z, size, time);
            }

            boolean in(Object level) {
                return ref.get() == level;
            }
        }

        private static Mark hint, lastTiny;

        private Old() {
        }

        // a blast's radius at a point, for the muke NTM may send there this tick (server thread only)
        public static void hint(Level level, double x, double y, double z, float size) {
            if (level instanceof ServerLevel server) mark(server, x, y, z, size, server.getGameTime());
        }

        static void mark(Object level, double x, double y, double z, float size, long time) {
            if (size > 0F) hint = new Mark(level, x, y, z, size, time);
        }

        static float sizeAt(Object level, double x, double y, double z, long time) {
            Mark h = hint;
            if (h == null || !h.in(level) || h.time != time) return DEFAULT_SIZE;
            double dx = h.x - x, dy = h.y - y, dz = h.z - z;
            return dx * dx + dy * dy + dz * dz <= HINT_RANGE * HINT_RANGE ? h.size : DEFAULT_SIZE;
        }

        // a tiny blast of a volley whose cloud is already there: true, and nothing to spawn
        static boolean joinsVolley(Object level, double x, double y, double z, long time) {
            Mark t = lastTiny;
            if (t != null && t.in(level) && time - t.time <= MERGE_TICKS && time >= t.time) {
                double dx = t.x - x, dz = t.z - z;
                if (dx * dx + dz * dz <= MERGE_RANGE * MERGE_RANGE) return true;
            }
            lastTiny = new Mark(level, x, y, z, TINY_VOLLEY_SIZE, time);
            return false;
        }

        // NTM's muke packet (MixinMiniNukeSend): the cloud instead, sized by the blast that sent it. False: the blast is
        // where the cloud would not be seen (cloudSeen), NTM's packet goes out as it is
        public static boolean fromMuke(ServerLevel level, double x, double y, double z, boolean tiny, boolean balefire) {
            if (!cloudSeen(level, x, z)) return false;
            long time = level.getGameTime();
            if (tiny) {
                if (!joinsVolley(level, x, y, z, time)) cloud(level, x, y, z, TINY_VOLLEY_SIZE, balefire);
            } else {
                cloud(level, x, y, z, sizeAt(level, x, y, z, time), balefire);
            }
            return true;
        }

        // NTM's cloud is an entity: past the players' simulation distance its chunk does not tick, the cloud is never sent
        // and nothing would be seen (NTM's bombs alike), where NTM's muke packet reaches 250 blocks. There the muke stays.
        static boolean cloudSeen(ServerLevel level, double x, double z) {
            return level.isPositionEntityTicking(BlockPos.containing(x, level.getMinY() + 1, z));
        }

        private static void cloud(ServerLevel level, double x, double y, double z, float size, boolean balefire) {
            EntityNukeTorex torex = new EntityNukeTorex(ModEntities.NUKE_TOREX.get(), level);
            torex.setScale(scale(size));
            torex.setTorexType(balefire ? MINI_BALE : MINI);
            torex.setPos(x, y, z);
            level.addFreshEntity(torex);
        }

        public static boolean mini(EntityNukeTorex torex) {
            byte type = torex.getTorexType();
            return type == MINI || type == MINI_BALE;
        }
        public static int wastePasses;

        private static Mark lastWaste;

        // a blast of this radius's ground laid waste (MiniWasteMutator, one more pass of NTM's rays, no harm and no sound):
        // whole out to WASTE_WHOLE times it, dying away in patches to wasteRadius
        public static void lay(ServerLevel level, double x, double y, double z, float size) {
            // (the pass is an ExplosionVNT too: the blast's radius it would leave for the cloud's size kept as it was)
            Mark kept = hint;
            try {
                MiniWasteMutator.apply(new ExplosionVNT(level, x, y, z, wasteRadius(size)), size * WASTE_WHOLE, wasteRadius(size)).explode();
            } finally {
                hint = kept;
            }
            wastePasses++;
        }

        // NTM's muke packet (MixinMiniNukeSend, before the blast or after it): the ground round the blast laid waste as a
        // nuke's is (MiniWasteMutator: grass, leaves and plants dead or gone, uranium ore to schrabidium; logs, planks,
        // doors and coal left), out to wasteRadius of the blast that sent it; a Tiny Tot volley once. One more pass of NTM's
        // rays, no harm and no sound. Server key miniNukeWaste (true)
        public static void waste(ServerLevel level, double x, double y, double z, boolean tiny) {
            if (!ReaimTimes.flag("miniNukeWaste", true)) return;
            long time = level.getGameTime();
            if (tiny) {
                Mark t = lastWaste;
                if (t != null && t.in(level) && time - t.time <= MERGE_TICKS && time >= t.time) {
                    double dx = t.x - x, dz = t.z - z;
                    if (dx * dx + dz * dz <= MERGE_RANGE * MERGE_RANGE) return;
                }
                lastWaste = new Mark(level, x, y, z, TINY_VOLLEY_SIZE, time);
            }
            float size = tiny ? TINY_VOLLEY_SIZE : sizeAt(level, x, y, z, time);
            lay(level, x, y, z, size);
        }

        // a puff of the ring's (the stand): its short life
        public static boolean ringPuff(EntityNukeTorex.Cloudlet c) {
            return c.cloudletLife == SHOCK_LIFE;
        }

        // client: the colours of NTM's types 0 and 1 (EntityNukeTorex.Cloudlet.updateColor) under the mod's two types
        public static void registerPalettes() {
            try {
                EntityNukeTorex.registerPalette(MINI, (c, col) -> {
                    c.colorR = 0.1 + 2.4 * col;
                    c.colorG = 0.075 + 1.225 * col;
                    c.colorB = 0.05 + 0.35 * col;
                });
                EntityNukeTorex.registerPalette(MINI_BALE, (c, col) -> {
                    c.colorR = 0.1 + 0.9 * col;
                    c.colorG = 0.1 + 1.9 * col;
                    c.colorB = 0.1 + 0.4 * col;
                });
            } catch (IllegalStateException e) {
                DebugLog.LOGGER.warn("Small nuclear clouds keep NTM's colours: torex type {} or {} is taken ({})", MINI,
                        MINI_BALE, e.getMessage());
            }
        }
    }

    static final class Now extends MiniNukeCloudBase {
        private Now() {
        }

        // a blast's radius at a point, for the muke NTM may send there this tick (server thread only)
        public static void hint(Level level, double x, double y, double z, float size) {
            if (level instanceof ServerLevel server) mark(server, x, y, z, size, server.getGameTime());
        }

        // NTM's muke packet (MixinMiniNukeSend): the cloud instead, sized by the blast that sent it. False: the blast is
        // where the cloud would not be seen (cloudSeen), NTM's packet goes out as it is
        public static boolean fromMuke(ServerLevel level, double x, double y, double z, boolean tiny, boolean balefire) {
            if (!cloudSeen(level, x, z)) return false;
            long time = level.getGameTime();
            if (tiny) {
                if (!joinsVolley(level, x, y, z, time)) cloud(level, x, y, z, TINY_VOLLEY_SIZE, balefire);
            } else {
                cloud(level, x, y, z, sizeAt(level, x, y, z, time), balefire);
            }
            return true;
        }

        // NTM's cloud is an entity: past the players' simulation distance its chunk does not tick, the cloud is never sent
        // and nothing would be seen (NTM's bombs alike), where NTM's muke packet reaches 250 blocks. There the muke stays.
        static boolean cloudSeen(ServerLevel level, double x, double z) {
            return level.isPositionEntityTicking(BlockPos.containing(x, level.getMinY() + 1, z));
        }

        private static void cloud(ServerLevel level, double x, double y, double z, float size, boolean balefire) {
            EntityNukeTorex torex = new EntityNukeTorex(ModEntities.NUKE_TOREX.get(), level);
            torex.setScale(scale(size));
            torex.setTorexType(balefire ? MINI_BALE : MINI);
            torex.setPos(x, y, z);
            level.addFreshEntity(torex);
        }

        public static boolean mini(EntityNukeTorex torex) {
            byte type = torex.getTorexType();
            return type == MINI || type == MINI_BALE;
        }
        public static int wastePasses;

        // a blast of this radius's ground laid waste (MiniWasteMutator, one more pass of NTM's rays, no harm and no sound):
        // whole out to WASTE_WHOLE times it, dying away in patches to wasteRadius
        public static void lay(ServerLevel level, double x, double y, double z, float size) {
            // (the pass is an ExplosionVNT too: the blast's radius it would leave for the cloud's size kept as it was)
            Mark kept = hint();
            try {
                MiniWasteMutator.apply(new ExplosionVNT(level, x, y, z, wasteRadius(size)), size * WASTE_WHOLE, wasteRadius(size)).explode();
            } finally {
                hint(kept);
            }
            wastePasses++;
        }

        // NTM's muke packet (MixinMiniNukeSend, before the blast or after it): the ground round the blast laid waste as a
        // nuke's is (MiniWasteMutator: grass, leaves and plants dead or gone, uranium ore to schrabidium; logs, planks,
        // doors and coal left), out to wasteRadius of the blast that sent it; a Tiny Tot volley once. One more pass of NTM's
        // rays, no harm and no sound. Server key miniNukeWaste (true)
        public static void waste(ServerLevel level, double x, double y, double z, boolean tiny) {
            if (!ReaimTimes.flag("miniNukeWaste", true)) return;
            long time = level.getGameTime();
            if (tiny && wasteJoins(level, x, y, z, time)) return;
            float size = tiny ? TINY_VOLLEY_SIZE : sizeAt(level, x, y, z, time);
            lay(level, x, y, z, size);
        }

        // a puff of the ring's (the stand): its short life
        public static boolean ringPuff(EntityNukeTorex.Cloudlet c) {
            return c.cloudletLife == SHOCK_LIFE;
        }

        // client: the colours of NTM's types 0 and 1 (EntityNukeTorex.Cloudlet.updateColor) under the mod's two types
        public static void registerPalettes() {
            try {
                EntityNukeTorex.registerPalette(MINI, (c, col) -> {
                    c.colorR = red(false, col);
                    c.colorG = green(false, col);
                    c.colorB = blue(false, col);
                });
                EntityNukeTorex.registerPalette(MINI_BALE, (c, col) -> {
                    c.colorR = red(true, col);
                    c.colorG = green(true, col);
                    c.colorB = blue(true, col);
                });
            } catch (IllegalStateException e) {
                DebugLog.LOGGER.warn("Small nuclear clouds keep NTM's colours: torex type {} or {} is taken ({})", MINI,
                        MINI_BALE, e.getMessage());
            }
        }
    }

    // ---- the run

    // offsets off the last spot: right at HINT_RANGE (2) and MERGE_RANGE (16), a hair under and over, along an axis
    // and on the diagonal
    static final double[] OFF = {0, 1, 2 - 1e-9, 2, 2 + 1e-9, 2 / Math.sqrt(2), 15.5, 16 - 1e-9, 16, 16 + 1e-9, 16 / Math.sqrt(2), 40};
    static final float[] SIZES = {-1F, 0F, 3F, 10F, 14.5F, 50F, 175F};

    final Map<String, Integer> seen = new TreeMap<>();
    ServerLevel lastTinyLevel, lastWasteLevel;
    long lastWasteTime;
    long lastTinyTime;

    void count(String what) {
        seen.merge(what, 1, Integer::sum);
    }

    @Test
    void blastsAsBefore() {
        Random r = new Random(10);
        ServerLevel[] levels = {new ServerLevel(1), new ServerLevel(2), new ServerLevel(3)};
        Level client = new Level(9);
        for (ServerLevel l : levels) l.time = 1000;
        double bx = 100, by = 64, bz = -40;
        for (int step = 0; step < 30000; step++) {
            ServerLevel level = levels[r.nextInt(r.nextInt(2) == 0 ? 3 : 1)];
            if (r.nextInt(10) == 0) bx = r.nextInt(400) - 200 + 0.5;
            double off = OFF[r.nextInt(OFF.length)];
            int dir = r.nextInt(5);
            double x = bx + (dir == 0 || dir == 3 ? off : dir == 2 ? -off : 0), z = bz + (dir == 1 || dir == 3 ? off : 0);
            double y = by + (r.nextInt(4) == 0 ? OFF[r.nextInt(6)] : r.nextInt(3) * 0.5);
            boolean tiny = r.nextInt(3) == 0, bale = r.nextBoolean();
            int what = r.nextInt(100);
            Object a, b;
            int la = LOG.size();
            String name;
            if (what < 30) {
                name = "hint";
                float size = SIZES[r.nextInt(SIZES.length)];
                Level at = r.nextInt(8) == 0 ? client : level;
                Old.hint(at, x, y, z, size);
                List<String> oa = new ArrayList<>(LOG.subList(la, LOG.size()));
                LOG.subList(la, LOG.size()).clear();
                Now.hint(at, x, y, z, size);
                assertEquals(oa, LOG.subList(la, LOG.size()), "step " + step + " hint");
                LOG.subList(la, LOG.size()).clear();
                a = b = null;
            } else if (what < 60) {
                name = "muke";
                level.ticking = r.nextInt(6) != 0;
                a = Old.fromMuke(level, x, y, z, tiny, bale);
                List<String> oa = new ArrayList<>(LOG.subList(la, LOG.size()));
                LOG.subList(la, LOG.size()).clear();
                b = Now.fromMuke(level, x, y, z, tiny, bale);
                assertEquals(oa, LOG.subList(la, LOG.size()), "step " + step + " muke");
                if (oa.stream().anyMatch(s -> s.startsWith("add"))) count(tiny ? "a volley's cloud" : "a cloud");
                else if ((Boolean) a && tiny) count("joined a volley");
                if (tiny && oa.stream().anyMatch(s -> s.startsWith("add")) && lastTinyLevel != null && lastTinyLevel != level && Math.abs(lastTinyTime - level.time) <= 2) count("a volley's cloud in another level");
                if (tiny && (Boolean) a) {
                    lastTinyLevel = level;
                    lastTinyTime = level.time;
                }
                if (oa.stream().anyMatch(s -> s.startsWith("add") && !s.contains(" " + Float.floatToRawIntBits(MiniNukeCloudBase.scale(10F)) + " "))) count("sized by a hint");
                LOG.subList(la, LOG.size()).clear();
            } else if (what < 80) {
                name = "waste";
                waste(r.nextInt(8) != 0);
                int pa = Old.wastePasses;
                Old.waste(level, x, y, z, tiny);
                List<String> oa = new ArrayList<>(LOG.subList(la, LOG.size()));
                LOG.subList(la, LOG.size()).clear();
                Now.waste(level, x, y, z, tiny);
                assertEquals(oa, LOG.subList(la, LOG.size()), "step " + step + " waste");
                if (tiny && Old.wastePasses == pa) count("a volley's waste joined");
                if (tiny && Old.wastePasses != pa && ReaimTimes.flag("miniNukeWaste", true)) {
                    if (lastWasteLevel != null && lastWasteLevel != level && level.time - lastWasteTime >= 0 && level.time - lastWasteTime <= 2) count("a volley's waste in another level");
                    lastWasteLevel = level;
                    lastWasteTime = level.time;
                }
                LOG.subList(la, LOG.size()).clear();
                a = Old.wastePasses;
                b = Now.wastePasses;
            } else if (what < 95) {
                name = "time";
                // all the levels at once (the server's tick), so that a blast in another level comes in the same ticks
                long dt = r.nextInt(4);
                for (ServerLevel l : levels) l.time += dt;
                a = b = null;
            } else {
                // a level whose time went back (a new world's): a volley's memory of the old time does not hold
                name = "back";
                level.time -= 1 + r.nextInt(3);
                count("time back");
                a = b = null;
            }
            assertEquals(a, b, "step " + step + " " + name);
            LOG.clear();
        }
        System.out.println("MiniNukeCloudSameTest: " + seen);
        for (String k : new String[] {"a cloud", "a volley's cloud", "joined a volley", "sized by a hint", "a volley's waste joined", "time back"})
            assertTrue(seen.getOrDefault(k, 0) > 50, k + " " + seen);
        // two levels' blasts within a volley's ticks of each other: rare by nature, a few are enough to tell the levels
        assertTrue(seen.getOrDefault("a volley's cloud in another level", 0) >= 10, seen.toString());
    }

    // a volley's mark is its level's: a small blast at the same spot and tick in another level is a cloud and a waste
    // of its own (and back in the first level it joins again), on both sides
    @Test
    void levelsApart() {
        waste(true);
        ServerLevel a = new ServerLevel(4), b = new ServerLevel(5);
        a.time = b.time = 500;
        ServerLevel[] order = {a, b, a, b, b, a};
        for (int i = 0; i < order.length; i++) {
            ServerLevel l = order[i];
            boolean o = Old.fromMuke(l, 10.5, 64, 10.5, true, false);
            List<String> oa = new ArrayList<>(LOG);
            LOG.clear();
            boolean n = Now.fromMuke(l, 10.5, 64, 10.5, true, false);
            assertEquals(o, n, "muke " + i);
            assertEquals(oa, LOG, "muke " + i);
            LOG.clear();
            Old.waste(l, 10.5, 64, 10.5, true);
            oa = new ArrayList<>(LOG);
            LOG.clear();
            Now.waste(l, 10.5, 64, 10.5, true);
            assertEquals(oa, LOG, "waste " + i);
            assertEquals(Old.wastePasses, Now.wastePasses, "waste " + i);
            LOG.clear();
        }
    }

    // a level marked by a hint, a volley and a waste on both sides is still let go (the marks hold it weakly)
    @Test
    void levelsLetGo() throws Exception {
        ServerLevel l = new ServerLevel(7);
        waste(true);
        Old.hint(l, 0, 64, 0, 20F);
        Now.hint(l, 0, 64, 0, 20F);
        Old.fromMuke(l, 0, 64, 0, true, false);
        Now.fromMuke(l, 0, 64, 0, true, false);
        Old.waste(l, 0, 64, 0, true);
        Now.waste(l, 0, 64, 0, true);
        java.lang.ref.WeakReference<Object> probe = new java.lang.ref.WeakReference<>(l);
        l = null;
        for (int i = 0; i < 50 && probe.get() != null; i++) {
            System.gc();
            Thread.sleep(10);
        }
        assertNull(probe.get());
        LOG.clear();
    }

    // the palettes bit for bit: col from 0 to past 1 and below 0, and NTM's heats a small cloud's puffs are coloured
    // by at its first tick and its last (MiniNukeCloudBase.heat at age 0 and at maxAge)
    @Test
    void palettesAsBefore() {
        Old.registerPalettes();
        Now.registerPalettes();
        assertEquals(4, EntityNukeTorex.PALETTES.size());
        List<Double> cols = new ArrayList<>(List.of(0.0, -0.0, 1.0, 0.5, -1e-9, 1e-300, 2.5, 100.0, Double.MIN_VALUE, Double.MAX_VALUE, Double.NaN));
        for (double scale : new double[] {0.01, 0.1, 0.142, 0.5, 1, 1.75, 5}) {
            for (int max : new int[] {1, 40, 600}) {
                cols.add(MiniNukeCloudBase.heat(scale, 0, max));
                cols.add(MiniNukeCloudBase.heat(scale, max, max));
                cols.add(MiniNukeCloudBase.heat(scale, max / 2, max));
            }
        }
        Random r = new Random(4);
        for (int i = 0; i < 2000; i++) cols.add(r.nextDouble() * 1.2 - 0.1);
        for (int k = 0; k < 2; k++) {
            for (double col : cols) {
                EntityNukeTorex.Cloudlet o = new EntityNukeTorex.Cloudlet(), n = new EntityNukeTorex.Cloudlet();
                EntityNukeTorex.PALETTES.get(k).color(o, col);
                EntityNukeTorex.PALETTES.get(2 + k).color(n, col);
                assertEquals(Double.doubleToRawLongBits(o.colorR), Double.doubleToRawLongBits(n.colorR), k + " r " + col);
                assertEquals(Double.doubleToRawLongBits(o.colorG), Double.doubleToRawLongBits(n.colorG), k + " g " + col);
                assertEquals(Double.doubleToRawLongBits(o.colorB), Double.doubleToRawLongBits(n.colorB), k + " b " + col);
            }
        }
        // a type taken: NTM's colours kept, the same warning
        EntityNukeTorex.taken = true;
        Old.registerPalettes();
        List<String> oa = new ArrayList<>(LOG);
        LOG.clear();
        Now.registerPalettes();
        assertEquals(oa, LOG);
        LOG.clear();
    }

    // bytes interpreted by call over the same run on each side (hint, muke, waste, a palette's colour; the stand-ins'
    // logs alike on both): new nowhere more
    @Test
    void allocatesNoMore() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        Process pr = new ProcessBuilder(java, "-Xint", "-cp", System.getProperty("java.class.path"), Alloc.class.getName())
                .redirectErrorStream(true).start();
        String out = new String(pr.getInputStream().readAllBytes());
        assertEquals(0, pr.waitFor(), out);
        String[] line = out.trim().split("\\n");
        String[] old = line[line.length - 2].split(" "), now = line[line.length - 1].split(" ");
        System.out.println("MiniNukeCloudSameTest: bytes interpreted (hint, muke, waste, colour): old " + String.join(" ", old) + ", new " + String.join(" ", now));
        for (int i = 0; i < old.length; i++) assertTrue(Long.parseLong(now[i]) <= Long.parseLong(old[i]), "stage " + i + ": " + old[i] + " -> " + now[i]);
    }

    static final class Alloc {
        public static void main(String[] args) {
            waste(true);
            Old.registerPalettes();
            Now.registerPalettes();
            run(true);
            run(false);
            System.out.println(run(true));
            System.out.println(run(false));
        }

        static String run(boolean old) {
            var bean = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
            long tid = Thread.currentThread().getId();
            Random r = new Random(5);
            ServerLevel[] levels = {new ServerLevel(1), new ServerLevel(2)};
            EntityNukeTorex.Cloudlet c = new EntityNukeTorex.Cloudlet();
            long[] bytes = new long[4];
            for (int step = 0; step < 3000; step++) {
                LOG.clear();
                ServerLevel l = levels[r.nextInt(2)];
                double x = r.nextInt(40), z = r.nextInt(40);
                boolean tiny = r.nextBoolean(), bale = r.nextBoolean();
                double col = r.nextDouble();
                int what = r.nextInt(4);
                long b0 = bean.getThreadAllocatedBytes(tid);
                if (what == 0) {
                    if (old) Old.hint(l, x, 64, z, 20F);
                    else Now.hint(l, x, 64, z, 20F);
                } else if (what == 1) {
                    if (old) Old.fromMuke(l, x, 64, z, tiny, bale);
                    else Now.fromMuke(l, x, 64, z, tiny, bale);
                } else if (what == 2) {
                    if (old) Old.waste(l, x, 64, z, tiny);
                    else Now.waste(l, x, 64, z, tiny);
                } else EntityNukeTorex.PALETTES.get((old ? 0 : 2) + (bale ? 1 : 0)).color(c, col);
                bytes[what] += bean.getThreadAllocatedBytes(tid) - b0;
                for (ServerLevel v : levels) v.time += r.nextInt(3);
            }
            return bytes[0] + " " + bytes[1] + " " + bytes[2] + " " + bytes[3];
        }
    }
}
