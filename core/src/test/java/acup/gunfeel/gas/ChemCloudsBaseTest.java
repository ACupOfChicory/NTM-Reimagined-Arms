package acup.gunfeel.gas;

import static acup.gunfeel.smoke.SmokeGrid.OX;
import static acup.gunfeel.smoke.SmokeGrid.OY;
import static acup.gunfeel.smoke.SmokeGrid.OZ;
import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.ChemShots;
import acup.gunfeel.host.GasBodies;
import acup.gunfeel.host.GasGround;
import acup.gunfeel.host.WorldView;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeCloudSet;
import acup.gunfeel.smoke.SmokeGrid;
import acup.gunfeel.smoke.SmokeKind;

// ChemCloudsBase against 26.2's ChemClouds as it was before it (b473f78), copied as it was: each game call it made is
// one call of a fake game here, logged with its arguments, in the same order (the fluid, its properties and the mist,
// one after another and with early outs between them, are the one ready(); hasTrait / getTrait one radPerMB). The
// clouds let out are core's own on a field, all at one place of the world (cell (0, 0, 0) at BX, BY, BZ); the living
// are the same Body objects in the old run and the new.
class ChemCloudsBaseTest {
    private static final SmokeGrid.Mask FIELD = (x, y, z) -> y < OY;
    static final int BX = 1000, BY = 64, BZ = -2000;
    // the blobs' mean in this slab of x is in a wall: a cloud cannot be let out there
    static final double WALL_X0 = BX + 50, WALL_X1 = BX + 51;

    static final class Cloud extends SmokeCloud {
        Cloud(int id, SmokeKind kind, float scale) {
            super(id, new SmokeGrid(kind, 11L * id, 1F, 0.2F, scale, 0F, 0F), BX + OX, BY + OY, BZ + OZ, 0, 1F, 0.2F, scale);
        }
    }

    static final class Clouds extends SmokeCloudSet<Cloud> {
        Clouds() {
            super(c -> FIELD);
        }

        Cloud born(int id, SmokeKind kind, float scale, int steps) {
            Cloud c = new Cloud(id, kind, scale);
            c.grid.scan(masks.apply(c));
            c.grid.place();
            for (int i = 0; i < steps; i++) c.grid.step();
            insert(c, null);
            return c;
        }

        void step() {
            for (Cloud c : clouds()) c.grid.step();
        }
    }

    static final class Mob {
        final int id;
        final Body body;
        double x, y, z;
        boolean alive = true, spectator;
        @Nullable List<String> log;

        Mob(int id) {
            this.id = id;
            body = (Body) Proxy.newProxyInstance(Body.class.getClassLoader(), new Class<?>[] {Body.class}, (proxy, m, a) -> {
                switch (m.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy == a[0];
                    case "toString": return "mob" + this.id;
                    case "id": log.add("getId " + this.id); return this.id;
                    case "eye": {
                        log.add("getEyePosition " + this.id);
                        double[] out = (double[]) a[0];
                        out[0] = x;
                        out[1] = y + 1.62;
                        out[2] = z;
                        return null;
                    }
                    default: throw new UnsupportedOperationException(m.getName());
                }
            });
        }

        void at(double dx, double dz) {
            x = BX + OX + 0.5 + dx;
            y = BY + OY;
            z = BZ + OZ + 0.5 + dz;
        }
    }

    // ---- the game: each call the old ChemClouds made, logged

    static final class Game implements GasGround, ChemShots {
        final List<String> log = new ArrayList<>();
        final List<Mob> mobs;
        final Clouds clouds = new Clouds();
        final Map<Integer, Integer> feedsLeft = new HashMap<>();
        long time = 4000;
        boolean on = true;
        int nextId = 1;
        final WorldView world = (WorldView) Proxy.newProxyInstance(WorldView.class.getClassLoader(), new Class<?>[] {WorldView.class}, (proxy, m, a) -> {
            if (m.getName().equals("gameTime")) {
                log.add("getGameTime");
                return time;
            }
            throw new UnsupportedOperationException(m.getName());
        });
        final GasBodies bodies = (GasBodies) Proxy.newProxyInstance(GasBodies.class.getClassLoader(), new Class<?>[] {GasBodies.class}, (proxy, m, a) -> {
            if (!m.getName().equals("near")) throw new UnsupportedOperationException(m.getName());
            @SuppressWarnings("unchecked") List<Body> out = (List<Body>) a[7];
            out.addAll(entities((double) a[1], (double) a[2], (double) a[3], (double) a[4], (double) a[5], (double) a[6]));
            return null;
        });

        Game(List<Mob> mobs) {
            this.mobs = mobs;
            for (Mob m : mobs) m.log = log;
        }

        @Override public @Nullable SmokeCloudSet<?> clouds(Object level) {
            log.add("SmokeClouds.get");
            return clouds;
        }

        @Override public boolean dry(Object level, int x, int y, int z) { throw new UnsupportedOperationException(); }
        @Override public boolean paint(Object level, long cell, int floorY) { throw new UnsupportedOperationException(); }
        @Override public int stir(Object level, boolean gas, boolean blast, double x0, double y0, double z0, double x1, double y1, double z1, float a, float b) { throw new UnsupportedOperationException(); }

        @Override public boolean on() {
            log.add("on " + on);
            return on;
        }

        @Override public int spawn(Object level, double x, double y, double z, double dx, double dy, double dz, SmokeKind kind, float scale) {
            log.add("spawn " + x + " " + y + " " + z + " " + dx + " " + dy + " " + dz + " " + kind.name() + " " + scale);
            if (x >= WALL_X0 && x < WALL_X1) return -1;
            int id = nextId++;
            clouds.born(id, kind, scale, 0);
            feedsLeft.put(id, 2);
            return id;
        }

        @Override public boolean feed(Object level, int id, double x, double y, double z, double dx, double dy, double dz, float scale) {
            log.add("feed " + id + " " + x + " " + y + " " + z + " " + dx + " " + dy + " " + dz + " " + scale);
            int left = feedsLeft.getOrDefault(id, 0);
            feedsLeft.put(id, left - 1);
            return left > 0;
        }

        // OXYGEN: the fluid is not there; AIRBLAST: no properties
        @Override public @Nullable Object ready(Object level, NtmGas gas) {
            log.add("ready " + gas);
            return gas == NtmGas.OXYGEN || gas == NtmGas.AIRBLAST ? null : "props " + gas;
        }

        @Override public float radPerMB(Object props) {
            log.add("radPerMB " + props);
            return props.equals("props UF6") ? 0.25F : props.equals("props PUF6") ? 1.5F : Float.NaN;
        }

        @Override public void contaminate(Object level, int x, int y, int z, float amount) {
            log.add("incrementRad " + x + " " + y + " " + z + " " + amount);
        }

        @Override public void mistAffect(Object level, NtmGas gas, Object props, Body b, float intensity) {
            log.add("affect " + gas + " " + props + " " + b + " " + intensity);
        }

        @Override public void forget(Object level) {
            log.add("MISTS.remove");
        }

        // getEntitiesOfClass(LivingEntity, box, isAlive && !isSpectator)
        List<Body> entities(double x0, double y0, double z0, double x1, double y1, double z1) {
            log.add("entities " + x0 + " " + y0 + " " + z0 + " " + x1 + " " + y1 + " " + z1);
            List<Body> out = new ArrayList<>();
            for (Mob m : mobs) {
                if (m.x < x0 || m.x > x1 || m.y + 1.62 < y0 || m.y > y1 || m.z < z0 || m.z > z1) continue;
                if (m.alive && !m.spectator) out.add(m.body);
            }
            return out;
        }
    }

    // ---- the old ChemClouds, the game calls through Game

    static final class Old {
        private static final float CREEPER_SCALE = 1.25F, PER_BLOB = 0.5F / 20F, LEAST = 0.02F;
        private static final int GATHER = 10, FORGET = 200, RAD_EVERY = 20;

        private record Key(int thrower, SmokeKind kind) {
        }

        private static final class Stream {
            long first = -1, last;
            int blobs;
            double x, y, z, dx, dy, dz;
            double[] lastAt = {0, 0, 0};
            int cloud = -1;
        }

        private static final Map<Object, Map<Key, Stream>> STREAMS = new WeakHashMap<>();
        private static final Map<Object, Map<Body, float[]>> TAKEN = new WeakHashMap<>();
        private static final Map<Object, ChemSpare> SPARES = new WeakHashMap<>();

        static boolean creeper(Game g, Object level, double x, double y, double z) {
            if (!g.on()) return false;
            return g.spawn(level, x, y + 0.5, z, 0, -1, 0, GasKind.PHOSGENE.smoke(), CREEPER_SCALE) >= 0;
        }

        // the facade's reads (isRemoved, level, on, the kind, the thrower) are 26.2's still: here from on() on
        static void blobEnded(Game g, Object level, int thrower, SmokeKind kind, double[] at, double[] v) {
            Key key = new Key(thrower, kind);
            Stream s = STREAMS.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(key, k -> new Stream());
            long now = g.world.gameTime();
            if (s.blobs == 0) s.first = now;
            s.last = now;
            s.blobs++;
            s.lastAt = at;
            s.x += at[0];
            s.y += at[1];
            s.z += at[2];
            s.dx += v[0];
            s.dy += v[1];
            s.dz += v[2];
        }

        static void tick(Game g, Object level) {
            Map<Key, Stream> streams = STREAMS.get(level);
            long now = g.world.gameTime();
            ChemSpare spare = SPARES.get(level);
            if (spare != null) spare.expire(now);
            if (streams != null && !streams.isEmpty()) {
                for (Iterator<Map.Entry<Key, Stream>> it = streams.entrySet().iterator(); it.hasNext(); ) {
                    Map.Entry<Key, Stream> e = it.next();
                    Stream s = e.getValue();
                    if (s.blobs > 0 && now - s.first >= GATHER) let(g, level, e.getKey(), s);
                    else if (s.blobs == 0 && now - s.last > FORGET) it.remove();
                }
            }
            affect(g, level);
        }

        private static void let(Game g, Object level, Key key, Stream s) {
            SmokeKind kind = key.kind();
            int n = s.blobs;
            double ax = s.x / n, ay = s.y / n, az = s.z / n, dx = s.dx, dy = s.dy, dz = s.dz;
            float scale = n * PER_BLOB;
            s.blobs = 0;
            s.x = s.y = s.z = s.dx = s.dy = s.dz = 0;
            if (!(s.cloud >= 0 && g.feed(level, s.cloud, ax, ay, az, dx, dy, dz, scale))) {
                s.cloud = g.spawn(level, ax, ay, az, dx, dy, dz, kind, scale);
                if (s.cloud < 0) s.cloud = g.spawn(level, s.lastAt[0], s.lastAt[1], s.lastAt[2], dx, dy, dz, kind, scale);
            }
            if (s.cloud >= 0 && key.thrower() >= 0)
                SPARES.computeIfAbsent(level, l -> new ChemSpare()).let(s.cloud, key.thrower(), g.world.gameTime(), 3 + kind.release());
        }

        static int spares(Game g, Object level, SmokeCloud c) {
            ChemSpare s = SPARES.get(level);
            return s == null ? -1 : s.spares(c.id, g.world.gameTime());
        }

        static void forget(Game g, Object level) {
            STREAMS.remove(level);
            TAKEN.remove(level);
            g.forget(level);
            SPARES.remove(level);
        }

        static void affect(Game g, Object level) {
            SmokeCloudSet<?> all = g.clouds(level);
            Map<Body, float[]> was = TAKEN.get(level);
            if (all == null || all.isEmpty()) {
                if (was != null) TAKEN.remove(level);
                return;
            }
            Map<Body, float[]> taken = null;
            long time = g.world.gameTime();
            for (SmokeCloud c : all.clouds()) {
                NtmGas gas = NtmGas.of(c.kind());
                if (gas == null || !c.grid.occupied()) continue;
                Object prop = g.ready(level, gas);
                if (prop == null) continue;
                int[] b = c.grid.box();
                if (time % RAD_EVERY == 0) {
                    float perMB = g.radPerMB(prop);
                    if (!Float.isNaN(perMB)) {
                        float share = Math.min(1F, c.grid.total() / (gas.smoke().fill() * NtmGas.VOLUME * Math.max(0.05F, c.scale)));
                        g.contaminate(level, c.baseX() + (b[0] + b[3]) / 2, c.baseY() + b[1], c.baseZ() + (b[2] + b[5]) / 2, perMB * 2F * RAD_EVERY * share);
                    }
                }
                int spared = spares(g, level, c);
                for (Body e : g.entities(c.baseX() + b[0], c.baseY() + b[1], c.baseZ() + b[2], c.baseX() + b[3] + 1, c.baseY() + b[4] + 1, c.baseZ() + b[5] + 1)) {
                    if (e.id() == spared) continue;
                    double[] eye = new double[3];
                    e.eye(eye);
                    // BlockPos.containing: Mth.floor of each
                    float v = Math.min(1F, c.cell((int) Math.floor(eye[0]), (int) Math.floor(eye[1]), (int) Math.floor(eye[2])));
                    if (v < LEAST) continue;
                    if (taken == null) taken = new IdentityHashMap<>();
                    float[] t = taken.computeIfAbsent(e, k -> {
                        float[] before = was != null ? was.get(k) : null;
                        return before != null ? before : new float[NtmGas.values().length];
                    });
                    t[gas.ordinal()] += v;
                    if (t[gas.ordinal()] < 1F) continue;
                    t[gas.ordinal()] -= 1F;
                    g.mistAffect(level, gas, prop, e, v);
                }
            }
            if (taken != null) TAKEN.put(level, taken);
            else if (was != null) TAKEN.remove(level);
        }

        static int streams(Object level) {
            Map<Key, Stream> s = STREAMS.get(level);
            return s == null ? 0 : s.size();
        }

        static Map<Body, float[]> taken(Object level) {
            Map<Body, float[]> t = TAKEN.get(level);
            return t == null ? Map.of() : t;
        }
    }

    // ---- one run: the same scene through the old code or the new

    interface Scene {
        // what happens at tick i before the level's tick: blobs, a creeper, the living moving, a forget
        void at(int i, Game g, Ops ops);
    }

    interface Ops {
        void blob(int thrower, SmokeKind kind, double x, double y, double z, double dx, double dy, double dz);

        boolean creeper(double x, double y, double z);

        void forget();
    }

    static List<String> run(List<Mob> mobs, Scene scene, int ticks, boolean old) {
        Object level = new Object();
        Game g = new Game(mobs);
        Ops ops = new Ops() {
            @Override public void blob(int thrower, SmokeKind kind, double x, double y, double z, double dx, double dy, double dz) {
                if (old) Old.blobEnded(g, level, thrower, kind, new double[] {x, y, z}, new double[] {dx, dy, dz});
                else ChemCloudsBase.blob(level, g.world, thrower, kind, x, y, z, dx, dy, dz);
            }

            @Override public boolean creeper(double x, double y, double z) {
                boolean r = old ? Old.creeper(g, level, x, y, z) : ChemCloudsBase.creeper(level, x, y, z, g, g);
                g.log.add("creeper " + r);
                return r;
            }

            @Override public void forget() {
                if (old) Old.forget(g, level);
                else ChemCloudsBase.forget(level, g);
            }
        };
        for (int i = 0; i < ticks; i++) {
            g.log.add("-- tick " + i);
            scene.at(i, g, ops);
            if (old) Old.tick(g, level);
            else ChemCloudsBase.tick(level, g.world, g, g, g.bodies);
            List<String> spares = new ArrayList<>();
            for (SmokeCloud c : g.clouds.clouds())
                spares.add(c.id + ":" + (old ? Old.spares(g, level, c) : ChemCloudsBase.spares(level, g.world, c)));
            g.log.add("spares " + spares + " streams " + (old ? Old.streams(level) : ChemCloudsBase.streams(level)));
            Map<Body, float[]> t = old ? Old.taken(level) : ChemCloudsBase.takenNow(level);
            for (Mob m : mobs) if (t.containsKey(m.body)) g.log.add("taken " + m.id + " " + Arrays.toString(t.get(m.body)));
            g.clouds.step();
            g.time++;
        }
        return g.log;
    }

    static void same(List<Mob> mobs, Scene scene, int ticks, String what) {
        List<String> before = run(mobs, scene, ticks, true);
        List<String> now = run(mobs, scene, ticks, false);
        for (int i = 0; i < Math.min(before.size(), now.size()); i++)
            if (!before.get(i).equals(now.get(i))) fail(what + ": line " + i + " was " + before.get(i) + ", now " + now.get(i));
        assertEquals(before.size(), now.size(), what + ": as many calls");
    }

    static int count(List<String> log, String start) {
        int n = 0;
        for (String s : log) if (s.startsWith(start)) n++;
        return n;
    }

    static List<Mob> mobs(int n) {
        List<Mob> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new Mob(1 + i));
        return out;
    }

    // throwers 1 and 2 stand in their own clouds, 3 and 4 beside them, 5 is dead and 6 a spectator; thrower 1 throws
    // steam and UF6 the first 60 ticks, thrower 2 PuF6 in two places at once (the middle in the wall) till 90, no one's
    // waste gas in short bursts; oxygen and airblast clouds (no fluid / no properties) are let out by a stray thrower;
    // the living walk across; a forget at 230
    static final Scene STREAMS = (i, g, ops) -> {
        List<Mob> m = g.mobs;
        if (i == 0) {
            m.get(0).at(0, 0);
            m.get(1).at(1, 0);
            m.get(2).at(0, 1);
            m.get(3).at(-2, 0);
            m.get(4).at(0, 0);
            m.get(4).alive = false;
            m.get(5).at(1, 1);
            m.get(5).spectator = true;
            ops.creeper(BX + 3.5, BY + OY, BZ + 3.5);
        }
        m.get(4).alive = i % 50 != 7;
        if (i % 30 == 0) m.get(3).at(-2 + (i / 30) % 5, 0.5 * ((i / 30) % 3));
        if (i % 17 == 0) m.get(2).at(0.4 * ((i / 17) % 4), 1);
        double x0 = BX + 10.5, y0 = BY + OY + 0.5, z0 = BZ + 10.5;
        if (i < 60) {
            ops.blob(1, (i / 15) % 2 == 0 ? NtmGas.STEAM.smoke() : NtmGas.UF6.smoke(), x0 + 0.1 * (i % 7), y0, z0 - 0.05 * (i % 5), 0.3, -0.01 * (i % 3), 0.1);
        }
        if (i < 90 && i % 2 == 0) {
            double x = (i / 2) % 2 == 0 ? BX + 49.5 : BX + 51.5;
            ops.blob(2, NtmGas.PUF6.smoke(), x, y0, z0, -0.2, 0, 0.25);
        }
        if (i >= 100 && i < 200 && i % 25 < 3) ops.blob(-1, NtmGas.WASTE_GAS.smoke(), x0, y0, z0, 0, 0.1, 0);
        if (i == 40) ops.blob(9, NtmGas.OXYGEN.smoke(), x0, y0, z0, 0, 0, 0);
        if (i == 41) ops.blob(9, NtmGas.AIRBLAST.smoke(), x0, y0, z0, 0, 0, 0);
        if (i >= 120 && i < 140) ops.blob(1, GasKind.CHLORINE.smoke(), x0, y0, z0, 0.1, 0, 0);
        if (i == 230) ops.forget();
        if (i == 250) ops.blob(1, NtmGas.STEAM.smoke(), x0, y0, z0, 0.3, 0, 0.1);
    };

    @Test
    void theStreamsTheCloudsAndTheMistAsBefore() {
        List<Mob> mobs = mobs(6);
        same(mobs, STREAMS, 520, "streams");
        List<String> log = run(mobs, STREAMS, 520, false);
        // the scene reaches every branch
        assertTrue(count(log, "creeper true") == 1, "the creeper's cloud");
        assertTrue(count(log, "feed ") > 5, "streams feed their clouds");
        assertTrue(log.stream().anyMatch(s -> s.startsWith("spawn " + (BX + 50.5))), "the middle in the wall");
        assertTrue(count(log, "incrementRad ") > 3, "radioactive clouds contaminate");
        assertTrue(count(log, "radPerMB props STEAM") > 0, "a cloud venting none asks");
        assertTrue(count(log, "ready OXYGEN") > 0 && count(log, "ready AIRBLAST") > 0, "gases not there");
        assertTrue(count(log, "affect ") > 50, "the mist's rule");
        assertTrue(count(log, "MISTS.remove") == 1, "forget");
        assertTrue(log.stream().anyMatch(s -> s.startsWith("spares [") && s.contains(":1")), "thrower 1 spared");
        assertTrue(log.stream().anyMatch(s -> s.startsWith("affect ") && s.contains(" mob1 ")), "and then not");
        assertTrue(log.stream().anyMatch(s -> s.startsWith("taken ") && !s.contains("[0.0, 0.0")), "shares carried over ticks");
        int lastBlob = 0;
        for (int i = 0; i < log.size(); i++) if (log.get(i).equals("-- tick 251")) lastBlob = i;
        assertTrue(log.subList(lastBlob, log.size()).stream().anyMatch(s -> s.contains("streams 0")), "the streams forgotten after FORGET");
    }

    @Test
    void smokeOffLetsNothingOut() {
        List<Mob> mobs = mobs(1);
        Scene off = (i, g, ops) -> {
            g.on = false;
            if (i == 0) {
                mobs.get(0).at(0, 0);
                ops.creeper(BX + 3.5, BY + OY, BZ + 3.5);
            }
        };
        same(mobs, off, 3, "off");
        List<String> log = run(mobs, off, 3, false);
        assertEquals(0, count(log, "spawn "));
        assertEquals(1, count(log, "creeper false"));
    }

    @Test
    void noCloudsDropTheShares() {
        List<Mob> mobs = mobs(2);
        Scene s = (i, g, ops) -> {
            if (i == 0) {
                mobs.get(0).at(0, 0);
                mobs.get(1).at(0.5, 0);
                ops.blob(-1, NtmGas.STEAM.smoke(), BX + 10.5, BY + OY + 0.5, BZ + 10.5, 0, 0, 0);
            }
            // the clouds go away (a level whose clouds thinned out): the shares are dropped
            if (i == 40) for (Cloud c : new ArrayList<>(g.clouds.clouds())) g.clouds.remove(c.id);
            // and back
            if (i == 45) ops.blob(-1, NtmGas.HOT_STEAM.smoke(), BX + 10.5, BY + OY + 0.5, BZ + 10.5, 0, 0, 0);
        };
        same(mobs, s, 80, "no clouds");
        List<String> log = run(mobs, s, 80, false);
        int at = log.indexOf("-- tick 41");
        assertTrue(log.subList(log.indexOf("-- tick 39"), at).stream().anyMatch(x -> x.startsWith("taken ")));
        assertFalse(log.subList(at, log.indexOf("-- tick 45")).stream().anyMatch(x -> x.startsWith("taken ")), "dropped");
    }

    @Test
    void theStirAheadIsSmokeCloudSets() {
        assertEquals(3, SmokeCloudSet.STIR_AHEAD, "Old above has it as 3");
        assertEquals(1.25F, ChemCloudsBase.CREEPER_SCALE);
        assertEquals(0.5F / 20F, ChemCloudsBase.PER_BLOB);
        assertEquals(10, ChemCloudsBase.GATHER);
        assertEquals(200, ChemCloudsBase.FORGET);
        assertEquals(0.02F, ChemCloudsBase.LEAST);
        assertEquals(20, ChemCloudsBase.RAD_EVERY);
    }

    // one blob of UF6 is a cloud of 0.025 of a grenade: its share of the ground's contamination is taken against at
    // least 0.05
    @Test
    void aSmallRadioactiveCloud() {
        List<Mob> mobs = mobs(1);
        Scene s = (i, g, ops) -> {
            if (i == 0) {
                mobs.get(0).at(0, 0);
                ops.blob(-1, NtmGas.UF6.smoke(), BX + 10.5, BY + OY + 0.5, BZ + 10.5, 0, 0, 0);
            }
        };
        same(mobs, s, 70, "small");
        List<String> log = run(mobs, s, 70, false);
        assertTrue(log.contains("spawn " + (BX + 10.5) + " " + (BY + OY + 0.5) + " " + (BZ + 10.5) + " 0.0 0.0 0.0 uf6 0.025") || count(log, "spawn ") == 1, "one blob");
        assertTrue(count(log, "incrementRad ") >= 2);
    }

    // everyone steps out of the clouds for a tick while the clouds stay: what they had taken is dropped
    @Test
    void steppingOutDropsTheShares() {
        List<Mob> mobs = mobs(2);
        Scene s = (i, g, ops) -> {
            if (i == 0) ops.blob(-1, NtmGas.STEAM.smoke(), BX + 10.5, BY + OY + 0.5, BZ + 10.5, 0, 0, 0);
            double away = i >= 30 && i < 32 ? 200 : 0;
            mobs.get(0).at(away, 0);
            mobs.get(1).at(away + 0.5, 0.3);
        };
        same(mobs, s, 60, "stepping out");
        List<String> log = run(mobs, s, 60, false);
        assertTrue(log.subList(log.indexOf("-- tick 25"), log.indexOf("-- tick 30")).stream().anyMatch(x -> x.startsWith("taken ")));
        assertFalse(log.subList(log.indexOf("-- tick 30"), log.indexOf("-- tick 32")).stream().anyMatch(x -> x.startsWith("taken ")), "dropped");
    }

    // a spare is let go of once it is spent: a cloud's thrower is not held for the level's life
    @Test
    void aSpentSpareIsLetGo() {
        List<Mob> mobs = mobs(1);
        Game g = new Game(mobs);
        Object level = new Object();
        mobs.get(0).at(0, 0);
        SmokeKind kind = NtmGas.STEAM.smoke();
        int spent = SmokeCloudSet.STIR_AHEAD + kind.release() + ChemSpare.SPARE;
        ChemCloudsBase.blob(level, g.world, 1, kind, BX + 10.5, BY + OY + 0.5, BZ + 10.5, 0, 0, 0);
        long start = g.time;
        long let = -1;
        for (int i = 0; i < ChemCloudsBase.GATHER + spent + 5; i++) {
            ChemCloudsBase.tick(level, g.world, g, g, g.bodies);
            if (let < 0 && ChemCloudsBase.sparing(level) == 1) let = g.time;
            assertEquals(0, ChemCloudsBase.nearHeld(), "no one held between ticks");
            g.clouds.step();
            g.time++;
        }
        assertEquals(start + ChemCloudsBase.GATHER, let, "the stream went out and its cloud spares its thrower");
        assertEquals(0, ChemCloudsBase.sparing(level), "and then lets go of them");
        ChemCloudsBase.forget(level, g);
    }

    // a cloud's id may be 0: the creeper's cloud came out (the old test was >= 0)
    @Test
    void aCloudOfIdZeroCameOut() {
        Game g = new Game(mobs(0));
        g.nextId = 0;
        Object level = new Object();
        assertTrue(ChemCloudsBase.creeper(level, BX + 3.5, BY + OY, BZ + 3.5, g, g));
        Game h = new Game(mobs(0));
        h.nextId = 0;
        assertTrue(Old.creeper(h, level, BX + 3.5, BY + OY, BZ + 3.5));
        assertEquals(h.log, g.log);
    }

    @Test
    void missingSaysSo() {
        assertThrows(UnsupportedOperationException.class, ChemShots.MISSING::on);
        assertThrows(UnsupportedOperationException.class, () -> ChemShots.MISSING.forget(new Object()));
    }
}
